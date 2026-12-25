package dev.omatheusmesmo.selfmat.nes.emulator.core.apu;

import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

/**
 * The triangle wave channel, normally used for bass. It has no volume control, only two duration counters.
 */
final class TriangleChannel {

    private static final int STEPS = 32;
    private static final int PEAK = 15;
    private static final int MIN_AUDIBLE_PERIOD = 2;

    private final LengthCounter length = new LengthCounter();

    /** Starts at the silent step, so that powering on does not produce a pop. */
    private int position = PEAK;
    private int period;
    private int timer;
    private boolean control;
    private int linearReloadValue;
    private int linearCounter;
    private boolean linearReload;

    LengthCounter length() {
        return length;
    }

    /**
     * @param register The register inside the channel, from 0 to 3. Register 1 does not exist.
     */
    void write(int register, int value) {
        switch (register) {
            case 0 -> {
                control = (value & 0x80) != 0;
                length.setHalted(control);
                linearReloadValue = value & 0x7F;
            }
            case 2 -> period = (period & 0x700) | value;
            case 3 -> {
                period = (period & 0x0FF) | (value & 0b111) << 8;
                length.load(value);
                linearReload = true;
            }
            default -> { }
        }
    }

    /**
     * Advances the waveform. Called every CPU cycle. Ultrasonic periods hold the current level, which avoids
     * the pop that real speakers would filter out.
     */
    void clockTimer() {
        if (timer > 0) {
            timer--;
            return;
        }
        timer = period;
        if (length.isActive() && linearCounter > 0 && period >= MIN_AUDIBLE_PERIOD) {
            position = (position + 1) % STEPS;
        }
    }

    void clockQuarterFrame() {
        if (linearReload) {
            linearCounter = linearReloadValue;
        } else if (linearCounter > 0) {
            linearCounter--;
        }
        if (!control) {
            linearReload = false;
        }
    }

    void clockHalfFrame() {
        length.clockHalfFrame();
    }

    int output() {
        return position <= PEAK ? PEAK - position : position - PEAK - 1;
    }

    void sync(StateStream state) {
        length.sync(state);
        position = state.sync(position);
        period = state.sync(period);
        timer = state.sync(timer);
        control = state.sync(control);
        linearReloadValue = state.sync(linearReloadValue);
        linearCounter = state.sync(linearCounter);
        linearReload = state.sync(linearReload);
    }
}
