package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.namco;

import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.nintendo.DxRomMapper;

/**
 * Mapper 76: the chip of DxROM wired to reach 128 KB of patterns, with four windows of 2 KB. Used by Megami Tensei.
 */
final class LargeWindowMapper extends DxRomMapper {

    private static final int FIRST_CHR_REGISTER = 2;
    private static final int FIRST_PRG_REGISTER = 6;

    LargeWindowMapper(int mapperNumber, int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring) {
        super(mapperNumber, prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring);
    }

    @Override
    protected void selectBank(int register, int value) {
        if (register >= FIRST_PRG_REGISTER) {
            super.selectBank(register, value);
        } else if (register >= FIRST_CHR_REGISTER) {
            mapChr((register - FIRST_CHR_REGISTER) * 2, 2, value & 0x3F);
        }
    }
}
