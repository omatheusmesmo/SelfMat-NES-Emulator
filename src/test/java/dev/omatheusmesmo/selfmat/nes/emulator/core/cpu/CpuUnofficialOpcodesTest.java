package dev.omatheusmesmo.selfmat.nes.emulator.core.cpu;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static dev.omatheusmesmo.selfmat.nes.emulator.core.cpu.CpuConstants.CARRY_FLAG;
import static dev.omatheusmesmo.selfmat.nes.emulator.core.cpu.CpuConstants.NEGATIVE_FLAG;
import static dev.omatheusmesmo.selfmat.nes.emulator.core.cpu.CpuConstants.OVERFLOW_FLAG;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Covers the unofficial opcodes that nestest does not exercise.
 */
class CpuUnofficialOpcodesTest {

    @Test
    @DisplayName("ANC copies the sign of the result into the carry")
    void anc() {
        CpuHarness h = CpuHarness.program(0x0B, 0x80);
        h.cpu.accumulator = 0xFF;

        assertEquals(2, h.step());

        assertEquals(0x80, h.cpu.accumulator);
        assertTrue(h.cpu.isFlagSet(CARRY_FLAG));
    }

    @Test
    @DisplayName("ALR masks A and shifts it right")
    void alr() {
        CpuHarness h = CpuHarness.program(0x4B, 0x0F);
        h.cpu.accumulator = 0xF5;

        h.step();

        assertEquals(0x02, h.cpu.accumulator);
        assertTrue(h.cpu.isFlagSet(CARRY_FLAG));
    }

    @Test
    @DisplayName("ARR rotates and takes carry from bit 6 and overflow from bits 6 and 5")
    void arr() {
        CpuHarness h = CpuHarness.program(0x6B, 0xFF);
        h.cpu.accumulator = 0x80;
        h.cpu.setFlag(CARRY_FLAG, true);

        h.step();

        assertEquals(0xC0, h.cpu.accumulator);
        assertTrue(h.cpu.isFlagSet(CARRY_FLAG));
        assertTrue(h.cpu.isFlagSet(OVERFLOW_FLAG));
    }

    @Test
    @DisplayName("AXS subtracts from A AND X, ignoring the incoming carry")
    void axs() {
        CpuHarness h = CpuHarness.program(0xCB, 0x02, 0xCB, 0xFF);
        h.cpu.accumulator = 0x0F;
        h.cpu.indexX = 0xF7;

        h.step();
        assertEquals(0x05, h.cpu.indexX);
        assertTrue(h.cpu.isFlagSet(CARRY_FLAG));

        h.step();
        assertEquals(0x06, h.cpu.indexX);
        assertFalse(h.cpu.isFlagSet(CARRY_FLAG));
    }

    @Test
    @DisplayName("LAS loads A, X and the stack pointer with memory AND the stack pointer")
    void las() {
        CpuHarness h = CpuHarness.program(0xBB, 0x00, 0x03).load(0x0301, 0x3C);
        h.cpu.indexY = 1;
        h.cpu.stackPointer = 0xF5;

        h.step();

        assertEquals(0x34, h.cpu.accumulator);
        assertEquals(0x34, h.cpu.indexX);
        assertEquals(0x34, h.cpu.stackPointer);
    }

    @Test
    @DisplayName("SHY stores Y AND the high address byte plus one, which corrupts the address on a page crossing")
    void shy() {
        CpuHarness h = CpuHarness.program(0x9C, 0x00, 0x03, 0x9C, 0xFF, 0x03);
        h.cpu.indexX = 0x10;
        h.cpu.indexY = 0x05;

        assertEquals(5, h.step());
        assertEquals(0x04, h.peek(0x0310));

        h.step();
        assertEquals(0x04, h.peek(0x040F));
    }

    @Test
    @DisplayName("SHA and SHS store A AND X AND the high address byte plus one, and SHS moves the stack pointer too")
    void shaAndShs() {
        CpuHarness h = CpuHarness.program(0x9F, 0x00, 0x03, 0x93, 0x20, 0x9B, 0x20, 0x03).load(0x20, 0x10, 0x03);
        h.cpu.accumulator = 0x3E;
        h.cpu.indexX = 0x0D;
        h.cpu.indexY = 1;

        assertEquals(5, h.step());
        assertEquals(0x04, h.peek(0x0301));
        assertEquals(6, h.step());
        assertEquals(0x04, h.peek(0x0311));
        assertEquals(5, h.step());
        assertEquals(0x04, h.peek(0x0321));
        assertEquals(0x0C, h.cpu.stackPointer);
    }

    @Test
    @DisplayName("ANE loads A with X AND the operand")
    void ane() {
        CpuHarness h = CpuHarness.program(0x8B, 0xF0);
        h.cpu.accumulator = 0xFF;
        h.cpu.indexX = 0x9C;

        assertEquals(2, h.step());

        assertEquals(0x90, h.cpu.accumulator);
        assertTrue(h.cpu.isFlagSet(NEGATIVE_FLAG));
    }
}
