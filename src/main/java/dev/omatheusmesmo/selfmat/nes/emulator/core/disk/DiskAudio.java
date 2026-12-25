package dev.omatheusmesmo.selfmat.nes.emulator.core.disk;

import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

/**
 * The sound channel of the RAM adapter: it repeats a wave drawn by the game, and a second unit bends its pitch.
 */
final class DiskAudio {

    private static final int WAVE_START = 0x4040;
    private static final int WAVE_STEPS = 64;
    private static final int WAVE_SHIFT = 18;
    private static final int WAVE_MASK = 0xFFFFFF;
    private static final int BEND_STEPS = 32;
    private static final int BEND_SHIFT = 13;
    private static final int BEND_MASK = 0x3FFFF;
    private static final int BEND_FRACTION = 0xFFF;
    private static final int[] BEND_CHANGES = {0, 1, 2, 4, 0, -4, -2, -1};
    private static final int BEND_RESET = 4;
    private static final int CYCLES_PER_STEP = 16;
    private static final int MAX_VOLUME = 32;
    private static final double[] MASTER_VOLUMES = {1, 2 / 3.0, 2 / 4.0, 2 / 5.0};
    /** At full volume it is 2.4 times as loud as a pulse channel of the console. */
    private static final double SCALE = 0.36 / (63 * MAX_VOLUME);
    /** A low-pass filter at 2 kHz, applied on every CPU cycle. */
    private static final double SMOOTHING = 0.007;
    private static final int UNDRIVEN_BITS = 0x40;
    private static final int USUAL_ENVELOPE_SPEED = 0xE8;

    private final byte[] wave = new byte[WAVE_STEPS];
    private final byte[] bends = new byte[BEND_STEPS];
    private final Envelope volume = new Envelope();
    private final Envelope depth = new Envelope();
    private int envelopeSpeed = USUAL_ENVELOPE_SPEED;
    private int pitch;
    private boolean stopped = true;
    private boolean envelopesStopped;
    private int wavePosition;
    private int bendPitch;
    private boolean bendStopped = true;
    private boolean bendOnEveryStep;
    private int bendPosition;
    private int bend;
    private boolean drawing;
    private int masterVolume;
    private int volumeInUse;
    private int cycles;
    private double held;
    private double level;

    /** @param address From $4040 to $408A. */
    void write(int address, int value) {
        if (address < WAVE_START + WAVE_STEPS) {
            if (drawing) {
                wave[address - WAVE_START] = (byte) (value & 0x3F);
            }
            return;
        }
        switch (address) {
            case 0x4080 -> {
                volume.write(value, envelopeSpeed);
                if (volume.gain == 0) {
                    volumeInUse = 0;
                }
            }
            case 0x4082 -> pitch = pitch & 0xF00 | value;
            case 0x4083 -> writePitchHigh(value);
            case 0x4084 -> depth.write(value, envelopeSpeed);
            case 0x4085 -> bend = signed(value);
            case 0x4086 -> bendPitch = bendPitch & 0xF00 | value;
            case 0x4087 -> writeBendPitchHigh(value);
            case 0x4088 -> {
                if (bendStopped) {
                    bends[bendPosition >> BEND_SHIFT] = (byte) (value & 0b111);
                    bendPosition = bendPosition + (1 << BEND_SHIFT) & BEND_MASK;
                }
            }
            case 0x4089 -> {
                drawing = (value & 0x80) != 0;
                masterVolume = value & 0b11;
            }
            case 0x408A -> envelopeSpeed = value;
            default -> { }
        }
    }

    private void writePitchHigh(int value) {
        pitch = pitch & 0x0FF | (value & 0x0F) << 8;
        stopped = (value & 0x80) != 0;
        envelopesStopped = (value & 0x40) != 0;
        if (stopped) {
            wavePosition = 0;
        }
        if (envelopesStopped) {
            volume.restart(envelopeSpeed);
            depth.restart(envelopeSpeed);
        }
    }

    private void writeBendPitchHigh(int value) {
        bendPitch = bendPitch & 0x0FF | (value & 0x0F) << 8;
        bendStopped = (value & 0x80) != 0;
        bendOnEveryStep = (value & 0x40) != 0;
        if (bendStopped) {
            bendPosition &= ~BEND_FRACTION;
        }
    }

    /** @param address From $4040 to $4092. */
    int read(int address) {
        if (address < WAVE_START + WAVE_STEPS) {
            return UNDRIVEN_BITS | wave[drawing ? address - WAVE_START : wavePosition >> WAVE_SHIFT];
        }
        return switch (address) {
            case 0x4090 -> UNDRIVEN_BITS | volume.gain;
            case 0x4091 -> wavePosition >> 12 & 0xFF;
            case 0x4092 -> UNDRIVEN_BITS | depth.gain;
            default -> UNDRIVEN_BITS;
        };
    }

    void clock() {
        if (!stopped && !envelopesStopped && envelopeSpeed != 0) {
            volume.clock(envelopeSpeed);
            depth.clock(envelopeSpeed);
        }
        cycles++;
        if (cycles == CYCLES_PER_STEP) {
            cycles = 0;
            if (!bendStopped) {
                stepBend();
            }
            if (!stopped) {
                wavePosition = wavePosition + bentPitch() & WAVE_MASK;
            }
        }
        int step = wavePosition >> WAVE_SHIFT;
        if (step == 0) {
            volumeInUse = Math.min(volume.gain, MAX_VOLUME);
        }
        if (!drawing) {
            held = wave[step] * volumeInUse * MASTER_VOLUMES[masterVolume] * SCALE;
        }
        level += (held - level) * SMOOTHING;
    }

    private void stepBend() {
        int moved = (bendPosition & BEND_FRACTION) + bendPitch;
        if (moved > BEND_FRACTION || bendOnEveryStep) {
            int change = bends[bendPosition >> BEND_SHIFT];
            bend = change == BEND_RESET ? 0 : signed(bend + BEND_CHANGES[change]);
        }
        int next = bendPosition + bendPitch;
        if (bendOnEveryStep && moved <= BEND_FRACTION) {
            next += BEND_FRACTION + 1;
        }
        bendPosition = next & BEND_MASK;
    }

    /** The chip multiplies with few bits and rounds in its own way, which can be heard. */
    private int bentPitch() {
        int product = bend * depth.gain;
        if ((product & 0x0F) != 0 && (product & 0x800) == 0) {
            product += 0x20;
        }
        return pitch * (product + 0x400 >> 4 & 0xFF) & 0xFFFFF;
    }

    /** @return The value of a signed number of seven bits. */
    private static int signed(int value) {
        return value << 25 >> 25;
    }

    double level() {
        return level;
    }

    void sync(StateStream state) {
        state.sync(wave);
        state.sync(bends);
        volume.sync(state);
        depth.sync(state);
        envelopeSpeed = state.sync(envelopeSpeed);
        pitch = state.sync(pitch);
        stopped = state.sync(stopped);
        envelopesStopped = state.sync(envelopesStopped);
        wavePosition = state.sync(wavePosition);
        bendPitch = state.sync(bendPitch);
        bendStopped = state.sync(bendStopped);
        bendOnEveryStep = state.sync(bendOnEveryStep);
        bendPosition = state.sync(bendPosition);
        bend = state.sync(bend);
        drawing = state.sync(drawing);
        masterVolume = state.sync(masterVolume);
        volumeInUse = state.sync(volumeInUse);
        cycles = state.sync(cycles);
        held = state.sync(held);
        level = state.sync(level);
    }

    /** Moves a gain up or down by one at a steady pace, unless the game sets it by hand. */
    private static final class Envelope {

        private int gain;
        private int speed;
        private boolean manual = true;
        private boolean rising;
        private int timer;

        void write(int value, int masterSpeed) {
            speed = value & 0x3F;
            manual = (value & 0x80) != 0;
            rising = (value & 0x40) != 0;
            if (manual) {
                gain = speed;
            }
            restart(masterSpeed);
        }

        void restart(int masterSpeed) {
            timer = 8 * (speed + 1) * (masterSpeed + 1);
        }

        void clock(int masterSpeed) {
            if (manual) {
                return;
            }
            timer--;
            if (timer <= 0) {
                restart(masterSpeed);
                if (rising && gain < MAX_VOLUME) {
                    gain++;
                } else if (!rising && gain > 0) {
                    gain--;
                }
            }
        }

        void sync(StateStream state) {
            gain = state.sync(gain);
            speed = state.sync(speed);
            manual = state.sync(manual);
            rising = state.sync(rising);
            timer = state.sync(timer);
        }
    }
}
