package dev.omatheusmesmo.selfmat.nes.emulator.core.cpu;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static dev.omatheusmesmo.selfmat.nes.emulator.core.cpu.CpuConstants.*;
import static org.junit.jupiter.api.Assertions.*;

class CpuTest {

    private static final int LDA_IMM = 0xA9;
    private static final int LDX_IMM = 0xA2;
    private static final int LDA_ABS_X = 0xBD;
    private static final int STA_ABS_X = 0x9D;
    private static final int ADC_IMM = 0x69;
    private static final int SBC_IMM = 0xE9;
    private static final int JMP_IND = 0x6C;
    private static final int BNE = 0xD0;
    private static final int BEQ = 0xF0;
    private static final int PHP = 0x08;
    private static final int PLP = 0x28;
    private static final int BRK = 0x00;
    private static final int RTI = 0x40;
    private static final int JSR = 0x20;
    private static final int RTS = 0x60;

    @Test
    @DisplayName("reset loads PC from the reset vector and sets I and U flags")
    void resetLoadsVectorAndFlags() {
        CpuHarness h = CpuHarness.programAt(0x0640, LDA_IMM, 0x01);

        assertEquals(0x0640, h.cpu.programCounter);
        assertEquals(INITIAL_STACK_POINTER, h.cpu.stackPointer);
        assertEquals(INTERRUPT_DISABLE | UNUSED_FLAG, h.cpu.statusRegister);
    }

    @Test
    @DisplayName("the reset button keeps A, X, Y and the other flags, and moves the stack without writing on it")
    void resetButtonKeepsRegisters() {
        CpuHarness h = CpuHarness.programAt(0x0640, LDA_IMM, 0x01);
        h.cpu.accumulator = 0x34;
        h.cpu.indexX = 0x56;
        h.cpu.indexY = 0x78;
        h.cpu.stackPointer = 0x01;
        h.cpu.statusRegister = CARRY_FLAG | UNUSED_FLAG;

        h.cpu.reset();

        assertEquals(0x0640, h.cpu.programCounter);
        assertEquals(0x34, h.cpu.accumulator);
        assertEquals(0x56, h.cpu.indexX);
        assertEquals(0x78, h.cpu.indexY);
        assertEquals(0xFE, h.cpu.stackPointer);
        assertEquals(CARRY_FLAG | INTERRUPT_DISABLE | UNUSED_FLAG, h.cpu.statusRegister);
        assertEquals(0, h.peek(STACK_PAGE_START + 1));
    }

    @Test
    @DisplayName("ADC sets carry and zero when 0xFF + 0x01 wraps to 0x00")
    void adcCarryOut() {
        CpuHarness h = CpuHarness.program(ADC_IMM, 0x01);
        h.cpu.accumulator = 0xFF;
        h.cpu.setFlag(CARRY_FLAG, false);

        h.step();

        assertEquals(0x00, h.cpu.accumulator);
        assertTrue(h.cpu.isFlagSet(CARRY_FLAG));
        assertTrue(h.cpu.isFlagSet(ZERO_FLAG));
        assertFalse(h.cpu.isFlagSet(OVERFLOW_FLAG));
    }

    @Test
    @DisplayName("ADC sets overflow when two positives produce a negative (0x50 + 0x50)")
    void adcSignedOverflow() {
        CpuHarness h = CpuHarness.program(ADC_IMM, 0x50);
        h.cpu.accumulator = 0x50;
        h.cpu.setFlag(CARRY_FLAG, false);

        h.step();

        assertEquals(0xA0, h.cpu.accumulator);
        assertTrue(h.cpu.isFlagSet(OVERFLOW_FLAG));
        assertTrue(h.cpu.isFlagSet(NEGATIVE_FLAG));
        assertFalse(h.cpu.isFlagSet(CARRY_FLAG));
    }

    @Test
    @DisplayName("SBC keeps carry set when no borrow is needed (0x50 - 0x10)")
    void sbcWithoutBorrow() {
        CpuHarness h = CpuHarness.program(SBC_IMM, 0x10);
        h.cpu.accumulator = 0x50;
        h.cpu.setFlag(CARRY_FLAG, true);

        h.step();

        assertEquals(0x40, h.cpu.accumulator);
        assertTrue(h.cpu.isFlagSet(CARRY_FLAG));
    }

    @Test
    @DisplayName("SBC clears carry when a borrow happens (0x00 - 0x01)")
    void sbcWithBorrowClearsCarry() {
        CpuHarness h = CpuHarness.program(SBC_IMM, 0x01);
        h.cpu.accumulator = 0x00;
        h.cpu.setFlag(CARRY_FLAG, true);

        h.step();

        assertEquals(0xFF, h.cpu.accumulator);
        assertFalse(h.cpu.isFlagSet(CARRY_FLAG));
        assertTrue(h.cpu.isFlagSet(NEGATIVE_FLAG));
    }

    @Test
    @DisplayName("SBC sets overflow when subtracting a negative from a positive overflows (0x50 - 0xB0)")
    void sbcSignedOverflow() {
        CpuHarness h = CpuHarness.program(SBC_IMM, 0xB0);
        h.cpu.accumulator = 0x50;
        h.cpu.setFlag(CARRY_FLAG, true);

        h.step();

        assertEquals(0xA0, h.cpu.accumulator);
        assertTrue(h.cpu.isFlagSet(OVERFLOW_FLAG));
        assertFalse(h.cpu.isFlagSet(CARRY_FLAG));
    }

    @Test
    @DisplayName("JMP indirect reads the high byte from the start of the same page when the pointer ends in $FF")
    void jmpIndirectPageBoundaryBug() {
        CpuHarness h = CpuHarness.program(JMP_IND, 0xFF, 0x02);
        h.load(0x02FF, 0x34);
        h.load(0x0200, 0x12);
        h.load(0x0300, 0x99);

        h.step();

        assertEquals(0x1234, h.cpu.programCounter);
    }

    @Test
    @DisplayName("PHP pushes status with B and U set, PLP restores it without the B bit")
    void phpAndPlpHandleBreakFlag() {
        CpuHarness h = CpuHarness.program(PHP, PLP);
        h.cpu.statusRegister = CARRY_FLAG | INTERRUPT_DISABLE | UNUSED_FLAG;

        h.step();

        assertEquals(CARRY_FLAG | INTERRUPT_DISABLE | BREAK_COMMAND | UNUSED_FLAG, h.peek(STACK_PAGE_START + INITIAL_STACK_POINTER));

        h.step();

        assertEquals(CARRY_FLAG | INTERRUPT_DISABLE | UNUSED_FLAG, h.cpu.statusRegister);
        assertEquals(INITIAL_STACK_POINTER, h.cpu.stackPointer);
    }

    @Test
    @DisplayName("JSR pushes the address of its last byte and RTS resumes after the JSR")
    void jsrAndRtsRoundTrip() {
        CpuHarness h = CpuHarness.program(JSR, 0x00, 0x07, LDA_IMM, 0x42);
        h.load(0x0700, RTS);

        h.step();

        assertEquals(0x0700, h.cpu.programCounter);
        assertEquals(0x06, h.peek(STACK_PAGE_START + INITIAL_STACK_POINTER));
        assertEquals(0x02, h.peek(STACK_PAGE_START + INITIAL_STACK_POINTER - 1));

        h.step();

        assertEquals(0x0603, h.cpu.programCounter);
        assertEquals(INITIAL_STACK_POINTER, h.cpu.stackPointer);
    }

    @Test
    @DisplayName("BRK pushes the opcode address + 2 and status with B set, then jumps through the IRQ vector")
    void brkPushesReturnAddressSkippingPaddingByte() {
        CpuHarness h = CpuHarness.program(BRK, 0xEA).interruptVector(0x0700);

        int cycles = h.step();

        assertEquals(7, cycles);
        assertEquals(0x0700, h.cpu.programCounter);
        assertTrue(h.cpu.isFlagSet(INTERRUPT_DISABLE));
        assertEquals(0x06, h.peek(STACK_PAGE_START + INITIAL_STACK_POINTER));
        assertEquals(0x02, h.peek(STACK_PAGE_START + INITIAL_STACK_POINTER - 1));
        assertEquals(INTERRUPT_DISABLE | BREAK_COMMAND | UNUSED_FLAG, h.peek(STACK_PAGE_START + INITIAL_STACK_POINTER - 2));
    }

    @Test
    @DisplayName("RTI after BRK resumes at the instruction following the padding byte")
    void rtiReturnsPastBrkPaddingByte() {
        CpuHarness h = CpuHarness.program(BRK, 0xEA, LDA_IMM, 0x42).interruptVector(0x0700);
        h.load(0x0700, RTI);

        h.step();
        h.step();

        assertEquals(0x0602, h.cpu.programCounter);
    }

    @Test
    @DisplayName("LDA absolute,X costs 4 cycles inside a page and 5 when the index crosses a page")
    void absoluteIndexedLoadPageCrossPenalty() {
        CpuHarness inPage = CpuHarness.program(LDX_IMM, 0x01, LDA_ABS_X, 0x00, 0x06);
        inPage.step();
        assertEquals(4, inPage.step());

        CpuHarness crossing = CpuHarness.program(LDX_IMM, 0x01, LDA_ABS_X, 0xFF, 0x06);
        crossing.step();
        assertEquals(5, crossing.step());
    }

    @Test
    @DisplayName("STA absolute,X always costs 5 cycles, with or without a page cross")
    void absoluteIndexedStoreHasNoPageCrossPenalty() {
        CpuHarness inPage = CpuHarness.program(LDX_IMM, 0x01, STA_ABS_X, 0x00, 0x06);
        inPage.step();
        assertEquals(5, inPage.step());

        CpuHarness crossing = CpuHarness.program(LDX_IMM, 0x01, STA_ABS_X, 0xFF, 0x06);
        crossing.step();
        assertEquals(5, crossing.step());
    }

    @Test
    @DisplayName("branch costs 2 cycles not taken, 3 taken, 4 taken across a page")
    void branchTiming() {
        CpuHarness notTaken = CpuHarness.program(LDA_IMM, 0x01, BEQ, 0x05);
        notTaken.step();
        assertEquals(2, notTaken.step());
        assertEquals(0x0604, notTaken.cpu.programCounter);

        CpuHarness taken = CpuHarness.program(LDA_IMM, 0x01, BNE, 0x05);
        taken.step();
        assertEquals(3, taken.step());
        assertEquals(0x0609, taken.cpu.programCounter);

        CpuHarness crossing = CpuHarness.programAt(0x06F0, LDA_IMM, 0x01, BNE, 0x20);
        crossing.step();
        assertEquals(4, crossing.step());
        assertEquals(0x0714, crossing.cpu.programCounter);
    }

    @Test
    @DisplayName("branch with a negative offset moves backwards")
    void branchBackwards() {
        CpuHarness h = CpuHarness.programAt(0x0610, LDA_IMM, 0x01, BNE, 0xFA);

        h.step();
        h.step();

        assertEquals(0x060E, h.cpu.programCounter);
    }

    @Test
    @DisplayName("an unofficial opcode is rejected instead of silently executing")
    void unknownOpcodeThrows() {
        CpuHarness h = CpuHarness.program(0x02);

        assertThrows(IllegalStateException.class, h::step);
    }
}
