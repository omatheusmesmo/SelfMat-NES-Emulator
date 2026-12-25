package dev.omatheusmesmo.selfmat.nes.emulator.core.ppu;

import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

import java.util.Arrays;

/**
 * Sprite memory (OAM) and the logic that picks and fetches the up to eight sprites of each scanline.
 * Evaluation and fetches happen at once, at the dot where the hardware starts fetching sprite patterns.
 */
final class SpriteUnit {

    static final int OAM_SIZE = 256;

    /** Set in the value returned by {@link #pixel} when the pixel belongs to sprite 0. */
    static final int SPRITE_ZERO = 0x40;
    /** Set in the value returned by {@link #pixel} when the sprite goes behind the background. */
    static final int BEHIND_BACKGROUND = 0x20;
    /** Mask of the palette RAM index in the value returned by {@link #pixel}. */
    static final int PALETTE_INDEX = 0x1F;

    private static final int SPRITE_COUNT = 64;
    private static final int BYTES_PER_SPRITE = 4;
    private static final int SPRITES_PER_SCANLINE = 8;
    private static final int EMPTY_SLOT_TILE = 0xFF;
    private static final int TILE = 1;
    private static final int ATTRIBUTES = 2;
    private static final int X = 3;
    private static final int ATTRIBUTES_IMPLEMENTED_BITS = 0xE3;
    private static final int SCANLINE_WIDTH = 256;
    private static final int SPRITE_PALETTES = 0x10;

    private final byte[] oam = new byte[OAM_SIZE];
    private final byte[] line = new byte[SCANLINE_WIDTH];
    private final int[] fetchedAddresses = new int[SPRITES_PER_SCANLINE];

    int read(int address) {
        return oam[address] & 0xFF;
    }

    void write(int address, int data) {
        boolean attributes = address % BYTES_PER_SPRITE == ATTRIBUTES;
        oam[address] = (byte) (attributes ? data & ATTRIBUTES_IMPLEMENTED_BITS : data);
    }

    /**
     * Empties the line buffer, so no sprite appears on the next scanline.
     */
    void clearLine() {
        Arrays.fill(line, (byte) 0);
    }

    /**
     * Prepares the sprites of the scanline after the given one. Sprites appear one line below their Y
     * coordinate because the hardware evaluates them during the previous line.
     * @return True when the hardware would set the sprite overflow flag.
     */
    boolean prepareLineAfter(int scanline, int height, int patternTable, PpuBus bus) {
        clearLine();
        Arrays.fill(fetchedAddresses, patternAddress(EMPTY_SLOT_TILE, 0, height, patternTable));
        int found = 0;
        int sprite = 0;
        while (sprite < SPRITE_COUNT && found < SPRITES_PER_SCANLINE) {
            int row = scanline - read(sprite * BYTES_PER_SPRITE);
            if (row >= 0 && row < height) {
                fetchedAddresses[found] = fetch(sprite, row, height, patternTable, bus);
                found++;
            }
            sprite++;
        }
        return overflows(sprite, scanline, height);
    }

    /**
     * @return The sprite pixel at the given column, or 0 when it is transparent.
     */
    int pixel(int x) {
        return line[x];
    }

    /**
     * Reproduces the hardware bug in the search for a ninth sprite: after each miss it advances both the
     * sprite and the byte inside it, so it compares tile numbers, attributes and X positions as if they were Y.
     */
    private boolean overflows(int firstSprite, int scanline, int height) {
        int offset = 0;
        for (int sprite = firstSprite; sprite < SPRITE_COUNT; sprite++) {
            int row = scanline - read(sprite * BYTES_PER_SPRITE + offset);
            if (row >= 0 && row < height) {
                return true;
            }
            offset = (offset + 1) % BYTES_PER_SPRITE;
        }
        return false;
    }

    /**
     * @return The pattern address fetched for one of the eight sprite slots of the prepared line. Empty slots
     * fetch tile $FF.
     */
    int fetchedAddress(int slot) {
        return fetchedAddresses[slot];
    }

    private int fetch(int sprite, int row, int height, int patternTable, PpuBus bus) {
        int base = sprite * BYTES_PER_SPRITE;
        int attributes = read(base + ATTRIBUTES);
        boolean flipHorizontally = (attributes & 0x40) != 0;
        boolean flipVertically = (attributes & 0x80) != 0;

        int address = patternAddress(read(base + TILE), flipVertically ? height - 1 - row : row, height, patternTable);
        int low = bus.read(address);
        int high = bus.read(address + 8);
        int flags = SPRITE_PALETTES | (attributes & 0b11) << 2
                | (attributes & BEHIND_BACKGROUND)
                | (sprite == 0 ? SPRITE_ZERO : 0);

        int left = read(base + X);
        for (int column = 0; column < 8 && left + column < SCANLINE_WIDTH; column++) {
            int bit = flipHorizontally ? column : 7 - column;
            int color = ((low >> bit) & 1) | ((high >> bit) & 1) << 1;
            if (color != 0 && line[left + column] == 0) {
                line[left + column] = (byte) (flags | color);
            }
        }
        return address;
    }

    private static int patternAddress(int tile, int row, int height, int patternTable) {
        if (height == 8) {
            return patternTable + tile * 16 + row;
        }
        int table = (tile & 1) * 0x1000;
        int half = row < 8 ? tile & 0xFE : tile | 1;
        return table + half * 16 + (row & 7);
    }

    void sync(StateStream state) {
        state.sync(oam);
        state.sync(line);
        state.sync(fetchedAddresses);
    }
}
