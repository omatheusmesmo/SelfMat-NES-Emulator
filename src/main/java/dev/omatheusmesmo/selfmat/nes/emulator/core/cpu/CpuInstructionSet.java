package dev.omatheusmesmo.selfmat.nes.emulator.core.cpu;

import dev.omatheusmesmo.selfmat.nes.emulator.core.cpu.opcode.*;

import static dev.omatheusmesmo.selfmat.nes.emulator.core.cpu.CpuConstants.*;

/**
 * Encapsulates the execution logic for 6502 CPU instructions.
 * This class interacts directly with the CPU's state (registers, bus, flags)
 * through a provided CPU instance. It also handles the dispatching of instructions
 * based on their mnemonic.
 */
public class CpuInstructionSet {

    private final CPU cpu; // Reference to the CPU instance

    /**
     * Constructs a new CpuInstructionSet with a reference to the CPU instance.
     * @param cpu The CPU instance this instruction set will operate on.
     */
    public CpuInstructionSet(CPU cpu) {
        this.cpu = cpu;
    }

    /**
     * Executes an instruction. The switch calls each implementation directly, which ahead-of-time compilers
     * can inline, unlike a lookup of function objects.
     * @param mnemonic The instruction to execute.
     * @param address The resolved operand address. Ignored by the instructions that take none.
     * @return The number of additional CPU cycles consumed.
     */
    int execute(Mnemonic mnemonic, int address) {
        return switch (mnemonic) {
            case LDA -> lda(address);
            case LDX -> ldx(address);
            case LDY -> ldy(address);
            case STA -> sta(address);
            case STX -> stx(address);
            case STY -> sty(address);
            case INX -> inx(address);
            case DEX -> dex(address);
            case INY -> iny(address);
            case DEY -> dey(address);
            case INC -> inc(address);
            case DEC -> dec(address);
            case JMP -> jmp(address);
            case JSR -> jsr(address);
            case RTS -> rts(address);
            case BRK -> brk(address);
            case ADC -> adc(address);
            case SBC -> sbc(address);
            case AND -> and(address);
            case ORA -> ora(address);
            case EOR -> eor(address);
            case PHA -> pha(address);
            case PLA -> pla(address);
            case PHP -> php(address);
            case PLP -> plp(address);
            case CLC -> clc(address);
            case SEC -> sec(address);
            case CLD -> cld(address);
            case SED -> sed(address);
            case CLI -> cli(address);
            case SEI -> sei(address);
            case CLV -> clv(address);
            case CMP -> cmp(address);
            case CPX -> cpx(address);
            case CPY -> cpy(address);
            case TAX -> tax(address);
            case TAY -> tay(address);
            case TSX -> tsx(address);
            case TXA -> txa(address);
            case TYA -> tya(address);
            case TXS -> txs(address);
            case BIT -> bit(address);
            case ASL -> asl(address);
            case LSR -> lsr(address);
            case ROL -> rol(address);
            case ROR -> ror(address);
            case RTI -> rti(address);
            case NOP -> nop(address);
            case BNE -> bne(address);
            case BEQ -> beq(address);
            case BPL -> bpl(address);
            case BMI -> bmi(address);
            case BVC -> bvc(address);
            case BVS -> bvs(address);
            case BCC -> bcc(address);
            case BCS -> bcs(address);
            case LAX -> lax(address);
            case SAX -> sax(address);
            case SLO -> slo(address);
            case RLA -> rla(address);
            case SRE -> sre(address);
            case RRA -> rra(address);
            case DCP -> dcp(address);
            case ISB -> isb(address);
            case ANC -> anc(address);
            case ALR -> alr(address);
            case ARR -> arr(address);
            case AXS -> axs(address);
            case LAS -> las(address);
            case ANE -> ane(address);
            case SHA -> sha(address);
            case SHS -> shs(address);
            case SHX -> shx(address);
            case SHY -> shy(address);
            case UNKNOWN -> throw new IllegalStateException("There is no implementation for unknown opcodes");
        };
    }

    /**
     * Updates the Zero (Z) and Negative (N) flags based on the given value.
     * @param value The value to check.
     */
    public void updateNegativeAndZeroFlags(int value) {
        cpu.setFlag(ZERO_FLAG, (value & BYTE_MASK) == INITIAL_VALUE);
        cpu.setFlag(NEGATIVE_FLAG, (value & NEGATIVE_FLAG) != INITIAL_VALUE);
    }

    /**
     * Updates the Carry (C), Zero (Z), Negative (N), and Overflow (V) flags
     * for arithmetic operations like ADC and SBC.
     */
    private void updateArithmeticFlags(int result, int operand1, int operand2, boolean isSBC) {
        // Carry Flag: SBC is A + ~M + C, so "no borrow" is exactly "carry out of bit 7", same as ADC
        cpu.setFlag(CARRY_FLAG, result > BYTE_MASK);

        // Zero Flag
        cpu.setFlag(ZERO_FLAG, (result & BYTE_MASK) == INITIAL_VALUE);

        // Negative Flag
        cpu.setFlag(NEGATIVE_FLAG, (result & NEGATIVE_FLAG) != INITIAL_VALUE);

        // Overflow Flag
        // Formula: (Operand1 ^ Result) & (Operand2 ^ Result) & 0x80
        // ADC: Overflow if signs of operands are same, but result sign is different.
        // SBC: Operand2 is effectively inverted.
        int intermediate = (operand1 ^ result) & (operand2 ^ result);
        if (isSBC) {
            intermediate = (operand1 ^ result) & ((~operand2) ^ result);
        }
        cpu.setFlag(OVERFLOW_FLAG, (intermediate & NEGATIVE_FLAG) != INITIAL_VALUE);
    }

    // --- Load and Store ---

    public int lda(int address) {
        cpu.accumulator = cpu.read(address) & BYTE_MASK;
        updateNegativeAndZeroFlags(cpu.accumulator);
        return cpu.pageCrossed ? 1 : 0; // LDA gains 1 cycle if page is crossed
    }

    public int ldx(int address) {
        cpu.indexX = cpu.read(address) & BYTE_MASK;
        updateNegativeAndZeroFlags(cpu.indexX);
        return cpu.pageCrossed ? 1 : 0;
    }

    public int ldy(int address) {
        cpu.indexY = cpu.read(address) & BYTE_MASK;
        updateNegativeAndZeroFlags(cpu.indexY);
        return cpu.pageCrossed ? 1 : 0;
    }

    public int sta(int address) {
        cpu.write(address, (byte) (cpu.accumulator & BYTE_MASK));
        return 0; // STA never adds cycles for page crossing in indexed modes
    }

    public int stx(int address) {
        cpu.write(address, (byte) (cpu.indexX & BYTE_MASK));
        return 0;
    }

    public int sty(int address) {
        cpu.write(address, (byte) (cpu.indexY & BYTE_MASK));
        return 0;
    }

    // --- Increment and Decrement ---

    public int inx(int address) {
        cpu.indexX = (cpu.indexX + 1) & BYTE_MASK;
        updateNegativeAndZeroFlags(cpu.indexX);
        return 0;
    }

    public int dex(int address) {
        cpu.indexX = (cpu.indexX - 1) & BYTE_MASK;
        updateNegativeAndZeroFlags(cpu.indexX);
        return 0;
    }

    public int iny(int address) {
        cpu.indexY = (cpu.indexY + 1) & BYTE_MASK;
        updateNegativeAndZeroFlags(cpu.indexY);
        return 0;
    }

    public int dey(int address) {
        cpu.indexY = (cpu.indexY - 1) & BYTE_MASK;
        updateNegativeAndZeroFlags(cpu.indexY);
        return 0;
    }

    public int inc(int address) {
        int value = (cpu.read(address) + 1) & BYTE_MASK;
        cpu.write(address, (byte) value);
        updateNegativeAndZeroFlags(value);
        return 0;
    }

    public int dec(int address) {
        int value = (cpu.read(address) - 1) & BYTE_MASK;
        cpu.write(address, (byte) value);
        updateNegativeAndZeroFlags(value);
        return 0;
    }

    // --- Branches and Jumps ---

    public int jmp(int address) {
        cpu.programCounter = address;
        return 0;
    }

    public int jsr(int address) {
        // Push PC-1 (High then Low)
        int returnAddr = cpu.programCounter - 1;
        cpu.pushAddress(returnAddr);
        cpu.programCounter = address;
        return 0;
    }

    public int rts(int address) {
        int returnAddr = cpu.popAddress();
        cpu.programCounter = returnAddr + 1;
        return 0;
    }

    public int brk(int address) {
        // BRK is 2 bytes (opcode + padding byte). PC already advanced past the opcode in fetch,
        // so the return address pushed on the stack must skip the padding byte as well.
        cpu.enterInterrupt(cpu.programCounter + 1, true);
        return 0;
    }

    // --- Arithmetic and Logic ---

    public int adc(int address) {
        int fetched = cpu.read(address) & BYTE_MASK;
        int sum = cpu.accumulator + fetched + (cpu.isFlagSet(CARRY_FLAG) ? 1 : 0);

        updateArithmeticFlags(sum, cpu.accumulator, fetched, false);
        cpu.accumulator = sum & BYTE_MASK;
        return cpu.pageCrossed ? 1 : 0;
    }

    public int sbc(int address) {
        int fetched = cpu.read(address) & BYTE_MASK;
        // SBC is A - M - (1 - C) -> A + (-M - 1) + C -> A + ~M + C
        int inverted = fetched ^ BYTE_MASK;
        int sum = cpu.accumulator + inverted + (cpu.isFlagSet(CARRY_FLAG) ? 1 : 0);

        updateArithmeticFlags(sum, cpu.accumulator, fetched, true);
        cpu.accumulator = sum & BYTE_MASK;
        return cpu.pageCrossed ? 1 : 0;
    }

    public int and(int address) {
        cpu.accumulator &= cpu.read(address) & BYTE_MASK;
        updateNegativeAndZeroFlags(cpu.accumulator);
        return cpu.pageCrossed ? 1 : 0;
    }

    public int ora(int address) {
        cpu.accumulator |= cpu.read(address) & BYTE_MASK;
        updateNegativeAndZeroFlags(cpu.accumulator);
        return cpu.pageCrossed ? 1 : 0;
    }

    public int eor(int address) {
        cpu.accumulator ^= cpu.read(address) & BYTE_MASK;
        updateNegativeAndZeroFlags(cpu.accumulator);
        return cpu.pageCrossed ? 1 : 0;
    }

    // --- Stack Operations ---

    public int pha(int address) {
        cpu.push((byte) cpu.accumulator);
        return 0;
    }

    public int pla(int address) {
        cpu.accumulator = cpu.pop() & BYTE_MASK;
        updateNegativeAndZeroFlags(cpu.accumulator);
        return 0;
    }

    public int php(int address) {
        // PHP always pushes with Break (B) and Unused (U) flags set
        cpu.push((byte) (cpu.statusRegister | BREAK_COMMAND | UNUSED_FLAG));
        return 0;
    }

    public int plp(int address) {
        // Pull into status, but ignore Unused (U) and Break (B) bits from stack
        // U is always 1, B usually ignored/cleared in register
        int pulled = cpu.pop() & BYTE_MASK;
        cpu.statusRegister = pulled;
        cpu.setFlag(UNUSED_FLAG, true);
        cpu.setFlag(BREAK_COMMAND, false); // B flag does not physically exist in the register
        return 0;
    }

    // Handle Processor Flags

    public int clc(int address) {
        cpu.setFlag(CARRY_FLAG, false);
        return 0;
    }

    public int sec(int address) {
        cpu.setFlag(CARRY_FLAG, true);
        return 0;
    }

    public int cld(int address) {
        cpu.setFlag(DECIMAL_MODE, false);
        return 0;
    }

    public int sed(int address) {
        cpu.setFlag(DECIMAL_MODE, true);
        return 0;
    }

    public int cli(int address) {
        cpu.setFlag(INTERRUPT_DISABLE, false);
        return 0;
    }

    public int sei(int address) {
        cpu.setFlag(INTERRUPT_DISABLE, true);
        return 0;
    }

    public int clv(int address) {
        cpu.setFlag(OVERFLOW_FLAG, false);
        return 0;
    }

    public int cmp(int address) {
        int fetched = cpu.read(address) & BYTE_MASK;
        int result = cpu.accumulator - fetched;

        // Set flags based on the comparison
        cpu.setFlag(CARRY_FLAG, cpu.accumulator >= fetched);
        updateNegativeAndZeroFlags(result);
        return cpu.pageCrossed ? 1 : 0;
    }

    public int cpx(int address) {
        int fetched = cpu.read(address) & BYTE_MASK;
        int result = cpu.indexX - fetched;

        // Set flags based on the comparison
        cpu.setFlag(CARRY_FLAG, cpu.indexX >= fetched);
        updateNegativeAndZeroFlags(result);
        return 0;
    }

    public int cpy(int address) {
        int fetched = cpu.read(address) & BYTE_MASK;
        int result = cpu.indexY - fetched;

        // Set flags based on the comparison
        cpu.setFlag(CARRY_FLAG, cpu.indexY >= fetched);
        updateNegativeAndZeroFlags(result);
        return 0;
    }

    public int tax(int address) {
        cpu.indexX = cpu.accumulator;
        updateNegativeAndZeroFlags(cpu.indexX);
        return 0;
    }

    public int tay(int address) {
        cpu.indexY = cpu.accumulator;
        updateNegativeAndZeroFlags(cpu.indexY);
        return 0;
    }

    public int tsx(int address) {
        cpu.indexX = cpu.stackPointer;
        updateNegativeAndZeroFlags(cpu.indexX);
        return 0;
    }

    public int txa(int address) {
        cpu.accumulator = cpu.indexX;
        updateNegativeAndZeroFlags(cpu.accumulator);
        return 0;
    }

    public int tya(int address) {
        cpu.accumulator = cpu.indexY;
        updateNegativeAndZeroFlags(cpu.accumulator);
        return 0;
    }

    public int txs(int address) {
        cpu.stackPointer = cpu.indexX;
        return 0;
    }

    public int bit(int address) {
        int value = cpu.read(address) & BYTE_MASK;
        cpu.setFlag(NEGATIVE_FLAG, (value & NEGATIVE_FLAG) != INITIAL_VALUE);
        cpu.setFlag(OVERFLOW_FLAG, (value & OVERFLOW_FLAG) != INITIAL_VALUE); // V flag is bit 6 of the operand
        cpu.setFlag(ZERO_FLAG, (cpu.accumulator & value) == INITIAL_VALUE);
        return 0;
    }

    public int asl(int address) {
        if (address == ACCUMULATOR_SENTINEL) {
            cpu.setFlag(CARRY_FLAG, (cpu.accumulator & NEGATIVE_FLAG) != INITIAL_VALUE);
            cpu.accumulator = (cpu.accumulator << 1) & BYTE_MASK;
            updateNegativeAndZeroFlags(cpu.accumulator);
        } else {
            int value = cpu.read(address) & BYTE_MASK;
            cpu.setFlag(CARRY_FLAG, (value & NEGATIVE_FLAG) != INITIAL_VALUE);
            value = (value << 1) & BYTE_MASK;
            cpu.write(address, (byte) value);
            updateNegativeAndZeroFlags(value);
        }
        return 0;
    }

    public int lsr(int address) {
        if (address == ACCUMULATOR_SENTINEL) {
            cpu.setFlag(CARRY_FLAG, (cpu.accumulator & CARRY_FLAG) != INITIAL_VALUE);
            cpu.accumulator = (cpu.accumulator >> 1) & BYTE_MASK;
            updateNegativeAndZeroFlags(cpu.accumulator);
        } else {
            int value = cpu.read(address) & BYTE_MASK;
            cpu.setFlag(CARRY_FLAG, (value & CARRY_FLAG) != INITIAL_VALUE);
            value = (value >> 1) & BYTE_MASK;
            cpu.write(address, (byte) value);
            updateNegativeAndZeroFlags(value);
        }
        return 0;
    }

    public int rol(int address) {
        boolean oldCarry = cpu.isFlagSet(CARRY_FLAG);
        if (address == ACCUMULATOR_SENTINEL) {
            cpu.setFlag(CARRY_FLAG, (cpu.accumulator & NEGATIVE_FLAG) != INITIAL_VALUE);
            cpu.accumulator = ((cpu.accumulator << 1) | (oldCarry ? 1 : 0)) & BYTE_MASK;
            updateNegativeAndZeroFlags(cpu.accumulator);
        } else {
            int value = cpu.read(address) & BYTE_MASK;
            cpu.setFlag(CARRY_FLAG, (value & NEGATIVE_FLAG) != INITIAL_VALUE);
            value = ((value << 1) | (oldCarry ? 1 : 0)) & BYTE_MASK;
            cpu.write(address, (byte) value);
            updateNegativeAndZeroFlags(value);
        }
        return 0;
    }

    public int ror(int address) {
        boolean oldCarry = cpu.isFlagSet(CARRY_FLAG);
        if (address == ACCUMULATOR_SENTINEL) {
            cpu.setFlag(CARRY_FLAG, (cpu.accumulator & CARRY_FLAG) != INITIAL_VALUE);
            cpu.accumulator = ((cpu.accumulator >> 1) | (oldCarry ? NEGATIVE_FLAG : 0)) & BYTE_MASK;
            updateNegativeAndZeroFlags(cpu.accumulator);
        } else {
            int value = cpu.read(address) & BYTE_MASK;
            cpu.setFlag(CARRY_FLAG, (value & CARRY_FLAG) != INITIAL_VALUE);
            value = ((value >> 1) | (oldCarry ? NEGATIVE_FLAG : 0)) & BYTE_MASK;
            cpu.write(address, (byte) value);
            updateNegativeAndZeroFlags(value);
        }
        return 0;
    }

    public int rti(int address) {
        // Pull Status first (but ignore B and U bits)
        int pulledStatus = cpu.pop() & BYTE_MASK;
        cpu.statusRegister = pulledStatus;
        cpu.setFlag(UNUSED_FLAG, true);
        cpu.setFlag(BREAK_COMMAND, false); // B flag does not physically exist in the register

        // Then pull PC (Low then High)
        cpu.programCounter = cpu.popAddress();
        return 0;
    }

    /**
     * Does nothing. The unofficial forms with an operand still take the extra cycle of an indexed read.
     */
    public int nop(int address) {
        return cpu.pageCrossed ? 1 : 0;
    }

    // --- Unofficial Instructions ---

    /**
     * LDA and LDX at once. Most unofficial instructions are two official ones that the decoder triggers together,
     * so they are composed the same way here.
     */
    public int lax(int address) {
        int extraCycles = lda(address);
        cpu.indexX = cpu.accumulator;
        return extraCycles;
    }

    public int sax(int address) {
        cpu.write(address, (byte) (cpu.accumulator & cpu.indexX));
        return 0;
    }

    public int slo(int address) {
        asl(address);
        ora(address);
        return 0;
    }

    public int rla(int address) {
        rol(address);
        and(address);
        return 0;
    }

    public int sre(int address) {
        lsr(address);
        eor(address);
        return 0;
    }

    public int rra(int address) {
        ror(address);
        adc(address);
        return 0;
    }

    public int dcp(int address) {
        dec(address);
        cmp(address);
        return 0;
    }

    public int isb(int address) {
        inc(address);
        sbc(address);
        return 0;
    }

    public int anc(int address) {
        and(address);
        cpu.setFlag(CARRY_FLAG, cpu.isFlagSet(NEGATIVE_FLAG));
        return 0;
    }

    public int alr(int address) {
        and(address);
        return lsr(ACCUMULATOR_SENTINEL);
    }

    /**
     * AND followed by ROR A, except that carry and overflow come from the adder: bit 6, and bit 6 XOR bit 5.
     */
    public int arr(int address) {
        and(address);
        ror(ACCUMULATOR_SENTINEL);
        int bit6 = (cpu.accumulator >> 6) & 1;
        int bit5 = (cpu.accumulator >> 5) & 1;
        cpu.setFlag(CARRY_FLAG, bit6 == 1);
        cpu.setFlag(OVERFLOW_FLAG, bit6 != bit5);
        return 0;
    }

    /**
     * X = (A AND X) - operand, comparing like CMP: the incoming carry is ignored.
     */
    public int axs(int address) {
        int masked = cpu.accumulator & cpu.indexX;
        int fetched = cpu.read(address) & BYTE_MASK;
        cpu.setFlag(CARRY_FLAG, masked >= fetched);
        cpu.indexX = (masked - fetched) & BYTE_MASK;
        updateNegativeAndZeroFlags(cpu.indexX);
        return 0;
    }

    public int las(int address) {
        int value = cpu.read(address) & cpu.stackPointer;
        cpu.accumulator = value;
        cpu.indexX = value;
        cpu.stackPointer = value;
        updateNegativeAndZeroFlags(value);
        return cpu.pageCrossed ? 1 : 0;
    }

    /**
     * A = X AND operand. On real consoles some bits of A may get in the way, depending on the chip and its temperature.
     */
    public int ane(int address) {
        cpu.accumulator = cpu.indexX & cpu.read(address) & BYTE_MASK;
        updateNegativeAndZeroFlags(cpu.accumulator);
        return 0;
    }

    public int sha(int address) {
        return storeAndHighByte(address, cpu.accumulator & cpu.indexX);
    }

    public int shs(int address) {
        cpu.stackPointer = cpu.accumulator & cpu.indexX;
        return storeAndHighByte(address, cpu.stackPointer);
    }

    public int shx(int address) {
        return storeAndHighByte(address, cpu.indexX);
    }

    public int shy(int address) {
        return storeAndHighByte(address, cpu.indexY);
    }

    /**
     * Stores the register ANDed with the high byte of the base address plus one. When the index crosses a
     * page, the stored value also replaces the high byte of the target address.
     */
    private int storeAndHighByte(int address, int register) {
        int highBytePlusOne = (address >> BITS_PER_BYTE) + (cpu.pageCrossed ? 0 : 1);
        int value = register & highBytePlusOne & BYTE_MASK;
        int target = cpu.pageCrossed ? value << BITS_PER_BYTE | address & BYTE_MASK : address;
        cpu.write(target, (byte) value);
        return 0;
    }

    private int branchIf(boolean condition, int address){
        if (condition) {
            int extraCycles = 1;
            if (cpu.pageCrossed) {
                extraCycles++;
            }
            cpu.programCounter = address;
            return extraCycles;
        }
        return 0;
    }

    public int bne(int address) {
        return branchIf(!cpu.isFlagSet(ZERO_FLAG), address);
    }

    public int beq(int address) {
        return branchIf(cpu.isFlagSet(ZERO_FLAG), address);
    }

    public int bpl(int address) {
        return branchIf(!cpu.isFlagSet(NEGATIVE_FLAG), address);
    }

    public int bmi(int address) {
        return branchIf(cpu.isFlagSet(NEGATIVE_FLAG), address);
    }

    public int bvc(int address) {
        return branchIf(!cpu.isFlagSet(OVERFLOW_FLAG), address);
    }

    public int bvs(int address) {
        return branchIf(cpu.isFlagSet(OVERFLOW_FLAG), address);
    }

    public int bcc(int address) {
        return branchIf(!cpu.isFlagSet(CARRY_FLAG), address);
    }

    public int bcs(int address) {
        return branchIf(cpu.isFlagSet(CARRY_FLAG), address);
    }
}
