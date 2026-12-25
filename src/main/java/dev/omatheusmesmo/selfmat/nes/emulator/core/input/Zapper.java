package dev.omatheusmesmo.selfmat.nes.emulator.core.input;

import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.Ppu;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * The light gun. Its sensor sees a small spot of the television, and stays on for some scanlines after the beam has
 * lit it. That is how a game finds out where it points. It may be moved from another thread.
 */
public final class Zapper {

    private static final int LIGHT_MISSING = 0x08;
    private static final int TRIGGER_HALF_PULLED = 0x10;
    /** The switch goes back by itself once the trigger is all the way in. */
    private static final int TRIGGER_FRAMES = 5;
    private static final int SPOT_RADIUS = 3;

    private static final double DARKEST_VISIBLE = 0.2;
    private static final double DARK_GRAY = 0.4;
    private static final double LIGHT_GRAY = 0.68;
    /**
     * How many scanlines each shade is seen for, as the author of Zap Ruder measured on the real one. The beam needs
     * some of them to cross the spot, and each row in it only lasts for the others.
     */
    private static final double DARK_GRAY_LINES = 19 - 2 * SPOT_RADIUS;
    private static final double LIGHT_GRAY_LINES = 24 - 2 * SPOT_RADIUS;
    private static final double WHITE_LINES = 26 - 2 * SPOT_RADIUS;

    private record Aim(int x, int y) {
    }

    private final AtomicInteger triggerFrames = new AtomicInteger();
    private volatile Aim aim;

    /** Points at a pixel of the picture. */
    public void aimAt(int x, int y) {
        aim = new Aim(x, y);
    }

    /** Points away from the television. */
    public void aimAway() {
        aim = null;
    }

    /** Starts with the next frame, so that every pull lasts the same. */
    public void pullTrigger() {
        triggerFrames.set(TRIGGER_FRAMES + 1);
    }

    /** Must be called before each frame. */
    public void startFrame() {
        triggerFrames.updateAndGet(frames -> Math.max(0, frames - 1));
    }

    /**
     * @param ppu Tells which part of the picture the beam has already drawn.
     * @return The bits that the gun puts in the register of its port.
     */
    public int read(Ppu ppu) {
        int trigger = triggerFrames.get() > 0 ? TRIGGER_HALF_PULLED : 0;
        return seesLight(ppu) ? trigger : trigger | LIGHT_MISSING;
    }

    private boolean seesLight(Ppu ppu) {
        Aim spot = aim;
        if (spot == null) {
            return false;
        }
        int first = Math.max(0, spot.y - SPOT_RADIUS);
        int last = Math.min(Ppu.SCREEN_HEIGHT - 1, spot.y + SPOT_RADIUS);
        for (int row = first; row <= last; row++) {
            int age = ppu.scanline() - row;
            boolean drawn = age > 0 || age == 0 && ppu.dot() > spot.x + SPOT_RADIUS;
            if (drawn && age < visibleLines(brightness(ppu.frameBuffer(), spot.x, row))) {
                return true;
            }
        }
        return false;
    }

    /** @return The average brightness of the part of a row that the sensor sees, from 0 to 1. */
    private static double brightness(int[] picture, int x, int row) {
        double sum = 0;
        for (int column = x - SPOT_RADIUS; column <= x + SPOT_RADIUS; column++) {
            if (column >= 0 && column < Ppu.SCREEN_WIDTH) {
                int color = picture[row * Ppu.SCREEN_WIDTH + column];
                sum += 0.299 * (color >> 16 & 0xFF) + 0.587 * (color >> 8 & 0xFF) + 0.114 * (color & 0xFF);
            }
        }
        return sum / ((2 * SPOT_RADIUS + 1) * 255);
    }

    private static double visibleLines(double brightness) {
        if (brightness < DARKEST_VISIBLE) {
            return 0;
        }
        if (brightness < LIGHT_GRAY) {
            return between(brightness, DARK_GRAY, DARK_GRAY_LINES, LIGHT_GRAY, LIGHT_GRAY_LINES);
        }
        return between(brightness, LIGHT_GRAY, LIGHT_GRAY_LINES, 1, WHITE_LINES);
    }

    private static double between(double value, double from, double fromLines, double to, double toLines) {
        return fromLines + (value - from) / (to - from) * (toLines - fromLines);
    }
}
