package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers;

import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.InesImage;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;

import static dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.MirroringMode.HORIZONTAL;
import static dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.MirroringMode.SINGLE_SCREEN_UPPER;
import static dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.MirroringMode.VERTICAL;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Checks the boards with chips of several makers against their documented registers. PRG bytes hold their 8 KB bank
 * number and CHR bytes their 1 KB bank number, in cartridges of 256 KB of program and 128 KB of patterns.
 */
class InterruptBoardsTest {

    private static final int PRG_UNITS = 16;
    private static final int CHR_UNITS = 16;
    private static final int NEVER = -1;
    private static final int DOTS_PER_SCANLINE = 341;

    @TempDir
    Path directory;

    private Mapper mapper;
    private long dot;

    private void load(int number) throws IOException {
        load(number, CHR_UNITS);
    }

    private void load(int number, int chrUnits) throws IOException {
        mapper = InesImage.load(directory, PRG_UNITS, chrUnits, (number & 0x0F) << 4, number & 0xF0).getMapper();
    }

    private void write(int address, int... values) {
        for (int value : values) {
            mapper.cpuWrite(address, (byte) value);
        }
    }

    private void assertPrg(int... banks) {
        int[] shown = new int[4];
        for (int window = 0; window < shown.length; window++) {
            shown[window] = mapper.cpuRead(0x8000 + window * 0x2000);
        }
        assertArrayEquals(banks, shown);
    }

    private void assertChr(int... banks) {
        int[] shown = new int[8];
        for (int window = 0; window < shown.length; window++) {
            shown[window] = mapper.ppuRead(window * 0x400);
        }
        assertArrayEquals(banks, shown);
    }

    /** @return How many CPU cycles pass until the interrupt. */
    private int cyclesUntilIrq(int limit) {
        for (int cycle = 1; cycle <= limit; cycle++) {
            mapper.clock();
            if (mapper.irqPending()) {
                return cycle;
            }
        }
        return NEVER;
    }

    /** Does what the PPU does in a scanline: reads the background from one table and then the sprites from the other. */
    private void scanline() {
        mapper.onPpuAddress(0x0000, dot);
        mapper.onPpuAddress(0x1000, dot + 260);
        dot += DOTS_PER_SCANLINE;
    }

    private int scanlinesUntilIrq(int limit, int cyclesAfterEach) {
        for (int line = 1; line <= limit; line++) {
            scanline();
            if (cyclesUntilIrq(cyclesAfterEach) != NEVER) {
                return line;
            }
        }
        return NEVER;
    }

    @Test
    @DisplayName("VRC1 keeps the highest bit of its pattern banks in the mirroring register")
    void vrc1() throws IOException {
        load(75);
        write(0x8000, 3);
        write(0xA000, 5);
        write(0xC000, 7);
        write(0xE000, 2);
        write(0xF000, 4);
        write(0x9000, 0b011);

        assertPrg(3, 5, 7, 31);
        assertChr(72, 73, 74, 75, 16, 17, 18, 19);
        assertEquals(HORIZONTAL, mapper.getMirroringMode());
    }

    @Test
    @DisplayName("VRC3 counts cycles with 16 bits, or with 8 and the rest frozen")
    void vrc3() throws IOException {
        load(73, 0);
        write(0xF000, 3);
        write(0x8000, 0xE);
        write(0x9000, 0xF);
        write(0xA000, 0xE);
        write(0xB000, 0xF);
        write(0xC000, 0b010);

        assertPrg(6, 7, 30, 31);
        assertEquals(0x102, cyclesUntilIrq(1000));

        write(0xC000, 0b111);
        assertFalse(mapper.irqPending());
        assertEquals(2, cyclesUntilIrq(1000));
        write(0xD000, 0);
        assertFalse(mapper.irqPending());
        assertEquals(2, cyclesUntilIrq(1000));
    }

    @Test
    @DisplayName("Sunsoft-3 takes the high half of its counter first, and stops after the interrupt")
    void sunsoft3() throws IOException {
        load(67);
        write(0x8800, 3);
        write(0xB800, 5);
        write(0xF800, 4);
        write(0xE800, 1);
        write(0xD800, 0);
        write(0xC800, 0x01, 0x05);
        write(0xD800, 0x10);

        assertPrg(8, 9, 30, 31);
        assertChr(6, 7, 2, 3, 4, 5, 10, 11);
        assertEquals(HORIZONTAL, mapper.getMirroringMode());
        assertEquals(0x106, cyclesUntilIrq(1000));
        write(0xD800, 0);
        assertEquals(NEVER, cyclesUntilIrq(0x20000));
    }

    @Test
    @DisplayName("Sunsoft-4 shows pattern banks as nametables, and hides its RAM until it is enabled")
    void sunsoft4() throws IOException {
        load(68, 32);
        byte[] vram = new byte[0x1000];
        write(0x9000, 3);
        write(0xF000, 0x02);
        write(0x6000, 0x55);
        assertEquals(0x60, mapper.cpuRead(0x6000));

        write(0xF000, 0x12);
        write(0x6000, 0x55);
        write(0xC000, 5);
        write(0xD000, 6);
        assertEquals(0, mapper.readNametable(0, vram));
        write(0xE000, 0x10);

        assertPrg(4, 5, 30, 31);
        assertEquals(0x55, mapper.cpuRead(0x6000));
        assertEquals((byte) 0x85, mapper.readNametable(0x000, vram));
        assertEquals((byte) 0x86, mapper.readNametable(0x7FF, vram));
        mapper.writeNametable(0, (byte) 9, vram);
        assertEquals(0, vram[0]);
    }

    @Test
    @DisplayName("Irem G-101 swaps the first bank with the one before the last")
    void iremG101() throws IOException {
        load(32);
        write(0x8000, 5);
        write(0xA000, 6);
        write(0xB003, 9);
        assertPrg(5, 6, 30, 31);

        write(0x9000, 0b10);
        assertPrg(30, 6, 5, 31);
        assertChr(0, 1, 2, 9, 4, 5, 6, 7);
        assertEquals(VERTICAL, mapper.getMirroringMode());
    }

    @Test
    @DisplayName("Irem H3001 counts cycles down to zero and stops")
    void iremH3001() throws IOException {
        load(65);
        assertPrg(0, 1, 30, 31);
        write(0xC000, 7);
        write(0xB005, 40);
        write(0x9001, 0x80);
        write(0x9005, 0x01);
        write(0x9006, 0x02);
        write(0x9004, 0);
        write(0x9003, 0x80);

        assertPrg(0, 1, 7, 31);
        assertEquals(40, mapper.ppuRead(0x1400));
        assertEquals(HORIZONTAL, mapper.getMirroringMode());
        assertEquals(0x102, cyclesUntilIrq(1000));
        write(0x9003, 0x80);
        assertEquals(NEVER, cyclesUntilIrq(0x20000));
    }

    @Test
    @DisplayName("the Jaleco chip builds its banks and its counter from 4 bit pieces")
    void jaleco() throws IOException {
        load(18);
        write(0x8000, 0x5);
        write(0x8001, 0x1);
        write(0x9000, 0x7);
        write(0xA002, 0x3);
        write(0xA003, 0x2);
        write(0xD002, 0x9);
        write(0xF002, 3);

        assertPrg(0x15, 1, 7, 31);
        assertChr(0, 0x23, 2, 3, 4, 5, 6, 9);
        assertEquals(SINGLE_SCREEN_UPPER, mapper.getMirroringMode());

        write(0xE000, 0x4);
        write(0xE001, 0x1);
        write(0xF000, 0);
        write(0xF001, 1);
        assertEquals(0x15, cyclesUntilIrq(1000));
        write(0xF000, 0);
        write(0xF001, 0b1001);
        assertEquals(5, cyclesUntilIrq(1000));
    }

    @Test
    @DisplayName("the Taito TC0190 has its mirroring in the bank register, and the TC0690 a scanline counter")
    void taitoTc() throws IOException {
        load(33);
        write(0x8000, 0x45);
        write(0x8001, 6);
        write(0x8002, 4);
        write(0xA001, 50);
        write(0xC000, 1);
        assertPrg(5, 6, 30, 31);
        assertChr(8, 9, 2, 3, 4, 50, 6, 7);
        assertEquals(HORIZONTAL, mapper.getMirroringMode());

        load(48);
        write(0xC000, 5 ^ 0xFF);
        write(0xC001, 0);
        write(0xC002, 0);
        assertEquals(6, scanlinesUntilIrq(20, 4));
        write(0xC003, 0);
        assertFalse(mapper.irqPending());
    }

    @Test
    @DisplayName("the Taito X1-005 has registers and its own memory in the RAM area")
    void taitoX1005() throws IOException {
        load(80);
        write(0x7F10, 0x44);
        write(0x7EF8, 0xA3);
        write(0x7F10, 0x55);
        write(0x7EFA, 3);
        write(0x7EFD, 4);
        write(0x7EF0, 10);
        write(0x7EF5, 20);
        write(0x7EF6, 1);

        assertPrg(3, 4, 30, 31);
        assertChr(10, 11, 2, 3, 4, 5, 6, 20);
        assertEquals(0x55, mapper.cpuRead(0x7F10));
        assertEquals(0x55, mapper.cpuRead(0x7F90));
        assertEquals(128, mapper.saveMemory().length);
        assertEquals(VERTICAL, mapper.getMirroringMode());
    }

    @Test
    @DisplayName("in mapper 207 the pattern banks choose the nametables")
    void taitoNametables() throws IOException {
        load(207);
        write(0x7EF0, 0x80 | 10);

        assertChr(10, 11, 2, 3, 4, 5, 6, 7);
        assertEquals(1, mapper.nametableBank(0));
        assertEquals(1, mapper.nametableBank(1));
        assertEquals(0, mapper.nametableBank(2));
    }

    @Test
    @DisplayName("the Taito X1-017 opens each part of its RAM with a different value")
    void taitoX1017() throws IOException {
        load(82);
        write(0x7EF7, 0xCA);
        write(0x6000, 0x11);
        write(0x6800, 0x22);
        write(0x7EFA, 3 << 2);
        write(0x7EF0, 10);
        write(0x7EF2, 20);

        assertEquals(0x11, mapper.cpuRead(0x6000));
        assertEquals(0x68, mapper.cpuRead(0x6800));
        assertPrg(3, 1, 30, 31);
        assertChr(10, 11, 0, 1, 20, 0, 0, 0);
        write(0x7EF6, 0b10);
        assertChr(20, 0, 0, 0, 10, 11, 0, 1);
    }

    @Test
    @DisplayName("RAMBO-1 has a third program bank and can split its large pattern banks")
    void rambo1Banks() throws IOException {
        load(64);
        int[] banks = {10, 12, 20, 21, 22, 23, 1, 2, 30, 32};
        for (int register = 0; register < banks.length; register++) {
            write(0x8000, register);
            write(0x8001, banks[register]);
        }
        write(0x8000, 0x0F);
        write(0x8001, 3);
        assertPrg(1, 2, 3, 31);
        assertChr(10, 11, 12, 13, 20, 21, 22, 23);

        write(0x8000, 0xE0);
        assertPrg(3, 1, 2, 31);
        assertChr(20, 21, 22, 23, 10, 30, 12, 32);
    }

    @Test
    @DisplayName("RAMBO-1 counts scanlines, or groups of 4 cycles")
    void rambo1Counter() throws IOException {
        load(64);
        write(0xC000, 5);
        write(0xC001, 0);
        write(0xE001, 0);
        assertEquals(7, scanlinesUntilIrq(20, 3));

        write(0xE000, 0);
        assertFalse(mapper.irqPending());
        write(0xC001, 1);
        write(0xE001, 0);
        assertEquals(7 * 4 + 1, cyclesUntilIrq(100));
        assertTrue(mapper.irqPending());
    }
}
