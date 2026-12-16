package dev.omatheusmesmo.selfmat.nes.emulator.core.ppu;

/**
 * The NES Picture Processing Unit, reduced for now to its timing: a dot counter inside a scanline and a
 * scanline counter inside a frame. One {@link #clock()} is one PPU dot, which is a third of a CPU cycle.
 * An NTSC frame is 341 dots by 262 scanlines (89,342 dots). Registers, memory and rendering are added later.
 */
public class Ppu {

    /** Number of dots (PPU clock cycles) in one scanline, numbered 0 to 340. */
    public static final int DOTS_PER_SCANLINE = 341;
    /** Number of scanlines in one NTSC frame: 240 visible, 1 post-render, 20 vblank and 1 pre-render. */
    public static final int SCANLINES_PER_FRAME = 262;

    private int dot;
    private int scanline;
    private long frameCount;

    /**
     * Advances the PPU by one dot, wrapping to the next scanline and the next frame as needed.
     */
    public void clock() {
        dot++;
        if (dot == DOTS_PER_SCANLINE) {
            dot = 0;
            scanline++;
            if (scanline == SCANLINES_PER_FRAME) {
                scanline = 0;
                frameCount++;
            }
        }
    }

    /**
     * Returns the timing counters to the start of frame 0.
     */
    public void reset() {
        dot = 0;
        scanline = 0;
        frameCount = 0;
    }

    /** @return The current dot inside the scanline, from 0 to 340. */
    public int dot() {
        return dot;
    }

    /** @return The current scanline inside the frame, from 0 to 261. */
    public int scanline() {
        return scanline;
    }

    /** @return How many full frames have completed since the last reset. */
    public long frameCount() {
        return frameCount;
    }
}
