package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.discrete;

/**
 * Implements Mapper 2 (UxROM): a switchable 16 KB PRG bank at $8000 and the last one fixed at $C000.
 * Used by Mega Man, Castlevania and Contra.
 */
public final class UxRomMapper extends BankLatchMapper {

    public UxRomMapper(int mapperNumber, int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring) {
        super(mapperNumber, prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring);
    }

    @Override
    void selectBanks(int value) {
        selectPrg16kWithFixedLast(value);
    }
}
