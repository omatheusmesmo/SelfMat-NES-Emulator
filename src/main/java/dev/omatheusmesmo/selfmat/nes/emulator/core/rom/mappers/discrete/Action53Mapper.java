package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.discrete;

import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.MirroringMode;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.BankedMapper;
import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

/**
 * Mapper 28: the board of the Action 53 collections of homebrew games. It can behave like many of the simple boards:
 * the menu of the collection chooses which, and gives the game a part of the ROM.
 */
final class Action53Mapper extends BankedMapper {

    private static final MirroringMode[] MIRRORING = {
            MirroringMode.SINGLE_SCREEN_LOWER, MirroringMode.SINGLE_SCREEN_UPPER, MirroringMode.VERTICAL, MirroringMode.HORIZONTAL
    };
    private static final int CHR_RAM_SIZE = 32 * 1024;
    private static final int SELECTOR_BLOCK = 0x5000;
    private static final int SUPERVISOR = 0x80;
    private static final int LAST_OUTER_BANK = 0xFF;
    private static final int FIXED_UPPER_HALF = 0x0C;

    private int selected;
    private int innerBank;
    private int mode;
    private int outerBank;

    Action53Mapper(int mapperNumber, int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring) {
        super(mapperNumber, prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring);
        if (isChrRam) {
            chrData = new byte[CHR_RAM_SIZE];
        }
    }

    @Override
    public void reset() {
        selected = 0;
        innerBank = 0;
        mode = FIXED_UPPER_HALF;
        outerBank = LAST_OUTER_BANK;
        mapChr(0, CHR_WINDOWS, 0);
        mapBanks();
    }

    @Override
    public void cpuWrite(int address, byte data) {
        if ((address & 0xF000) == SELECTOR_BLOCK) {
            selected = data & (SUPERVISOR | 1);
        } else {
            super.cpuWrite(address, data);
        }
    }

    @Override
    protected void writeRegister(int address, int value) {
        switch (selected) {
            case 0 -> {
                mapChr(0, CHR_WINDOWS, value & 0b11);
                chooseSingleScreen(value);
            }
            case 1 -> {
                innerBank = value & 0x0F;
                chooseSingleScreen(value);
            }
            case SUPERVISOR -> mode = value & 0x3F;
            default -> outerBank = value;
        }
        mapBanks();
    }

    /** Games made for boards with a single nametable choose it together with the bank. */
    private void chooseSingleScreen(int value) {
        if ((mode & 0b10) == 0) {
            mode = mode & ~1 | value >> 4 & 1;
        }
    }

    private void mapBanks() {
        setMirroringMode(MIRRORING[mode & 0b11]);
        switch (mode >> 2 & 0b11) {
            case 2 -> {
                mapPrg(0, 2, outerBank << 1);
                mapPrg(2, 2, inGame(innerBank));
            }
            case 3 -> {
                mapPrg(0, 2, inGame(innerBank));
                mapPrg(2, 2, outerBank << 1 | 1);
            }
            default -> {
                mapPrg(0, 2, inGame(innerBank << 1));
                mapPrg(2, 2, inGame(innerBank << 1 | 1));
            }
        }
    }

    /** @return A 16 KB bank of the ROM: the game only controls as many bits as its size needs. */
    private int inGame(int bank) {
        int gameMask = (2 << (mode >> 4)) - 1;
        return outerBank << 1 & ~gameMask | bank & gameMask;
    }

    @Override
    public void sync(StateStream state) {
        super.sync(state);
        selected = state.sync(selected);
        innerBank = state.sync(innerBank);
        mode = state.sync(mode);
        outerBank = state.sync(outerBank);
    }
}
