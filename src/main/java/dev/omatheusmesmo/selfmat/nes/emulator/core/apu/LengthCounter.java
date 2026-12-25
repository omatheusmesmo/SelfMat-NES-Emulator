package dev.omatheusmesmo.selfmat.nes.emulator.core.apu;

import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

/**
 * Silences a channel after a programmed duration, counted in half frames.
 */
final class LengthCounter {

    private static final int[] DURATIONS = {
            10, 254, 20, 2, 40, 4, 80, 6, 160, 8, 60, 10, 14, 12, 26, 14,
            12, 16, 24, 18, 48, 20, 96, 22, 192, 24, 72, 26, 16, 28, 32, 30
    };

    private static final int NOTHING = -1;

    private boolean enabled;
    private boolean halted;
    private boolean nextHalted;
    private int remaining;
    private int pendingLoad = NOTHING;

    void setEnabled(boolean enabled) {
        this.enabled = enabled;
        if (!enabled) {
            remaining = 0;
            pendingLoad = NOTHING;
        }
    }

    void setHalted(boolean halted) {
        nextHalted = halted;
    }

    /**
     * Loads a duration from the upper five bits of the channel's last register. Ignored while disabled.
     */
    void load(int registerValue) {
        if (enabled) {
            pendingLoad = DURATIONS[registerValue >> 3];
        }
    }

    /**
     * Counts down. A load written in this same cycle is lost if the counter was still running.
     */
    void clockHalfFrame() {
        if (remaining > 0) {
            pendingLoad = NOTHING;
            if (!halted) {
                remaining--;
            }
        }
    }

    /**
     * Applies the register writes of the previous CPU cycle. Must run after any half frame of this cycle.
     */
    void applyWrites() {
        halted = nextHalted;
        if (pendingLoad != NOTHING) {
            remaining = pendingLoad;
            pendingLoad = NOTHING;
        }
    }

    boolean isActive() {
        return remaining > 0 || pendingLoad != NOTHING;
    }

    void sync(StateStream state) {
        enabled = state.sync(enabled);
        halted = state.sync(halted);
        nextHalted = state.sync(nextHalted);
        remaining = state.sync(remaining);
        pendingLoad = state.sync(pendingLoad);
    }
}
