package dev.omatheusmesmo.selfmat.nes.emulator.core.ppu;

import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.ICartridge;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.Mapper;

/**
 * The 14-bit address space of the PPU: pattern tables on the cartridge ($0000-$1FFF), nametables in VRAM
 * ($2000-$3EFF) and palette RAM ($3F00-$3FFF).
 */
public final class PpuBus {

    private static final int ADDRESS_MASK = 0x3FFF;
    private static final int NAMETABLES_START = 0x2000;
    private static final int PALETTE_START = 0x3F00;
    private static final int NAMETABLE_SIZE = 0x0400;
    private static final int NAMETABLE_COUNT = 4;
    private static final int PALETTE_SIZE = 32;

    private final Mapper mapper;
    private final byte[] vram = new byte[NAMETABLE_COUNT * NAMETABLE_SIZE];
    private final byte[] palette = new byte[PALETTE_SIZE];

    /**
     * @param cartridge The cartridge that provides the pattern tables and decides the nametable mirroring.
     */
    public PpuBus(ICartridge cartridge) {
        this.mapper = cartridge.getMapper();
    }

    int read(int address) {
        address &= ADDRESS_MASK;
        if (address < NAMETABLES_START) {
            return mapper.ppuRead(address) & 0xFF;
        }
        if (address < PALETTE_START) {
            return vram[vramIndex(address)] & 0xFF;
        }
        return readPalette(address);
    }

    void write(int address, int data) {
        address &= ADDRESS_MASK;
        if (address < NAMETABLES_START) {
            mapper.ppuWrite(address, (byte) data);
        } else if (address < PALETTE_START) {
            vram[vramIndex(address)] = (byte) data;
        } else {
            palette[paletteIndex(address)] = (byte) (data & 0x3F);
        }
    }

    /**
     * Reads a palette entry directly, as the pixel output does.
     * @param index The entry, from 0 to 31. Higher bits are ignored.
     */
    int readPalette(int index) {
        return palette[paletteIndex(index)];
    }

    /**
     * Shows an address to the cartridge, which sees the bus even when no data is transferred.
     */
    void announce(int address, long dot) {
        mapper.onPpuAddress(address & ADDRESS_MASK, dot);
    }

    /**
     * Maps a nametable address to VRAM. The mode is asked on every access because mappers change it at runtime.
     */
    private int vramIndex(int address) {
        int table = (address >> 10) & 0b11;
        int bank = switch (mapper.getMirroringMode()) {
            case HORIZONTAL -> table >> 1;
            case VERTICAL -> table & 1;
            case SINGLE_SCREEN_LOWER -> 0;
            case SINGLE_SCREEN_UPPER -> 1;
            case FOUR_SCREEN -> table;
        };
        return bank * NAMETABLE_SIZE + (address & (NAMETABLE_SIZE - 1));
    }

    /**
     * Entries $10, $14, $18 and $1C are the transparent color of the sprite palettes and share storage
     * with the same entry of the background palettes.
     */
    private static int paletteIndex(int address) {
        int index = address & (PALETTE_SIZE - 1);
        return (index & 0b11) == 0 ? index & 0x0F : index;
    }
}
