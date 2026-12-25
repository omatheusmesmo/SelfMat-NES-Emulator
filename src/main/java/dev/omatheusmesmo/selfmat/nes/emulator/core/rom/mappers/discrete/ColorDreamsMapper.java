package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.discrete;

/**
 * Implements Mapper 11 (Color Dreams): PRG bank of 32 KB in the low bits and CHR bank of 8 KB in the high nibble.
 * Used by Crystal Mines and Bible Adventures.
 */
public final class ColorDreamsMapper extends BankLatchMapper {

    public ColorDreamsMapper(int mapperNumber, int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring) {
        super(mapperNumber, prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring);
    }

    @Override
    void selectBanks(int value) {
        selectPrg32k(value & 0b11);
        selectChr8k(value >> 4);
    }
}
