package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.nintendo;

/**
 * Mapper 10, used by the Fire Emblem games. One 16 KB program bank is switchable and the last one is fixed.
 */
public class Mmc4Mapper extends TileLatchMapper {

    public Mmc4Mapper(int mapperNumber, int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring) {
        super(mapperNumber, prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring);
    }

    @Override
    void selectProgramBank(int bank) {
        mapPrg(0, 2, bank);
        mapPrg(2, 2, LAST_BANK);
    }

    @Override
    boolean watchesRow(int row) {
        return true;
    }
}
