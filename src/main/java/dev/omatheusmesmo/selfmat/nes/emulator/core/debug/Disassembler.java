package dev.omatheusmesmo.selfmat.nes.emulator.core.debug;

import dev.omatheusmesmo.selfmat.nes.emulator.core.cpu.opcode.AddressingMode;
import dev.omatheusmesmo.selfmat.nes.emulator.core.cpu.opcode.InstructionMetadata;
import dev.omatheusmesmo.selfmat.nes.emulator.core.cpu.opcode.Mnemonic;
import dev.omatheusmesmo.selfmat.nes.emulator.core.cpu.opcode.Opcodes;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntUnaryOperator;

/**
 * Turns the program in memory back into instructions that people can read.
 */
public final class Disassembler {

    private static final int LONGEST_INSTRUCTION = 3;
    private static final int ADDRESSES = 0x10000;

    private final IntUnaryOperator memory;

    /** @param memory Gives the byte at an address, or a negative number where there is no way to know. */
    public Disassembler(IntUnaryOperator memory) {
        this.memory = memory;
    }

    /**
     * @param bytes The instruction as it is in memory, in hexadecimal.
     * @param text The instruction in assembly language.
     */
    public record Line(int address, int length, String bytes, String text) {
    }

    public Line at(int address) {
        int opcode = memory.applyAsInt(address);
        if (opcode < 0) {
            return new Line(address, 1, "??", "???");
        }
        InstructionMetadata instruction = Opcodes.getInstructionMetadata(opcode);
        if (instruction.mnemonic() == Mnemonic.UNKNOWN) {
            return new Line(address, 1, hex(opcode, 2), "???");
        }
        int length = lengthOf(instruction.addressingMode());
        StringBuilder bytes = new StringBuilder(hex(opcode, 2));
        for (int i = 1; i < length; i++) {
            bytes.append(' ').append(hex(byteAt(address + i), 2));
        }
        String operand = operand(instruction.addressingMode(), address);
        return new Line(address, length, bytes.toString(), (instruction.mnemonic() + " " + operand).stripTrailing());
    }

    /**
     * Lists the program around an instruction. Nothing in memory tells where the instructions before it start, so
     * they are read from the furthest address that leads exactly to it.
     */
    public List<Line> around(int address, int before, int count) {
        List<Line> lines = new ArrayList<>(before(address, before));
        int next = address;
        while (lines.size() < count) {
            Line line = at(next);
            lines.add(line);
            next = next + line.length() & ADDRESSES - 1;
        }
        return lines;
    }

    private List<Line> before(int address, int count) {
        for (int start = Math.max(0, address - count * LONGEST_INSTRUCTION); start < address; start++) {
            List<Line> lines = new ArrayList<>();
            int next = start;
            while (next < address) {
                Line line = at(next);
                lines.add(line);
                next += line.length();
            }
            if (next == address) {
                return lines.subList(Math.max(0, lines.size() - count), lines.size());
            }
        }
        return List.of();
    }

    private String operand(AddressingMode mode, int address) {
        int low = byteAt(address + 1);
        String zeroPage = "$" + hex(low, 2);
        String absolute = "$" + hex(byteAt(address + 2) << 8 | low, 4);
        return switch (mode) {
            case IMMEDIATE -> "#" + zeroPage;
            case ZERO_PAGE -> zeroPage;
            case ZERO_PAGE_X -> zeroPage + ",X";
            case ZERO_PAGE_Y -> zeroPage + ",Y";
            case ABSOLUTE -> absolute;
            case ABSOLUTE_X -> absolute + ",X";
            case ABSOLUTE_Y -> absolute + ",Y";
            case INDIRECT -> "(" + absolute + ")";
            case INDEXED_INDIRECT -> "(" + zeroPage + ",X)";
            case INDIRECT_INDEXED -> "(" + zeroPage + "),Y";
            case RELATIVE -> "$" + hex(address + 2 + (byte) low & ADDRESSES - 1, 4);
            case ACCUMULATOR -> "A";
            case IMPLIED, UNKNOWN -> "";
        };
    }

    private int byteAt(int address) {
        return memory.applyAsInt(address & ADDRESSES - 1) & 0xFF;
    }

    private static int lengthOf(AddressingMode mode) {
        return switch (mode) {
            case IMPLIED, ACCUMULATOR, UNKNOWN -> 1;
            case ABSOLUTE, ABSOLUTE_X, ABSOLUTE_Y, INDIRECT -> LONGEST_INSTRUCTION;
            default -> 2;
        };
    }

    /** @return The number in hexadecimal, with leading zeros. */
    public static String hex(int value, int digits) {
        StringBuilder text = new StringBuilder(digits);
        for (int shift = (digits - 1) * 4; shift >= 0; shift -= 4) {
            text.append("0123456789ABCDEF".charAt(value >> shift & 0x0F));
        }
        return text.toString();
    }
}
