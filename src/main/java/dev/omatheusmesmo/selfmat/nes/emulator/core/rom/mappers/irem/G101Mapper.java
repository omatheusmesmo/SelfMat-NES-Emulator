package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.irem;

import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.MirroringMode;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.BankedMapper;
import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

/**
 * Mapper 32: the Irem G-101, used by Image Fight. The board of Major League only has one nametable and no register for it.
 */
final class G101Mapper extends BankedMapper {

    private static final int SINGLE_SCREEN_BOARD = 1;
    private static final int SWAPPED_WINDOWS = 0b10;

    private int firstBank;
    private boolean swapped;

    G101Mapper(int mapperNumber, int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring) {
        super(mapperNumber, prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring);
    }

    @Override
    public void reset() {
        firstBank = 0;
        swapped = false;
        mapPrg(0, 2, 0);
        mapPrg(2, 2, LAST_BANK);
        mapChr(0, CHR_WINDOWS, 0);
        if (submapper == SINGLE_SCREEN_BOARD) {
            setMirroringMode(MirroringMode.SINGLE_SCREEN_LOWER);
        }
    }

    @Override
    protected void writeRegister(int address, int value) {
        switch (address >> 12) {
            case 0x8 -> {
                firstBank = value & 0x1F;
                mapSwappedWindows();
            }
            case 0x9 -> {
                if (submapper != SINGLE_SCREEN_BOARD) {
                    setMirroringMode((value & 1) != 0 ? MirroringMode.HORIZONTAL : MirroringMode.VERTICAL);
                    swapped = (value & SWAPPED_WINDOWS) != 0;
                    mapSwappedWindows();
                }
            }
            case 0xA -> mapPrg(1, 1, value & 0x1F);
            case 0xB -> mapChr(address & 0b111, 1, value);
            default -> { }
        }
    }

    private void mapSwappedWindows() {
        mapPrg(swapped ? 2 : 0, 1, firstBank);
        mapPrg(swapped ? 0 : 2, 1, LAST_BANK - 1);
    }

    @Override
    public void sync(StateStream state) {
        super.sync(state);
        firstBank = state.sync(firstBank);
        swapped = state.sync(swapped);
    }
}
