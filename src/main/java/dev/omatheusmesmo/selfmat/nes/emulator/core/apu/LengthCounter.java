package dev.omatheusmesmo.selfmat.nes.emulator.core.apu;

/**
 * Silences a channel after a programmed duration, counted in half frames.
 */
final class LengthCounter {

    private static final int[] DURATIONS = {
            10, 254, 20, 2, 40, 4, 80, 6, 160, 8, 60, 10, 14, 12, 26, 14,
            12, 16, 24, 18, 48, 20, 96, 22, 192, 24, 72, 26, 16, 28, 32, 30
    };

    private boolean enabled;
    private boolean halted;
    private int remaining;

    void setEnabled(boolean enabled) {
        this.enabled = enabled;
        if (!enabled) {
            remaining = 0;
        }
    }

    void setHalted(boolean halted) {
        this.halted = halted;
    }

    /**
     * Loads a duration from the upper five bits of the channel's last register. Ignored while disabled.
     */
    void load(int registerValue) {
        if (enabled) {
            remaining = DURATIONS[registerValue >> 3];
        }
    }

    void clockHalfFrame() {
        if (remaining > 0 && !halted) {
            remaining--;
        }
    }

    boolean isActive() {
        return remaining > 0;
    }
}
