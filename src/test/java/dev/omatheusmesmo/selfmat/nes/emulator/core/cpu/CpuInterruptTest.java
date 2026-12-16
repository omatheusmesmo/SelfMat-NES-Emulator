package dev.omatheusmesmo.selfmat.nes.emulator.core.cpu;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static dev.omatheusmesmo.selfmat.nes.emulator.core.cpu.CpuConstants.*;
import static org.junit.jupiter.api.Assertions.*;

class CpuInterruptTest {

    private static final int LDA_IMM = 0xA9;
    private static final int RTI = 0x40;
    private static final int HANDLER = 0x0700;
    private static final int INTERRUPT_CYCLES = 7;

    @Test
    @DisplayName("NMI pushes the current PC and status with B clear, sets I, and jumps through $FFFA")
    void nmiEntrySequence() {
        CpuHarness h = CpuHarness.program(LDA_IMM, 0x42).nmiVector(HANDLER);
        h.cpu.statusRegister = CARRY_FLAG | UNUSED_FLAG;

        h.cpu.requestNmi();
        int cycles = h.step();

        assertEquals(INTERRUPT_CYCLES, cycles);
        assertEquals(HANDLER, h.cpu.programCounter);
        assertEquals(0x00, h.cpu.accumulator);
        assertTrue(h.cpu.isFlagSet(INTERRUPT_DISABLE));
        assertEquals(0x06, h.peek(STACK_PAGE_START + INITIAL_STACK_POINTER));
        assertEquals(0x00, h.peek(STACK_PAGE_START + INITIAL_STACK_POINTER - 1));
        assertEquals(CARRY_FLAG | UNUSED_FLAG, h.peek(STACK_PAGE_START + INITIAL_STACK_POINTER - 2));
    }

    @Test
    @DisplayName("NMI cannot be masked by the Interrupt Disable flag")
    void nmiIgnoresInterruptDisable() {
        CpuHarness h = CpuHarness.program(LDA_IMM, 0x42).nmiVector(HANDLER);
        h.cpu.setFlag(INTERRUPT_DISABLE, true);

        h.cpu.requestNmi();
        h.step();

        assertEquals(HANDLER, h.cpu.programCounter);
    }

    @Test
    @DisplayName("one NMI request is serviced exactly once")
    void nmiIsEdgeTriggered() {
        CpuHarness h = CpuHarness.program(LDA_IMM, 0x42).nmiVector(HANDLER);
        h.load(HANDLER, LDA_IMM, 0x07);

        h.cpu.requestNmi();
        h.step();
        h.step();

        assertEquals(0x07, h.cpu.accumulator);
        assertEquals(HANDLER + 2, h.cpu.programCounter);
    }

    @Test
    @DisplayName("RTI after NMI resumes the interrupted instruction with the original flags")
    void rtiResumesInterruptedProgram() {
        CpuHarness h = CpuHarness.program(LDA_IMM, 0x42).nmiVector(HANDLER);
        h.load(HANDLER, RTI);
        h.cpu.statusRegister = CARRY_FLAG | UNUSED_FLAG;

        h.cpu.requestNmi();
        h.step();
        h.step();

        assertEquals(0x0600, h.cpu.programCounter);
        assertEquals(CARRY_FLAG | UNUSED_FLAG, h.cpu.statusRegister);
        assertEquals(INITIAL_STACK_POINTER, h.cpu.stackPointer);

        h.step();

        assertEquals(0x42, h.cpu.accumulator);
    }

    @Test
    @DisplayName("an NMI requested mid-instruction waits until the instruction has finished its cycles")
    void nmiWaitsForInstructionBoundary() {
        CpuHarness h = CpuHarness.program(LDA_IMM, 0x42).nmiVector(HANDLER);

        h.cpu.clock();
        h.cpu.requestNmi();
        h.cpu.clock();

        assertEquals(0x0602, h.cpu.programCounter);
        assertEquals(0x42, h.cpu.accumulator);

        h.cpu.clock();

        assertEquals(HANDLER, h.cpu.programCounter);
    }
}
