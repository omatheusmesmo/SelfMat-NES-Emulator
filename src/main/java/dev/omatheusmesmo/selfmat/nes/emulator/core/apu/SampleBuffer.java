package dev.omatheusmesmo.selfmat.nes.emulator.core.apu;

import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

/**
 * Converts the APU output, one level per CPU cycle, to signed 16-bit audio at the host sample rate.
 * Each sample is the average of the levels it spans, which attenuates the harmonics that would otherwise
 * alias into the audible range. A high-pass filter then removes the constant offset, as the console does.
 */
final class SampleBuffer {

    private static final double HIGH_PASS_FREQUENCY = 90;
    private static final double AMPLITUDE = 30_000;

    private final short[] samples = new short[Apu.SAMPLE_RATE / 10];
    private final short[] differences = new short[samples.length];
    private final double highPassFactor =
            1 / (1 + 2 * Math.PI * HIGH_PASS_FREQUENCY / Apu.SAMPLE_RATE);

    private final double samplesPerCycle;
    private int count;
    private double phase;
    private double sum;
    private int summed;
    private double previousInput;
    private double previousOutput;
    private double differenceSum;
    private double differenceInput;
    private double differenceOutput;

    SampleBuffer(double cpuFrequency) {
        samplesPerCycle = Apu.SAMPLE_RATE / cpuFrequency;
    }

    /**
     * @param difference How much louder the first pulse channel is than the second one.
     */
    void add(double level, double difference) {
        sum += level;
        differenceSum += difference;
        summed++;
        phase += samplesPerCycle;
        if (phase >= 1) {
            phase -= 1;
            emit(sum / summed, differenceSum / summed);
            sum = 0;
            differenceSum = 0;
            summed = 0;
        }
    }

    /**
     * Like {@link #drain(short[])}, and also takes the difference between the two pulse channels at each sample.
     */
    int drain(short[] target, short[] differenceTarget) {
        System.arraycopy(differences, 0, differenceTarget, 0, Math.min(count, differenceTarget.length));
        return drain(target);
    }

    /**
     * Moves the pending samples into the given array and empties the buffer.
     * @return The number of samples copied.
     */
    int drain(short[] target) {
        int copied = Math.min(count, target.length);
        System.arraycopy(samples, 0, target, 0, copied);
        count = 0;
        return copied;
    }

    /**
     * Samples past the capacity are dropped, which only happens when nobody is listening.
     */
    private void emit(double input, double difference) {
        double output = highPassFactor * (previousOutput + input - previousInput);
        previousInput = input;
        previousOutput = output;
        differenceOutput = highPassFactor * (differenceOutput + difference - differenceInput);
        differenceInput = difference;
        if (count < samples.length) {
            samples[count] = toSample(output);
            differences[count] = toSample(differenceOutput);
            count++;
        }
    }

    private static short toSample(double level) {
        return (short) Math.clamp(level * AMPLITUDE, Short.MIN_VALUE, Short.MAX_VALUE);
    }

    /** The difference between the pulses is not saved. It only serves the listener, and settles in some milliseconds. */
    void sync(StateStream state) {
        phase = state.sync(phase);
        sum = state.sync(sum);
        summed = state.sync(summed);
        previousInput = state.sync(previousInput);
        previousOutput = state.sync(previousOutput);
    }
}
