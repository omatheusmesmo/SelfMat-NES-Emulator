package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.discrete;

import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.MirroringMode;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.BankedMapper;

/**
 * Mapper 30: the UNROM 512, a board for new games with up to 512 KB of program and 32 KB of pattern RAM. The version
 * that writes its own ROM to save the game is not supported.
 */
final class Unrom512Mapper extends BankedMapper {

    private static final int CHR_RAM_SIZE = 32 * 1024;
    private static final int DIRECTION_BOARD = 3;
    private static final int MIRRORING = 0x80;

    private final boolean vertical;
    private boolean choosesNametable;

    Unrom512Mapper(int mapperNumber, int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring) {
        super(mapperNumber, prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring);
        vertical = isVerticalMirroring;
        if (isChrRam) {
            chrData = new byte[CHR_RAM_SIZE];
        }
    }

    @Override
    public void reset() {
        mapPrg(0, 2, 0);
        mapPrg(2, 2, LAST_BANK);
        mapChr(0, CHR_WINDOWS, 0);
    }

    /** The flag only means four nametables together with the vertical one. Alone, it means one that the game chooses. */
    @Override
    public void useFourScreenVram() {
        if (vertical) {
            super.useFourScreenVram();
        } else {
            choosesNametable = true;
            setMirroringMode(MirroringMode.SINGLE_SCREEN_LOWER);
        }
    }

    @Override
    protected void writeRegister(int address, int value) {
        mapPrg(0, 2, value & 0x1F);
        mapChr(0, CHR_WINDOWS, value >> 5 & 0b11);
        boolean high = (value & MIRRORING) != 0;
        if (submapper == DIRECTION_BOARD) {
            setMirroringMode(high ? MirroringMode.VERTICAL : MirroringMode.HORIZONTAL);
        } else if (choosesNametable) {
            setMirroringMode(high ? MirroringMode.SINGLE_SCREEN_UPPER : MirroringMode.SINGLE_SCREEN_LOWER);
        }
    }
}
