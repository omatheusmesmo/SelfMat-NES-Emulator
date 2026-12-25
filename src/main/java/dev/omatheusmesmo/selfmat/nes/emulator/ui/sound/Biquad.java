package dev.omatheusmesmo.selfmat.nes.emulator.ui.sound;

import dev.omatheusmesmo.selfmat.nes.emulator.core.apu.Apu;

/**
 * A second order filter, with the formulas of the Audio EQ Cookbook by Robert Bristow-Johnson.
 */
final class Biquad {

    /** The largest quality that does not raise any frequency. */
    private static final double FLAT = Math.sqrt(0.5);

    private final double b0;
    private final double b1;
    private final double b2;
    private final double a1;
    private final double a2;
    private double memory1;
    private double memory2;

    private Biquad(double b0, double b1, double b2, double a0, double a1, double a2) {
        this.b0 = b0 / a0;
        this.b1 = b1 / a0;
        this.b2 = b2 / a0;
        this.a1 = a1 / a0;
        this.a2 = a2 / a0;
    }

    static Biquad lowPass(double frequency) {
        double cosine = Math.cos(angle(frequency));
        double alpha = Math.sin(angle(frequency)) / (2 * FLAT);
        return new Biquad((1 - cosine) / 2, 1 - cosine, (1 - cosine) / 2, 1 + alpha, -2 * cosine, 1 - alpha);
    }

    static Biquad highPass(double frequency) {
        double cosine = Math.cos(angle(frequency));
        double alpha = Math.sin(angle(frequency)) / (2 * FLAT);
        return new Biquad((1 + cosine) / 2, -1 - cosine, (1 + cosine) / 2, 1 + alpha, -2 * cosine, 1 - alpha);
    }

    /** Raises everything below the frequency by so many decibels. */
    static Biquad lowShelf(double frequency, double decibels) {
        double gain = Math.pow(10, decibels / 40);
        double cosine = Math.cos(angle(frequency));
        double slope = 2 * Math.sqrt(gain) * Math.sin(angle(frequency)) / (2 * FLAT);
        return new Biquad(
                gain * (gain + 1 - (gain - 1) * cosine + slope),
                2 * gain * (gain - 1 - (gain + 1) * cosine),
                gain * (gain + 1 - (gain - 1) * cosine - slope),
                gain + 1 + (gain - 1) * cosine + slope,
                -2 * (gain - 1 + (gain + 1) * cosine),
                gain + 1 + (gain - 1) * cosine - slope);
    }

    double apply(double input) {
        double output = b0 * input + memory1;
        memory1 = b1 * input - a1 * output + memory2;
        memory2 = b2 * input - a2 * output;
        return output;
    }

    private static double angle(double frequency) {
        return 2 * Math.PI * frequency / Apu.SAMPLE_RATE;
    }
}
