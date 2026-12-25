package dev.omatheusmesmo.selfmat.nes.emulator.core.ppu;

import dev.omatheusmesmo.selfmat.nes.emulator.core.Region;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.Cartridge;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.Mapper;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.NRomMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Drives the PPU only through its CPU registers, as a game does, and checks registers and output pixels.
 * Tile 1 is solid color 1, tile 2 has only its left column set and tile 3 only its top row.
 */
class PpuRenderingTest {

    private static final int CONTROL = 0;
    private static final int MASK = 1;
    private static final int STATUS = 2;
    private static final int OAM_ADDRESS = 3;
    private static final int OAM_DATA = 4;
    private static final int SCROLL = 5;
    private static final int ADDRESS = 6;
    private static final int DATA = 7;

    private static final int SHOW_ALL = 0x1E;
    private static final int SHOW_ALL_BUT_LEFT_COLUMN = 0x18;
    private static final int VBLANK = 0x80;
    private static final int SPRITE_ZERO_HIT = 0x40;
    private static final int OVERFLOW = 0x20;

    private static final int SOLID = 1;
    private static final int LEFT_COLUMN = 2;
    private static final int TOP_ROW = 3;

    private static final int BACKDROP = NesPalette.rgb(0x0F, 0);
    private static final int BACKGROUND = NesPalette.rgb(0x16, 0);
    private static final int SPRITE = NesPalette.rgb(0x2A, 0);

    private Ppu ppu;

    @BeforeEach
    void powerOn() {
        ppu = withMirroring(false);
    }

    private static Ppu withMirroring(boolean vertical) {
        return newPpu(vertical, Region.NTSC);
    }

    private static Ppu newPpu(boolean vertical, Region region) {
        Mapper mapper = new NRomMapper(0, 16 * 1024, 0, vertical);
        Ppu ppu = new Ppu(new PpuBus(new Cartridge(null, null, null, null, mapper)), region);
        for (int row = 0; row < 8; row++) {
            poke(ppu, SOLID * 16 + row, 0xFF);
            poke(ppu, LEFT_COLUMN * 16 + row, 0x80);
        }
        poke(ppu, TOP_ROW * 16, 0xFF);
        poke(ppu, 0x3F00, 0x0F);
        poke(ppu, 0x3F01, 0x16);
        poke(ppu, 0x3F11, 0x2A);
        for (int i = 0; i < 256; i++) {
            write(ppu, OAM_DATA, 0xFF);
        }
        return ppu;
    }

    private static void write(Ppu ppu, int register, int value) {
        ppu.writeRegister(register, (byte) value);
        if (register == ADDRESS || register == DATA) {
            finishAccess(ppu);
        }
    }

    private static int readData(Ppu ppu) {
        int data = ppu.readRegister(DATA) & 0xFF;
        finishAccess(ppu);
        return data;
    }

    /** The accesses to the video memory go on after the CPU has finished. */
    private static void finishAccess(Ppu ppu) {
        for (int i = 0; i < 6; i++) {
            ppu.clock();
        }
    }

    private static void setAddress(Ppu ppu, int address) {
        ppu.readRegister(STATUS);
        write(ppu, ADDRESS, address >> 8);
        write(ppu, ADDRESS, address & 0xFF);
    }

    private static void poke(Ppu ppu, int address, int value) {
        setAddress(ppu, address);
        write(ppu, DATA, value);
    }

    private static int peek(Ppu ppu, int address) {
        setAddress(ppu, address);
        readData(ppu);
        return readData(ppu);
    }

    private void sprite(int number, int y, int tile, int attributes, int x) {
        write(ppu, OAM_ADDRESS, number * 4);
        for (int value : new int[]{y, tile, attributes, x}) {
            write(ppu, OAM_DATA, value);
        }
        write(ppu, OAM_ADDRESS, 0);
    }

    private void runTo(int scanline, int dot) {
        do {
            ppu.clock();
        } while (ppu.scanline() != scanline || ppu.dot() != dot);
    }

    private void renderFrame(int control, int mask, int scrollX, int scrollY) {
        write(ppu, CONTROL, control);
        write(ppu, MASK, mask);
        ppu.readRegister(STATUS);
        write(ppu, SCROLL, scrollX);
        write(ppu, SCROLL, scrollY);
        runTo(0, 0);
        runTo(240, 1);
    }

    private int pixel(int x, int y) {
        return ppu.frameBuffer()[y * Ppu.SCREEN_WIDTH + x];
    }

    private int status() {
        return ppu.readRegister(STATUS) & 0xE0;
    }

    @Test
    @DisplayName("vertical blank starts at scanline 241 dot 1 and ends at the pre-render line")
    void verticalBlankFlag() {
        runTo(241, 0);
        assertFalse((status() & VBLANK) != 0);
        runTo(241, 2);
        assertTrue((status() & VBLANK) != 0);
        assertFalse((status() & VBLANK) != 0, "reading the status clears the flag");

        runTo(241, 2);
        runTo(261, 2);
        assertFalse((status() & VBLANK) != 0);
    }

    @Test
    @DisplayName("reading the status one dot before vertical blank cancels it for that frame only")
    void statusReadSuppressesVerticalBlank() {
        write(ppu, CONTROL, 0x80);
        runTo(241, 1);
        assertFalse((status() & VBLANK) != 0);

        ppu.clock();
        assertFalse(ppu.nmiAsserted());
        assertFalse((status() & VBLANK) != 0);

        runTo(241, 2);
        assertTrue(ppu.nmiAsserted());
    }

    @Test
    @DisplayName("the NMI output follows both the vblank flag and the enable bit")
    void nmiOutput() {
        runTo(241, 2);
        assertFalse(ppu.nmiAsserted());

        write(ppu, CONTROL, 0x80);
        assertTrue(ppu.nmiAsserted());

        ppu.readRegister(STATUS);
        assertFalse(ppu.nmiAsserted());
    }

    @Test
    @DisplayName("odd frames are one dot shorter, only while rendering")
    void oddFrameSkipsOneDot() {
        runTo(0, 0);
        runTo(0, 0);
        assertEquals(341 * 262, dotsInNextFrame());
        assertEquals(341 * 262, dotsInNextFrame());

        write(ppu, MASK, SHOW_ALL);
        assertEquals(341 * 262, dotsInNextFrame());
        assertEquals(341 * 262 - 1, dotsInNextFrame());
    }

    private int dotsInNextFrame() {
        long frame = ppu.frameCount();
        int dots = 0;
        while (ppu.frameCount() == frame) {
            ppu.clock();
            dots++;
        }
        return dots;
    }

    @Test
    @DisplayName("VRAM reads are delayed by one read, palette reads are not")
    void dataReadBuffer() {
        poke(ppu, 0x2100, 0x11);
        poke(ppu, 0x2101, 0x22);

        setAddress(ppu, 0x2100);
        readData(ppu);
        assertEquals(0x11, readData(ppu));
        assertEquals(0x22, readData(ppu));

        setAddress(ppu, 0x3F01);
        assertEquals(0x16, ppu.readRegister(DATA) & 0x3F);
    }

    @Test
    @DisplayName("control bit 2 makes VRAM accesses step by a whole row")
    void verticalIncrement() {
        write(ppu, CONTROL, 0x04);
        setAddress(ppu, 0x2000);
        write(ppu, DATA, 0x33);
        write(ppu, DATA, 0x44);

        assertEquals(0x44, peek(ppu, 0x2020));
    }

    @Test
    @DisplayName("nametables are shared according to the cartridge mirroring")
    void nametableMirroring() {
        poke(ppu, 0x2000, 0x55);
        assertEquals(0x55, peek(ppu, 0x2400));
        assertEquals(0x00, peek(ppu, 0x2800));

        Ppu vertical = withMirroring(true);
        poke(vertical, 0x2000, 0x55);
        assertEquals(0x00, peek(vertical, 0x2400));
        assertEquals(0x55, peek(vertical, 0x2800));
    }

    @Test
    @DisplayName("the transparent entries of the sprite palettes mirror the background ones")
    void paletteMirroring() {
        poke(ppu, 0x3F10, 0x21);

        setAddress(ppu, 0x3F00);
        assertEquals(0x21, ppu.readRegister(DATA) & 0x3F);
    }

    @Test
    @DisplayName("a background tile covers exactly its 8x8 cell")
    void backgroundTile() {
        poke(ppu, 0x2000 + 3 * 32 + 5, SOLID);

        renderFrame(0, SHOW_ALL, 0, 0);

        assertEquals(BACKGROUND, pixel(40, 24));
        assertEquals(BACKGROUND, pixel(47, 31));
        assertEquals(BACKDROP, pixel(39, 24));
        assertEquals(BACKDROP, pixel(48, 24));
        assertEquals(BACKDROP, pixel(40, 23));
        assertEquals(BACKDROP, pixel(40, 32));
    }

    @Test
    @DisplayName("attribute bytes choose the palette of each 16x16 quadrant")
    void backgroundPalette() {
        poke(ppu, 0x3F0D, 0x30);
        poke(ppu, 0x2000 + 2 * 32 + 2, SOLID);
        poke(ppu, 0x2000, SOLID);
        poke(ppu, 0x23C0, 0b11_00_00_00);

        renderFrame(0, SHOW_ALL, 0, 0);

        assertEquals(NesPalette.rgb(0x30, 0), pixel(16, 16));
        assertEquals(BACKGROUND, pixel(0, 0));
    }

    @Test
    @DisplayName("the scroll moves the picture by single pixels")
    void fineScroll() {
        poke(ppu, 0x2000 + 3 * 32 + 5, SOLID);

        renderFrame(0, SHOW_ALL, 3, 2);

        assertEquals(BACKGROUND, pixel(37, 22));
        assertEquals(BACKGROUND, pixel(44, 29));
        assertEquals(BACKDROP, pixel(36, 22));
        assertEquals(BACKDROP, pixel(45, 22));
        assertEquals(BACKDROP, pixel(37, 21));
        assertEquals(BACKDROP, pixel(37, 30));
    }

    @Test
    @DisplayName("scrolling past the edge shows the neighbouring nametables")
    void scrollCrossesNametables() {
        ppu = withMirroring(true);
        poke(ppu, 0x2400, SOLID);
        renderFrame(0, SHOW_ALL, 8, 0);
        assertEquals(BACKGROUND, pixel(248, 0));

        powerOn();
        poke(ppu, 0x2800, SOLID);
        renderFrame(0, SHOW_ALL, 0, 8);
        assertEquals(BACKGROUND, pixel(0, 232));
    }

    @Test
    @DisplayName("a sprite appears one line below its Y coordinate")
    void spritePosition() {
        sprite(5, 49, SOLID, 0, 100);

        renderFrame(0, SHOW_ALL, 0, 0);

        assertEquals(SPRITE, pixel(100, 50));
        assertEquals(SPRITE, pixel(107, 57));
        assertEquals(BACKDROP, pixel(100, 49));
        assertEquals(BACKDROP, pixel(100, 58));
        assertEquals(BACKDROP, pixel(108, 50));
    }

    @Test
    @DisplayName("sprites can be flipped on both axes")
    void spriteFlip() {
        sprite(0, 49, LEFT_COLUMN, 0x40, 100);
        sprite(1, 49, TOP_ROW, 0x80, 120);

        renderFrame(0, SHOW_ALL, 0, 0);

        assertEquals(BACKDROP, pixel(100, 50));
        assertEquals(SPRITE, pixel(107, 50));
        assertEquals(BACKDROP, pixel(120, 50));
        assertEquals(SPRITE, pixel(120, 57));
    }

    @Test
    @DisplayName("8x16 sprites stack two tiles, and flipping swaps them")
    void tallSprites() {
        sprite(0, 49, LEFT_COLUMN, 0, 100);
        sprite(1, 49, LEFT_COLUMN, 0x80, 120);

        renderFrame(0x20, SHOW_ALL, 0, 0);

        assertEquals(BACKDROP, pixel(101, 50));
        assertEquals(SPRITE, pixel(101, 58));
        assertEquals(SPRITE, pixel(121, 57));
        assertEquals(BACKDROP, pixel(121, 58));
    }

    @Test
    @DisplayName("priority puts a sprite behind opaque background only, and lower OAM entries win over higher ones")
    void spritePriority() {
        poke(ppu, 0x3F15, 0x30);
        poke(ppu, 0x2000 + 6 * 32 + 12, SOLID);
        sprite(0, 47, SOLID, 0x20, 100);
        sprite(1, 99, SOLID, 0, 100);
        sprite(2, 99, SOLID, 1, 104);

        renderFrame(0, SHOW_ALL, 0, 0);

        assertEquals(BACKGROUND, pixel(100, 48));
        assertEquals(SPRITE, pixel(104, 48));
        assertEquals(SPRITE, pixel(104, 100));
        assertEquals(NesPalette.rgb(0x30, 0), pixel(108, 100));
    }

    @Test
    @DisplayName("only eight sprites fit on a scanline and the ninth sets the overflow flag")
    void spriteLimit() {
        for (int i = 0; i < 8; i++) {
            sprite(i, 49, SOLID, 0, i * 16 + 8);
        }
        renderFrame(0, SHOW_ALL, 0, 0);
        assertEquals(0, status() & OVERFLOW);

        sprite(8, 49, SOLID, 0, 200);
        renderFrame(0, SHOW_ALL, 0, 0);

        assertEquals(OVERFLOW, status() & OVERFLOW);
        assertEquals(SPRITE, pixel(120, 50));
        assertEquals(BACKDROP, pixel(200, 50));
    }

    @Test
    @DisplayName("sprite 0 over opaque background sets the hit flag, but not over transparent background")
    void spriteZeroHit() {
        sprite(0, 47, SOLID, 0, 100);
        renderFrame(0, SHOW_ALL, 0, 0);
        assertEquals(0, status() & SPRITE_ZERO_HIT);

        poke(ppu, 0x2000 + 6 * 32 + 12, SOLID);
        renderFrame(0, SHOW_ALL, 0, 0);
        assertEquals(SPRITE_ZERO_HIT, status() & SPRITE_ZERO_HIT);
    }

    @Test
    @DisplayName("while rendering, the CPU sees the byte of the sprite memory that the PPU is using")
    void spriteMemoryWhileRendering() {
        sprite(0, 0x12, 0x34, 0, 0x56);
        write(ppu, OAM_ADDRESS, 0);
        write(ppu, MASK, SHOW_ALL);
        runTo(0, 0);

        runTo(49, 10);
        assertEquals(0xFF, ppu.readRegister(OAM_DATA) & 0xFF);
        runTo(49, 65);
        assertEquals(0x12, ppu.readRegister(OAM_DATA) & 0xFF);

        runTo(18, 258);
        assertEquals(0x34, ppu.readRegister(OAM_DATA) & 0xFF);
        runTo(18, 262);
        assertEquals(0x56, ppu.readRegister(OAM_DATA) & 0xFF);
    }

    @Test
    @DisplayName("a write to the sprite memory while rendering is lost")
    void spriteMemoryWriteWhileRendering() {
        sprite(0, 0x12, 0x34, 0, 0x56);
        write(ppu, MASK, SHOW_ALL);
        runTo(0, 0);
        runTo(100, 300);
        write(ppu, OAM_DATA, 0x77);
        write(ppu, MASK, 0);
        runTo(241, 0);

        int[] memory = new int[4];
        for (int i = 0; i < memory.length; i++) {
            write(ppu, OAM_ADDRESS, i);
            memory[i] = ppu.readRegister(OAM_DATA) & 0xFF;
        }
        assertArrayEquals(new int[]{0x12, 0x34, 0, 0x56}, memory);
    }

    @Test
    @DisplayName("the first sprite that the search looks at counts as sprite 0")
    void anySpriteCanBeSpriteZero() {
        poke(ppu, 0x2000 + 6 * 32 + 12, SOLID);
        sprite(2, 48, SOLID, 0, 100);
        renderFrame(0, SHOW_ALL, 0, 0);
        assertEquals(0, status() & SPRITE_ZERO_HIT);

        runTo(0, 0);
        runTo(48, 330);
        write(ppu, OAM_ADDRESS, 2 * 4);
        runTo(240, 1);

        assertEquals(SPRITE_ZERO_HIT, status() & SPRITE_ZERO_HIT);
    }

    @Test
    @DisplayName("with eight sprites found, the search for a ninth one also looks at the wrong bytes")
    void overflowBug() {
        for (int i = 0; i < 8; i++) {
            sprite(i, 49, SOLID, 0, i * 16 + 8);
        }
        sprite(9, 0xFF, 49, 0, 0);

        renderFrame(0, SHOW_ALL, 0, 0);

        assertEquals(OVERFLOW, status() & OVERFLOW);
    }

    @Test
    @DisplayName("turning rendering off in the middle of a line damages a row of the sprite memory in the next frame")
    void spriteMemoryCorruption() {
        for (int i = 0; i < 64; i++) {
            sprite(i, 0xF0, i, 0, i);
        }
        write(ppu, MASK, SHOW_ALL);
        runTo(0, 0);
        runTo(50, 7);
        write(ppu, MASK, 0);
        runTo(241, 0);
        write(ppu, OAM_ADDRESS, 32 * 4);
        write(ppu, MASK, SHOW_ALL);
        runTo(0, 0);
        runTo(240, 1);

        assertEquals(7, tileOfSprite(7));
        assertEquals(32, tileOfSprite(8));
        assertEquals(33, tileOfSprite(9));
        assertEquals(10, tileOfSprite(10));
    }

    @Test
    @DisplayName("reading the data register while rendering gives what the picture is reading and moves the scroll")
    void dataReadWhileRendering() {
        poke(ppu, 0x2000 + 5, 0x55);
        setAddress(ppu, 0x2000);
        write(ppu, MASK, SHOW_ALL);
        write(ppu, SCROLL, 0);
        write(ppu, SCROLL, 0);
        runTo(241, 0);
        runTo(0, 24 + 2 - 4);
        int before = ppu.registers().vramAddress();

        ppu.readRegister(DATA);
        runTo(0, 24 + 4);
        write(ppu, MASK, 0);
        runTo(241, 0);

        assertEquals(0x55, ppu.readRegister(DATA) & 0xFF);
        assertEquals(before + 0x1001 + 1, ppu.registers().vramAddress() & 0x7FFF);
    }

    @Test
    @DisplayName("an address that changes between both dots of a read only changes its high half")
    void hybridAddress() {
        poke(ppu, 0x2400 + 5, SOLID);
        write(ppu, SCROLL, 0);
        write(ppu, SCROLL, 0);
        write(ppu, CONTROL, 0);
        write(ppu, MASK, SHOW_ALL);
        runTo(241, 0);
        runTo(0, 0);
        runTo(0, 10);
        ppu.writeRegister(ADDRESS, (byte) 0x24);
        runTo(0, 26 - 3 + 1);
        ppu.writeRegister(ADDRESS, (byte) 0x00);
        runTo(240, 1);

        assertEquals(BACKGROUND, pixel(40, 0));
        assertEquals(BACKGROUND, pixel(47, 0));
        assertEquals(BACKDROP, pixel(48, 0));
    }

    @Test
    @DisplayName("with rendering off, the picture shows the palette entry that the address points to")
    void backdropOverride() {
        setAddress(ppu, 0x3F01);
        runTo(241, 0);

        assertEquals(BACKGROUND, pixel(100, 100));
    }

    @Test
    @DisplayName("sprites found before rendering was turned off can appear on the first line of the next picture")
    void spritesOnTheFirstLine() {
        sprite(0, 0, SOLID, 0, 100);
        renderFrame(0, SHOW_ALL, 0, 0);
        assertEquals(BACKDROP, pixel(100, 0));

        runTo(0, 0);
        runTo(0, 252);
        write(ppu, MASK, 0);
        runTo(241, 0);
        write(ppu, MASK, SHOW_ALL);
        runTo(0, 0);
        runTo(240, 1);

        assertEquals(SPRITE, pixel(100, 0));
        assertEquals(SPRITE, pixel(107, 0));
        assertEquals(BACKDROP, pixel(108, 0));
    }

    @Test
    @DisplayName("only the PPUs made for NTSC games copy a row over the first one when the sprite address is not 0")
    void spriteAddressBug() {
        assertEquals(20, firstTileWithSpriteAddress(Region.NTSC));
        assertEquals(20, firstTileWithSpriteAddress(Region.DENDY));
        assertEquals(0, firstTileWithSpriteAddress(Region.PAL));
    }

    private int firstTileWithSpriteAddress(Region region) {
        ppu = newPpu(false, region);
        for (int i = 0; i < 64; i++) {
            sprite(i, 0xF0, i, 0, i);
        }
        runTo(241, 0);
        write(ppu, OAM_ADDRESS, 20 * 4);
        write(ppu, MASK, SHOW_ALL);
        runTo(0, 0);
        runTo(240, 1);
        return tileOfSprite(0);
    }

    private int tileOfSprite(int number) {
        write(ppu, OAM_ADDRESS, number * 4 + 1);
        return ppu.readRegister(OAM_DATA) & 0xFF;
    }

    @Test
    @DisplayName("the leftmost eight pixels can be hidden, which also prevents a sprite 0 hit there")
    void leftColumnClipping() {
        poke(ppu, 0x2000 + 6 * 32, SOLID);
        sprite(0, 47, SOLID, 0, 0);

        renderFrame(0, SHOW_ALL_BUT_LEFT_COLUMN, 0, 0);

        assertEquals(BACKDROP, pixel(0, 48));
        assertEquals(0, status() & SPRITE_ZERO_HIT);
    }
}
