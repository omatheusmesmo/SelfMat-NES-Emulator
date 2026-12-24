package dev.omatheusmesmo.selfmat.nes.emulator.core;

import dev.omatheusmesmo.selfmat.nes.emulator.core.input.Button;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.ICartridge;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.RomLoader;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Paths;

import static org.junit.jupiter.api.Assertions.assertEquals;

class NesTest {

    private static final String ROM_RESOURCE = "/nestest/nestest.nes";
    private static final int PPU_DOTS_PER_CPU_CYCLE = 3;
    private static final int DOTS_PER_FRAME = 341 * 262;
    private static final int FRAMES_FOR_WHOLE_CPU_CYCLES = 3;
    private static final long CPU_CYCLES_IN_THREE_FRAMES = 89_342;

    private Nes nes;

    @BeforeEach
    void loadConsole() throws IOException, URISyntaxException {
        String path = Paths.get(getClass().getResource(ROM_RESOURCE).toURI()).toString();
        ICartridge cartridge = new RomLoader().loadRom(path);
        nes = new Nes(cartridge);
    }

    @Test
    @DisplayName("the CPU runs once for every three PPU dots")
    void cpuRunsAtOneThirdOfPpuRate() {
        int cpuCycles = 1000;

        for (int i = 0; i < cpuCycles * PPU_DOTS_PER_CPU_CYCLE; i++) {
            nes.clock();
        }

        assertEquals(cpuCycles, nes.cpuCycles());
    }

    @Test
    @DisplayName("the CPU clocks on the first dot and then on every third dot")
    void cpuClocksOnFirstDot() {
        nes.clock();
        assertEquals(1, nes.cpuCycles());

        nes.clock();
        nes.clock();
        assertEquals(1, nes.cpuCycles());

        nes.clock();
        assertEquals(2, nes.cpuCycles());
    }

    @Test
    @DisplayName("runFrame stops exactly when the PPU completes a frame")
    void runFrameCompletesOneFrame() {
        nes.runFrame();

        assertEquals(1, nes.ppu().frameCount());
        assertEquals(0, nes.ppu().scanline());
        assertEquals(0, nes.ppu().dot());
        assertEquals(DOTS_PER_FRAME, nes.masterClock());
    }

    @Test
    @DisplayName("three frames are exactly 89,342 CPU cycles, because 3 x 89,342 dots divides evenly by 3")
    void threeFramesAreWholeCpuCycles() {
        for (int i = 0; i < FRAMES_FOR_WHOLE_CPU_CYCLES; i++) {
            nes.runFrame();
        }

        assertEquals(CPU_CYCLES_IN_THREE_FRAMES, nes.cpuCycles());
    }

    @Test
    @DisplayName("nestest draws its menu, reacts to Start and reports every official opcode as correct")
    void nestestRunsFromItsMenu() {
        runFrames(20);
        assertEquals("Run all tests", nametableText(4, 7, 13));

        nes.controller1().setPressed(Button.START, true);
        runFrames(5);
        nes.controller1().setPressed(Button.START, false);
        runFrames(120);

        for (int row = 4; row <= 17; row++) {
            assertEquals("OK", nametableText(row, 4, 2), "menu row " + row);
        }
    }

    private void runFrames(int count) {
        for (int i = 0; i < count; i++) {
            nes.runFrame();
        }
    }

    private String nametableText(int row, int column, int length) {
        int address = 0x2000 + row * 32 + column;
        nes.bus().read(0x2002);
        nes.bus().write(0x2006, (byte) (address >> 8));
        nes.bus().write(0x2006, (byte) address);
        nes.bus().read(0x2007);
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < length; i++) {
            text.append((char) nes.bus().read(0x2007));
        }
        return text.toString();
    }

    @Test
    @DisplayName("reset restarts the clocks and the CPU cycle count")
    void resetRestartsEverything() {
        nes.runFrame();

        nes.reset();

        assertEquals(0, nes.masterClock());
        assertEquals(0, nes.cpuCycles());
        assertEquals(0, nes.ppu().frameCount());
    }
}
