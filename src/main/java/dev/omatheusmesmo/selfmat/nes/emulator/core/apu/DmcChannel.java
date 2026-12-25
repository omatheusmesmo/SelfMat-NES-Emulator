package dev.omatheusmesmo.selfmat.nes.emulator.core.apu;

import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

import java.util.function.IntUnaryOperator;

/**
 * The delta modulation channel. It plays 1-bit samples straight from CPU memory, where each bit moves the
 * 7-bit output level up or down by two.
 */
final class DmcChannel {

    static final int[] NTSC_PERIODS = {
            428, 380, 340, 320, 286, 254, 226, 214, 190, 160, 142, 128, 106, 84, 72, 54
    };
    static final int[] PAL_PERIODS = {
            398, 354, 316, 298, 276, 236, 210, 198, 176, 148, 132, 118, 98, 78, 66, 50
    };
    private static final int MAX_LEVEL = 127;
    private static final int BITS_PER_SAMPLE_BYTE = 8;

    private final IntUnaryOperator memoryReader;

    private boolean irqEnabled;
    private boolean irqPending;
    private boolean loop;
    private final int[] periods;
    private int period;
    private int timer;
    private int level;

    private int sampleAddress = 0xC000;
    private int sampleLength = 1;
    private int currentAddress;
    private int bytesRemaining;

    private int buffer;
    private boolean bufferFull;
    private int shiftRegister;
    private int bitsRemaining = BITS_PER_SAMPLE_BYTE;
    private boolean silent = true;

    /**
     * @param memoryReader Fetches a byte of CPU memory, halting the CPU while it does.
     */
    DmcChannel(IntUnaryOperator memoryReader, int[] periods) {
        this.memoryReader = memoryReader;
        this.periods = periods;
        this.period = periods[0];
        this.timer = period - 1;
    }

    /**
     * @param register The register inside the channel, from 0 to 3.
     */
    void write(int register, int value) {
        switch (register) {
            case 0 -> {
                irqEnabled = (value & 0x80) != 0;
                irqPending &= irqEnabled;
                loop = (value & 0x40) != 0;
                period = periods[value & 0x0F];
            }
            case 1 -> level = value & MAX_LEVEL;
            case 2 -> sampleAddress = 0xC000 + value * 64;
            default -> sampleLength = value * 16 + 1;
        }
    }

    /**
     * Starts the sample if it is not already playing, or stops fetching. Either way the IRQ is acknowledged.
     */
    void setEnabled(boolean enabled) {
        irqPending = false;
        if (!enabled) {
            bytesRemaining = 0;
        } else if (bytesRemaining == 0) {
            startSample();
            fillBuffer();
        }
    }

    boolean isActive() {
        return bytesRemaining > 0;
    }

    boolean irqPending() {
        return irqPending;
    }

    /**
     * Advances the output unit. Called every CPU cycle.
     */
    void clockTimer() {
        if (timer > 0) {
            timer--;
            return;
        }
        timer = period - 1;
        if (!silent) {
            int next = level + ((shiftRegister & 1) != 0 ? 2 : -2);
            if (next >= 0 && next <= MAX_LEVEL) {
                level = next;
            }
            shiftRegister >>= 1;
        }
        bitsRemaining--;
        if (bitsRemaining == 0) {
            bitsRemaining = BITS_PER_SAMPLE_BYTE;
            silent = !bufferFull;
            shiftRegister = buffer;
            bufferFull = false;
            fillBuffer();
        }
    }

    int output() {
        return level;
    }

    private void startSample() {
        currentAddress = sampleAddress;
        bytesRemaining = sampleLength;
    }

    private void fillBuffer() {
        if (bufferFull || bytesRemaining == 0) {
            return;
        }
        buffer = memoryReader.applyAsInt(currentAddress) & 0xFF;
        bufferFull = true;
        currentAddress = currentAddress == 0xFFFF ? 0x8000 : currentAddress + 1;
        bytesRemaining--;
        if (bytesRemaining == 0) {
            if (loop) {
                startSample();
            } else {
                irqPending = irqEnabled;
            }
        }
    }

    void sync(StateStream state) {
        irqEnabled = state.sync(irqEnabled);
        irqPending = state.sync(irqPending);
        loop = state.sync(loop);
        period = state.sync(period);
        timer = state.sync(timer);
        level = state.sync(level);
        sampleAddress = state.sync(sampleAddress);
        sampleLength = state.sync(sampleLength);
        currentAddress = state.sync(currentAddress);
        bytesRemaining = state.sync(bytesRemaining);
        buffer = state.sync(buffer);
        bufferFull = state.sync(bufferFull);
        shiftRegister = state.sync(shiftRegister);
        bitsRemaining = state.sync(bitsRemaining);
        silent = state.sync(silent);
    }
}
