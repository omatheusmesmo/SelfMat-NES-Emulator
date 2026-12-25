package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.konami;

import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

/** A channel of the {@link Vrc7Audio}: a modulator that bends the phase of the carrier, which is the one that is heard. */
final class FmChannel {

    private static final int KEY = 0x10;
    private static final int SUSTAIN = 0x20;
    private static final int MODULATOR_LEVEL_UNIT = 32;
    private static final int VOLUME_UNIT = 128;
    /** How much quieter the high notes get in the highest octave, by the highest bits of the frequency. */
    private static final int[] KEY_SCALING = {0, 32, 40, 45, 48, 51, 53, 55, 56, 58, 59, 60, 61, 62, 63, 64};

    private final FmOperator modulator = new FmOperator(0);
    private final FmOperator carrier = new FmOperator(1);
    private int frequency;
    private int octave;
    private boolean key;
    private boolean sustained;
    private int instrument;
    private int volume;

    void reset() {
        modulator.reset();
        carrier.reset();
        frequency = 0;
        octave = 0;
        key = false;
        sustained = false;
        instrument = 0;
        volume = 0;
    }

    int instrument() {
        return instrument;
    }

    void setLowFrequency(int value) {
        frequency = frequency & 0x100 | value;
    }

    void setKey(int value, int[] patch) {
        frequency = frequency & 0xFF | (value & 1) << 8;
        octave = value >> 1 & 0b111;
        sustained = (value & SUSTAIN) != 0;
        boolean pressed = (value & KEY) != 0;
        if (pressed && !key) {
            modulator.press();
            carrier.press();
        } else if (!pressed && key) {
            carrier.release();
            if (!modulator.holdsLevel(patch)) {
                modulator.release();
            }
        }
        key = pressed;
    }

    void setSound(int value) {
        instrument = value >> 4;
        volume = value & 0x0F;
    }

    int sample(int[] patch, int tremolo, int vibrato) {
        int keyCode = octave << 1 | frequency >> 8;
        int keyScaling = Math.max(0, KEY_SCALING[frequency >> 5] * 4 - (8 - octave << 5));
        modulator.advance(patch, frequency, octave, vibrato, keyCode, sustained);
        carrier.advance(patch, frequency, octave, vibrato, keyCode, sustained);

        int feedback = patch[3] & 0b111;
        int bend = feedback == 0 ? 0 : modulator.lastTwoOutputs() >> 9 - feedback;
        int modulation = modulator.output(patch, bend, (patch[2] & 0x3F) * MODULATOR_LEVEL_UNIT, keyScaling, tremolo);
        return carrier.output(patch, modulation, volume * VOLUME_UNIT, keyScaling, tremolo);
    }

    void sync(StateStream state) {
        modulator.sync(state);
        carrier.sync(state);
        frequency = state.sync(frequency);
        octave = state.sync(octave);
        key = state.sync(key);
        sustained = state.sync(sustained);
        instrument = state.sync(instrument);
        volume = state.sync(volume);
    }
}
