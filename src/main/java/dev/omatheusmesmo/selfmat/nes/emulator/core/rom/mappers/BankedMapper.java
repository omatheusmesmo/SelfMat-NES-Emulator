package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers;

import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

/**
 * Base for boards that slide windows of cartridge memory in front of the CPU and the PPU: four windows of 8 KB of
 * program ROM and eight windows of 1 KB of pattern data. Subclasses only decide which bank each window shows.
 */
public abstract class BankedMapper extends Mapper {

    protected static final int PRG_WINDOWS = 4;
    protected static final int CHR_WINDOWS = 8;
    protected static final int LAST_BANK = -1;

    private static final int PRG_WINDOW_SIZE = 0x2000;
    private static final int CHR_WINDOW_SIZE = 0x0400;
    private static final int PRG_RAM_SIZE = 0x2000;

    private final int[] prgOffsets = new int[PRG_WINDOWS];
    private final int[] chrOffsets = new int[CHR_WINDOWS];

    protected BankedMapper(int mapperNumber, int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring) {
        super(mapperNumber, prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring);
        prgRamData = new byte[PRG_RAM_SIZE];
    }

    /**
     * Handles a write to $8000-$FFFF.
     * @param value The byte, from 0 to 255.
     */
    protected abstract void writeRegister(int address, int value);

    /**
     * Shows a bank in consecutive program windows.
     * @param window The first window, from 0 ($8000) to 3 ($E000).
     * @param windows The size of the bank, in windows.
     * @param bank The bank number, in units of its own size. Negative numbers count from the end of the ROM.
     */
    protected final void mapPrg(int window, int windows, int bank) {
        for (int i = 0; i < windows; i++) {
            prgOffsets[window + i] = Math.floorMod((bank * windows + i) * PRG_WINDOW_SIZE, prgRomData.length);
        }
    }

    /**
     * Shows a bank in consecutive pattern windows.
     * @param window The first window, from 0 ($0000) to 7 ($1C00).
     * @param windows The size of the bank, in windows.
     * @param bank The bank number, in units of its own size.
     */
    protected final void mapChr(int window, int windows, int bank) {
        for (int i = 0; i < windows; i++) {
            chrOffsets[window + i] = Math.floorMod((bank * windows + i) * CHR_WINDOW_SIZE, chrData.length);
        }
    }

    @Override
    public byte cpuRead(int address) {
        if (address >= CPU_PRG_ROM_START) {
            return prgRomData[prgOffsets[(address >> 13) & 0b11] + (address & (PRG_WINDOW_SIZE - 1))];
        }
        return address >= CPU_PRG_RAM_START ? readPrgRam(address & (PRG_RAM_SIZE - 1)) : openBus();
    }

    @Override
    public void cpuWrite(int address, byte data) {
        if (address >= CPU_PRG_ROM_START) {
            writeRegister(address, data & 0xFF);
        } else if (address >= CPU_PRG_RAM_START) {
            writePrgRam(address & (PRG_RAM_SIZE - 1), data);
        }
    }

    protected byte readPrgRam(int offset) {
        return prgRamData[offset];
    }

    protected void writePrgRam(int offset, byte data) {
        prgRamData[offset] = data;
    }

    @Override
    public byte ppuRead(int address) {
        return chrData[chrOffsets[address >> 10] + (address & (CHR_WINDOW_SIZE - 1))];
    }

    @Override
    public void ppuWrite(int address, byte data) {
        if (isChrRam) {
            chrData[chrOffsets[address >> 10] + (address & (CHR_WINDOW_SIZE - 1))] = data;
        }
    }

    @Override
    public void sync(StateStream state) {
        super.sync(state);
        state.sync(prgOffsets);
        state.sync(chrOffsets);
    }
}
