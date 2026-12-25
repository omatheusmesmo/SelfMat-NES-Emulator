package dev.omatheusmesmo.selfmat.nes.emulator.core.cpu;

import dev.omatheusmesmo.selfmat.nes.emulator.core.cpu.opcode.Mnemonic;

import static dev.omatheusmesmo.selfmat.nes.emulator.core.cpu.CpuConstants.*;

/**
 * What the instructions of the 6502 do with their operand. How the operand gets here, cycle by cycle, is up to the
 * {@link CPU}.
 */
final class CpuInstructionSet {

    private final CPU cpu;

    CpuInstructionSet(CPU cpu) {
        this.cpu = cpu;
    }

    /** Runs an instruction that takes a value, either from memory or right after the opcode. */
    void read(Mnemonic mnemonic, int value) {
        switch (mnemonic) {
            case LDA -> cpu.accumulator = load(value);
            case LDX -> cpu.indexX = load(value);
            case LDY -> cpu.indexY = load(value);
            case LAX -> {
                cpu.accumulator = load(value);
                cpu.indexX = value;
            }
            case AND -> and(value);
            case ORA -> cpu.accumulator = load(cpu.accumulator | value);
            case EOR -> cpu.accumulator = load(cpu.accumulator ^ value);
            case ADC -> add(value);
            case SBC -> add(value ^ BYTE_MASK);
            case CMP -> compare(cpu.accumulator, value);
            case CPX -> compare(cpu.indexX, value);
            case CPY -> compare(cpu.indexY, value);
            case BIT -> bit(value);
            case NOP -> { }
            case ANC -> {
                and(value);
                cpu.setFlag(CARRY_FLAG, cpu.isFlagSet(NEGATIVE_FLAG));
            }
            case ALR -> {
                and(value);
                cpu.accumulator = shiftRight(cpu.accumulator, 0);
            }
            case ARR -> arr(value);
            case AXS -> axs(value);
            case ANE -> cpu.accumulator = load(cpu.indexX & value);
            case LAS -> {
                cpu.stackPointer = load(value & cpu.stackPointer);
                cpu.accumulator = cpu.stackPointer;
                cpu.indexX = cpu.stackPointer;
            }
            default -> throw new IllegalStateException(mnemonic + " does not read a value");
        }
    }

    /**
     * Changes a value that goes back to where it came from. Most of the unofficial ones are two official instructions
     * that the decoder triggers together, so they are composed the same way here.
     */
    int modify(Mnemonic mnemonic, int value) {
        return switch (mnemonic) {
            case ASL -> shiftLeft(value, 0);
            case LSR -> shiftRight(value, 0);
            case ROL -> shiftLeft(value, carry());
            case ROR -> shiftRight(value, carry());
            case INC -> load(value + 1 & BYTE_MASK);
            case DEC -> load(value - 1 & BYTE_MASK);
            case SLO -> then(Mnemonic.ORA, shiftLeft(value, 0));
            case RLA -> then(Mnemonic.AND, shiftLeft(value, carry()));
            case SRE -> then(Mnemonic.EOR, shiftRight(value, 0));
            case RRA -> then(Mnemonic.ADC, shiftRight(value, carry()));
            case DCP -> then(Mnemonic.CMP, value - 1 & BYTE_MASK);
            case ISB -> then(Mnemonic.SBC, value + 1 & BYTE_MASK);
            default -> throw new IllegalStateException(mnemonic + " does not change a value");
        };
    }

    /** @return What an instruction stores. The ones that depend on the address too only give their part. */
    int stored(Mnemonic mnemonic) {
        return switch (mnemonic) {
            case STA -> cpu.accumulator;
            case STX, SHX -> cpu.indexX;
            case STY, SHY -> cpu.indexY;
            case SAX, SHA, SHS -> cpu.accumulator & cpu.indexX;
            default -> throw new IllegalStateException(mnemonic + " does not store a value");
        };
    }

    /** Runs an instruction without an operand in memory. */
    void run(Mnemonic mnemonic) {
        switch (mnemonic) {
            case ASL, LSR, ROL, ROR -> cpu.accumulator = modify(mnemonic, cpu.accumulator);
            case INX -> cpu.indexX = load(cpu.indexX + 1 & BYTE_MASK);
            case DEX -> cpu.indexX = load(cpu.indexX - 1 & BYTE_MASK);
            case INY -> cpu.indexY = load(cpu.indexY + 1 & BYTE_MASK);
            case DEY -> cpu.indexY = load(cpu.indexY - 1 & BYTE_MASK);
            case TAX -> cpu.indexX = load(cpu.accumulator);
            case TAY -> cpu.indexY = load(cpu.accumulator);
            case TSX -> cpu.indexX = load(cpu.stackPointer);
            case TXA -> cpu.accumulator = load(cpu.indexX);
            case TYA -> cpu.accumulator = load(cpu.indexY);
            case TXS -> cpu.stackPointer = cpu.indexX;
            case CLC -> cpu.setFlag(CARRY_FLAG, false);
            case SEC -> cpu.setFlag(CARRY_FLAG, true);
            case CLD -> cpu.setFlag(DECIMAL_MODE, false);
            case SED -> cpu.setFlag(DECIMAL_MODE, true);
            case CLI -> cpu.setFlag(INTERRUPT_DISABLE, false);
            case SEI -> cpu.setFlag(INTERRUPT_DISABLE, true);
            case CLV -> cpu.setFlag(OVERFLOW_FLAG, false);
            case NOP -> { }
            default -> throw new IllegalStateException(mnemonic + " needs an operand");
        }
    }

    boolean isBranchTaken(Mnemonic mnemonic) {
        return switch (mnemonic) {
            case BCC -> !cpu.isFlagSet(CARRY_FLAG);
            case BCS -> cpu.isFlagSet(CARRY_FLAG);
            case BNE -> !cpu.isFlagSet(ZERO_FLAG);
            case BEQ -> cpu.isFlagSet(ZERO_FLAG);
            case BPL -> !cpu.isFlagSet(NEGATIVE_FLAG);
            case BMI -> cpu.isFlagSet(NEGATIVE_FLAG);
            case BVC -> !cpu.isFlagSet(OVERFLOW_FLAG);
            case BVS -> cpu.isFlagSet(OVERFLOW_FLAG);
            default -> throw new IllegalStateException(mnemonic + " is not a branch");
        };
    }

    /** Updates the Zero and Negative flags. @return The same value, on its way to a register. */
    int load(int value) {
        cpu.setFlag(ZERO_FLAG, value == 0);
        cpu.setFlag(NEGATIVE_FLAG, (value & NEGATIVE_FLAG) != 0);
        return value;
    }

    private int carry() {
        return cpu.isFlagSet(CARRY_FLAG) ? 1 : 0;
    }

    private int then(Mnemonic second, int value) {
        read(second, value);
        return value;
    }

    private void and(int value) {
        cpu.accumulator = load(cpu.accumulator & value);
    }

    /** Subtracting is adding the value with its bits inverted, so SBC comes here too. */
    private void add(int value) {
        int sum = cpu.accumulator + value + carry();
        cpu.setFlag(CARRY_FLAG, sum > BYTE_MASK);
        cpu.setFlag(OVERFLOW_FLAG, ((cpu.accumulator ^ sum) & (value ^ sum) & NEGATIVE_FLAG) != 0);
        cpu.accumulator = load(sum & BYTE_MASK);
    }

    private void compare(int register, int value) {
        cpu.setFlag(CARRY_FLAG, register >= value);
        load(register - value & BYTE_MASK);
    }

    private void bit(int value) {
        cpu.setFlag(NEGATIVE_FLAG, (value & NEGATIVE_FLAG) != 0);
        cpu.setFlag(OVERFLOW_FLAG, (value & OVERFLOW_FLAG) != 0);
        cpu.setFlag(ZERO_FLAG, (cpu.accumulator & value) == 0);
    }

    private int shiftLeft(int value, int entering) {
        cpu.setFlag(CARRY_FLAG, (value & 0x80) != 0);
        return load((value << 1 | entering) & BYTE_MASK);
    }

    private int shiftRight(int value, int entering) {
        cpu.setFlag(CARRY_FLAG, (value & 1) != 0);
        return load(value >> 1 | entering << 7);
    }

    /**
     * AND followed by ROR A, except that carry and overflow come from the adder: bit 6, and bit 6 XOR bit 5.
     */
    private void arr(int value) {
        and(value);
        cpu.accumulator = shiftRight(cpu.accumulator, carry());
        int bit6 = cpu.accumulator >> 6 & 1;
        int bit5 = cpu.accumulator >> 5 & 1;
        cpu.setFlag(CARRY_FLAG, bit6 == 1);
        cpu.setFlag(OVERFLOW_FLAG, bit6 != bit5);
    }

    /** X = (A AND X) - value, comparing like CMP: the incoming carry is ignored. */
    private void axs(int value) {
        int masked = cpu.accumulator & cpu.indexX;
        compare(masked, value);
        cpu.indexX = masked - value & BYTE_MASK;
    }
}
