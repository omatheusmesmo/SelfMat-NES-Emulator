package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.discrete;

import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.BankedMapper;
import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

/**
 * Mapper 232: the cartridges with four games of Camerica. One register chooses the game, which is a block of 64 KB, and
 * the other one a bank inside it.
 */
final class QuattroMapper extends BankedMapper {

    private static final int BANK_REGISTER_START = 0xC000;
    private static final int SWAPPED_LINES_BOARD = 1;
    private static final int LAST_PAGE = 0b11;

    private int block;
    private int page;

    QuattroMapper(int mapperNumber, int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring) {
        super(mapperNumber, prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring);
    }

    @Override
    public void reset() {
        block = 0;
        page = 0;
        mapChr(0, CHR_WINDOWS, 0);
        mapBanks();
    }

    @Override
    protected void writeRegister(int address, int value) {
        if (address >= BANK_REGISTER_START) {
            page = value & 0b11;
        } else {
            block = submapper == SWAPPED_LINES_BOARD ? value >> 4 & 1 | value >> 2 & 2 : value >> 3 & 0b11;
        }
        mapBanks();
    }

    private void mapBanks() {
        mapPrg(0, 2, block << 2 | page);
        mapPrg(2, 2, block << 2 | LAST_PAGE);
    }

    @Override
    public void sync(StateStream state) {
        super.sync(state);
        block = state.sync(block);
        page = state.sync(page);
    }
}
