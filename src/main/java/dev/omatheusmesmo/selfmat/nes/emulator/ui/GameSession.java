package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import dev.omatheusmesmo.selfmat.nes.emulator.core.Nes;
import dev.omatheusmesmo.selfmat.nes.emulator.core.apu.Apu;
import dev.omatheusmesmo.selfmat.nes.emulator.core.input.Button;
import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.Ppu;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.RomLoader;
import dev.omatheusmesmo.selfmat.nes.emulator.ui.sdl.Speaker;

import java.io.IOException;

/**
 * A console running one ROM. The emulation has its own thread and leaves each picture for the interface to pick up.
 */
final class GameSession {

    private static final int GLOW_SAMPLE_STEP = 61;

    private final RomEntry rom;
    private final Nes nes;
    private final Speaker speaker;
    private final EmulationLoop loop;
    private final short[] samples = new short[Apu.SAMPLE_RATE / 10];

    private final int[] picture = new int[Ppu.SCREEN_WIDTH * Ppu.SCREEN_HEIGHT];
    private boolean pictureIsNew;
    private volatile String failure;

    /**
     * @param speaker Where the sound goes, or null to run silently.
     */
    GameSession(RomEntry rom, Speaker speaker) throws IOException {
        this.rom = rom;
        this.nes = new Nes(new RomLoader().loadRom(rom.path().toString()));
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

    void press(Button button, boolean down) {
        nes.controller1().setPressed(button, down);
    }

    void releaseButtons() {
        nes.controller1().releaseAll();
    }

    void setPaused(boolean paused) {
        releaseButtons();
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

    private void finishFrame(Nes console) {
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
