package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers;

import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.InesImage;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

/**
 * Drives a board without a console. PRG bytes hold their 8 KB bank number and CHR bytes their 1 KB bank number, in
 * cartridges of 256 KB of program and 128 KB of patterns.
 */
abstract class BoardTest {

    private static final int PRG_UNITS = 16;
    private static final int CHR_UNITS = 16;
    protected static final int NEVER = -1;
    private static final int DOTS_PER_SCANLINE = 341;

    @TempDir
    Path directory;

    protected Mapper mapper;
    private long dot;

    protected void load(int number) throws IOException {
        load(number, CHR_UNITS);
    }

    protected void load(int number, int chrUnits) throws IOException {
        load(number, PRG_UNITS, chrUnits);
    }

    protected void load(int number, int prgUnits, int chrUnits) throws IOException {
        mapper = InesImage.load(directory, prgUnits, chrUnits, (number & 0x0F) << 4, number & 0xF0).getMapper();
    }

    protected void write(int address, int... values) {
        for (int value : values) {
            mapper.cpuWrite(address, (byte) value);
        }
    }

    protected void assertPrg(int... banks) {
        int[] shown = new int[4];
        for (int window = 0; window < shown.length; window++) {
            shown[window] = mapper.cpuRead(0x8000 + window * 0x2000);
        }
        assertArrayEquals(banks, shown);
    }

    protected void assertChr(int... banks) {
        int[] shown = new int[8];
        for (int window = 0; window < shown.length; window++) {
            shown[window] = mapper.ppuRead(window * 0x400);
        }
        assertArrayEquals(banks, shown);
    }

    /** @return How many CPU cycles pass until the interrupt. */
    protected int cyclesUntilIrq(int limit) {
        for (int cycle = 1; cycle <= limit; cycle++) {
            mapper.clock();
            if (mapper.irqPending()) {
                return cycle;
            }
        }
        return NEVER;
    }

    /** Does what the PPU does in a scanline: reads the background from one table and then the sprites from the other. */
    protected void scanline() {
        mapper.onPpuAddress(0x0000, dot);
        mapper.onPpuAddress(0x1000, dot + 260);
        dot += DOTS_PER_SCANLINE;
    }

    protected int scanlinesUntilIrq(int limit, int cyclesAfterEach) {
        for (int line = 1; line <= limit; line++) {
            scanline();
            if (cyclesUntilIrq(cyclesAfterEach) != NEVER) {
                return line;
            }
        }
        return NEVER;
    }
}
