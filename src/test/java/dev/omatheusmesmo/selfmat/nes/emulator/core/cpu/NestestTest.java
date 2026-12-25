package dev.omatheusmesmo.selfmat.nes.emulator.core.cpu;

import dev.omatheusmesmo.selfmat.nes.emulator.core.memory.Bus;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.ICartridge;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.RomLoader;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * Runs Kevin Horton's nestest ROM in automation mode and compares the CPU state before every
 * instruction against the reference nestest.log, line by line.
 * The log covers the official opcodes first and the unofficial ones from line 5004 on.
 * The PPU column is ignored because the test runs the CPU without the rest of the console.
 */
class NestestTest {

    private static final String ROM_RESOURCE = "/nestest/nestest.nes";
    private static final String LOG_RESOURCE = "/nestest/nestest.log";
    private static final int AUTOMATION_START_ADDRESS = 0xC000;
    private static final int CYCLES_AFTER_RESET = 7;
    private static final int RESULT_BYTE_OFFICIAL = 0x0002;
    private static final int RESULT_BYTE_UNOFFICIAL = 0x0003;

    private static final Pattern LOG_LINE = Pattern.compile(
            "^([0-9A-F]{4}) .* A:([0-9A-F]{2}) X:([0-9A-F]{2}) Y:([0-9A-F]{2}) P:([0-9A-F]{2}) SP:([0-9A-F]{2}) PPU:.* CYC:(\\d+)$");

    @Test
    @DisplayName("CPU matches every line of nestest.log and reports no failure in $02 and $03")
    void cpuMatchesReferenceTrace() throws IOException, URISyntaxException {
        List<String> reference = Files.readAllLines(resourcePath(LOG_RESOURCE));
        ICartridge cartridge = new RomLoader().loadRom(resourcePath(ROM_RESOURCE).toString());
        Bus bus = new Bus(cartridge);
        CPU cpu = new CPU(bus);
        cpu.jumpTo(AUTOMATION_START_ADDRESS);
        long cycles = CYCLES_AFTER_RESET;

        for (int line = 0; line < reference.size(); line++) {
            String expected = expectedState(reference.get(line));
            String actual = actualState(cpu, cycles);
            if (!expected.equals(actual)) {
                fail(divergenceMessage(reference, line, expected, actual));
            }
            do {
                cpu.clock();
                cycles++;
            } while (!cpu.isBetweenInstructions());
        }

        assertEquals(0x00, bus.read(RESULT_BYTE_OFFICIAL) & 0xFF,
                "nestest reported a failing test code in byte $02 (see nestest.txt for the code table)");
        assertEquals(0x00, bus.read(RESULT_BYTE_UNOFFICIAL) & 0xFF,
                "nestest reported a failing test code in byte $03 (see nestest.txt for the code table)");
    }

    private static String expectedState(String logLine) {
        Matcher m = LOG_LINE.matcher(logLine);
        if (!m.matches()) {
            throw new IllegalStateException("Unparseable nestest.log line: " + logLine);
        }
        return String.format("%s A:%s X:%s Y:%s P:%s SP:%s CYC:%s",
                m.group(1), m.group(2), m.group(3), m.group(4), m.group(5), m.group(6), m.group(7));
    }

    private static String actualState(CPU cpu, long cycles) {
        return String.format("%04X A:%02X X:%02X Y:%02X P:%02X SP:%02X CYC:%d",
                cpu.programCounter, cpu.accumulator, cpu.indexX, cpu.indexY,
                cpu.statusRegister, cpu.stackPointer, cycles);
    }

    private static String divergenceMessage(List<String> reference, int line, String expected, String actual) {
        String previous = line > 0 ? reference.get(line - 1) : "(first line)";
        return String.format(
                "CPU diverged from nestest.log at line %d%n  expected: %s%n  actual:   %s%n"
                        + "  previous log line (probably the culprit): %s%n  this log line: %s",
                line + 1, expected, actual, previous, reference.get(line));
    }

    private Path resourcePath(String resource) throws URISyntaxException {
        return Paths.get(getClass().getResource(resource).toURI());
    }
}
