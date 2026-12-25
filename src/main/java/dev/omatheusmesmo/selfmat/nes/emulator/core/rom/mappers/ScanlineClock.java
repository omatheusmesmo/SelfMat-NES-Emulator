package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers;

import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

/**
 * Notices each scanline by the address bus of the PPU, as the MMC3 does: the PPU reads the tiles of the background from
 * one pattern table and the ones of the sprites from the other, so line A12 rises once in each scanline. Shorter
 * changes do not count.
 */
public final class ScanlineClock {

    private static final int A12 = 0x1000;
    private static final int FILTER_DOTS = 10;

    private boolean high;
    private long lowSince;

    /** @return Whether the address is the one that marks a new scanline. */
    public boolean sees(int address, long dot) {
        boolean wasHigh = high;
        high = (address & A12) != 0;
        if (wasHigh && !high) {
            lowSince = dot;
        }
        return high && !wasHigh && dot - lowSince >= FILTER_DOTS;
    }

    public void sync(StateStream state) {
        high = state.sync(high);
        lowSince = state.sync(lowSince);
    }
}
