package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.nintendo;

/**
 * Mapper 9, made for Punch-Out!!. One 8 KB program bank is switchable and the last three are fixed.
 */
public class Mmc2Mapper extends TileLatchMapper {

    public Mmc2Mapper(int mapperNumber, int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring) {
        super(mapperNumber, prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring);
    }

    @Override
    void selectProgramBank(int bank) {
        mapPrg(0, 1, bank);
        mapPrg(1, 1, LAST_BANK - 2);
        mapPrg(2, 1, LAST_BANK - 1);
        mapPrg(3, 1, LAST_BANK);
    }

    @Override
    boolean watchesRow(int row) {
        return row == 0;
    }
}
