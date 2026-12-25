package dev.omatheusmesmo.selfmat.nes.emulator.core.apu;

import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

/**
 * One of the two square wave channels, with selectable duty cycle, volume envelope and pitch sweep.
 */
final class PulseChannel {

    private static final int[][] DUTY_CYCLES = {
            {0, 1, 0, 0, 0, 0, 0, 0},
            {0, 1, 1, 0, 0, 0, 0, 0},
            {0, 1, 1, 1, 1, 0, 0, 0},
            {1, 0, 0, 1, 1, 1, 1, 1}
    };
    private static final int MIN_PERIOD = 8;
    private static final int MAX_PERIOD = 0x7FF;

    private final LengthCounter length = new LengthCounter();
    private final Envelope envelope = new Envelope();
    private final int sweepNegateExtra;
    private final boolean hasSweep;

    private int duty;
    private int sequencePosition;
    private int period;
    private int timer;

    private boolean sweepEnabled;
    private boolean sweepNegate;
    private boolean sweepReload;
    private int sweepPeriod;
    private int sweepShift;
    private int sweepDivider;

    /**
     * @param sweepNegateExtra Extra amount subtracted when sweeping up: 1 on the first channel, 0 on the
     *                         second, because the hardware negates in ones' and two's complement respectively.
     */
    PulseChannel(int sweepNegateExtra) {
        this(sweepNegateExtra, true);
    }

    private PulseChannel(int sweepNegateExtra, boolean hasSweep) {
        this.sweepNegateExtra = sweepNegateExtra;
        this.hasSweep = hasSweep;
    }

    /**
     * @return A channel like those of the MMC5, that cannot change its own pitch and accepts any period.
     */
    static PulseChannel withoutSweep() {
        return new PulseChannel(0, false);
    }

    LengthCounter length() {
        return length;
    }

    /**
     * @param register The register inside the channel, from 0 to 3.
     */
    void write(int register, int value) {
        switch (register) {
            case 0 -> {
                duty = value >> 6;
                length.setHalted((value & 0x20) != 0);
                envelope.write(value);
            }
            case 1 -> {
                sweepEnabled = hasSweep && (value & 0x80) != 0;
                sweepPeriod = (value >> 4) & 0b111;
                sweepNegate = (value & 0x08) != 0;
                sweepShift = value & 0b111;
                sweepReload = true;
            }
            case 2 -> period = (period & 0x700) | value;
            default -> {
                period = (period & 0x0FF) | (value & 0b111) << 8;
                length.load(value);
                sequencePosition = 0;
                envelope.restart();
            }
        }
    }

    /**
     * Advances the waveform. Called every second CPU cycle.
     */
    void clockTimer() {
        if (timer == 0) {
            timer = period;
            sequencePosition = (sequencePosition + 1) & 0b111;
        } else {
            timer--;
        }
    }

    void clockQuarterFrame() {
        envelope.clockQuarterFrame();
    }

    void clockHalfFrame() {
        length.clockHalfFrame();
        if (sweepDivider == 0 && sweepEnabled && sweepShift > 0 && !isMutedBySweep()) {
            period = sweepTarget();
        }
        if (sweepDivider == 0 || sweepReload) {
            sweepDivider = sweepPeriod;
            sweepReload = false;
        } else {
            sweepDivider--;
        }
    }

    int output() {
        boolean silent = !length.isActive() || isMutedBySweep() || DUTY_CYCLES[duty][sequencePosition] == 0;
        return silent ? 0 : envelope.volume();
    }

    private int sweepTarget() {
        int change = period >> sweepShift;
        return sweepNegate ? Math.max(0, period - change - sweepNegateExtra) : period + change;
    }

    /**
     * An out-of-range target period silences the channel even when the sweep itself is disabled.
     */
    private boolean isMutedBySweep() {
        return hasSweep && (period < MIN_PERIOD || sweepTarget() > MAX_PERIOD);
    }

    void sync(StateStream state) {
        length.sync(state);
        envelope.sync(state);
        duty = state.sync(duty);
        sequencePosition = state.sync(sequencePosition);
        period = state.sync(period);
        timer = state.sync(timer);
        sweepEnabled = state.sync(sweepEnabled);
        sweepNegate = state.sync(sweepNegate);
        sweepReload = state.sync(sweepReload);
        sweepPeriod = state.sync(sweepPeriod);
        sweepShift = state.sync(sweepShift);
        sweepDivider = state.sync(sweepDivider);
    }
}
