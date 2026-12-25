package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.bandai;

import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

/**
 * The memory chips X24C01 and X24C02, with 128 and 256 bytes, which the game reads and writes one bit at a time through
 * two lines. Data may only change while the clock is low: a change while it is high starts or stops a conversation. The
 * chip takes each byte in 8 clocks, from its highest bit, and one more clock confirms it. The games of Bandai send the
 * lowest bit first to the small chip, which does not matter to it: it keeps those bytes mirrored.
 */
final class SerialEeprom {

    private static final int SMALL_SIZE = 128;
    private static final int BITS = 8;
    private static final int DEVICE_CODE = 0xA0;
    private static final int DEVICE_CODE_MASK = 0xF0;

    private enum Step {
        IDLE, DEVICE, ADDRESS, READ, WRITE
    }

    private final byte[] memory;
    private final boolean small;
    private Step step = Step.IDLE;
    /** What begins after the current byte is confirmed. */
    private Step next = Step.IDLE;
    private boolean clock;
    private boolean data;
    private boolean output;
    private int bits;
    private int shifted;
    private int address;

    SerialEeprom(int size) {
        memory = new byte[size];
        small = size == SMALL_SIZE;
    }

    /** @return The contents, shared with the chip. The mapper saves them. */
    byte[] memory() {
        return memory;
    }

    void reset() {
        step = Step.IDLE;
        next = Step.IDLE;
        clock = false;
        data = false;
        output = true;
        bits = 0;
        shifted = 0;
        address = 0;
    }

    /** @return The level of the data line when the game releases it. */
    boolean output() {
        return output;
    }

    void setLines(boolean newClock, boolean newData) {
        if (clock && newClock) {
            if (newData != data) {
                startOrStop(newData);
            }
        } else if (newClock) {
            clockRises(newData);
        } else if (clock) {
            clockFalls();
        }
        clock = newClock;
        data = newData;
    }

    private void startOrStop(boolean stop) {
        step = stop ? Step.IDLE : small ? Step.ADDRESS : Step.DEVICE;
        output = true;
        bits = 0;
    }

    private void clockRises(boolean bit) {
        if (step == Step.IDLE) {
            return;
        }
        if (bits < BITS) {
            shifted = shifted << 1 & 0xFF | (bit ? 1 : 0);
        } else if (step == Step.READ && bit) {
            step = Step.IDLE;
        }
        bits++;
    }

    private void clockFalls() {
        if (step == Step.IDLE) {
            output = true;
            return;
        }
        if (bits == BITS) {
            finishByte();
        } else if (bits > BITS) {
            bits = 0;
            step = next;
            output = true;
        }
        if (step == Step.READ && bits < BITS) {
            output = (memory[address] >> BITS - 1 - bits & 1) != 0;
        }
    }

    /** After a byte that the chip sent, the game confirms it. Otherwise the chip does, by holding the line low. */
    private void finishByte() {
        output = step == Step.READ;
        next = step;
        switch (step) {
            case DEVICE -> {
                if ((shifted & DEVICE_CODE_MASK) == DEVICE_CODE) {
                    next = isReadRequested() ? Step.READ : Step.ADDRESS;
                } else {
                    step = Step.IDLE;
                    output = true;
                }
            }
            case ADDRESS -> receiveAddress();
            case WRITE -> {
                memory[address] = (byte) shifted;
                advance();
            }
            default -> advance();
        }
    }

    /** The small chip has no device code: its address comes first, with the direction in the last bit. */
    private void receiveAddress() {
        address = small ? shifted >> 1 : shifted;
        next = small && isReadRequested() ? Step.READ : Step.WRITE;
    }

    private boolean isReadRequested() {
        return (shifted & 1) != 0;
    }

    private void advance() {
        address = address + 1 & memory.length - 1;
    }

    /** Leaves out the contents, which are the program RAM of the mapper. */
    void sync(StateStream state) {
        step = state.sync(step, Step.values());
        next = state.sync(next, Step.values());
        clock = state.sync(clock);
        data = state.sync(data);
        output = state.sync(output);
        bits = state.sync(bits);
        shifted = state.sync(shifted);
        address = state.sync(address);
    }
}
