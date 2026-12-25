package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.konami;

import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

/**
 * The sound of the VRC7: six channels of FM synthesis, a smaller relative of the Yamaha YM2413. In each channel, one
 * sine wave bends the phase of another one, which gives sounds like those of bells, brass or an organ.
 * <p>
 * Ported from TetaNES, by Luke Petherbridge, under the MIT license: see {@code THIRD-PARTY-NOTICES.md}. Its model works
 * with logarithms, as the chip does: levels are attenuations in 256ths of an octave, so multiplying is adding.
 */
final class Vrc7Audio {

    /** The chip has its own clock, twice as fast as the CPU, and takes 72 of its cycles for all the channels. */
    private static final int CYCLES_PER_SAMPLE = 36;
    private static final int CHANNELS = 6;
    private static final int TREMOLO_SAMPLES = 13_440;
    private static final int TREMOLO_STEPS = 28;
    private static final int VIBRATO_STEP_BITS = 10;
    private static final int VIBRATO_STEPS = 8;
    /** One channel at full volume is about as loud as a pulse channel of the console. */
    private static final double GAIN = 0.20 / 4096;

    private static final int INSTRUMENT_BYTES = 8;
    /** The instruments in the ROM of the chip. The game defines the one with number 0. */
    private static final int[][] INSTRUMENTS = {
            {0x03, 0x21, 0x05, 0x06, 0xE8, 0x81, 0x42, 0x27},
            {0x13, 0x41, 0x14, 0x0D, 0xD8, 0xF6, 0x23, 0x12},
            {0x11, 0x11, 0x08, 0x08, 0xFA, 0xB2, 0x20, 0x12},
            {0x31, 0x61, 0x0C, 0x07, 0xA8, 0x64, 0x61, 0x27},
            {0x32, 0x21, 0x1E, 0x06, 0xE1, 0x76, 0x01, 0x28},
            {0x02, 0x01, 0x06, 0x00, 0xA3, 0xE2, 0xF4, 0xF4},
            {0x21, 0x61, 0x1D, 0x07, 0x82, 0x81, 0x11, 0x07},
            {0x23, 0x21, 0x22, 0x17, 0xA2, 0x72, 0x01, 0x17},
            {0x35, 0x11, 0x25, 0x00, 0x40, 0x73, 0x72, 0x01},
            {0xB5, 0x01, 0x0F, 0x0F, 0xA8, 0xA5, 0x51, 0x02},
            {0x17, 0xC1, 0x24, 0x07, 0xF8, 0xF8, 0x22, 0x12},
            {0x71, 0x23, 0x11, 0x06, 0x65, 0x74, 0x18, 0x16},
            {0x01, 0x02, 0xD3, 0x05, 0xC9, 0x95, 0x03, 0x02},
            {0x61, 0x63, 0x0C, 0x00, 0x94, 0xC0, 0x33, 0xF6},
            {0x21, 0x72, 0x0D, 0x00, 0xC1, 0xD5, 0x56, 0x06}
    };

    private final int[] customInstrument = new int[INSTRUMENT_BYTES];
    private final FmChannel[] channels = new FmChannel[CHANNELS];
    private int address;
    private int cycle;
    private int tremoloSample;
    private int vibratoSample;
    private boolean heldInReset;
    private double level;

    Vrc7Audio() {
        for (int channel = 0; channel < CHANNELS; channel++) {
            channels[channel] = new FmChannel();
        }
    }

    void reset() {
        for (int i = 0; i < customInstrument.length; i++) {
            customInstrument[i] = 0;
        }
        for (FmChannel channel : channels) {
            channel.reset();
        }
        address = 0;
        cycle = 0;
        tremoloSample = 0;
        vibratoSample = 0;
        heldInReset = false;
        level = 0;
    }

    /** While it is held in reset, the chip is silent and forgets everything. */
    void setHeldInReset(boolean held) {
        if (held) {
            reset();
        }
        heldInReset = held;
    }

    void setAddress(int value) {
        if (!heldInReset) {
            address = value;
        }
    }

    void write(int value) {
        if (heldInReset) {
            return;
        }
        int index = address & 0x0F;
        if (address < customInstrument.length) {
            customInstrument[index] = value;
        } else if (index < CHANNELS) {
            switch (address >> 4) {
                case 1 -> channels[index].setLowFrequency(value);
                case 2 -> channels[index].setKey(value, instrument(channels[index]));
                case 3 -> channels[index].setSound(value);
                default -> { }
            }
        }
    }

    private int[] instrument(FmChannel channel) {
        return channel.instrument() == 0 ? customInstrument : INSTRUMENTS[channel.instrument() - 1];
    }

    void clock() {
        if (heldInReset) {
            return;
        }
        cycle++;
        if (cycle == CYCLES_PER_SAMPLE) {
            cycle = 0;
            sample();
        }
    }

    private void sample() {
        tremoloSample = (tremoloSample + 1) % TREMOLO_SAMPLES;
        vibratoSample = (vibratoSample + 1) % (VIBRATO_STEPS << VIBRATO_STEP_BITS);
        int step = tremoloSample * TREMOLO_STEPS / TREMOLO_SAMPLES;
        int tremolo = Math.min(step, TREMOLO_STEPS - 1 - step);
        int vibrato = vibratoSample >> VIBRATO_STEP_BITS;
        int sum = 0;
        for (FmChannel channel : channels) {
            sum += channel.sample(instrument(channel), tremolo, vibrato);
        }
        level = sum * GAIN;
    }

    double level() {
        return level;
    }

    void sync(StateStream state) {
        state.sync(customInstrument);
        for (FmChannel channel : channels) {
            channel.sync(state);
        }
        address = state.sync(address);
        cycle = state.sync(cycle);
        tremoloSample = state.sync(tremoloSample);
        vibratoSample = state.sync(vibratoSample);
        heldInReset = state.sync(heldInReset);
        level = state.sync(level);
    }
}
