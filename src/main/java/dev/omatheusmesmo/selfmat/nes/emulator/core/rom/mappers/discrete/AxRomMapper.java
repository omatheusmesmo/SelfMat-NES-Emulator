package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.discrete;

import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.MirroringMode;

/**
 * Implements Mapper 7 (AxROM): switchable 32 KB PRG banks and a single nametable chosen by bit 4.
 * Used by Battletoads and Marble Madness.
 */
public final class AxRomMapper extends BankLatchMapper {

    public AxRomMapper(int mapperNumber, int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring) {
        super(mapperNumber, prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring);
    }

    @Override
    void selectBanks(int value) {
        selectPrg32k(value & 0b111);
        setMirroringMode((value & 0x10) == 0 ? MirroringMode.SINGLE_SCREEN_LOWER : MirroringMode.SINGLE_SCREEN_UPPER);
    }
}
