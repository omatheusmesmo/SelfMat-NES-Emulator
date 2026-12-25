package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.namco;

import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.MirroringMode;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.BankedMapper;
import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

/**
 * Mapper 210: the Namco 175 and 340, simpler relatives of the 163 without its sound and its counter. Only the 340 can
 * change the mirroring. Old headers do not tell which one it is, so it counts as a 340 once it uses those bits.
 */
final class Namco175Mapper extends BankedMapper {

    private static final int FIXED_MIRRORING_BOARD = 1;
    private static final int MIRRORING_BOARD = 2;
    private static final MirroringMode[] MIRRORING = {
            MirroringMode.SINGLE_SCREEN_LOWER, MirroringMode.VERTICAL, MirroringMode.SINGLE_SCREEN_UPPER, MirroringMode.HORIZONTAL
    };

    private boolean changesMirroring;

    Namco175Mapper(int mapperNumber, int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring) {
        super(mapperNumber, prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring);
    }

    @Override
    public void reset() {
        changesMirroring = submapper == MIRRORING_BOARD;
        mapPrg(0, 2, 0);
        mapPrg(2, 2, LAST_BANK);
        mapChr(0, CHR_WINDOWS, 0);
    }

    @Override
    protected void writeRegister(int address, int value) {
        int register = address >> 11 & 0x0F;
        switch (register) {
            case 0x0, 0x1, 0x2, 0x3, 0x4, 0x5, 0x6, 0x7 -> mapChr(register, 1, value);
            case 0xC -> {
                mapPrg(0, 1, value & 0x3F);
                changesMirroring |= submapper != FIXED_MIRRORING_BOARD && value >> 6 != 0;
                if (changesMirroring) {
                    setMirroringMode(MIRRORING[value >> 6]);
                }
            }
            case 0xD -> mapPrg(1, 1, value & 0x3F);
            case 0xE -> mapPrg(2, 1, value & 0x3F);
            default -> { }
        }
    }

    @Override
    public void sync(StateStream state) {
        super.sync(state);
        changesMirroring = state.sync(changesMirroring);
    }
}
