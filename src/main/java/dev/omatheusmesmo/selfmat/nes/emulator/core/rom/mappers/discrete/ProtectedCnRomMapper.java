package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.discrete;

import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.BankedMapper;
import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

/**
 * Mapper 185: a CNROM with a single pattern bank. The games check that the pattern memory disappears after they write
 * certain values, as a protection against copies. Each cartridge had its own values: new headers tell them, and the
 * others are recognized by the ones that no known game uses to see its patterns.
 */
final class ProtectedCnRomMapper extends BankedMapper {

    private static final int FIRST_KEY_BOARD = 4;
    private static final int NEVER_A_KEY = 0x13;
    private static final byte OPEN_BUS = (byte) 0xFF;

    private boolean chrEnabled;

    ProtectedCnRomMapper(int mapperNumber, int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring) {
        super(mapperNumber, prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring);
    }

    @Override
    public void reset() {
        chrEnabled = true;
        mapPrg(0, 2, 0);
        mapPrg(2, 2, LAST_BANK);
        mapChr(0, CHR_WINDOWS, 0);
    }

    @Override
    protected void writeRegister(int address, int value) {
        chrEnabled = submapper >= FIRST_KEY_BOARD
                ? (value & 0b11) == submapper - FIRST_KEY_BOARD
                : (value & 0x0F) != 0 && value != NEVER_A_KEY;
    }

    @Override
    public byte ppuRead(int address) {
        return chrEnabled ? super.ppuRead(address) : OPEN_BUS;
    }

    @Override
    public void sync(StateStream state) {
        super.sync(state);
        chrEnabled = state.sync(chrEnabled);
    }
}
