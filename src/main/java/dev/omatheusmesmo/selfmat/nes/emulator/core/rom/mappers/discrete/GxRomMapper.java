package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.discrete;

/**
 * Implements Mapper 66 (GxROM): CHR bank of 8 KB in bits 0-1 and PRG bank of 32 KB in bits 4-5.
 * Used by Super Mario Bros. + Duck Hunt and Dragon Power.
 */
public final class GxRomMapper extends BankLatchMapper {

    public GxRomMapper(int mapperNumber, int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring) {
        super(mapperNumber, prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring);
    }

    @Override
    void selectBanks(int value) {
        selectPrg32k((value >> 4) & 0b11);
        selectChr8k(value & 0b11);
    }
}
