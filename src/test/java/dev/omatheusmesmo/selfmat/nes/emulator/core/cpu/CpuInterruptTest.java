package dev.omatheusmesmo.selfmat.nes.emulator.core.cpu;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static dev.omatheusmesmo.selfmat.nes.emulator.core.cpu.CpuConstants.*;
import static org.junit.jupiter.api.Assertions.*;

class CpuInterruptTest {

    private static final int CLI = 0x58;
    private static final int STA_ABS = 0x8D;
    private static final int BRK = 0x00;
    private static final int LDA_IMM = 0xA9;
    private static final int NOP = 0xEA;
    private static final int RTI = 0x40;
    private static final int HANDLER = 0x0700;
    private static final int INTERRUPT_CYCLES = 7;

    @Test
    @DisplayName("NMI pushes the current PC and status with B clear, sets I, and jumps through $FFFA")
    void nmiEntrySequence() {
        CpuHarness h = afterNop(LDA_IMM, 0x42).nmiVector(HANDLER);
        h.cpu.statusRegister = CARRY_FLAG | UNUSED_FLAG;

        h.cpu.requestNmi();
        h.step();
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
        CpuHarness h = afterNop(LDA_IMM, 0x42).nmiVector(HANDLER);
        h.cpu.setFlag(INTERRUPT_DISABLE, true);

        h.cpu.requestNmi();
        h.step();
        h.step();

        assertEquals(HANDLER, h.cpu.programCounter);
    }

    @Test
    @DisplayName("one NMI request is serviced exactly once")
    void nmiIsEdgeTriggered() {
        CpuHarness h = afterNop(LDA_IMM, 0x42).nmiVector(HANDLER);
        h.load(HANDLER, LDA_IMM, 0x07);

        h.cpu.requestNmi();
        h.step();
        h.step();
        h.step();

        assertEquals(0x07, h.cpu.accumulator);
        assertEquals(HANDLER + 2, h.cpu.programCounter);
    }

    @Test
    @DisplayName("RTI after NMI resumes the interrupted instruction with the original flags")
    void rtiResumesInterruptedProgram() {
        CpuHarness h = afterNop(LDA_IMM, 0x42).nmiVector(HANDLER);
        h.load(HANDLER, RTI);
        h.cpu.statusRegister = CARRY_FLAG | UNUSED_FLAG;

        h.cpu.requestNmi();
        h.step();
        h.step();
        h.step();

        assertEquals(0x0600, h.cpu.programCounter);
        assertEquals(CARRY_FLAG | UNUSED_FLAG, h.cpu.statusRegister);
        assertEquals(INITIAL_STACK_POINTER, h.cpu.stackPointer);

        h.step();

        assertEquals(0x42, h.cpu.accumulator);
    }

    @Test
    @DisplayName("reset discards a pending NMI and an in-progress instruction")
    void resetClearsPendingState() {
        CpuHarness h = CpuHarness.program(LDA_IMM, 0x42).nmiVector(HANDLER);

        h.cpu.clock();
        h.cpu.requestNmi();
        h.cpu.reset();
        h.cpu.clock();
        h.cpu.clock();

        assertEquals(0x0602, h.cpu.programCounter);
        assertEquals(0x42, h.cpu.accumulator);
        assertEquals(INITIAL_STACK_POINTER - BYTES_PUSHED_BY_INTERRUPT, h.cpu.stackPointer);
    }

    @Test
    @DisplayName("IRQ is ignored while the Interrupt Disable flag is set")
    void irqMaskedByInterruptDisable() {
        CpuHarness h = afterNop(LDA_IMM, 0x42).interruptVector(HANDLER);
        h.cpu.setFlag(INTERRUPT_DISABLE, true);

        h.cpu.setIrqLine(true);
        h.step();
        h.step();

        assertEquals(0x0602, h.cpu.programCounter);
        assertEquals(0x42, h.cpu.accumulator);
    }

    @Test
    @DisplayName("IRQ pushes PC and status with B clear, sets I, and jumps through $FFFE in 7 cycles")
    void irqEntrySequence() {
        CpuHarness h = afterNop(LDA_IMM, 0x42).interruptVector(HANDLER);
        h.cpu.statusRegister = UNUSED_FLAG;

        h.cpu.setIrqLine(true);
        h.step();
        int cycles = h.step();

        assertEquals(INTERRUPT_CYCLES, cycles);
        assertEquals(HANDLER, h.cpu.programCounter);
        assertTrue(h.cpu.isFlagSet(INTERRUPT_DISABLE));
        assertEquals(0x06, h.peek(STACK_PAGE_START + INITIAL_STACK_POINTER));
        assertEquals(0x00, h.peek(STACK_PAGE_START + INITIAL_STACK_POINTER - 1));
        assertEquals(UNUSED_FLAG, h.peek(STACK_PAGE_START + INITIAL_STACK_POINTER - 2));
    }

    @Test
    @DisplayName("BRK and IRQ share a vector but only BRK pushes the B flag")
    void breakFlagDistinguishesBrkFromIrq() {
        CpuHarness brk = CpuHarness.program(0x00, 0xEA).interruptVector(HANDLER);
        brk.cpu.setFlag(INTERRUPT_DISABLE, false);
        brk.step();

        CpuHarness irq = afterNop(LDA_IMM, 0x42).interruptVector(HANDLER);
        irq.cpu.setFlag(INTERRUPT_DISABLE, false);
        irq.cpu.setIrqLine(true);
        irq.step();
        irq.step();

        int statusSlot = STACK_PAGE_START + INITIAL_STACK_POINTER - 2;
        assertEquals(BREAK_COMMAND, brk.peek(statusSlot) & BREAK_COMMAND);
        assertEquals(0, irq.peek(statusSlot) & BREAK_COMMAND);
    }

    @Test
    @DisplayName("IRQ is level-triggered: it fires again after RTI while the line is held, and stops once released")
    void irqIsLevelTriggered() {
        CpuHarness h = afterNop(LDA_IMM, 0x42).interruptVector(HANDLER);
        h.load(HANDLER, RTI);
        h.cpu.setFlag(INTERRUPT_DISABLE, false);

        h.cpu.setIrqLine(true);
        h.step();
        h.step();
        assertEquals(HANDLER, h.cpu.programCounter);

        h.step();
        assertEquals(0x0600, h.cpu.programCounter);

        h.step();
        assertEquals(HANDLER, h.cpu.programCounter);

        h.cpu.setIrqLine(false);
        h.step();
        h.step();
        assertEquals(0x0602, h.cpu.programCounter);
        assertEquals(0x42, h.cpu.accumulator);
    }

    @Test
    @DisplayName("NMI takes priority over IRQ when both are pending")
    void nmiBeatsIrq() {
        CpuHarness h = afterNop(LDA_IMM, 0x42).nmiVector(0x0800).interruptVector(HANDLER);
        h.cpu.setFlag(INTERRUPT_DISABLE, false);

        h.cpu.setIrqLine(true);
        h.cpu.requestNmi();
        h.step();
        h.step();

        assertEquals(0x0800, h.cpu.programCounter);
    }

    @Test
    @DisplayName("an NMI requested mid-instruction waits until the instruction has finished its cycles")
    void nmiWaitsForInstructionBoundary() {
        CpuHarness h = CpuHarness.program(LDA_IMM, 0x42).nmiVector(HANDLER);

        h.cpu.clock();
        assertEquals(0x00, h.cpu.accumulator, "the instruction takes effect on its last cycle");
        h.cpu.requestNmi();
        h.cpu.clock();

        assertEquals(0x0602, h.cpu.programCounter);
        assertEquals(0x42, h.cpu.accumulator);

        clock(h, INTERRUPT_CYCLES - 1);
        assertEquals(0x0602, h.cpu.programCounter);
        h.cpu.clock();
        assertEquals(HANDLER, h.cpu.programCounter);
    }

    @Test
    @DisplayName("CLI lets one more instruction run before a waiting IRQ is taken")
    void cliDelaysIrqByOneInstruction() {
        CpuHarness h = CpuHarness.program(CLI, LDA_IMM, 0x42, LDA_IMM, 0x99).interruptVector(HANDLER);
        h.cpu.setIrqLine(true);

        clock(h, 2 + 2);
        assertEquals(0x42, h.cpu.accumulator);
        clock(h, INTERRUPT_CYCLES);

        assertEquals(HANDLER, h.cpu.programCounter);
        assertEquals(0x42, h.cpu.accumulator);
    }

    @Test
    @DisplayName("an NMI during BRK takes over its vector but keeps the B flag on the stack")
    void nmiTakesOverBrk() {
        CpuHarness h = CpuHarness.program(BRK).interruptVector(0x0500).nmiVector(HANDLER);

        clock(h, 2);
        h.cpu.requestNmi();
        clock(h, 5);

        assertEquals(HANDLER, h.cpu.programCounter);
        assertEquals(BREAK_COMMAND, h.peek(0x0100 + INITIAL_STACK_POINTER - 2) & BREAK_COMMAND);
    }

    @Test
    @DisplayName("an OAM DMA suspends the CPU right after the instruction that wrote $4014")
    void oamDmaSuspendsCpu() {
        CpuHarness h = CpuHarness.program(STA_ABS, 0x14, 0x40, LDA_IMM, 0x42);

        clock(h, 4 + 514 + 1);
        assertEquals(0x00, h.cpu.accumulator);
        clock(h, 1);

        assertEquals(0x42, h.cpu.accumulator);
    }

    /** The CPU looks for interrupts in the last cycle of an instruction, so there has to be one before the program. */
    private static CpuHarness afterNop(int... program) {
        int[] bytes = new int[program.length + 1];
        bytes[0] = NOP;
        System.arraycopy(program, 0, bytes, 1, program.length);
        return CpuHarness.programAt(CpuHarness.DEFAULT_ORIGIN - 1, bytes);
    }

    private static void clock(CpuHarness h, int cycles) {
        for (int i = 0; i < cycles; i++) {
            h.clock();
        }
    }
}
