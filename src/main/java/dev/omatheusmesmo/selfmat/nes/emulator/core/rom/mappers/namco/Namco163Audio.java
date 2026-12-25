package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.namco;

import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

/**
 * The sound of the Namco 163: up to eight channels that play waves drawn by the game. One memory of 128 bytes holds the
 * waves, 4 bits for each sample, and at its end the registers of the channels, 8 bytes for each one. The chip plays one
 * channel after the other, so more channels sound quieter.
 */
final class Namco163Audio {

    static final int MEMORY_SIZE = 128;

    private static final int CHANNELS = 8;
    private static final int REGISTERS = 0x40;
    private static final int REGISTERS_PER_CHANNEL = 8;
    private static final int CYCLES_PER_CHANNEL = 15;
    private static final int AUTO_INCREMENT = 0x80;
    private static final int LAST_REGISTER = 0x7F;
    private static final int SILENCE = 8;
    /** The peak of a channel alone, compared with a pulse channel, depends on the resistors of each board. */
    private static final double PULSE_LEVEL = 0.15 / (15 * 15);
    private static final int SILENT_BOARD = 2;
    private static final int LOUD_BOARD = 4;
    private static final int LOUDEST_BOARD = 5;
    private static final double USUAL_DECIBELS = 12;
    private static final double LOUD_DECIBELS = 16.5;
    private static final double LOUDEST_DECIBELS = 18.75;

    private final int[] outputs = new int[CHANNELS];
    /** Where the memory of the chip begins in the array of the mapper. */
    private final int start;
    private byte[] memory = new byte[0];
    private double scale;
    private int address;
    private boolean increments;
    private boolean disabled;
    private int cycle;
    private int channel;

    Namco163Audio(int start) {
        this.start = start;
    }

    void connect(byte[] memory, int submapper) {
        this.memory = memory;
        scale = switch (submapper) {
            case SILENT_BOARD -> 0;
            case LOUD_BOARD -> louder(LOUD_DECIBELS);
            case LOUDEST_BOARD -> louder(LOUDEST_DECIBELS);
            default -> louder(USUAL_DECIBELS);
        };
        address = 0;
        increments = false;
        disabled = false;
        cycle = 0;
        channel = 0;
        for (int i = 0; i < CHANNELS; i++) {
            outputs[i] = 0;
        }
    }

    private static double louder(double decibels) {
        return PULSE_LEVEL * Math.pow(10, decibels / 20);
    }

    void setAddress(int value) {
        address = value & LAST_REGISTER;
        increments = (value & AUTO_INCREMENT) != 0;
    }

    void setDisabled(boolean disabled) {
        this.disabled = disabled;
    }

    byte read() {
        byte value = memory[start + address];
        advance();
        return value;
    }

    void write(byte value) {
        memory[start + address] = value;
        advance();
    }

    private void advance() {
        if (increments) {
            address = address + 1 & LAST_REGISTER;
        }
    }

    void clock() {
        if (disabled) {
            return;
        }
        cycle++;
        if (cycle == CYCLES_PER_CHANNEL) {
            cycle = 0;
            play(CHANNELS - 1 - channel);
            channel++;
            if (channel >= playing()) {
                channel = 0;
            }
        }
    }

    private int playing() {
        return (register(LAST_REGISTER) >> 4 & 0b111) + 1;
    }

    /** The position in the wave is kept in the registers, where the game can see it and change it. */
    private void play(int index) {
        int base = REGISTERS + index * REGISTERS_PER_CHANNEL;
        int frequency = register(base) | register(base + 2) << 8 | (register(base + 4) & 0b11) << 16;
        int length = 256 - (register(base + 4) & 0xFC) << 16;
        int phase = register(base + 1) | register(base + 3) << 8 | register(base + 5) << 16;
        phase = (phase + frequency) % length;
        memory[start + base + 1] = (byte) phase;
        memory[start + base + 3] = (byte) (phase >> 8);
        memory[start + base + 5] = (byte) (phase >> 16);

        int sample = (phase >> 16) + register(base + 6) & 0xFF;
        int pair = register(sample >> 1);
        int height = (sample & 1) == 0 ? pair & 0x0F : pair >> 4;
        outputs[index] = (height - SILENCE) * (register(base + 7) & 0x0F);
    }

    private int register(int index) {
        return memory[start + index] & 0xFF;
    }

    double level() {
        if (disabled) {
            return 0;
        }
        int playing = playing();
        int sum = 0;
        for (int index = CHANNELS - playing; index < CHANNELS; index++) {
            sum += outputs[index];
        }
        return sum * scale / playing;
    }

    void sync(StateStream state) {
        state.sync(outputs);
        address = state.sync(address);
        increments = state.sync(increments);
        disabled = state.sync(disabled);
        cycle = state.sync(cycle);
        channel = state.sync(channel);
    }
}
