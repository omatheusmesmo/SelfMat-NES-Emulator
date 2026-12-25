package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.nintendo;

import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.MirroringMode;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.BankedMapper;
import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

/**
 * What the MMC2 and the MMC4 share. Each pattern table has two banks, and the PPU itself switches between them: when it
 * fetches tile $FD or $FE the chip changes the bank of that table. The game places those tiles in the picture to use
 * more than 256 different tiles without spending any CPU time.
 */
abstract class TileLatchMapper extends BankedMapper {

    private static final int FIRST_TILE = 0xFD;
    private static final int SECOND_TILE = 0xFE;
    private static final int TABLE_WINDOWS = CHR_WINDOWS / 2;

    /** For each table, the bank after tile $FD and the bank after tile $FE. */
    private final int[][] banks = new int[2][2];
    private final int[] latches = new int[2];

    TileLatchMapper(int mapperNumber, int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring) {
        super(mapperNumber, prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring);
    }

    abstract void selectProgramBank(int bank);

    /**
     * @param row The row of the tile being fetched, from 0 to 7.
     * @return Whether the chip reacts to that row in the first pattern table.
     */
    abstract boolean watchesRow(int row);

    @Override
    public void reset() {
        for (int table = 0; table < banks.length; table++) {
            banks[table][0] = 0;
            banks[table][1] = 0;
            latches[table] = 1;
            showBank(table);
        }
        selectProgramBank(0);
    }

    @Override
    protected void writeRegister(int address, int value) {
        switch (address >> 12) {
            case 0xA -> selectProgramBank(value & 0x0F);
            case 0xB -> selectPatternBank(0, 0, value);
            case 0xC -> selectPatternBank(0, 1, value);
            case 0xD -> selectPatternBank(1, 0, value);
            case 0xE -> selectPatternBank(1, 1, value);
            case 0xF -> setMirroringMode((value & 1) == 0 ? MirroringMode.VERTICAL : MirroringMode.HORIZONTAL);
            default -> { }
        }
    }

    @Override
    public byte ppuRead(int address) {
        byte data = super.ppuRead(address);
        int tile = (address >> 4) & 0xFF;
        boolean highPlane = (address & 0b1000) != 0;
        if (highPlane && (tile == FIRST_TILE || tile == SECOND_TILE)) {
            int table = address >> 12;
            if (table == 1 || watchesRow(address & 0b111)) {
                latches[table] = tile - FIRST_TILE;
                showBank(table);
            }
        }
        return data;
    }

    private void selectPatternBank(int table, int latch, int value) {
        banks[table][latch] = value & 0x1F;
        showBank(table);
    }

    private void showBank(int table) {
        mapChr(table * TABLE_WINDOWS, TABLE_WINDOWS, banks[table][latches[table]]);
    }

    @Override
    public void sync(StateStream state) {
        super.sync(state);
        for (int[] row : banks) {
            state.sync(row);
        }
        state.sync(latches);
    }
}
