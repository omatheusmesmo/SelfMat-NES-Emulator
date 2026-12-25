package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.nintendo;

import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.PpuPhase;
import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

import java.util.Arrays;

/**
 * How the MMC5 replaces the background while the PPU fetches it. Each nametable can come from the console, from the
 * memory of the chip, or be a single repeated tile. With extended attributes each tile has its own palette and pattern
 * bank, and a vertical split shows part of the screen with another scroll position.
 */
final class Mmc5Background {

    private static final int RAM_SIZE = 0x0400;
    private static final int ATTRIBUTES_START = 0x03C0;
    private static final int PATTERN_BANK_SIZE = 0x1000;
    private static final int TILES_PER_ROW = 32;
    private static final int PICTURE_HEIGHT = 240;
    private static final byte OPEN_BUS = 0x5C;

    private static final int EXTENDED_ATTRIBUTES = 0b01;
    private static final int CPU_MEMORY = 0b10;
    private static final int READ_ONLY = 0b11;

    private static final int SOURCE_CHIP_MEMORY = 2;
    private static final int SOURCE_FILL = 3;

    private static final int SPLIT_ENABLED = 0x80;
    private static final int SPLIT_ON_THE_RIGHT = 0x40;

    private final byte[] ram = new byte[RAM_SIZE];
    private int ramMode;
    private int nametableSources;
    private int fillTile;
    private int fillPalette;
    private int upperPatternBits;
    private int splitControl;
    private int splitScroll;
    private int splitBank;

    private PpuPhase phase = PpuPhase.PICTURE_END;
    private int line;
    private int column;
    private boolean attributeIsNext;
    private boolean insideSplit;
    private int extendedAttribute;

    void reset() {
        ramMode = 0;
        nametableSources = 0;
        fillTile = 0;
        fillPalette = 0;
        upperPatternBits = 0;
        splitControl = 0;
        splitScroll = 0;
        splitBank = 0;
        Arrays.fill(ram, (byte) 0);
    }

    void writeRegister(int address, int value) {
        switch (address) {
            case 0x5104 -> ramMode = value & 0b11;
            case 0x5105 -> nametableSources = value;
            case 0x5106 -> fillTile = value;
            case 0x5107 -> fillPalette = value & 0b11;
            case 0x5200 -> splitControl = value;
            case 0x5201 -> splitScroll = value;
            case 0x5202 -> splitBank = value;
            default -> { }
        }
    }

    void setUpperPatternBits(int bits) {
        upperPatternBits = bits;
    }

    byte cpuRead(int offset) {
        return ramMode >= CPU_MEMORY ? ram[offset] : OPEN_BUS;
    }

    /**
     * While the memory belongs to the picture, the chip only has time for writes during the picture itself.
     */
    void cpuWrite(int offset, byte data, boolean insidePicture) {
        if (ramMode == CPU_MEMORY || ramMode != READ_ONLY && insidePicture) {
            ram[offset] = data;
        }
    }

    PpuPhase phase() {
        return phase;
    }

    /**
     * @param line The scanline whose tiles the PPU is about to fetch.
     */
    void startLine(int line) {
        this.line = line;
        phase = PpuPhase.BACKGROUND_FETCHES;
        column = 0;
        attributeIsNext = false;
        insideSplit = false;
    }

    void stopLine(PpuPhase nextPhase) {
        phase = nextPhase;
    }

    /**
     * The PPU reads two bytes for each tile: first its number and then its attributes.
     */
    byte readNametable(int address, byte[] vram) {
        if (phase != PpuPhase.BACKGROUND_FETCHES) {
            return readSource(address, vram);
        }
        boolean attribute = attributeIsNext;
        attributeIsNext = !attributeIsNext;
        if (attribute) {
            return readAttribute(address, vram);
        }
        insideSplit = isInsideSplit(column);
        column++;
        if (insideSplit) {
            return ram[splitRow() * TILES_PER_ROW + splitColumn()];
        }
        extendedAttribute = ram[address & (RAM_SIZE - 1)] & 0xFF;
        return readSource(address, vram);
    }

    private byte readAttribute(int address, byte[] vram) {
        if (insideSplit) {
            int row = splitRow();
            int attributes = ram[ATTRIBUTES_START + (row >> 2) * 8 + (splitColumn() >> 2)];
            return inEveryQuadrant(attributes >> ((row & 0b10) << 1 | splitColumn() & 0b10));
        }
        return ramMode == EXTENDED_ATTRIBUTES ? inEveryQuadrant(extendedAttribute >> 6) : readSource(address, vram);
    }

    /**
     * An attribute byte holds the palettes of four areas and the PPU chooses one, so all of them get the same value.
     */
    private static byte inEveryQuadrant(int palette) {
        return (byte) ((palette & 0b11) * 0b01010101);
    }

    private byte readSource(int address, byte[] vram) {
        int offset = address & (RAM_SIZE - 1);
        int source = source(address);
        return switch (source) {
            case SOURCE_CHIP_MEMORY -> ramMode < CPU_MEMORY ? ram[offset] : 0;
            case SOURCE_FILL -> offset < ATTRIBUTES_START ? (byte) fillTile : inEveryQuadrant(fillPalette);
            default -> vram[source * RAM_SIZE + offset];
        };
    }

    void writeNametable(int address, byte data, byte[] vram) {
        int offset = address & (RAM_SIZE - 1);
        int source = source(address);
        if (source < SOURCE_CHIP_MEMORY) {
            vram[source * RAM_SIZE + offset] = data;
        } else if (source == SOURCE_CHIP_MEMORY && ramMode < CPU_MEMORY) {
            ram[offset] = data;
        }
    }

    private int source(int address) {
        return nametableSources >> (address >> 10) * 2 & 0b11;
    }

    private boolean isInsideSplit(int tile) {
        if ((splitControl & SPLIT_ENABLED) == 0 || ramMode >= CPU_MEMORY) {
            return false;
        }
        boolean beforeThreshold = tile < (splitControl & 0x1F);
        return beforeThreshold != ((splitControl & SPLIT_ON_THE_RIGHT) != 0);
    }

    private int splitColumn() {
        return (column - 1) % TILES_PER_ROW;
    }

    private int splitRow() {
        int y = splitScroll + line;
        if (splitScroll < PICTURE_HEIGHT && y >= PICTURE_HEIGHT) {
            y -= PICTURE_HEIGHT;
        }
        return (y & 0xFF) >> 3;
    }

    /**
     * @return Whether the pattern being fetched ignores the bank registers.
     */
    boolean replacesPatterns() {
        return phase == PpuPhase.BACKGROUND_FETCHES && (insideSplit || ramMode == EXTENDED_ATTRIBUTES);
    }

    int patternIndex(int address) {
        int bank = insideSplit ? splitBank : upperPatternBits << 6 | extendedAttribute & 0x3F;
        return bank * PATTERN_BANK_SIZE + (address & (PATTERN_BANK_SIZE - 1));
    }

    void sync(StateStream state) {
        state.sync(ram);
        ramMode = state.sync(ramMode);
        nametableSources = state.sync(nametableSources);
        fillTile = state.sync(fillTile);
        fillPalette = state.sync(fillPalette);
        upperPatternBits = state.sync(upperPatternBits);
        splitControl = state.sync(splitControl);
        splitScroll = state.sync(splitScroll);
        splitBank = state.sync(splitBank);
        phase = state.sync(phase, PpuPhase.values());
        line = state.sync(line);
        column = state.sync(column);
        attributeIsNext = state.sync(attributeIsNext);
        insideSplit = state.sync(insideSplit);
        extendedAttribute = state.sync(extendedAttribute);
    }
}
