package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.discrete;

import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.BankedMapper;
import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

/**
 * Mappers 72 and 92: the boards JF-17 and JF-19 of Jaleco. The bank is in the low bits, and it is taken when the bit of
 * the program or the pattern memory goes from 0 to 1. The second board switches the upper half of the program instead.
 */
final class JalecoSwitchMapper extends BankedMapper {

    private static final int UPPER_HALF_MAPPER = 92;
    private static final int TAKE_PRG = 0x80;
    private static final int TAKE_CHR = 0x40;

    private int lastValue;

    JalecoSwitchMapper(int mapperNumber, int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring) {
        super(mapperNumber, prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring);
    }

    @Override
    public void reset() {
        lastValue = 0;
        mapPrg(0, 2, 0);
        mapPrg(2, 2, LAST_BANK);
        mapChr(0, CHR_WINDOWS, 0);
    }

    @Override
    protected void writeRegister(int address, int value) {
        int rising = value & ~lastValue;
        lastValue = value;
        if ((rising & TAKE_PRG) != 0) {
            mapPrg(mapperNumber == UPPER_HALF_MAPPER ? 2 : 0, 2, value & 0x0F);
        }
        if ((rising & TAKE_CHR) != 0) {
            mapChr(0, CHR_WINDOWS, value & 0x0F);
        }
    }

    @Override
    public void sync(StateStream state) {
        super.sync(state);
        lastValue = state.sync(lastValue);
    }
}
