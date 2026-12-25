package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.nintendo;

import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.PpuPhase;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.InesImage;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.Mapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class Mmc5MapperTest {

    private static final int ROM = 0x80;
    private static final int TALL_SPRITES = 0x20;
    private static final int ATTRIBUTES = 0x3C0;

    @TempDir
    Path directory;

    private final byte[] vram = new byte[0x1000];
    private Mapper mapper;

    @BeforeEach
    void loadCartridge() throws IOException {
        mapper = InesImage.load(directory, 8, 16, 0x50, 0).getMapper();
    }

    private void write(int address, int value) {
        mapper.cpuWrite(address, (byte) value);
    }

    private int[] programBanks() {
        return new int[]{mapper.cpuRead(0x8000), mapper.cpuRead(0xA000), mapper.cpuRead(0xC000), mapper.cpuRead(0xE000)};
    }

    private int nametable(int address) {
        return mapper.readNametable(address, vram) & 0xFF;
    }

    @Test
    @DisplayName("each program mode divides the space in banks of a different size")
    void programModes() {
        write(0x5114, ROM | 1);
        write(0x5115, ROM | 5);
        write(0x5116, ROM | 7);
        write(0x5117, ROM | 14);

        int[][] banksByMode = {{12, 13, 14, 15}, {4, 5, 14, 15}, {4, 5, 7, 14}, {1, 5, 7, 14}};
        for (int mode = 0; mode < banksByMode.length; mode++) {
            write(0x5100, mode);
            assertArrayEquals(banksByMode[mode], programBanks(), "mode " + mode);
        }
    }

    @Test
    @DisplayName("RAM can be written only with both keys, and is the same memory in every window")
    void protectedRam() {
        write(0x5113, 3);
        write(0x6000, 0x11);
        assertEquals(0, mapper.cpuRead(0x6000));

        write(0x5102, 0b10);
        write(0x5103, 0b01);
        write(0x6000, 0x22);
        write(0x5114, 3);
        assertEquals(0x22, mapper.cpuRead(0x8000));
    }

    @Test
    @DisplayName("tall sprites and background use separate pattern banks")
    void separatePatternBanks() {
        write(0x5101, 3);
        write(0x5120, 40);
        write(0x5128, 50);

        mapper.onPpuPhase(PpuPhase.BACKGROUND_FETCHES);
        assertEquals(40, mapper.ppuRead(0x0000));

        mapper.onPpuRegisterWrite(0x2000, TALL_SPRITES);
        assertEquals(50, mapper.ppuRead(0x0000));
        assertEquals(50, mapper.ppuRead(0x1000));
        mapper.onPpuPhase(PpuPhase.SPRITE_FETCHES);
        assertEquals(40, mapper.ppuRead(0x0000));
    }

    @Test
    @DisplayName("large pattern banks are numbered in units of their own size")
    void patternBankSizes() {
        write(0x5127, 3);
        write(0x5123, 5);
        write(0x5101, 0);
        assertEquals(24, mapper.ppuRead(0x0000));
        write(0x5101, 1);
        assertEquals(20, mapper.ppuRead(0x0000));
        assertEquals(12, mapper.ppuRead(0x1000));
    }

    @Test
    @DisplayName("the interrupt comes at the chosen scanline, counting from 0 in each picture")
    void scanlineInterrupt() {
        write(0x5203, 3);
        write(0x5204, 0x80);

        for (int picture = 0; picture < 2; picture++) {
            for (int line = 0; line < 3; line++) {
                mapper.onPpuPhase(PpuPhase.SCANLINE_START);
                assertFalse(mapper.irqPending());
            }
            mapper.onPpuPhase(PpuPhase.SCANLINE_START);
            assertTrue(mapper.irqPending());
            assertEquals((byte) 0xC0, mapper.cpuRead(0x5204));
            assertFalse(mapper.irqPending());

            mapper.onPpuPhase(PpuPhase.PICTURE_END);
            assertEquals(0, mapper.cpuRead(0x5204));
        }
    }

    @Test
    @DisplayName("each nametable comes from the console, from the chip or from a single tile")
    void nametableSources() {
        write(0x5105, 0b11_10_01_00);
        write(0x5106, 0x99);
        write(0x5107, 0b10);
        mapper.writeNametable(0x005, (byte) 1, vram);
        mapper.writeNametable(0x405, (byte) 2, vram);
        mapper.writeNametable(0x805, (byte) 3, vram);

        assertArrayEquals(new int[]{1, 2, 3, 0x99},
                new int[]{nametable(0x005), nametable(0x405), nametable(0x805), nametable(0xC05)});
        assertEquals(0b10101010, nametable(0xC00 | ATTRIBUTES));
        assertEquals(1, vram[0x005]);
        assertEquals(2, vram[0x405]);
        assertEquals(0, vram[0x805]);
    }

    @Test
    @DisplayName("an extended attribute gives a tile its own palette and pattern bank")
    void extendedAttributes() {
        write(0x5104, 0b10);
        write(0x5C00 + 0x21, 0b11_000101);
        write(0x5104, 0b01);
        vram[0x21] = 0x77;

        mapper.onPpuPhase(PpuPhase.BACKGROUND_FETCHES);
        assertEquals(0x77, nametable(0x21));
        assertEquals(0b11111111, nametable(ATTRIBUTES));
        assertEquals(5 * 4 + 1, mapper.ppuRead(0x0400));

        mapper.onPpuPhase(PpuPhase.SPRITE_FETCHES);
        assertEquals(0, mapper.ppuRead(0x0000));
    }

    @Test
    @DisplayName("the split shows the chip's memory on one side of the screen, with its own scroll and patterns")
    void verticalSplit() {
        write(0x5104, 0b10);
        write(0x5C00 + 2 * 32, 0x55);
        write(0x5C00 + ATTRIBUTES, 0b00_10_00_00);
        write(0x5104, 0b00);
        write(0x5200, 0x80 | 1);
        write(0x5201, 16);
        write(0x5202, 6);
        vram[0] = 0x11;

        mapper.onPpuPhase(PpuPhase.BACKGROUND_FETCHES);
        assertEquals(0x55, nametable(0));
        assertEquals(0b10101010, nametable(ATTRIBUTES));
        assertEquals(6 * 4, mapper.ppuRead(0x0000));

        assertEquals(0x11, nametable(0));
        nametable(ATTRIBUTES);
        assertEquals(0, mapper.ppuRead(0x0000));
    }

    @Test
    @DisplayName("the multiplier gives a 16-bit product")
    void multiplier() {
        write(0x5205, 200);
        write(0x5206, 100);
        assertEquals(20_000, (mapper.cpuRead(0x5206) & 0xFF) << 8 | mapper.cpuRead(0x5205) & 0xFF);
    }
}
