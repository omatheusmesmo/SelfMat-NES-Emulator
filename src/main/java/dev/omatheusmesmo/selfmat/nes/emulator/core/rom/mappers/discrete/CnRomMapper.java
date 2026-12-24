package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.discrete;

/**
 * Implements Mapper 3 (CNROM): fixed PRG and a switchable 8 KB CHR bank.
 * Used by Arkanoid, Gradius and Solomon's Key.
 */
public final class CnRomMapper extends BankLatchMapper {

    public CnRomMapper(int mapperNumber, int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring) {
        super(mapperNumber, prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring);
    }

    @Override
    void selectBanks(int value) {
        selectChr8k(value);
    }
}
