package dev.omatheusmesmo.selfmat.nes.emulator.core.debug;

import dev.omatheusmesmo.selfmat.nes.emulator.core.Nes;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.InesImage;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.RomLoader;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DebuggerTest {

    private static final int BYTES_COLUMN = 6;
    private static final int TEXT_COLUMN = 16;
    private static final int REGISTERS_COLUMN = 48;
    private static final int RESET = 0x8000;
    private static final int SUBROUTINE = 0x8020;
    private static final int INNER = 0x8030;

    @TempDir
    Path directory;

    private Nes nes;
    private Debugger debugger;

    /**
     * <pre>
     * 8000 LDX #$01        8020 PHA            8030 INC $0810 (a mirror of $0010)
     * 8002 JSR $8020       8021 JSR $8030      8033 RTS
     * 8005 LDA $0F,X       8024 PLA
     * 8007 STA $0200       8025 RTS
     * 800A JMP $800A
     * </pre>
     */
    @BeforeEach
    void loadProgram() throws Exception {
        byte[] rom = InesImage.build(1, 1, 0, 0);
        put(rom, RESET, 0xA2, 0x01, 0x20, 0x20, 0x80, 0xB5, 0x0F, 0x8D, 0x00, 0x02, 0x4C, 0x0A, 0x80);
        put(rom, SUBROUTINE, 0x48, 0x20, 0x30, 0x80, 0x68, 0x60);
        put(rom, INNER, 0xEE, 0x10, 0x08, 0x60);
        put(rom, 0xBFFC, 0x00, 0x80);
        Path file = Files.write(directory.resolve("program.nes"), rom);
        nes = new Nes(new RomLoader().loadRom(file.toString()));
        debugger = new Debugger(nes);
    }

    private static void put(byte[] rom, int address, int... bytes) {
        for (int i = 0; i < bytes.length; i++) {
            rom[16 + address - RESET + i] = (byte) bytes[i];
        }
    }

    private int programCounter() {
        return nes.cpu().registers().programCounter();
    }

    @Test
    @DisplayName("the disassembly is the one of another emulator, for every instruction of nestest")
    void matchesNestestLog() throws Exception {
        Path folder = Path.of(getClass().getResource("/nestest").toURI());
        Nes test = new Nes(new RomLoader().loadRom(folder.resolve("nestest.nes").toString()));
        Disassembler disassembler = new Disassembler(test.bus()::peek);
        List<String> log = Files.readAllLines(folder.resolve("nestest.log")).stream()
                .filter(line -> Integer.parseInt(line.substring(0, 4), 16) >= RESET).toList();
        assertTrue(log.size() > 8000);
        for (String line : log) {
            String text = line.substring(TEXT_COLUMN, REGISTERS_COLUMN).split(" [=@] ")[0].strip();
            Disassembler.Line ours = disassembler.at(Integer.parseInt(line.substring(0, 4), 16));
            assertEquals(line.substring(BYTES_COLUMN, TEXT_COLUMN - 1).strip() + "|" + text, ours.bytes() + "|" + ours.text());
        }
    }

    @Test
    @DisplayName("the lines before an instruction lead exactly to it")
    void listsAround() {
        Disassembler disassembler = new Disassembler(nes.bus()::peek);

        List<Disassembler.Line> lines = disassembler.around(0x8007, 2, 4);

        assertEquals(List.of("JSR $8020", "LDA $0F,X", "STA $0200", "JMP $800A"), lines.stream().map(Disassembler.Line::text).toList());
        assertEquals("???", new Disassembler(address -> -1).at(0x2000).text());
    }

    @Test
    @DisplayName("steps go into a subroutine, over it and out of it")
    void steps() {
        debugger.step();
        debugger.step();
        assertEquals(SUBROUTINE, programCounter());
        debugger.step();
        debugger.stepOver();
        assertEquals(0x8024, programCounter());
        debugger.stepOut();
        assertEquals(0x8005, programCounter());
        assertEquals(1, nes.bus().peek(0x0010));
        assertEquals(0x10, debugger.target().orElseThrow());
    }

    @Test
    @DisplayName("stepping out from inside a nested call stops in the caller")
    void stepsOutOfNested() {
        debugger.toggle(new Breakpoint(Breakpoint.Kind.EXECUTE, INNER));
        assertFalse(debugger.runFrame());
        debugger.stepOut();
        assertEquals(0x8024, programCounter());
    }

    @Test
    @DisplayName("the game stops before an instruction runs, reads or writes the chosen address, and can go on")
    void stopsAtBreakpoints() {
        Breakpoint execute = new Breakpoint(Breakpoint.Kind.EXECUTE, 0x8024);
        Breakpoint read = new Breakpoint(Breakpoint.Kind.READ, 0x0010);
        Breakpoint write = new Breakpoint(Breakpoint.Kind.WRITE, 0x0200);
        debugger.toggle(execute);
        debugger.toggle(read);
        debugger.toggle(write);

        assertStop(read, INNER);
        assertEquals(0, nes.bus().peek(0x0010));
        assertStop(execute, 0x8024);
        assertStop(read, 0x8005);
        assertStop(write, 0x8007);
        assertEquals(0, nes.bus().peek(0x0200));
        assertTrue(debugger.runFrame());
        assertEquals(Optional.empty(), debugger.reached());
        assertEquals(1, nes.bus().peek(0x0200));

        debugger.toggle(read);
        assertFalse(debugger.breakpoints().contains(read));
    }

    private void assertStop(Breakpoint breakpoint, int address) {
        assertFalse(debugger.runFrame());
        assertEquals(Optional.of(breakpoint), debugger.reached());
        assertEquals(address, programCounter());
    }

    @Test
    @DisplayName("looking at the whole memory changes nothing, with any board")
    void peeksWithoutEffects() throws Exception {
        for (int mapper : new int[] {0, 1, 4, 5, 16, 19, 80, 85}) {
            Nes console = new Nes(InesImage.load(directory, 8, 4, (mapper & 0x0F) << 4, mapper & 0xF0));
            byte[] before = console.saveState();
            for (int address = 0; address < 0x10000; address++) {
                console.bus().peek(address);
            }
            assertArrayEquals(before, console.saveState(), "mapper " + mapper);
        }
        assertEquals(-1, nes.bus().peek(0x2002));
    }
}
