package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.konami;

import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

/**
 * One of the two sine waves of an {@link FmChannel}, with the envelope that gives it its shape in time. An instrument has
 * 8 bytes, and the operator reads its own half of them.
 */
final class FmOperator {

    private static final int TREMOLO = 0x80;
    private static final int VIBRATO = 0x40;
    private static final int HOLDS_LEVEL = 0x20;
    private static final int KEY_SCALES_RATE = 0x10;
    private static final int HALF_WAVE = 0x08;

    private static final int PHASE_MASK = 0x7FFFF;
    private static final int PHASE_FRACTION_BITS = 9;
    /** By the multiplier of the instrument, in halves, because the first one is a half. */
    private static final int[] MULTIPLIERS = {1, 2, 4, 6, 8, 10, 12, 14, 16, 18, 20, 20, 24, 24, 30, 30};

    private static final int SILENT = 127;
    /** From this level the chip turns the operator off, and a note that was still sounding lets the next one start. */
    private static final int DAMPED = 124;
    private static final int DAMP_RATE = 12;
    private static final int SUSTAINED_RELEASE_RATE = 5;
    private static final int DEFAULT_RELEASE_RATE = 7;
    private static final int MAX_RATE = 63;
    private static final int INSTANT_ATTACK_RATE = 60;
    private static final int ENVELOPE_FRACTION_BITS = 14;

    private static final int ENVELOPE_UNIT = 16;
    private static final int KEY_SCALING_UNIT = 8;
    private static final int[] KEY_SCALING_SHIFT = {0, 2, 1, 0};

    private static final int QUARTER = 256;
    private static final int OCTAVE = 256;
    private static final int OCTAVES = 13;
    private static final int[] SINE_ATTENUATION = new int[QUARTER];
    private static final int[] LINEAR = new int[OCTAVE];

    static {
        for (int i = 0; i < QUARTER; i++) {
            double sine = Math.sin((i + 0.5) * Math.PI / 2 / QUARTER);
            SINE_ATTENUATION[i] = (int) Math.round(-Math.log(sine) / Math.log(2) * OCTAVE);
            LINEAR[i] = (int) Math.round(4096 * Math.pow(2, -(double) i / OCTAVE));
        }
    }

    private enum Stage {
        DAMP, ATTACK, DECAY, SUSTAIN, RELEASE
    }

    /** 0 for the modulator and 1 for the carrier: the place of its bytes in the instrument. */
    private final int part;
    private Stage stage = Stage.RELEASE;
    private int phase;
    private int envelope = SILENT;
    private int envelopeFraction;
    private int lastOutput;
    private int outputBefore;

    FmOperator(int part) {
        this.part = part;
    }

    void reset() {
        stage = Stage.RELEASE;
        phase = 0;
        envelope = SILENT;
        envelopeFraction = 0;
        lastOutput = 0;
        outputBefore = 0;
    }

    void press() {
        stage = Stage.DAMP;
    }

    void release() {
        stage = Stage.RELEASE;
    }

    /** @return Whether the instrument stays at the same level while the key is pressed, instead of fading. */
    boolean holdsLevel(int[] patch) {
        return (patch[part] & HOLDS_LEVEL) != 0;
    }

    int lastTwoOutputs() {
        return lastOutput + outputBefore;
    }

    void advance(int[] patch, int frequency, int octave, int vibrato, int keyCode, boolean sustained) {
        int bent = frequency * 2 + ((patch[part] & VIBRATO) != 0 ? vibratoOf(frequency, vibrato) : 0);
        phase = phase + (Math.max(0, bent) * MULTIPLIERS[patch[part] & 0x0F] << octave >> 2) & PHASE_MASK;
        advanceEnvelope(patch, keyCode, sustained);
    }

    private static int vibratoOf(int frequency, int step) {
        int depth = frequency >> 6;
        int size = switch (step & 0b11) {
            case 0 -> 0;
            case 2 -> depth;
            default -> depth >> 1;
        };
        return step < 4 ? size : -size;
    }

    private void advanceEnvelope(int[] patch, int keyCode, boolean sustained) {
        if (stage == Stage.DAMP && envelope >= DAMPED) {
            phase = 0;
            stage = Stage.ATTACK;
        }
        int instrumentRate = rate(patch, sustained);
        if (instrumentRate == 0) {
            return;
        }
        int scaling = (patch[part] & KEY_SCALES_RATE) != 0 ? keyCode : keyCode >> 2;
        int rate = Math.min(instrumentRate * 4 + scaling, MAX_RATE);
        if (stage == Stage.ATTACK && rate >= INSTANT_ATTACK_RATE) {
            envelope = 0;
            stage = Stage.DECAY;
            return;
        }
        envelopeFraction += 4 + (rate & 0b11) << (rate >> 2);
        int steps = envelopeFraction >> ENVELOPE_FRACTION_BITS;
        envelopeFraction &= (1 << ENVELOPE_FRACTION_BITS) - 1;
        if (stage == Stage.ATTACK) {
            attack(steps);
        } else {
            envelope = Math.min(envelope + steps, SILENT);
            if (stage == Stage.DECAY && envelope >= patch[6 + part] >> 4 << 3) {
                stage = Stage.SUSTAIN;
            }
        }
    }

    private void attack(int steps) {
        for (int step = 0; step < steps; step++) {
            envelope = Math.max(0, envelope - (envelope >> 2) - 1);
        }
        if (envelope == 0) {
            stage = Stage.DECAY;
        }
    }

    private int rate(int[] patch, boolean sustained) {
        int release = patch[6 + part] & 0x0F;
        return switch (stage) {
            case DAMP -> DAMP_RATE;
            case ATTACK -> patch[4 + part] >> 4;
            case DECAY -> patch[4 + part] & 0x0F;
            case SUSTAIN -> holdsLevel(patch) ? 0 : release;
            case RELEASE -> sustained ? SUSTAINED_RELEASE_RATE : holdsLevel(patch) ? release : DEFAULT_RELEASE_RATE;
        };
    }

    /**
     * @param bend How far the phase is moved, in 1024ths of a wave.
     * @param level The attenuation asked by the instrument or by the volume.
     */
    int output(int[] patch, int bend, int level, int keyScaling, int tremolo) {
        int attenuation = envelope * ENVELOPE_UNIT + level;
        int scalingLevel = patch[2 + part] >> 6;
        if (scalingLevel != 0) {
            attenuation += (keyScaling >> KEY_SCALING_SHIFT[scalingLevel]) * KEY_SCALING_UNIT;
        }
        if ((patch[part] & TREMOLO) != 0) {
            attenuation += tremolo * ENVELOPE_UNIT;
        }
        outputBefore = lastOutput;
        lastOutput = envelope >= DAMPED ? 0 : wave((phase >> PHASE_FRACTION_BITS) + bend, attenuation, (patch[3] & HALF_WAVE << part) != 0);
        return lastOutput;
    }

    private static int wave(int position, int attenuation, boolean halfWave) {
        boolean negative = (position & 2 * QUARTER) != 0;
        if (negative && halfWave) {
            return 0;
        }
        int inQuarter = (position & QUARTER) == 0 ? position & QUARTER - 1 : QUARTER - 1 - (position & QUARTER - 1);
        int total = SINE_ATTENUATION[inQuarter] + attenuation;
        int level = total >= OCTAVES * OCTAVE ? 0 : LINEAR[total % OCTAVE] >> total / OCTAVE;
        return negative ? -level : level;
    }

    void sync(StateStream state) {
        stage = state.sync(stage, Stage.values());
        phase = state.sync(phase);
        envelope = state.sync(envelope);
        envelopeFraction = state.sync(envelopeFraction);
        lastOutput = state.sync(lastOutput);
        outputBefore = state.sync(outputBefore);
    }
}
