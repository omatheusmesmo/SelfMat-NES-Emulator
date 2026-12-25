package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import dev.omatheusmesmo.selfmat.nes.emulator.core.disk.DiskDrive;
import dev.omatheusmesmo.selfmat.nes.emulator.core.disk.RamAdapter;
import dev.omatheusmesmo.selfmat.nes.emulator.core.Nes;
import dev.omatheusmesmo.selfmat.nes.emulator.core.Region;
import dev.omatheusmesmo.selfmat.nes.emulator.core.apu.Apu;
import dev.omatheusmesmo.selfmat.nes.emulator.core.apu.Channel;
import dev.omatheusmesmo.selfmat.nes.emulator.core.debug.Debugger;
import dev.omatheusmesmo.selfmat.nes.emulator.core.input.Button;
import dev.omatheusmesmo.selfmat.nes.emulator.core.input.Controller;
import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.Ppu;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.ICartridge;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.RomLoader;
import dev.omatheusmesmo.selfmat.nes.emulator.netplay.Handshake;
import dev.omatheusmesmo.selfmat.nes.emulator.netplay.Netplay;
import dev.omatheusmesmo.selfmat.nes.emulator.ui.sdl.Speaker;
import dev.omatheusmesmo.selfmat.nes.emulator.ui.sound.SoundEffects;
import dev.omatheusmesmo.selfmat.nes.emulator.ui.sound.SoundProfile;

import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Files;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.zip.CRC32;

/**
 * A console running one ROM. The emulation has its own thread and leaves each picture for the interface to pick up.
 */
final class GameSession {

    private static final int GLOW_SAMPLE_STEP = 61;
    private static final int FRAMES_BETWEEN_SAVES = 300;
    private static final int FRAMES_OF_A_GLANCE = 600;
    private static final long REWIND_BYTES = 48 << 20;

    private final RomEntry rom;
    private final Nes nes;
    private final Speaker speaker;
    private final EmulationLoop loop;
    private final BatterySave save;
    private final StateSlots states;
    private final CheatList cheats;
    private final DiskDrive drive;
    private long framesPlayed;
    private boolean zapper;
    private Netplay netplay;
    private boolean guest;
    private final long romChecksum;
    private final short[] samples = new short[Apu.SAMPLE_RATE / 10];
    private final short[] pulseDifference = new short[samples.length];
    private final short[] stereo = new short[2 * samples.length];
    private final SoundEffects effects = new SoundEffects();
    private final Set<Channel> muted = EnumSet.noneOf(Channel.class);

    private final int[] picture = new int[Ppu.SCREEN_WIDTH * Ppu.SCREEN_HEIGHT];
    private boolean pictureIsNew;
    private volatile String failure;

    /**
     * @param region The version of the console to run it on.
     * @param speaker Where the sound goes, or null for a silent preview, which never changes the saved game.
     */
    GameSession(RomEntry rom, Region region, Speaker speaker) throws IOException {
        this(rom, region, speaker, speaker != null);
    }

    /** @param savesProgress Whether the battery of the cartridge is written to its file. */
    GameSession(RomEntry rom, Region region, Speaker speaker, boolean savesProgress) throws IOException {
        this.rom = rom;
        ICartridge cartridge = new RomLoader(Settings.defaultFile().getParent()).loadRom(rom.path().toString());
        this.save = insertBattery(rom, cartridge, savesProgress);
        this.romChecksum = checksum(cartridge);
        this.drive = cartridge.getMapper() instanceof RamAdapter adapter ? adapter.drive() : null;
        this.states = new StateSlots(rom.filesPath(), romChecksum);
        this.nes = new Nes(cartridge, region);
        this.cheats = new CheatList(rom.filesPath());
        nes.setCheats(speaker == null ? List.of() : cheats.inUse());
        this.speaker = speaker;
        this.loop = new EmulationLoop(nes, new Rewind(speaker == null ? 0 : REWIND_BYTES), this::finishFrame, error -> failure = String.valueOf(error.getMessage()));
        loop.start();
    }

    RomEntry rom() {
        return rom;
    }

    Region region() {
        return nes.region();
    }

    /** @return Why the emulation stopped, or null while it is fine. */
    String failure() {
        return failure;
    }

    /**
     * @param player The player, from 0.
     * @param buttons What they hold, as a combination of {@link Button#mask()}.
     * @param turboButtons What they want to press many times a second.
     */
    void hold(int player, int buttons, int turboButtons) {
        if (netplay != null) {
            if (player == 0) {
                netplay.hold(buttons, turboButtons);
            }
            return;
        }
        Controller controller = player == 0 ? nes.controller1() : nes.controller2();
        controller.setPressed(buttons);
        controller.setTurbo(turboButtons);
    }

    /** Tells apart the games of two players who want to play together. */
    long romChecksum() {
        return romChecksum;
    }

    /** @return The state that the other player must start from. */
    byte[] copyConsole() {
        return loop.withConsole(Nes::saveState);
    }

    /**
     * Shares the game with another player from the given state on. Everything that only one of the consoles would have
     * is taken away.
     */
    void share(Handshake.Start start) {
        connectZapper(false);
        loop.withConsole(console -> {
            console.setCheats(List.of());
            console.loadState(start.state());
            return null;
        });
        loop.setSpeed(Speed.NORMAL);
        netplay = start.netplay();
        guest |= netplay.player() != 0;
        loop.setGate(netplay::startFrame);
    }

    boolean isShared() {
        return netplay != null;
    }

    boolean isWaitingForPlayer() {
        return netplay != null && netplay.isWaiting();
    }

    /** @return Why the game has just stopped being shared, if it has. From then on it goes on with one player. */
    Optional<String> takeSharingEnd() {
        Optional<String> ending = netplay == null ? Optional.empty() : netplay.ending();
        ending.ifPresent(reason -> {
            loop.setGate(console -> true);
            netplay = null;
            hold(0, 0, 0);
            hold(1, 0, 0);
            applyCheats();
        });
        return ending;
    }

    void stopSharing() {
        if (netplay != null) {
            netplay.close();
        }
    }

    /** @return Whether the game has more than one side of a disk to choose from. */
    boolean canChangeDisk() {
        return drive != null && drive.sides() > 1 && !isShared();
    }

    /** @return The side in the drive, as it is written on the disks. */
    String diskSide() {
        String name = "ide " + (char) ('A' + drive.side() % 2);
        return drive.sides() > 2 ? "Disk " + (drive.side() / 2 + 1) + ", s" + name : "S" + name;
    }

    void changeDisk(int steps) {
        loop.withConsole(console -> {
            drive.insert(Math.floorMod(drive.side() + steps, drive.sides()));
            return null;
        });
    }

    boolean hasZapper() {
        return zapper;
    }

    void connectZapper(boolean connected) {
        zapper = connected;
        loop.withConsole(console -> {
            console.connectZapper(connected);
            return null;
        });
    }

    /** Points the light gun at a pixel of the picture, or away from the screen when there is none. */
    void aim(Optional<Stage.Pixel> pixel) {
        pixel.ifPresentOrElse(target -> nes.zapper().aimAt(target.x(), target.y()), nes.zapper()::aimAway);
    }

    void shoot() {
        nes.zapper().pullTrigger();
    }

    void setSpeed(Speed speed, FastForward fastForward) {
        loop.setFastForward(fastForward);
        loop.setSpeed(speed);
    }

    /** Runs only one frame of the paused game. */
    void advanceFrame() {
        loop.advanceFrame();
    }

    void setPaused(boolean paused) {
        hold(0, 0, 0);
        hold(1, 0, 0);
        loop.setPaused(paused);
        if (paused && speaker != null) {
            speaker.silence();
        }
    }

    void reset() {
        loop.withConsole(console -> {
            console.reset();
            return null;
        });
    }

    /** @return Whether a breakpoint has paused the game. */
    boolean isAtBreakpoint() {
        return loop.isAtBreakpoint();
    }

    /** Lets the debugger move the paused game, and shows how far the picture has got. */
    void debug(Consumer<Debugger> action) {
        try {
            loop.withConsole(console -> {
                action.accept(loop.debugger());
                console.apu().drainSamples(samples, pulseDifference);
                show(console.ppu().frameBuffer());
                return null;
            });
        } catch (IllegalStateException e) {
            failure = e.getMessage();
        }
    }

    /** Looks at the paused game without moving it. */
    void inspect(Consumer<Debugger> action) {
        loop.withConsole(console -> {
            action.accept(loop.debugger());
            return null;
        });
    }

    StateSlots states() {
        return states;
    }

    /** @return A copy of the latest picture, as 0xRRGGBB pixels. */
    synchronized int[] copyPicture() {
        return picture.clone();
    }

    CheatList cheats() {
        return cheats;
    }

    /** Must be called after a change to {@link #cheats()}. */
    void applyCheats() {
        loop.withConsole(console -> {
            console.setCheats(cheats.inUse());
            return null;
        });
    }

    void setSound(SoundProfile profile) {
        effects.setProfile(profile);
    }

    boolean isMuted(Channel channel) {
        return muted.contains(channel);
    }

    void toggle(Channel channel) {
        if (!muted.remove(channel)) {
            muted.add(channel);
        }
        loop.withConsole(console -> {
            console.apu().setMuted(muted);
            return null;
        });
    }

    void saveState(int slot) throws IOException {
        states.save(slot, loop.withConsole(GameSession::momentOf));
    }

    /** Continues from a saved state, or leaves the game as it is when that is not possible. */
    void loadState(int slot) throws IOException {
        StateSlots.Moment moment = states.load(slot);
        if (moment.picture().length != picture.length) {
            throw new IOException("The file is damaged");
        }
        try {
            loop.withConsole(console -> {
                console.loadState(moment.console());
                show(moment.picture());
                return null;
            });
        } catch (IllegalArgumentException e) {
            throw new IOException(e.getMessage(), e);
        }
    }

    /**
     * Stops the game, which can be continued later from the last session slot unless it was only a glance.
     */
    void stop() {
        stopSharing();
        loop.stop();
        if (!guest && speaker != null && failure == null && framesPlayed >= FRAMES_OF_A_GLANCE) {
            try {
                saveState(StateSlots.LAST_SESSION);
            } catch (IOException e) {
                System.err.println("Could not save the last session: " + e.getMessage());
            }
        }
        if (save != null) {
            save.store();
            save.close();
        }
        if (speaker != null) {
            speaker.silence();
        }
    }

    /**
     * Copies the latest picture into the given array, unless it was already taken.
     */
    synchronized boolean takePicture(int[] target) {
        if (!pictureIsNew) {
            return false;
        }
        System.arraycopy(picture, 0, target, 0, picture.length);
        pictureIsNew = false;
        return true;
    }

    /**
     * @return The color that dominates a picture, estimated from a sample of its pixels. Vivid pixels count more,
     * because a plain average of different colors is always gray.
     */
    static int dominantColor(int[] picture) {
        long red = 0;
        long green = 0;
        long blue = 0;
        long total = 0;
        for (int i = 0; i < picture.length; i += GLOW_SAMPLE_STEP) {
            int r = (picture[i] >> 16) & 0xFF;
            int g = (picture[i] >> 8) & 0xFF;
            int b = picture[i] & 0xFF;
            int vividness = Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b));
            int weight = 1 + vividness * vividness / 64;
            red += (long) r * weight;
            green += (long) g * weight;
            blue += (long) b * weight;
            total += weight;
        }
        return (int) (red / total) << 16 | (int) (green / total) << 8 | (int) (blue / total);
    }

    /**
     * Shortens the sound by the given factor, in place, so it lasts as long as the picture. It gets higher, like a
     * tape that is played too fast.
     * @return The number of samples left.
     */
    static int speedUp(short[] samples, int count, int factor) {
        int shorter = count / factor;
        for (int i = 0; i < shorter; i++) {
            int sum = 0;
            for (int j = 0; j < factor; j++) {
                sum += samples[i * factor + j];
            }
            samples[i] = (short) (sum / factor);
        }
        return shorter;
    }

    private static BatterySave insertBattery(RomEntry rom, ICartridge cartridge, boolean writable) throws IOException {
        byte[] memory = cartridge.getMapper().saveMemory();
        if (!rom.battery() || memory.length == 0) {
            return null;
        }
        Path file = BatterySave.fileFor(rom.filesPath());
        if (rom.isDisk() && Files.exists(file) && Files.size(file) != memory.length) {
            throw new IOException(file.getFileName() + " belongs to another game or emulator");
        }
        if (writable) {
            return new BatterySave(rom.filesPath(), memory);
        }
        BatterySave.load(rom.filesPath(), memory);
        return null;
    }

    private static StateSlots.Moment momentOf(Nes console) {
        return new StateSlots.Moment(console.ppu().frameBuffer().clone(), console.saveState());
    }

    private static long checksum(ICartridge cartridge) {
        CRC32 checksum = new CRC32();
        checksum.update(cartridge.prgRomData());
        checksum.update(cartridge.chrRomData());
        return checksum.getValue();
    }

    private synchronized void show(int[] frame) {
        System.arraycopy(frame, 0, picture, 0, picture.length);
        pictureIsNew = true;
    }

    private void finishFrame(Nes console) {
        framesPlayed++;
        if (save != null && framesPlayed % FRAMES_BETWEEN_SAVES == 0) {
            save.store();
        }
        show(console.ppu().frameBuffer());
        int count = console.apu().drainSamples(samples, pulseDifference);
        if (speaker == null || loop.speed() == Speed.REWIND) {
            return;
        }
        if (loop.speed() == Speed.FAST) {
            int factor = loop.fastForward().factor();
            speedUp(pulseDifference, count, factor);
            count = speedUp(samples, count, factor);
        }
        effects.process(samples, pulseDifference, count, stereo);
        speaker.play(stereo, count);
    }
}
