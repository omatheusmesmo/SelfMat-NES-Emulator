package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import dev.omatheusmesmo.selfmat.nes.emulator.core.Nes;
import dev.omatheusmesmo.selfmat.nes.emulator.core.apu.Apu;
import dev.omatheusmesmo.selfmat.nes.emulator.core.input.Button;
import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.Ppu;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.ICartridge;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.RomLoader;
import dev.omatheusmesmo.selfmat.nes.emulator.ui.sdl.Speaker;

import java.io.IOException;

/**
 * A console running one ROM. The emulation has its own thread and leaves each picture for the interface to pick up.
 */
final class GameSession {

    private static final int GLOW_SAMPLE_STEP = 61;
    private static final int FRAMES_BETWEEN_SAVES = 300;

    private final RomEntry rom;
    private final Nes nes;
    private final Speaker speaker;
    private final EmulationLoop loop;
    private final BatterySave save;
    private final short[] samples = new short[Apu.SAMPLE_RATE / 10];

    private final int[] picture = new int[Ppu.SCREEN_WIDTH * Ppu.SCREEN_HEIGHT];
    private boolean pictureIsNew;
    private volatile String failure;

    /**
     * @param speaker Where the sound goes, or null for a silent preview, which never changes the saved game.
     */
    GameSession(RomEntry rom, Speaker speaker) throws IOException {
        this.rom = rom;
        ICartridge cartridge = new RomLoader().loadRom(rom.path().toString());
        this.save = insertBattery(rom, cartridge, speaker != null);
        this.nes = new Nes(cartridge);
        this.speaker = speaker;
        this.loop = new EmulationLoop(nes, this::finishFrame, error -> failure = String.valueOf(error.getMessage()));
        loop.start();
    }

    RomEntry rom() {
        return rom;
    }

    /** @return Why the emulation stopped, or null while it is fine. */
    String failure() {
        return failure;
    }

    /**
     * @param first The held buttons of the first controller, as a combination of {@link Button#mask()}.
     * @param second The same for the second controller.
     */
    void hold(int first, int second) {
        nes.controller1().setPressed(first);
        nes.controller2().setPressed(second);
    }

    void setPaused(boolean paused) {
        hold(0, 0);
        loop.setPaused(paused);
        if (paused && speaker != null) {
            speaker.silence();
        }
    }

    void reset() {
        loop.requestReset();
    }

    void stop() {
        loop.stop();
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

    private static BatterySave insertBattery(RomEntry rom, ICartridge cartridge, boolean writable) throws IOException {
        byte[] memory = cartridge.getMapper().saveMemory();
        if (!rom.battery() || memory.length == 0) {
            return null;
        }
        if (writable) {
            return new BatterySave(rom.path(), memory);
        }
        BatterySave.load(rom.path(), memory);
        return null;
    }

    private void finishFrame(Nes console) {
        if (save != null && console.ppu().frameCount() % FRAMES_BETWEEN_SAVES == 0) {
            save.store();
        }
        synchronized (this) {
            System.arraycopy(console.ppu().frameBuffer(), 0, picture, 0, picture.length);
            pictureIsNew = true;
        }
        int count = console.apu().drainSamples(samples);
        if (speaker != null) {
            speaker.play(samples, count);
        }
    }
}
