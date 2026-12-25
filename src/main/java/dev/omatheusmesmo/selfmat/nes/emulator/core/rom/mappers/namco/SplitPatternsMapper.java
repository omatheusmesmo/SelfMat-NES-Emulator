package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.namco;

import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.MirroringMode;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.nintendo.DxRomMapper;

/**
 * Mappers 88 and 154: the chip of DxROM with 128 KB of patterns, where each pattern table only sees its own half. The
 * second board, of Devil Man, also chooses a single nametable.
 */
final class SplitPatternsMapper extends DxRomMapper {

    private static final int SINGLE_SCREEN_MAPPER = 154;
    private static final int NAMETABLE = 0x40;
    private static final int FIRST_SMALL_WINDOW = 2;
    private static final int FIRST_PRG_REGISTER = 6;
    private static final int UPPER_HALF = 0x40;

    SplitPatternsMapper(int mapperNumber, int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring) {
        super(mapperNumber, prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring);
    }

    @Override
    protected void writeRegister(int address, int value) {
        super.writeRegister(address, value);
        if (mapperNumber == SINGLE_SCREEN_MAPPER) {
            setMirroringMode((value & NAMETABLE) != 0 ? MirroringMode.SINGLE_SCREEN_UPPER : MirroringMode.SINGLE_SCREEN_LOWER);
        }
    }

    @Override
    protected void selectBank(int register, int value) {
        if (register >= FIRST_SMALL_WINDOW && register < FIRST_PRG_REGISTER) {
            mapChr(register + 2, 1, UPPER_HALF | value & 0x3F);
        } else {
            super.selectBank(register, value);
        }
    }
}
