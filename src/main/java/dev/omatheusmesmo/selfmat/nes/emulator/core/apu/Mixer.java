package dev.omatheusmesmo.selfmat.nes.emulator.core.apu;

import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

/**
 * Combines the channels with the formula of the console's nonlinear mixer. It runs on every CPU cycle while the
 * channels change far less often, so the slow divisions are only done for new inputs.
 */
final class Mixer {

    private static final int MAX_PULSES = 30;
    private static final double[] PULSE_LEVELS = new double[MAX_PULSES + 1];

    static {
        for (int pulses = 1; pulses <= MAX_PULSES; pulses++) {
            PULSE_LEVELS[pulses] = 95.88 / (8128.0 / pulses + 100);
        }
    }

    private int othersInput;
    private double othersLevel;

    /**
     * @return The output level, from 0 to about 1.
     */
    double level(int pulse1, int pulse2, int triangle, int noise, int dmc) {
        int input = triangle << 11 | noise << 7 | dmc;
        if (input != othersInput) {
            othersInput = input;
            othersLevel = othersLevel(triangle, noise, dmc);
        }
        return PULSE_LEVELS[pulse1 + pulse2] + othersLevel;
    }

    /**
     * @return How much louder the first pulse is than the second one, in the scale of {@link #level}.
     */
    static double pulseDifference(int pulse1, int pulse2) {
        return PULSE_LEVELS[pulse1] - PULSE_LEVELS[pulse2];
    }

    private static double othersLevel(int triangle, int noise, int dmc) {
        double others = triangle / 8227.0 + noise / 12241.0 + dmc / 22638.0;
        return others == 0 ? 0 : 159.79 / (1 / others + 100);
    }

    void sync(StateStream state) {
        othersInput = state.sync(othersInput);
        othersLevel = state.sync(othersLevel);
    }
}
