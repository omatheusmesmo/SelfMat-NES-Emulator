package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.sunsoft;

import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

import java.util.Arrays;

/**
 * The sound of the Sunsoft 5B, a Yamaha YM2149: three square waves that share a noise and an envelope generator. Its
 * volume is logarithmic, and much louder than the console.
 */
final class Sunsoft5bAudio {

    private static final int CHANNELS = 3;
    private static final int TICK_MASK = 0x0F;
    private static final int NOISE_TICK_MASK = 0x1F;

    private static final int NOISE_PERIOD = 0x6;
    private static final int DISABLED_SOURCES = 0x7;
    private static final int FIRST_VOLUME = 0x8;
    private static final int ENVELOPE_PERIOD_LOW = 0xB;
    private static final int ENVELOPE_PERIOD_HIGH = 0xC;
    private static final int ENVELOPE_SHAPE = 0xD;
    private static final int REGISTERS = 0x10;
    private static final int ENVELOPE_VOLUME = 0x10;

    private static final int MAX_LEVEL = 31;
    private static final double DECIBELS_PER_LEVEL = 1.5;
    /** Volume 12 is about as loud as a full volume pulse of the console, and the maximum is 9 dB above it. */
    private static final double LOUDEST = 0.42;
    private static final double[] LEVELS = new double[MAX_LEVEL + 1];

    static {
        for (int level = 2; level <= MAX_LEVEL; level++) {
            LEVELS[level] = LOUDEST * Math.pow(10, (level - MAX_LEVEL) * DECIBELS_PER_LEVEL / 20);
        }
    }

    private final int[] registers = new int[REGISTERS];
    private final int[] toneCounters = new int[CHANNELS];
    private final boolean[] tones = new boolean[CHANNELS];
    private final Envelope envelope = new Envelope();
    private int selected;
    private boolean writable;
    private int cycle;
    private int noiseCounter;
    private int noise;
    private double level;

    void reset() {
        Arrays.fill(registers, 0);
        registers[DISABLED_SOURCES] = 0xFF;
        selected = 0;
        writable = true;
        noise = 1;
        level = 0;
    }

    void select(int value) {
        selected = value & 0x0F;
        writable = (value & 0xF0) == 0;
    }

    void write(int value) {
        if (!writable) {
            return;
        }
        registers[selected] = value;
        if (selected == ENVELOPE_SHAPE) {
            envelope.start(value);
        }
    }

    double level() {
        return level;
    }

    /**
     * Advances one CPU cycle. The generators only move once every 16 of them, and the noise once every 32.
     */
    void clock() {
        cycle++;
        if ((cycle & TICK_MASK) != 0) {
            return;
        }
        for (int channel = 0; channel < CHANNELS; channel++) {
            clockTone(channel);
        }
        if ((cycle & NOISE_TICK_MASK) == 0) {
            clockNoise();
        }
        envelope.clock(registers[ENVELOPE_PERIOD_HIGH] << 8 | registers[ENVELOPE_PERIOD_LOW]);
        level = mix();
    }

    private void clockTone(int channel) {
        int period = (registers[channel * 2 + 1] & 0x0F) << 8 | registers[channel * 2];
        toneCounters[channel]++;
        if (toneCounters[channel] >= period) {
            toneCounters[channel] = 0;
            tones[channel] = !tones[channel];
        }
    }

    /**
     * A 17-bit shift register fed by the exclusive or of two of its bits.
     */
    private void clockNoise() {
        noiseCounter++;
        if (noiseCounter >= (registers[NOISE_PERIOD] & 0x1F)) {
            noiseCounter = 0;
            noise = noise << 1 & 0x1FFFF | (noise >> 16 ^ noise >> 13) & 1;
        }
    }

    private double mix() {
        double sum = 0;
        for (int channel = 0; channel < CHANNELS; channel++) {
            boolean toneOpen = tones[channel] || isDisabled(channel);
            boolean noiseOpen = (noise & 1) != 0 || isDisabled(CHANNELS + channel);
            if (toneOpen && noiseOpen) {
                sum += LEVELS[volume(registers[FIRST_VOLUME + channel])];
            }
        }
        return sum;
    }

    private boolean isDisabled(int source) {
        return (registers[DISABLED_SOURCES] >> source & 1) != 0;
    }

    /**
     * The envelope has twice the resolution of the volume register, whose step n is the level 2n + 1.
     */
    private int volume(int register) {
        return (register & ENVELOPE_VOLUME) != 0 ? envelope.level() : (register & 0x0F) * 2 + 1;
    }

    void sync(StateStream state) {
        state.sync(registers);
        state.sync(toneCounters);
        state.sync(tones);
        envelope.sync(state);
        selected = state.sync(selected);
        writable = state.sync(writable);
        cycle = state.sync(cycle);
        noiseCounter = state.sync(noiseCounter);
        noise = state.sync(noise);
        level = state.sync(level);
    }

    /**
     * A ramp of 32 levels that can repeat, bounce or stop, depending on four bits.
     */
    private static final class Envelope {

        private boolean continues;
        private boolean alternates;
        private boolean holds;
        private boolean rising;
        private boolean finished;
        private int counter;
        private int step;

        void start(int shape) {
            continues = (shape & 0b1000) != 0;
            rising = (shape & 0b0100) != 0;
            alternates = (shape & 0b0010) != 0;
            holds = (shape & 0b0001) != 0;
            finished = false;
            counter = 0;
            step = 0;
        }

        void clock(int period) {
            counter++;
            if (counter < period) {
                return;
            }
            counter = 0;
            if (finished) {
                return;
            }
            if (step < MAX_LEVEL) {
                step++;
            } else if (continues && !holds) {
                step = 0;
                rising ^= alternates;
            } else {
                finished = true;
            }
        }

        int level() {
            if (finished) {
                return continues && rising != alternates ? MAX_LEVEL : 0;
            }
            return rising ? step : MAX_LEVEL - step;
        }

        void sync(StateStream state) {
            continues = state.sync(continues);
            alternates = state.sync(alternates);
            holds = state.sync(holds);
            rising = state.sync(rising);
            finished = state.sync(finished);
            counter = state.sync(counter);
            step = state.sync(step);
        }
    }
}
