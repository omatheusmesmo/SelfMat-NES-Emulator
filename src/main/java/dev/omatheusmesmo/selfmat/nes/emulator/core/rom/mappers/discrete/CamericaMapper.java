package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.discrete;

import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.MirroringMode;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.BankedMapper;

/**
 * Mapper 71: the boards of Camerica and Codemasters. Like UxROM, plus a register that Fire Hawk uses to choose the
 * nametable shown on the whole screen.
 */
public class CamericaMapper extends BankedMapper {

    private static final int BANK_REGISTER_START = 0xC000;
    private static final int MIRRORING_REGISTER = 0x9;

    public CamericaMapper(int mapperNumber, int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring) {
        super(mapperNumber, prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring);
    }

    @Override
    public void reset() {
        mapPrg(0, 2, 0);
        mapPrg(2, 2, LAST_BANK);
        mapChr(0, CHR_WINDOWS, 0);
    }

    @Override
    protected void writeRegister(int address, int value) {
        if (address >= BANK_REGISTER_START) {
            mapPrg(0, 2, value & 0x0F);
        } else if (address >> 12 == MIRRORING_REGISTER) {
            setMirroringMode((value & 0x10) == 0 ? MirroringMode.SINGLE_SCREEN_LOWER : MirroringMode.SINGLE_SCREEN_UPPER);
        }
    }
}
