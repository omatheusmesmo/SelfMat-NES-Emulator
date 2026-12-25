package dev.omatheusmesmo.selfmat.nes.emulator.core.ppu;

import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

import java.util.Arrays;

/**
 * Sprite memory (OAM) and the logic that finds, fetches and draws the up to eight sprites of each scanline.
 * <p>
 * During a scanline it looks for the sprites of the next one: it empties a second, smaller memory, copies there the
 * sprites that it finds and then loads one shift register with each. All of it goes through a single buffer, one byte
 * at a time, and stops where it is when the game turns rendering off.
 */
final class SpriteUnit {

    static final int OAM_SIZE = 256;

    /** Set in the value returned by {@link #nextPixel} when the pixel belongs to sprite 0. */
    static final int SPRITE_ZERO = 0x40;
    /** Set in the value returned by {@link #nextPixel} when the sprite goes behind the background. */
    static final int BEHIND_BACKGROUND = 0x20;
    /** Mask of the palette RAM index in the value returned by {@link #nextPixel}. */
    static final int PALETTE_INDEX = 0x1F;

    static final int FETCH_START_DOT = 257;
    static final int FETCH_END_DOT = 320;
    private static final int CLEAR_END_DOT = 64;
    private static final int SEARCH_END_DOT = 256;
    static final int COUNTING_START_DOT = 339;
    /** The first sprite that the search finds here counts as sprite 0, whichever it is. */
    private static final int FIRST_DECISION_DOT = 66;

    private static final int BYTES_PER_SPRITE = 4;
    private static final int SPRITES_PER_SCANLINE = 8;
    private static final int LINE_MEMORY_SIZE = SPRITES_PER_SCANLINE * BYTES_PER_SPRITE;
    private static final int ROW_SIZE = 8;
    private static final int ATTRIBUTES = 2;
    private static final int ATTRIBUTES_IMPLEMENTED_BITS = 0xE3;
    private static final int FLIP_HORIZONTALLY = 0x40;
    private static final int FLIP_VERTICALLY = 0x80;
    private static final int SPRITE_PALETTES = 0x10;
    private static final int EMPTY = 0xFF;
    private static final int LAST_PIXEL_BIT = 0x80;

    private final byte[] oam = new byte[OAM_SIZE];
    private int address;
    private final byte[] lineMemory = new byte[LINE_MEMORY_SIZE];
    private int lineAddress;
    /** Whether the address of the line memory has gone all the way around, after which it does not move. */
    private boolean lineMemoryFull;
    /** The last byte read from the memory of all the sprites, until something is done with it. */
    private int buffer;

    /** The bytes left to copy of the sprite found. */
    private int bytesToCopy;
    private boolean searchFinished;
    private boolean spriteZeroFound;

    private int fetchedY;
    private int fetchedTile;
    private int fetchedAttributes;
    private int fetchedAddress;

    private final int[] patternLow = new int[SPRITES_PER_SCANLINE];
    private final int[] patternHigh = new int[SPRITES_PER_SCANLINE];
    private final int[] flags = new int[SPRITES_PER_SCANLINE];
    /** The dots left until each sprite starts. */
    private final int[] counters = new int[SPRITES_PER_SCANLINE];
    /** While it is false, all the sprites start at once. */
    private boolean counting;
    /** The sprites that still have something to draw, as bits. */
    private int visible;

    int read(int address) {
        return oam[address] & 0xFF;
    }

    /** @return The byte at the current address. */
    int read() {
        return read(address);
    }

    /** @return The byte that goes through the unit in a dot with rendering, before the work of that dot is done. */
    int bufferAt(int dot) {
        if (dot == 0 || dot > SEARCH_END_DOT) {
            return lineByte();
        }
        if (dot <= CLEAR_END_DOT) {
            return EMPTY;
        }
        if (dot % 2 == 1) {
            return read();
        }
        return isCopying() ? buffer : lineByte();
    }

    /** Whether what is read from the sprite memory still goes to the line memory. */
    private boolean isCopying() {
        return !lineMemoryFull && (!searchFinished || bytesToCopy > 0);
    }

    void setAddress(int address) {
        this.address = address;
    }

    void write(int data) {
        boolean attributes = address % BYTES_PER_SPRITE == ATTRIBUTES;
        oam[address] = (byte) (attributes ? data & ATTRIBUTES_IMPLEMENTED_BITS : data);
        address = address + 1 & 0xFF;
    }

    /** What a write does while rendering: the data is lost and the address goes to the next sprite. */
    void skipSprite() {
        address = nextSprite();
    }

    /** Forgets the sprites of the current scanline and the next one. */
    void clear() {
        Arrays.fill(lineMemory, (byte) EMPTY);
        lineAddress = 0;
        lineMemoryFull = false;
        visible = 0;
    }

    /**
     * What happens when the vertical blank ends. The memory is one array with 32 rows, whose last column is the line
     * memory. The address goes from the one of the sprites to the one of the line in the middle of a read, and what was
     * read from a row is written to the other. A game that turns rendering off in the middle of a line sees it.
     * <p>
     * Turning rendering on during the picture can do the same, but only in some of the alignments that the clocks of
     * the CPU and the PPU can have at power-on, so it is left out.
     */
    void corruptRow() {
        int row = address / ROW_SIZE;
        if (row != lineAddress) {
            System.arraycopy(oam, row * ROW_SIZE, oam, lineAddress * ROW_SIZE, ROW_SIZE);
            lineMemory[lineAddress] = lineMemory[row];
        }
    }

    /**
     * Does the work of one of the dots from 1 to {@link #SEARCH_END_DOT} of a visible scanline while rendering.
     * @return True when it finds a ninth sprite, or something that looks like one.
     */
    boolean search(int dot, int scanline, int height) {
        boolean overflow = false;
        if (dot <= CLEAR_END_DOT) {
            if (dot % 2 == 0) {
                lineMemory[lineAddress] = (byte) EMPTY;
                advanceLine();
            }
        } else if (dot % 2 == 1) {
            buffer = read();
            overflow = lineMemoryFull && !searchFinished && bytesToCopy == 0 && isInRange(buffer, scanline, height);
        } else if (searchFinished && bytesToCopy == 0) {
            address = nextSprite();
        } else {
            decide(dot, scanline, height);
        }
        rewindLineAfter(dot);
        return overflow;
    }

    /** The part of {@link #search} that the scanline before the picture does too. */
    void rewindLineAfter(int dot) {
        if (dot == CLEAR_END_DOT || dot == SEARCH_END_DOT) {
            rewindLine();
        }
    }

    /** Lets the sprites that were fetched wait for their positions, in all the scanlines with rendering. */
    void startCounting() {
        counting = true;
        rewindLine();
    }

    private void rewindLine() {
        lineAddress = 0;
        lineMemoryFull = false;
        bytesToCopy = 0;
        searchFinished = false;
    }

    private int lineByte() {
        return lineMemory[lineAddress] & 0xFF;
    }

    private void advanceLine() {
        if (!lineMemoryFull) {
            lineAddress = (lineAddress + 1) % LINE_MEMORY_SIZE;
            lineMemoryFull = lineAddress == 0;
        }
    }

    /** Whether a Y position is the one of a sprite that is in the next scanline. */
    private static boolean isInRange(int y, int scanline, int height) {
        int row = scanline - y;
        return row >= 0 && row < height;
    }

    /**
     * Decides what to do with the byte that was read in the previous dot.
     */
    private void decide(int dot, int scanline, int height) {
        boolean inRange = isInRange(buffer, scanline, height);
        boolean full = lineMemoryFull;
        if (!full) {
            lineMemory[lineAddress] = (byte) buffer;
        }
        if (bytesToCopy > 0) {
            copyByte(inRange, full);
        } else {
            if (dot == FIRST_DECISION_DOT) {
                spriteZeroFound = inRange;
            }
            if (inRange) {
                bytesToCopy = BYTES_PER_SPRITE - 1;
                advanceAddress();
                advanceLine();
            } else {
                int next = full ? nextSpriteWithBug() : nextSprite();
                searchFinished = next < address;
                address = next;
            }
        }
    }

    /** The last byte, the X position, goes through the same comparison as the Y position. */
    private void copyByte(boolean inRange, boolean full) {
        bytesToCopy--;
        advanceAddress();
        advanceLine();
        if (bytesToCopy == 0) {
            searchFinished |= full;
            if (!inRange) {
                address &= -BYTES_PER_SPRITE;
            }
        }
    }

    private void advanceAddress() {
        address = address + 1 & 0xFF;
        searchFinished |= address == 0;
    }

    private int nextSprite() {
        return address + BYTES_PER_SPRITE & 0xFF & -BYTES_PER_SPRITE;
    }

    /**
     * With eight sprites found, the byte inside the sprite moves too, without a carry. So the search for a ninth one
     * compares tile numbers, attributes and X positions as if they were Y positions.
     */
    private int nextSpriteWithBug() {
        return nextSprite() | address + 1 & BYTES_PER_SPRITE - 1;
    }

    /**
     * Does the work of one of the dots from {@link #FETCH_START_DOT} to {@link #FETCH_END_DOT}, eight for each sprite.
     * @param scanline The current one. The line before the picture counts as its number without the ninth bit.
     */
    void fetch(int dot, int scanline, int height, int patternTable, PpuBus bus, long now) {
        if (dot == FETCH_START_DOT) {
            counting = false;
        }
        address = 0;
        int slot = (dot - FETCH_START_DOT) / 8;
        switch ((dot - FETCH_START_DOT) % 8) {
            case 0 -> {
                fetchedY = lineByte();
                advanceLine();
            }
            case 1 -> {
                fetchedTile = lineByte();
                advanceLine();
            }
            case 2 -> {
                fetchedAttributes = lineByte();
                advanceLine();
            }
            case 3 -> {
                counters[slot] = lineByte();
                flags[slot] = SPRITE_PALETTES | (fetchedAttributes & 0b11) << 2 | fetchedAttributes & BEHIND_BACKGROUND
                        | (slot == 0 && spriteZeroFound ? SPRITE_ZERO : 0);
                fetchedAddress = patternAddress(scanline & 0xFF, height, patternTable);
            }
            case 4 -> bus.latch(fetchedAddress, now);
            case 5 -> patternLow[slot] = fetchPattern(fetchedAddress, scanline, height, bus);
            case 6 -> bus.latch(fetchedAddress + 8, now);
            case 7 -> {
                patternHigh[slot] = fetchPattern(fetchedAddress + 8, scanline, height, bus);
                boolean opaque = (patternLow[slot] | patternHigh[slot]) != 0;
                visible = visible & ~(1 << slot) | (opaque ? 1 << slot : 0);
                advanceLine();
            }
            default -> { }
        }
    }

    /** @return The address of the pattern of the sprite being fetched. */
    int fetchedAddress() {
        return fetchedAddress;
    }

    private int patternAddress(int scanline, int height, int patternTable) {
        int row = scanline - fetchedY & height - 1;
        if ((fetchedAttributes & FLIP_VERTICALLY) != 0) {
            row = height - 1 - row;
        }
        if (height == ROW_SIZE) {
            return patternTable + fetchedTile * 16 + row;
        }
        int table = (fetchedTile & 1) * 0x1000;
        int half = row < 8 ? fetchedTile & 0xFE : fetchedTile | 1;
        return table + half * 16 + (row & 7);
    }

    /** The pattern is always read, but a slot without a sprite in the scanline gets a transparent one. */
    private int fetchPattern(int patternAddress, int scanline, int height, PpuBus bus) {
        int pattern = bus.fetch(patternAddress);
        if (!isInRange(fetchedY, scanline & 0xFF, height)) {
            return 0;
        }
        return (fetchedAttributes & FLIP_HORIZONTALLY) != 0 ? Integer.reverse(pattern) >>> 24 : pattern;
    }

    /**
     * Moves one dot to the right in a visible scanline.
     * @return The pixel of the first sprite that has one here, or 0.
     */
    int nextPixel() {
        int pixel = 0;
        for (int left = visible; left != 0; left &= left - 1) {
            int slot = Integer.numberOfTrailingZeros(left);
            if (counting && counters[slot] > 0) {
                counters[slot]--;
            } else {
                int color = shift(slot);
                if (pixel == 0 && color != 0) {
                    pixel = flags[slot] | color;
                }
            }
        }
        return pixel;
    }

    /**
     * Like {@link #nextPixel()} in the first dot of a picture that starts one dot early. The shifters have not seen yet
     * that they have to wait, so all of them give one pixel.
     */
    int firstPixelOfShortFrame() {
        int pixel = 0;
        for (int left = visible; left != 0; left &= left - 1) {
            int slot = Integer.numberOfTrailingZeros(left);
            int color = shift(slot);
            counters[slot] = Math.max(0, counters[slot] - 1);
            if (pixel == 0 && color != 0) {
                pixel = flags[slot] | color;
            }
        }
        return pixel;
    }

    /** Moves one dot to the right with rendering off. The sprites get closer, but the ones that have started stay. */
    void skipPixel() {
        if (counting) {
            for (int left = visible; left != 0; left &= left - 1) {
                int slot = Integer.numberOfTrailingZeros(left);
                counters[slot] = Math.max(0, counters[slot] - 1);
            }
        }
    }

    private int shift(int slot) {
        int color = (patternLow[slot] & LAST_PIXEL_BIT) >> 7 | (patternHigh[slot] & LAST_PIXEL_BIT) >> 6;
        patternLow[slot] = patternLow[slot] << 1 & 0xFF;
        patternHigh[slot] = patternHigh[slot] << 1 & 0xFF;
        if ((patternLow[slot] | patternHigh[slot]) == 0) {
            visible &= ~(1 << slot);
        }
        return color;
    }

    void sync(StateStream state) {
        state.sync(oam);
        address = state.sync(address);
        state.sync(lineMemory);
        lineAddress = state.sync(lineAddress);
        lineMemoryFull = state.sync(lineMemoryFull);
        buffer = state.sync(buffer);
        bytesToCopy = state.sync(bytesToCopy);
        searchFinished = state.sync(searchFinished);
        spriteZeroFound = state.sync(spriteZeroFound);
        fetchedY = state.sync(fetchedY);
        fetchedTile = state.sync(fetchedTile);
        fetchedAttributes = state.sync(fetchedAttributes);
        fetchedAddress = state.sync(fetchedAddress);
        state.sync(patternLow);
        state.sync(patternHigh);
        state.sync(flags);
        state.sync(counters);
        counting = state.sync(counting);
        visible = state.sync(visible);
    }
}
