package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.discrete;

import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.MirroringMode;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.BankedMapper;

/**
 * Mapper 78: two boards with the same registers, except that one bit chooses a single nametable in Cosmo Carrier and the
 * direction of the mirroring in Holy Diver. Old headers mark the second one with the flag for four nametables.
 */
final class HolyDiverMapper extends BankedMapper {

    private static final int SINGLE_SCREEN_BOARD = 1;
    private static final int DIRECTION_BOARD = 3;
    private static final int MIRRORING = 0x08;

    HolyDiverMapper(int mapperNumber, int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring) {
        super(mapperNumber, prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring);
    }

    @Override
    public void reset() {
        mapPrg(0, 2, 0);
        mapPrg(2, 2, LAST_BANK);
        mapChr(0, CHR_WINDOWS, 0);
    }

    @Override
    public void useFourScreenVram() {
        submapper = DIRECTION_BOARD;
    }

    @Override
    protected void writeRegister(int address, int value) {
        mapPrg(0, 2, value & 0b111);
        mapChr(0, CHR_WINDOWS, value >> 4);
        boolean high = (value & MIRRORING) != 0;
        if (submapper == DIRECTION_BOARD) {
            setMirroringMode(high ? MirroringMode.VERTICAL : MirroringMode.HORIZONTAL);
        } else if (submapper == SINGLE_SCREEN_BOARD || submapper == 0) {
            setMirroringMode(high ? MirroringMode.SINGLE_SCREEN_UPPER : MirroringMode.SINGLE_SCREEN_LOWER);
        }
    }
}
