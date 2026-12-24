package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.discrete;

/**
 * Implements the BNROM variant of Mapper 34: switchable 32 KB PRG banks and CHR RAM.
 * Used by Deadly Towers.
 */
public final class BnRomMapper extends BankLatchMapper {

    public BnRomMapper(int mapperNumber, int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring) {
        super(mapperNumber, prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring);
    }

    @Override
    void selectBanks(int value) {
        selectPrg32k(value);
    }
}
