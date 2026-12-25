package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.konami;

import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.MirroringMode;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.InesImage;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.Mapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.Timeout;

import java.io.IOException;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

@Timeout(10)
class KonamiMappersTest {

    private static final int PRG_UNITS = 8;
    private static final int CHR_UNITS = 16;
    private static final int CYCLES_FOR_THREE_SCANLINES = 341;

    @TempDir
    Path directory;

    private Mapper load(int number) throws IOException {
        return InesImage.load(directory, PRG_UNITS, CHR_UNITS, (number & 0x0F) << 4, number & 0xF0).getMapper();
    }

    private static int[] programBanks(Mapper mapper) {
        return new int[]{mapper.cpuRead(0x8000), mapper.cpuRead(0xA000), mapper.cpuRead(0xC000), mapper.cpuRead(0xE000)};
    }

    private static int cyclesUntilIrq(Mapper mapper) {
        int cycles = 0;
        while (!mapper.irqPending()) {
            mapper.clock();
            cycles++;
        }
        return cycles;
    }

    /** The addresses of registers 0 to 3 of a block on each board, as documented for the real cartridges. */
    private static int[][] wirings(int number) {
        return switch (number) {
            case 21 -> new int[][]{{0x00, 0x02, 0x04, 0x06}, {0x00, 0x40, 0x80, 0xC0}};
            case 23 -> new int[][]{{0x00, 0x01, 0x02, 0x03}, {0x00, 0x04, 0x08, 0x0C}};
            default -> new int[][]{{0x00, 0x02, 0x01, 0x03}, {0x00, 0x08, 0x04, 0x0C}};
        };
    }

    @Test
    @DisplayName("each VRC4 board finds its registers on its own address lines")
    void vrc4Wirings() throws IOException {
        for (int number : new int[]{21, 23, 25}) {
            for (int[] lines : wirings(number)) {
                Mapper mapper = load(number);
                mapper.cpuWrite(0xB000 | lines[2], (byte) 0x5);
                mapper.cpuWrite(0xB000 | lines[3], (byte) 0x4);
                assertEquals(0x45, mapper.ppuRead(0x0400), "mapper " + number);
                assertEquals(0, mapper.ppuRead(0x0000), "mapper " + number);
            }
        }
    }

    @Test
    @DisplayName("VRC2a ignores the lowest bit of its pattern banks")
    void vrc2aPatternBanks() throws IOException {
        Mapper mapper = load(22);
        mapper.cpuWrite(0xC000, (byte) 0x6);
        mapper.cpuWrite(0xC002, (byte) 0x2);
        assertEquals(0x13, mapper.ppuRead(0x0800));
    }

    @Test
    @DisplayName("VRC4 can move its switchable program bank to $C000")
    void vrc4ProgramLayout() throws IOException {
        Mapper mapper = load(23);
        mapper.cpuWrite(0x8000, (byte) 3);
        mapper.cpuWrite(0xA000, (byte) 4);
        assertArrayEquals(new int[]{3, 4, 14, 15}, programBanks(mapper));
        mapper.cpuWrite(0x9002, (byte) 0b10);
        assertArrayEquals(new int[]{14, 4, 3, 15}, programBanks(mapper));
        mapper.cpuWrite(0x9003, (byte) 0);
        assertArrayEquals(new int[]{14, 4, 3, 15}, programBanks(mapper));
    }

    @Test
    @DisplayName("VRC4 has four mirroring modes, and a VRC2 game that writes $FF gets the horizontal one")
    void mirroring() throws IOException {
        Mapper mapper = load(23);
        mapper.cpuWrite(0x9000, (byte) 3);
        assertEquals(MirroringMode.SINGLE_SCREEN_UPPER, mapper.getMirroringMode());
        mapper.cpuWrite(0x9000, (byte) 0xFF);
        assertEquals(MirroringMode.HORIZONTAL, mapper.getMirroringMode());
    }

    @Test
    @DisplayName("the scanline mode of the interrupt counter lasts 341 dots per count")
    void scanlineInterrupts() throws IOException {
        Mapper mapper = load(24);
        mapper.cpuWrite(0xF000, (byte) (0x100 - 3));
        mapper.cpuWrite(0xF001, (byte) 0b011);

        assertEquals(CYCLES_FOR_THREE_SCANLINES, cyclesUntilIrq(mapper));

        mapper.cpuWrite(0xF002, (byte) 0);
        assertFalse(mapper.irqPending());
        assertEquals(CYCLES_FOR_THREE_SCANLINES, cyclesUntilIrq(mapper));
    }

    @Test
    @DisplayName("the cycle mode counts every CPU cycle, and stops after the acknowledge when asked to")
    void cycleInterrupts() throws IOException {
        Mapper mapper = load(23);
        mapper.cpuWrite(0xF000, (byte) 0x0);
        mapper.cpuWrite(0xF001, (byte) 0xF);
        mapper.cpuWrite(0xF002, (byte) 0b110);

        assertEquals(16, cyclesUntilIrq(mapper));

        mapper.cpuWrite(0xF003, (byte) 0);
        for (int cycle = 0; cycle < 100; cycle++) {
            mapper.clock();
        }
        assertFalse(mapper.irqPending());
    }

    @Test
    @DisplayName("the two VRC6 boards swap their register lines")
    void vrc6Wirings() throws IOException {
        for (int number : new int[]{24, 26}) {
            Mapper mapper = load(number);
            mapper.cpuWrite(0x8000, (byte) 2);
            mapper.cpuWrite(0xC000, (byte) 9);
            mapper.cpuWrite(0xD001, (byte) 7);
            mapper.cpuWrite(0xB003, (byte) 0b0100);

            assertArrayEquals(new int[]{4, 5, 9, 15}, programBanks(mapper));
            assertEquals(7, mapper.ppuRead(number == 24 ? 0x0400 : 0x0800), "mapper " + number);
            assertEquals(MirroringMode.HORIZONTAL, mapper.getMirroringMode());
        }
    }
}
