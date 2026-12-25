package dev.omatheusmesmo.selfmat.nes.emulator.core.ppu;

import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.Cartridge;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.NRomMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PpuTest {

    private static final int DOTS_PER_SCANLINE = 341;
    private static final int SCANLINES_PER_FRAME = 262;
    private static final int DOTS_PER_FRAME = DOTS_PER_SCANLINE * SCANLINES_PER_FRAME;

    private static Ppu newPpu() {
        return new Ppu(new PpuBus(new Cartridge(null, null, null, null, new NRomMapper(0, 0x4000, 0, false))));
    }

    private static void clock(Ppu ppu, int times) {
        for (int i = 0; i < times; i++) {
            ppu.clock();
        }
    }

    @Test
    @DisplayName("a new PPU starts at scanline 0, dot 0 of frame 0")
    void startsAtOrigin() {
        Ppu ppu = newPpu();

        assertEquals(0, ppu.scanline());
        assertEquals(0, ppu.dot());
        assertEquals(0, ppu.frameCount());
    }

    @Test
    @DisplayName("each clock advances one dot until the scanline is full")
    void dotAdvancesWithinScanline() {
        Ppu ppu = newPpu();

        clock(ppu, DOTS_PER_SCANLINE - 1);

        assertEquals(0, ppu.scanline());
        assertEquals(DOTS_PER_SCANLINE - 1, ppu.dot());
    }

    @Test
    @DisplayName("341 dots finish a scanline and wrap the dot counter to 0")
    void scanlineWraps() {
        Ppu ppu = newPpu();

        clock(ppu, DOTS_PER_SCANLINE);

        assertEquals(1, ppu.scanline());
        assertEquals(0, ppu.dot());
    }

    @Test
    @DisplayName("262 scanlines (89,342 dots) finish a frame and wrap the scanline counter to 0")
    void frameWraps() {
        Ppu ppu = newPpu();

        clock(ppu, DOTS_PER_FRAME - 1);

        assertEquals(SCANLINES_PER_FRAME - 1, ppu.scanline());
        assertEquals(DOTS_PER_SCANLINE - 1, ppu.dot());
        assertEquals(0, ppu.frameCount());

        ppu.clock();

        assertEquals(0, ppu.scanline());
        assertEquals(0, ppu.dot());
        assertEquals(1, ppu.frameCount());
    }

    @Test
    @DisplayName("reset returns the PPU to scanline 0, dot 0 of frame 0")
    void resetRestartsTiming() {
        Ppu ppu = newPpu();
        clock(ppu, DOTS_PER_FRAME + 500);

        ppu.reset();

        assertEquals(0, ppu.scanline());
        assertEquals(0, ppu.dot());
        assertEquals(0, ppu.frameCount());
    }

    @Test
    @DisplayName("a write-only register returns the last value that went through any of them, until it fades")
    void registerLinesHoldTheirValue() {
        Ppu ppu = newPpu();

        ppu.writeRegister(2, (byte) 0x5A);
        assertEquals(0x5A, ppu.readRegister(0));

        clock(ppu, 2 * 60 * DOTS_PER_FRAME);
        assertEquals(0, ppu.readRegister(0));
    }

    @Test
    @DisplayName("reading the status only refreshes its three bits")
    void statusDrivesThreeBits() {
        Ppu ppu = newPpu();
        ppu.writeRegister(2, (byte) 0xFF);

        assertEquals(0x1F, ppu.readRegister(2));
        assertEquals(0x1F, ppu.readRegister(0));
    }
}
