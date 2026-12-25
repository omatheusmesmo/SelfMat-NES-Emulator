package dev.omatheusmesmo.selfmat.nes.emulator.core.cpu;

import dev.omatheusmesmo.selfmat.nes.emulator.core.memory.Bus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static dev.omatheusmesmo.selfmat.nes.emulator.core.cpu.CpuConstants.RESET_VECTOR_LOW;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The 6502 uses the bus in every cycle, even when it has nothing to ask for. Games can see it, because some registers
 * change when they are read.
 */
class CpuBusAccessTest {

    private static final int PROGRAM = 0x0600;

    private final List<String> accesses = new ArrayList<>();
    private Bus bus;
    private CPU cpu;

    @Test
    @DisplayName("an index that crosses a page makes the CPU read from the wrong page first")
    void readsWrongPage() {
        load(0xBD, 0xF0, 0x02);
        cpu.indexX = 0x20;

        assertEquals(List.of("R0600", "R0601", "R0602", "R0210", "R0310"), run());
    }

    @Test
    @DisplayName("a store with an index always reads first, because it cannot take a wrong write back")
    void storeReadsFirst() {
        load(0x9D, 0x00, 0x02);
        cpu.indexX = 0x05;
        cpu.accumulator = 0x77;

        assertEquals(List.of("R0600", "R0601", "R0602", "R0205", "W0205=77"), run());
    }

    @Test
    @DisplayName("an instruction that changes memory writes the old value before the new one")
    void writesTwice() {
        load(0xEE, 0x00, 0x02);
        bus.write(0x0200, (byte) 0x41);
        accesses.clear();

        assertEquals(List.of("R0600", "R0601", "R0602", "R0200", "W0200=41", "W0200=42"), run());
    }

    @Test
    @DisplayName("JSR reads the high byte of its target after the return address is on the stack")
    void jsrReadsTargetLast() {
        load(0x20, 0x34, 0x02);

        assertEquals(List.of("R0600", "R0601", "R01FD", "W01FD=06", "W01FC=02", "R0602"), run());
        assertEquals(0x0234, cpu.programCounter);
    }

    @Test
    @DisplayName("a taken branch reads the next instruction, and also the wrong page when it leaves the page")
    void branchReadsAhead() {
        load(0xD0, 0x80);

        assertEquals(List.of("R0600", "R0601", "R0602", "R0682"), run());
        assertEquals(0x0582, cpu.programCounter);
    }

    @Test
    @DisplayName("the NOP instructions with an operand read it from memory")
    void nopReadsItsOperand() {
        load(0x0C, 0x34, 0x02);

        assertEquals(List.of("R0600", "R0601", "R0602", "R0234"), run());
    }

    @Test
    @DisplayName("while a sample is fetched, the CPU repeats its read")
    void sampleRepeatsRead() {
        load(0xEE, 0x00, 0x02);
        startSample();
        accesses.clear();
        cpu.clock();

        do {
            clock();
        } while (cpu.programCounter == PROGRAM || !cpu.isBetweenInstructions());

        assertEquals(List.of("R0600", "R0600", "R0600", "R0601", "R0602", "R0200", "W0200=00", "W0200=01"), accesses,
                "two cycles to stop, the fetch, which is not the CPU's, and the read again");
    }

    private void startSample() {
        bus.write(0x4013, (byte) 0);
        bus.write(0x4015, (byte) 0x10);
        while (!bus.apu().wantsSample()) {
            bus.clock(0);
        }
    }

    private void load(int... program) {
        FlatCartridge cartridge = new FlatCartridge();
        cartridge.setVector(RESET_VECTOR_LOW, PROGRAM);
        bus = new Bus(cartridge) {
            @Override
            public byte read(int address) {
                accesses.add(String.format("R%04X", address));
                return super.read(address);
            }

            @Override
            public void write(int address, byte data) {
                accesses.add(String.format("W%04X=%02X", address, data & 0xFF));
                super.write(address, data);
            }
        };
        for (int i = 0; i < program.length; i++) {
            bus.write(PROGRAM + i, (byte) program[i]);
        }
        cpu = new CPU(bus);
        accesses.clear();
    }

    private void clock() {
        bus.clock(0);
        cpu.clock();
    }

    private List<String> run() {
        do {
            clock();
        } while (!cpu.isBetweenInstructions());
        return accesses;
    }
}
