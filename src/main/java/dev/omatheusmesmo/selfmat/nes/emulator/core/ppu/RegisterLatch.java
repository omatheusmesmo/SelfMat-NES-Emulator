package dev.omatheusmesmo.selfmat.nes.emulator.core.ppu;

import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

/**
 * The lines between the CPU and the registers of the PPU. They hold the last value that went through them, which the
 * CPU reads in the bits that no register drives, until each bit fades to zero.
 */
final class RegisterLatch {

    private static final int BITS = 8;
    /** About 600 ms. The real time changes with the temperature of the chip. */
    private static final long DOTS_UNTIL_FADED = 3_200_000;

    private int value;
    private final long[] drivenAt = new long[BITS];

    /** @param mask The bits that a register or the CPU drives. The others go on fading. */
    void drive(int data, int mask, long now) {
        value = read(now) & ~mask | data & mask;
        for (int bit = 0; bit < BITS; bit++) {
            if ((mask >> bit & 1) != 0) {
                drivenAt[bit] = now;
            }
        }
    }

    int read(long now) {
        for (int bit = 0; bit < BITS; bit++) {
            if (now - drivenAt[bit] > DOTS_UNTIL_FADED) {
                value &= ~(1 << bit);
            }
        }
        return value;
    }

    void sync(StateStream state) {
        value = state.sync(value);
        for (int bit = 0; bit < BITS; bit++) {
            drivenAt[bit] = state.sync(drivenAt[bit]);
        }
    }
}
