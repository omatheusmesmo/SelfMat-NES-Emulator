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
    /** The shifters move once more between loading a tile and showing the one before. */
    private static final int FIRST_PIXEL_BIT = 16;
    private static final int SCANLINE_DETECTION_DOT = 4;

    private static final int LATE_MASK = 1;
    private static final int LATE_ADDRESS = 1 << 1;
    private static final int LATE_DATA_LATCH = 1 << 2;
    private static final int LATE_DATA_READ = 1 << 3;
    private static final int LATE_DATA_WRITE = 1 << 4;
    private static final int SCHEDULE_BITS = 5;

    private static final int SPRITE_FETCH_DOT = SpriteUnit.FETCH_START_DOT;
    /** How long a write to the mask takes to reach the logic that turns rendering on and off. */
    private static final int MASK_DELAY = 3;
    private static final int ADDRESS_DELAY = 3;
    private static final int DATA_LATCH_DELAY = 3;
    private static final int DATA_READ_DELAY = 5;
    private static final int DATA_WRITE_DELAY = 4;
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
    /** The bits that change the colors: grayscale and the three of emphasis. */
    private static final int MASK_TINT = 0xE0 | MASK_GRAYSCALE;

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
    /** What the registers have started and is not done yet: some bits for each of the next dots, one for each {@code LATE}. */
    private int schedule;
    /** Whether rendering is on and this is a scanline that uses it. */
    private boolean rendering;
    private int status;
    private int readBuffer;
    private final RegisterLatch latch = new RegisterLatch();
    private boolean vblankSuppressed;
    private boolean skipLastDot;
    /** Whether the last dot before this picture was skipped. */
    private boolean startedEarly;

    /** The palette as it looks on the screen, as 0xRRGGBB. */
    private final int[] colors = new int[32];
    private int writtenData;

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
        updateColors();
    }

    /**
     * Performs the work of the current dot and advances to the next one, wrapping to the next scanline and
     * the next frame as needed.
     */
    public void clock() {
        int due = 0;
        if (schedule != 0) {
            schedule >>>= SCHEDULE_BITS;
            due = schedule & (1 << SCHEDULE_BITS) - 1;
            applyRegisters(due);
        }
        if (scanline < SCREEN_HEIGHT) {
            if (rendering) {
                renderingScanline();
                if (dot >= 1 && dot <= SCREEN_WIDTH) {
                    outputPixel(dot - 1);
                }
            } else if (dot >= 1 && dot <= SCREEN_WIDTH) {
                outputBackdrop(dot - 1);
            }
        } else if (scanline == preRenderScanline) {
            if (dot == 1) {
                status &= ~STATUS_VBLANK;
                updateRendering();
                if (rendering && region.hasSpriteMemoryBug()) {
                    sprites.corruptRow();
                }
            }
            if (rendering) {
                renderingScanline();
            }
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
        if (due != 0) {
            accessData(due);
        }
        advance();
    }

    private void schedule(int work, int dots) {
        schedule |= work << dots * SCHEDULE_BITS;
    }

    private void applyRegisters(int due) {
        if (isSet(due, LATE_MASK)) {
            mask = writtenMask;
            updateRendering();
        }
        if (isSet(due, LATE_ADDRESS)) {
            vramAddress = pendingAddress;
            bus.announce(vramAddress, totalDots);
        }
    }

    /**
     * Moves the accesses of the data register, which take their own time to begin and do not wait for the ones of the
     * picture. While rendering, the picture decides the address, and the CPU gets whatever is on the lines.
     */
    private void accessData(int due) {
        if (isSet(due, LATE_DATA_LATCH) && !rendering) {
            bus.latch(vramAddress, totalDots);
        }
        if (isSet(due, LATE_DATA_READ)) {
            if (!rendering) {
                readBuffer = bus.fetch(isPalette(vramAddress) ? vramAddress - 0x1000 : vramAddress);
            } else {
                readBuffer = dot % 2 == 0 ? bus.data() : bus.fetchWithOpenLatch(pictureAddress());
            }
            incrementVramAddress();
        }
        if (isSet(due, LATE_DATA_WRITE)) {
            if (isPalette(vramAddress)) {
                bus.write(vramAddress, writtenData);
                updateColors();
            } else {
                bus.store(rendering ? pictureAddress() : vramAddress, writtenData);
            }
            incrementVramAddress();
        }
    }

    private static boolean isPalette(int address) {
        return (address & 0x3F00) == 0x3F00;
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
        schedule = 0;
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
        updateColors();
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
                int changes = writtenMask ^ value;
                writtenMask = value;
                if ((changes & MASK_TINT) != 0) {
                    updateColors();
                }
                schedule(LATE_MASK, MASK_DELAY);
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
                writtenData = value;
                schedule(LATE_DATA_LATCH, DATA_LATCH_DELAY);
                schedule(LATE_DATA_WRITE, DATA_WRITE_DELAY);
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
        if (dot == 0) {
            return;
        }
        if (dot < SPRITE_FETCH_DOT) {
            renderTileDot();
        } else if (dot <= SpriteUnit.FETCH_END_DOT) {
            renderSpriteDot();
        } else {
            prepareNextLine();
        }
    }

    /** The visible part of the line: tiles are read for the picture, and sprites are looked for in the next line. */
    private void renderTileDot() {
        if (dot > 1) {
            shiftBackground();
        }
        fetchTile((dot - 1) % 8);
        if (dot == 256) {
            incrementY();
        }
        if (scanline == preRenderScanline) {
            sprites.rewindLineAfter(dot);
            return;
        }
        if (dot == SCANLINE_DETECTION_DOT) {
            bus.enter(PpuPhase.SCANLINE_START);
        }
        if (sprites.search(dot, scanline, spriteHeight())) {
            status |= STATUS_OVERFLOW;
        }
    }

    private void renderSpriteDot() {
        if (dot == SPRITE_FETCH_DOT) {
            shiftBackground();
            bus.enter(PpuPhase.SPRITE_FETCHES);
        }
        fetchUnusedTiles((dot - SPRITE_FETCH_DOT) % 8);
        sprites.fetch(dot, scanline, spriteHeight(), isSet(control, CONTROL_SPRITE_TABLE) ? 0x1000 : 0, bus, totalDots);
        if (dot == SPRITE_FETCH_DOT) {
            copyPendingBits(HORIZONTAL_BITS);
        } else if (dot == SpriteUnit.FETCH_END_DOT) {
            bus.enter(PpuPhase.BACKGROUND_FETCHES);
        } else if (scanline == preRenderScanline && dot >= 280 && dot <= 304) {
            copyPendingBits(VERTICAL_BITS);
        }
    }

    /** The first two tiles of the next line, and two reads that nobody uses. */
    private void prepareNextLine() {
        if (dot > 321 && dot <= 337) {
            shiftBackground();
        }
        if (dot <= 336) {
            fetchTile((dot - 1) % 8);
        } else {
            fetchUnusedTiles(dot - 337);
        }
        if (dot == SpriteUnit.COUNTING_START_DOT) {
            sprites.startCounting();
        }
    }

    private int spriteHeight() {
        return isSet(control, CONTROL_TALL_SPRITES) ? 16 : 8;
    }

    /** The first half of the eight dots of each sprite is like the one of a tile, but nobody looks at what it reads. */
    private void fetchUnusedTiles(int position) {
        if (position == 0 || position == 2) {
            bus.latch(nametableAddress(), totalDots);
        } else if (position == 1 || position == 3) {
            bus.fetch(nametableAddress());
        }
    }

    private void fetchTile(int step) {
        switch (step) {
            case 0 -> bus.latch(nametableAddress(), totalDots);
            case 1 -> nextTile = bus.fetch(nametableAddress());
            case 2 -> bus.latch(attributeAddress(), totalDots);
            case 3 -> {
                int quadrantShift = (vramAddress >> 4) & 0b100 | vramAddress & 0b010;
                nextPalette = (bus.fetch(attributeAddress()) >> quadrantShift) & 0b11;
            }
            case 4 -> bus.latch(backgroundPatternAddress(), totalDots);
            case 5 -> nextPatternLow = bus.fetch(backgroundPatternAddress());
            case 6 -> bus.latch(backgroundPatternAddress() + 8, totalDots);
            default -> {
                nextPatternHigh = bus.fetch(backgroundPatternAddress() + 8);
                loadShifters();
                incrementCoarseX();
            }
        }
    }

    /** @return What the picture puts on the address lines in this dot, for the accesses of the CPU that get in the way. */
    private int pictureAddress() {
        if (dot > 336) {
            return nametableAddress();
        }
        int position = (dot + 7) % 8;
        if (dot >= SPRITE_FETCH_DOT && dot <= SpriteUnit.FETCH_END_DOT) {
            return position < 4 ? nametableAddress() : sprites.fetchedAddress() + (position < 6 ? 0 : 8);
        }
        return switch (position / 2) {
            case 0 -> nametableAddress();
            case 1 -> attributeAddress();
            case 2 -> backgroundPatternAddress();
            default -> backgroundPatternAddress() + 8;
        };
    }

    private int nametableAddress() {
        return 0x2000 | vramAddress & 0x0FFF;
    }

    /**
     * An attribute byte holds the palette numbers of a 4x4 tile area, two bits for each 2x2 quadrant.
     */
    private int attributeAddress() {
        return 0x23C0 | vramAddress & (NAMETABLE_X | NAMETABLE_Y) | (vramAddress >> 4) & 0x38 | (vramAddress >> 2) & 0x07;
    }

    private int backgroundPatternAddress() {
        int table = isSet(control, CONTROL_BACKGROUND_TABLE) ? 0x1000 : 0;
        return table + nextTile * 16 + ((vramAddress & FINE_Y) >> 12);
    }

    private void loadShifters() {
        patternShiftLow = (patternShiftLow & ~0xFF) | nextPatternLow;
        patternShiftHigh = (patternShiftHigh & ~0xFF) | nextPatternHigh;
        paletteShiftLow = (paletteShiftLow & ~0xFF) | ((nextPalette & 0b01) != 0 ? 0xFF : 0);
        paletteShiftHigh = (paletteShiftHigh & ~0xFF) | ((nextPalette & 0b10) != 0 ? 0xFF : 0);
    }

    /**
     * New tiles are loaded over what enters from the right, so it is only seen when a game turns rendering off at the
     * right moment: color 2 of the last palette.
     */
    private void shiftBackground() {
        patternShiftLow <<= 1;
        patternShiftHigh = patternShiftHigh << 1 | 1;
        paletteShiftLow = paletteShiftLow << 1 | paletteShiftLow & 1;
        paletteShiftHigh = paletteShiftHigh << 1 | paletteShiftHigh & 1;
    }

    private void outputPixel(int x) {
        int background = backgroundPixel(x);
        int sprite = spritePixel(x);
        int entry = background;
        if (sprite != 0) {
            if (background != 0 && isSet(sprite, SpriteUnit.SPRITE_ZERO) && x != SCREEN_WIDTH - 1) {
                status |= STATUS_SPRITE_ZERO_HIT;
            }
            if (background == 0 || !isSet(sprite, SpriteUnit.BEHIND_BACKGROUND)) {
                entry = sprite & SpriteUnit.PALETTE_INDEX;
            }
        }
        frameBuffer[scanline * SCREEN_WIDTH + x] = colors[entry];
    }

    /** With rendering off, the whole picture has one color. An address inside the palette chooses another one. */
    private void outputBackdrop(int x) {
        sprites.skipPixel();
        frameBuffer[scanline * SCREEN_WIDTH + x] = colors[isPalette(vramAddress) ? vramAddress % colors.length : 0];
    }

    /** Needed after every change of the palette or of the bits of the mask that tint the picture. */
    private void updateColors() {
        int visibleBits = isSet(writtenMask, MASK_GRAYSCALE) ? 0x30 : COLOR_BITS;
        int emphasis = writtenMask >> 5 & 0b111;
        for (int entry = 0; entry < colors.length; entry++) {
            colors[entry] = NesPalette.rgb(bus.readPalette(entry) & visibleBits, emphasis);
        }
    }

    private int backgroundPixel(int x) {
        if (!isSet(mask, x < 8 ? MASK_BACKGROUND_LEFT : MASK_BACKGROUND) || !isSet(mask, MASK_BACKGROUND)) {
            return 0;
        }
        int bit = FIRST_PIXEL_BIT - fineX;
        int color = ((patternShiftLow >> bit) & 1) | ((patternShiftHigh >> bit) & 1) << 1;
        if (color == 0) {
            return 0;
        }
        int palette = ((paletteShiftLow >> bit) & 1) | ((paletteShiftHigh >> bit) & 1) << 1;
        return palette << 2 | color;
    }

    private int spritePixel(int x) {
        int pixel;
        if (startedEarly) {
            pixel = x == 0 ? sprites.firstPixelOfShortFrame() : sprites.nextPixel();
            startedEarly = false;
        } else {
            pixel = sprites.nextPixel();
        }
        return pixel != 0 && isSet(mask, MASK_SPRITES) && (x >= 8 || isSet(mask, MASK_SPRITES_LEFT)) ? pixel : 0;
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
            schedule(LATE_ADDRESS, ADDRESS_DELAY);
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
        if (isPalette(vramAddress)) {
            latch.drive(bus.read(vramAddress) & (isSet(writtenMask, MASK_GRAYSCALE) ? 0x30 : COLOR_BITS), COLOR_BITS, totalDots);
        } else {
            latch.drive(readBuffer, 0xFF, totalDots);
        }
        schedule(LATE_DATA_LATCH, DATA_LATCH_DELAY);
        schedule(LATE_DATA_READ, DATA_READ_DELAY);
    }

    /** While rendering, the address moves in both directions, as it does between tiles and between lines. */
    private void incrementVramAddress() {
        if (rendering) {
            incrementCoarseX();
            incrementY();
            return;
        }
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
        schedule = state.sync(schedule);
        writtenData = state.sync(writtenData);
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
        updateColors();
    }
}
