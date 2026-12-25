package dev.omatheusmesmo.selfmat.nes.emulator.core.ppu;

import dev.omatheusmesmo.selfmat.nes.emulator.core.Region;
import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

import java.util.Arrays;

/**
 * The NES Picture Processing Unit (NTSC 2C02). One {@link #clock()} is one PPU dot, which is a third of a
 * CPU cycle, and each visible dot outputs one pixel into {@link #frameBuffer()}.
 * An NTSC frame is 341 dots by 262 scanlines (89,342 dots), one dot shorter on odd frames while rendering.
 * <p>
 * The background follows the hardware pipeline: the scroll position lives in the same register as the VRAM
 * address, and tiles are fetched two ahead into shift registers. This makes mid-frame scroll changes work.
 */
public class Ppu {

    /** Number of dots (PPU clock cycles) in one scanline, numbered 0 to 340. */
    public static final int DOTS_PER_SCANLINE = 341;
    /** Width of the picture in pixels. */
    public static final int SCREEN_WIDTH = 256;
    /** Height of the picture in pixels. */
    public static final int SCREEN_HEIGHT = 240;

    /** Where the third read of the same nametable address reveals a new scanline to the MMC5. */
    private static final int SCANLINE_DETECTION_DOT = 4;
    private static final int SPRITE_FETCH_DOT = SpriteUnit.FETCH_START_DOT;
    /** How long a write to the mask takes to reach the logic that turns rendering on and off. */
    private static final int MASK_DELAY = 3;
    /** Here a write to the mask is seen sooner than by the rest of the rendering logic. */
    private static final int ODD_FRAME_DECISION_DOT = 338;
    /**
     * The hardware clears all the flags at once, but a read of the status takes the vertical blank when it begins and
     * the sprite flags when it ends, two dots later. So the CPU sees them go away two dots before, on the previous line.
     */
    private static final int SPRITE_FLAGS_CLEAR_DOT = DOTS_PER_SCANLINE - 1;

    private static final int CONTROL_VERTICAL_INCREMENT = 0x04;
    private static final int CONTROL_SPRITE_TABLE = 0x08;
    private static final int CONTROL_BACKGROUND_TABLE = 0x10;
    private static final int CONTROL_TALL_SPRITES = 0x20;
    private static final int CONTROL_NMI = 0x80;

    private static final int MASK_GRAYSCALE = 0x01;
    private static final int MASK_BACKGROUND_LEFT = 0x02;
    private static final int MASK_SPRITES_LEFT = 0x04;
    private static final int MASK_BACKGROUND = 0x08;
    private static final int MASK_SPRITES = 0x10;

    private static final int STATUS_OVERFLOW = 0x20;
    private static final int STATUS_SPRITE_ZERO_HIT = 0x40;
    private static final int STATUS_VBLANK = 0x80;
    private static final int STATUS_BITS = STATUS_VBLANK | STATUS_SPRITE_ZERO_HIT | STATUS_OVERFLOW;
    /** The palette only has these bits. */
    private static final int COLOR_BITS = 0x3F;

    private static final int COARSE_X = 0x001F;
    private static final int COARSE_Y = 0x03E0;
    private static final int NAMETABLE_X = 0x0400;
    private static final int NAMETABLE_Y = 0x0800;
    private static final int FINE_Y = 0x7000;
    private static final int HORIZONTAL_BITS = COARSE_X | NAMETABLE_X;
    private static final int VERTICAL_BITS = COARSE_Y | NAMETABLE_Y | FINE_Y;

    private final Region region;
    private final int vblankScanline;
    /** The last one, which fetches the first tiles of the next picture. */
    private final int preRenderScanline;
    private final PpuBus bus;
    private final SpriteUnit sprites = new SpriteUnit();
    private final int[] frameBuffer = new int[SCREEN_WIDTH * SCREEN_HEIGHT];

    private int dot;
    private int scanline;
    private long frameCount;
    private long totalDots;

    private int control;
    private int mask;
    private int writtenMask;
    private int dotsToMask;
    /** Whether rendering is on and this is a scanline that uses it. */
    private boolean rendering;
    private int status;
    private int readBuffer;
    private final RegisterLatch latch = new RegisterLatch();
    private boolean vblankSuppressed;
    private boolean skipLastDot;
    /** Whether the last dot before this picture was skipped. */
    private boolean startedEarly;

    /** Current VRAM address, which doubles as the scroll position while rendering ("v" in the literature). */
    private int vramAddress;
    /** Address being assembled by $2000, $2005 and $2006 ("t"), copied to {@link #vramAddress} at fixed dots. */
    private int pendingAddress;
    private int fineX;
    private boolean secondWrite;

    private int nextTile;
    private int nextPalette;
    private int nextPatternLow;
    private int nextPatternHigh;
    private int patternShiftLow;
    private int patternShiftHigh;
    private int paletteShiftLow;
    private int paletteShiftHigh;

    /**
     * @param bus The PPU address space.
     */
    public Ppu(PpuBus bus) {
        this(bus, Region.NTSC);
    }

    /** @param region The version of the console, which decides the size of a frame. */
    public Ppu(PpuBus bus, Region region) {
        this.bus = bus;
        this.region = region;
        this.vblankScanline = region.vblankScanline();
        this.preRenderScanline = region.scanlines() - 1;
    }

    /**
     * Performs the work of the current dot and advances to the next one, wrapping to the next scanline and
     * the next frame as needed.
     */
    public void clock() {
        if (dotsToMask > 0 && --dotsToMask == 0) {
            mask = writtenMask;
            updateRendering();
        }
        if (scanline < SCREEN_HEIGHT) {
            renderingScanline();
            if (dot >= 1 && dot <= SCREEN_WIDTH) {
                outputPixel(dot - 1);
            }
        } else if (scanline == preRenderScanline) {
            if (dot == 1) {
                status &= ~STATUS_VBLANK;
                updateRendering();
                if (rendering && region.hasSpriteMemoryBug()) {
                    sprites.corruptRow();
                }
            }
            renderingScanline();
        } else if (scanline == preRenderScanline - 1 && dot == SPRITE_FLAGS_CLEAR_DOT) {
            status &= STATUS_VBLANK;
        } else if (scanline == SCREEN_HEIGHT && dot == 0) {
            rendering = false;
            bus.enter(PpuPhase.PICTURE_END);
        } else if (scanline == vblankScanline && dot == 1) {
            if (!vblankSuppressed) {
                status |= STATUS_VBLANK;
            }
            vblankSuppressed = false;
        }
        advance();
    }

    private void updateRendering() {
        rendering = (mask & (MASK_BACKGROUND | MASK_SPRITES)) != 0
                && (scanline < SCREEN_HEIGHT || scanline == preRenderScanline && dot > 0);
    }

    /**
     * Returns the PPU to the start of frame 0 with its registers cleared. VRAM, palette and OAM keep their
     * content, as they do when the console's reset button is pressed.
     */
    public void reset() {
        dot = 0;
        scanline = 0;
        frameCount = 0;
        control = 0;
        mask = 0;
        writtenMask = 0;
        dotsToMask = 0;
        rendering = false;
        status = 0;
        readBuffer = 0;
        vramAddress = 0;
        pendingAddress = 0;
        fineX = 0;
        secondWrite = false;
        vblankSuppressed = false;
        skipLastDot = false;
        startedEarly = false;
        sprites.clear();
        Arrays.fill(frameBuffer, 0);
    }

    /**
     * Reads a PPU register as seen by the CPU. Reading the status one dot before vertical blank starts
     * returns the flag clear and prevents it from being set in that frame. Write-only registers return the last value on the PPU's I/O bus.
     * @param register The register number, from 0 ($2000) to 7 ($2007).
     */
    public byte readRegister(int register) {
        switch (register) {
            case 2 -> {
                latch.drive(status, STATUS_BITS, totalDots);
                status &= ~STATUS_VBLANK;
                secondWrite = false;
                vblankSuppressed = scanline == vblankScanline && dot == 1;
            }
            case 4 -> latch.drive(rendering ? sprites.bufferAt(dot) : sprites.read(), 0xFF, totalDots);
            case 7 -> readData();
            default -> { }
        }
        return (byte) latch.read(totalDots);
    }

    /**
     * Writes a PPU register as seen by the CPU.
     * @param register The register number, from 0 ($2000) to 7 ($2007).
     */
    public void writeRegister(int register, byte data) {
        int value = data & 0xFF;
        latch.drive(value, 0xFF, totalDots);
        switch (register) {
            case 0 -> {
                control = value;
                pendingAddress = (pendingAddress & ~(NAMETABLE_X | NAMETABLE_Y)) | (value & 0b11) << 10;
            }
            case 1 -> {
                writtenMask = value;
                dotsToMask = MASK_DELAY;
            }
            case 3 -> sprites.setAddress(value);
            case 4 -> {
                if (rendering) {
                    sprites.skipSprite();
                } else {
                    sprites.write(value);
                }
            }
            case 5 -> writeScroll(value);
            case 6 -> writeAddress(value);
            case 7 -> {
                bus.write(vramAddress, value);
                incrementVramAddress();
            }
            default -> { }
        }
    }

    /**
     * @return The level of the NMI output: high while the vertical blank flag is set and NMIs are enabled.
     * The CPU reacts to its rising edge.
     */
    public boolean nmiAsserted() {
        return (status & STATUS_VBLANK) != 0 && (control & CONTROL_NMI) != 0;
    }

    /**
     * @return The live picture as 0xRRGGBB pixels, row by row. It is complete when {@link #frameCount()} changes.
     */
    public int[] frameBuffer() {
        return frameBuffer;
    }

    /** What the game has asked of the PPU, and where its next access to video memory goes. */
    public record Registers(int control, int mask, int status, int vramAddress) {
    }

    public Registers registers() {
        return new Registers(control, writtenMask, status, vramAddress);
    }

    /** @return The color of one of the 32 palette entries, as 0xRRGGBB. */
    public int paletteColor(int entry) {
        return NesPalette.rgb(bus.readPalette(entry), 0);
    }

    /** @return The current dot inside the scanline, from 0 to 340. */
    public int dot() {
        return dot;
    }

    /** @return The current scanline inside the frame, from 0 to 261. */
    public int scanline() {
        return scanline;
    }

    /** @return How many full frames have completed since the last reset. */
    public long frameCount() {
        return frameCount;
    }

    private void advance() {
        totalDots++;
        if (dot == ODD_FRAME_DECISION_DOT) {
            skipLastDot = scanline == preRenderScanline && frameCount % 2 == 1 && region.hasShortOddFrames()
                    && (writtenMask & (MASK_BACKGROUND | MASK_SPRITES)) != 0;
        } else if (skipLastDot && dot == DOTS_PER_SCANLINE - 2) {
            startedEarly = true;
            dot++;
        }
        dot++;
        if (dot == DOTS_PER_SCANLINE) {
            dot = 0;
            scanline++;
            if (scanline > preRenderScanline) {
                scanline = 0;
                frameCount++;
            }
        }
    }

    private boolean renderingEnabled() {
        return (mask & (MASK_BACKGROUND | MASK_SPRITES)) != 0;
    }

    private boolean isSet(int register, int bit) {
        return (register & bit) != 0;
    }

    /**
     * Fetches and scroll updates shared by the visible scanlines and the pre-render one.
     */
    private void renderingScanline() {
        if (!rendering) {
            return;
        }
        if ((dot >= 2 && dot <= 257) || (dot >= 322 && dot <= 337)) {
            shiftBackground();
        }
        if ((dot >= 1 && dot <= 256) || (dot >= 321 && dot <= 336)) {
            fetchBackground();
        }
        switch (dot) {
            case SCANLINE_DETECTION_DOT -> {
                if (scanline != preRenderScanline) {
                    bus.enter(PpuPhase.SCANLINE_START);
                }
            }
            case 256 -> incrementY();
            case SPRITE_FETCH_DOT -> {
                loadShifters();
                copyPendingBits(HORIZONTAL_BITS);
                bus.enter(PpuPhase.SPRITE_FETCHES);
            }
            case 337 -> loadShifters();
            default -> { }
        }
        if (scanline == preRenderScanline && dot >= 280 && dot <= 304) {
            copyPendingBits(VERTICAL_BITS);
        }
        renderSprites();
    }

    private int fetch(int address) {
        bus.announce(address, totalDots);
        return bus.read(address);
    }

    private void renderSprites() {
        int height = isSet(control, CONTROL_TALL_SPRITES) ? 16 : 8;
        if (dot >= SPRITE_FETCH_DOT && dot <= SpriteUnit.FETCH_END_DOT) {
            sprites.fetch(dot, scanline, height, isSet(control, CONTROL_SPRITE_TABLE) ? 0x1000 : 0, bus);
            announceSpriteFetches();
            if (dot == SpriteUnit.FETCH_END_DOT) {
                bus.enter(PpuPhase.BACKGROUND_FETCHES);
            }
        } else if (dot == SpriteUnit.COUNTING_START_DOT) {
            sprites.startCounting();
        } else if (scanline == preRenderScanline) {
            sprites.rewindLineAfter(dot);
        } else if (dot > 0 && dot < SPRITE_FETCH_DOT && sprites.search(dot, scanline, height)) {
            status |= STATUS_OVERFLOW;
        }
    }

    /**
     * Each of the eight sprite slots takes eight dots: two unused nametable fetches and then its pattern.
     */
    private void announceSpriteFetches() {
        int position = (dot - SPRITE_FETCH_DOT) % 8;
        if (position == 1) {
            bus.announce(0x2000, totalDots);
        } else if (position == 4) {
            bus.announce(sprites.fetchedAddress(), totalDots);
        }
    }

    private void fetchBackground() {
        switch ((dot - 1) % 8) {
            case 0 -> {
                if (dot != 1 && dot != 321) {
                    loadShifters();
                }
                nextTile = fetch(0x2000 | (vramAddress & 0x0FFF));
            }
            case 2 -> nextPalette = fetchPaletteNumber();
            case 4 -> nextPatternLow = fetch(backgroundPatternAddress());
            case 6 -> nextPatternHigh = fetch(backgroundPatternAddress() + 8);
            case 7 -> incrementCoarseX();
            default -> { }
        }
    }

    /**
     * An attribute byte holds the palette numbers of a 4x4 tile area, two bits for each 2x2 quadrant.
     */
    private int fetchPaletteNumber() {
        int address = 0x23C0 | (vramAddress & (NAMETABLE_X | NAMETABLE_Y))
                | (vramAddress >> 4) & 0x38 | (vramAddress >> 2) & 0x07;
        int quadrantShift = (vramAddress >> 4) & 0b100 | vramAddress & 0b010;
        return (bus.read(address) >> quadrantShift) & 0b11;
    }

    private int backgroundPatternAddress() {
        int table = isSet(control, CONTROL_BACKGROUND_TABLE) ? 0x1000 : 0;
        return table + nextTile * 16 + ((vramAddress & FINE_Y) >> 12);
    }

    private void loadShifters() {
        patternShiftLow = (patternShiftLow & 0xFF00) | nextPatternLow;
        patternShiftHigh = (patternShiftHigh & 0xFF00) | nextPatternHigh;
        paletteShiftLow = (paletteShiftLow & 0xFF00) | ((nextPalette & 0b01) != 0 ? 0xFF : 0);
        paletteShiftHigh = (paletteShiftHigh & 0xFF00) | ((nextPalette & 0b10) != 0 ? 0xFF : 0);
    }

    private void shiftBackground() {
        patternShiftLow <<= 1;
        patternShiftHigh <<= 1;
        paletteShiftLow <<= 1;
        paletteShiftHigh <<= 1;
    }

    private void outputPixel(int x) {
        int background = backgroundPixel(x);
        int sprite = spritePixel(x);
        boolean backgroundOpaque = background != 0;
        boolean spriteOpaque = sprite != 0;

        if (backgroundOpaque && spriteOpaque && isSet(sprite, SpriteUnit.SPRITE_ZERO) && x != SCREEN_WIDTH - 1) {
            status |= STATUS_SPRITE_ZERO_HIT;
        }

        boolean spriteWins = spriteOpaque && !(backgroundOpaque && isSet(sprite, SpriteUnit.BEHIND_BACKGROUND));
        int color = bus.readPalette(spriteWins ? sprite & SpriteUnit.PALETTE_INDEX : background);
        if (isSet(writtenMask, MASK_GRAYSCALE)) {
            color &= 0x30;
        }
        frameBuffer[scanline * SCREEN_WIDTH + x] = NesPalette.rgb(color, writtenMask >> 5);
    }

    private int backgroundPixel(int x) {
        if (!isSet(mask, MASK_BACKGROUND) || (x < 8 && !isSet(mask, MASK_BACKGROUND_LEFT))) {
            return 0;
        }
        int bit = 15 - fineX;
        int color = ((patternShiftLow >> bit) & 1) | ((patternShiftHigh >> bit) & 1) << 1;
        if (color == 0) {
            return 0;
        }
        int palette = ((paletteShiftLow >> bit) & 1) | ((paletteShiftHigh >> bit) & 1) << 1;
        return palette << 2 | color;
    }

    private int spritePixel(int x) {
        if (!rendering) {
            sprites.skipPixel();
            return 0;
        }
        int pixel = x == 0 && startedEarly ? sprites.firstPixelOfShortFrame() : sprites.nextPixel();
        startedEarly = false;
        return isSet(mask, MASK_SPRITES) && (x >= 8 || isSet(mask, MASK_SPRITES_LEFT)) ? pixel : 0;
    }

    private void incrementCoarseX() {
        if ((vramAddress & COARSE_X) == COARSE_X) {
            vramAddress = (vramAddress & ~COARSE_X) ^ NAMETABLE_X;
        } else {
            vramAddress++;
        }
    }

    /**
     * Moves one pixel row down. Row 29 is the last tile row of a nametable, so it wraps into the next one.
     * Rows 30 and 31 are attribute data: a game that scrolls there wraps without changing nametable.
     */
    private void incrementY() {
        if ((vramAddress & FINE_Y) != FINE_Y) {
            vramAddress += 0x1000;
            return;
        }
        vramAddress &= ~FINE_Y;
        int coarseY = (vramAddress & COARSE_Y) >> 5;
        if (coarseY == 29) {
            coarseY = 0;
            vramAddress ^= NAMETABLE_Y;
        } else {
            coarseY = (coarseY + 1) & 0x1F;
        }
        vramAddress = (vramAddress & ~COARSE_Y) | coarseY << 5;
    }

    private void copyPendingBits(int bits) {
        vramAddress = (vramAddress & ~bits) | (pendingAddress & bits);
    }

    private void writeScroll(int value) {
        if (secondWrite) {
            pendingAddress = (pendingAddress & ~(FINE_Y | COARSE_Y)) | (value & 0b111) << 12 | (value >> 3) << 5;
        } else {
            pendingAddress = (pendingAddress & ~COARSE_X) | value >> 3;
            fineX = value & 0b111;
        }
        secondWrite = !secondWrite;
    }

    private void writeAddress(int value) {
        if (secondWrite) {
            pendingAddress = (pendingAddress & 0x7F00) | value;
            vramAddress = pendingAddress;
            bus.announce(vramAddress, totalDots);
        } else {
            pendingAddress = (pendingAddress & 0x00FF) | (value & 0x3F) << 8;
        }
        secondWrite = !secondWrite;
    }

    /**
     * Reads VRAM through a one-byte buffer, so the CPU gets the value of the previous read. Palette reads
     * skip the buffer, which is filled with the nametable byte that lies under the palette addresses.
     */
    private void readData() {
        boolean palette = (vramAddress & 0x3F00) == 0x3F00;
        if (palette) {
            latch.drive(bus.read(vramAddress) & (isSet(writtenMask, MASK_GRAYSCALE) ? 0x30 : COLOR_BITS), COLOR_BITS, totalDots);
        } else {
            latch.drive(readBuffer, 0xFF, totalDots);
        }
        readBuffer = bus.read(palette ? vramAddress - 0x1000 : vramAddress);
        incrementVramAddress();
    }

    private void incrementVramAddress() {
        vramAddress = (vramAddress + (isSet(control, CONTROL_VERTICAL_INCREMENT) ? 32 : 1)) & 0x7FFF;
        bus.announce(vramAddress, totalDots);
    }

    public void sync(StateStream state) {
        bus.sync(state);
        sprites.sync(state);
        dot = state.sync(dot);
        scanline = state.sync(scanline);
        frameCount = state.sync(frameCount);
        totalDots = state.sync(totalDots);
        control = state.sync(control);
        mask = state.sync(mask);
        writtenMask = state.sync(writtenMask);
        dotsToMask = state.sync(dotsToMask);
        rendering = state.sync(rendering);
        status = state.sync(status);
        readBuffer = state.sync(readBuffer);
        latch.sync(state);
        vblankSuppressed = state.sync(vblankSuppressed);
        skipLastDot = state.sync(skipLastDot);
        startedEarly = state.sync(startedEarly);
        vramAddress = state.sync(vramAddress);
        pendingAddress = state.sync(pendingAddress);
        fineX = state.sync(fineX);
        secondWrite = state.sync(secondWrite);
        nextTile = state.sync(nextTile);
        nextPalette = state.sync(nextPalette);
        nextPatternLow = state.sync(nextPatternLow);
        nextPatternHigh = state.sync(nextPatternHigh);
        patternShiftLow = state.sync(patternShiftLow);
        patternShiftHigh = state.sync(patternShiftHigh);
        paletteShiftLow = state.sync(paletteShiftLow);
        paletteShiftHigh = state.sync(paletteShiftHigh);
    }
}
