package dev.omatheusmesmo.selfmat.nes.emulator.core.cpu;

import dev.omatheusmesmo.selfmat.nes.emulator.core.cpu.opcode.*;
import dev.omatheusmesmo.selfmat.nes.emulator.core.memory.Bus;
import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

import static dev.omatheusmesmo.selfmat.nes.emulator.core.cpu.CpuConstants.*;

/**
 * Represents the 6502 Central Processing Unit (CPU) of the NES.
 * This class handles CPU state, fetches and executes instructions,
 * and manages interaction with the system bus.
 */
public class CPU {

    private final Bus bus;
    private final CpuInstructionSet instructionSet;

    // --- Registers ---
    /** Accumulator register (8-bit). */
    int accumulator;
    /** X index register (8-bit). */
    int indexX;
    /** Y index register (8-bit). */
    int indexY;
    /** Program Counter (16-bit). Points to the next instruction to be fetched. */
    int programCounter;
    /** Stack Pointer (8-bit). Points to the next free location on the stack (page 0x01). */
    int stackPointer;
    /** Processor Status register (8-bit). Contains various flags. */
    int statusRegister;
    /** Whether the operand address of the current instruction is in a different page from its base address. */
    boolean pageCrossed;

    private static final int BRK_OPCODE = 0x00;
    private static final int RTI_OPCODE = 0x40;
    /** Remaining cycles of an interrupt entry when the hardware chooses which vector to read. */
    private static final int VECTOR_CHOICE_CYCLE = 3;

    private int cyclesRemaining;
    private int stallCycles;
    private boolean effectPending;
    private boolean interruptDetected;
    private boolean interruptSamplingSkipped;
    private boolean nmiVectorChosen;
    private boolean nmiPending;
    private boolean irqLine;

    /**
     * Constructs a new CPU instance.
     * @param bus The system bus that the CPU interacts with for memory access.
     */
    public CPU(Bus bus) {
        this.bus = bus;
        this.instructionSet = new CpuInstructionSet(this); // Inject this CPU instance into its instruction set
        reset();
    }

    // --- Control Methods ---

    /**
     * Resets the CPU to its initial state.
     * Fetches the starting Program Counter from the Reset Vector (0xFFFC).
     */
    public void reset() {
        accumulator = INITIAL_VALUE;
        indexX = INITIAL_VALUE;
        indexY = INITIAL_VALUE;
        stackPointer = INITIAL_STACK_POINTER;
        statusRegister = INTERRUPT_DISABLE | UNUSED_FLAG;
        cyclesRemaining = INITIAL_VALUE;
        stallCycles = INITIAL_VALUE;
        interruptDetected = false;
        nmiVectorChosen = false;
        nmiPending = false;

        // Reset vector: read 16-bit address from 0xFFFC
        int lo = read(RESET_VECTOR_LOW) & BYTE_MASK;
        int hi = read(RESET_VECTOR_HIGH) & BYTE_MASK;
        programCounter = (hi << BITS_PER_BYTE) | lo;
    }

    /**
     * Requests a Non-Maskable Interrupt. The request is remembered until the CPU reaches the next
     * instruction boundary, where it is serviced regardless of the Interrupt Disable flag.
     * Requests are edge-like: asking twice before servicing still produces a single NMI.
     */
    public void requestNmi() {
        nmiPending = true;
    }

    /**
     * Sets the level of the IRQ line. While the line is asserted and the Interrupt Disable flag is clear,
     * the CPU enters the IRQ handler at each instruction boundary, so the source (for example a mapper)
     * must release the line when the game acknowledges it. NMI has priority over IRQ.
     * @param asserted True to hold the line low (interrupt requested), false to release it.
     */
    public void setIrqLine(boolean asserted) {
        irqLine = asserted;
    }

    /**
     * Simulates one clock cycle of the CPU. An instruction takes effect on its last cycle, which is when the
     * hardware performs its data access, so devices see reads and writes at the right moment.
     * Cycles taken by DMA suspend the CPU between any two of its own.
     */
    public void clock() {
        stallCycles += bus.takeStallCycles();
        if (stallCycles > 0) {
            stallCycles--;
            return;
        }
        if (cyclesRemaining == 0) {
            cyclesRemaining = interruptDetected ? INTERRUPT_CYCLES : nextInstructionCycles();
            effectPending = true;
        }
        if (cyclesRemaining == VECTOR_CHOICE_CYCLE) {
            nmiVectorChosen = nmiPending;
        }
        if (cyclesRemaining == 1) {
            finishInstruction();
        }
        cyclesRemaining--;
    }

    /**
     * Runs on the last cycle of an instruction, and again if a page crossing or a taken branch extends it.
     * A taken branch that stays in its page does not sample interrupts on the extra cycle.
     * Interrupts are sampled before the instruction takes effect, so one that changes the Interrupt Disable
     * flag still lets the next instruction through. Interrupt entries are not sampled: the first instruction
     * of a handler always executes.
     */
    private void finishInstruction() {
        if (!effectPending) {
            interruptDetected = interruptSamplingSkipped ? interruptDetected : isInterruptRequested();
            return;
        }
        boolean enteringInterrupt = interruptDetected;
        interruptDetected = !enteringInterrupt && isInterruptRequested();
        effectPending = false;
        if (enteringInterrupt) {
            serviceInterrupt();
        } else {
            int opcode = read(programCounter) & BYTE_MASK;
            int extraCycles = executeInstruction();
            cyclesRemaining += extraCycles;
            interruptSamplingSkipped = extraCycles == 1
                    && Opcodes.getInstructionMetadata(opcode).addressingMode() == AddressingMode.RELATIVE;
            if (opcode == RTI_OPCODE) {
                interruptDetected = isInterruptRequested();
            } else if (opcode == BRK_OPCODE) {
                interruptDetected = false;
            }
        }
    }

    /**
     * Executes a single 6502 instruction, or enters a pending interrupt, without regard to clock cycles.
     * @return The number of CPU cycles consumed.
     * @throws IllegalStateException if an unknown or unimplemented opcode is encountered.
     */
    public int step() {
        nmiVectorChosen = nmiPending;
        if (isInterruptRequested()) {
            serviceInterrupt();
            return INTERRUPT_CYCLES;
        }
        int cycles = nextInstructionCycles();
        return cycles + executeInstruction();
    }

    private boolean isInterruptRequested() {
        return nmiPending || (irqLine && !isFlagSet(INTERRUPT_DISABLE));
    }

    private void serviceInterrupt() {
        enterInterrupt(programCounter, false);
    }

    private int nextInstructionCycles() {
        return Opcodes.getInstructionMetadata(read(programCounter)).cycles();
    }

    /**
     * Fetches the opcode, decodes it, resolves the operand address and dispatches to its implementation.
     * @return The cycles consumed on top of the base count of the opcode.
     */
    private int executeInstruction() {
        int opcode = fetch() & BYTE_MASK;
        InstructionMetadata metadata = Opcodes.getInstructionMetadata(opcode);

        if (metadata.addressingMode() == AddressingMode.UNKNOWN) {
            throw new IllegalStateException(String.format("Unknown opcode: 0x%02X at PC: 0x%04X", opcode, (programCounter - 1) & MAX_ADDRESS_VALUE));
        }

        int address = resolveAddress(metadata.addressingMode());
        return instructionSet.execute(metadata.mnemonic(), address);
    }

    /** What the registers hold. The program counter is at the next instruction once the current one has finished. */
    public record Registers(int accumulator, int x, int y, int programCounter, int stackPointer, int status) {
    }

    public Registers registers() {
        return new Registers(accumulator, indexX, indexY, programCounter, stackPointer, statusRegister);
    }

    /** @return Whether the last instruction has finished and the next one has not started. */
    public boolean isBetweenInstructions() {
        return cyclesRemaining == 0;
    }

    // --- Helper Methods for Memory and Flags (Package-Private for CpuInstructionSet) ---

    /**
     * Reads a byte from the system bus at the specified 16-bit address.
     * @param address The 16-bit memory address to read from.
     * @return The byte read from memory.
     */
    byte read(int address) {
        return bus.read(address);
    }

    /**
     * Writes a byte to the system bus at the specified 16-bit address.
     * @param address The 16-bit memory address to write to.
     * @param data The byte data to write.
     */
    void write(int address, byte data) {
        bus.write(address, data);
    }

    /**
     * Sets or clears a specific flag in the Processor Status register.
     * @param flag The flag bit to modify (e.g., CARRY_FLAG, ZERO_FLAG).
     * @param value True to set the flag, false to clear it.
     */
    void setFlag(int flag, boolean value) {
        if (value) statusRegister |= flag;
        else statusRegister &= ~flag;
    }

    /**
     * Checks if a specific flag in the Processor Status register is set.
     * @param flag The flag bit to check.
     * @return True if the flag is set, false otherwise.
     */
    boolean isFlagSet(int flag) {
        return (statusRegister & flag) != INITIAL_VALUE;
    }

    /**
     * Fetches the byte at the current Program Counter (PC) and increments the PC.
     * @return The byte fetched from memory.
     */
    byte fetch() {
        byte data = read(programCounter);
        programCounter = (programCounter + 1) & MAX_ADDRESS_VALUE;
        return data;
    }

    /**
     * Pushes a byte onto the CPU stack.
     * Decrements the stack pointer after writing the data.
     * The stack is located on memory page 0x01 ($0100 - $01FF).
     * @param data The byte to push onto the stack.
     */
    void push(byte data) {
        write(STACK_PAGE_START + stackPointer, data);
        stackPointer = (stackPointer - 1) & BYTE_MASK;
    }

    /**
     * Pushes a 16-bit address onto the CPU stack.
     * Pushes high byte then low byte.
     * @param address The 16-bit address to push.
     */
    void pushAddress(int address) {
        push((byte) ((address >> BITS_PER_BYTE) & BYTE_MASK)); // Push high byte
        push((byte) (address & BYTE_MASK)); // Push low byte
    }

    /**
     * Pops a byte from the CPU stack.
     * Increments the stack pointer before reading the data.
     * The stack is located on memory page 0x01 ($0100 - $01FF).
     * @return The byte popped from the stack.
     */
    byte pop() {
        stackPointer = (stackPointer + 1) & BYTE_MASK;
        return read(STACK_PAGE_START + stackPointer);
    }

    /**
     * Pops a 16-bit address from the CPU stack.
     * Pops low byte then high byte.
     * @return The 16-bit address popped from the stack.
     */
    int popAddress() {
        int lo = pop() & BYTE_MASK; // Pop low byte
        int hi = pop() & BYTE_MASK; // Pop high byte
        return (hi << BITS_PER_BYTE) | lo;
    }

    /**
     * Performs the entry sequence shared by BRK, IRQ and NMI: pushes the return address and the
     * status register, sets the Interrupt Disable flag, and loads PC from the given vector.
     * The pushed status always has the Unused bit set. The Break bit is set only for BRK, which is how
     * a handler sharing the IRQ vector can tell a software interrupt from a hardware one.
     * An NMI that arrives early enough takes over a BRK or IRQ entry already in progress and uses its vector.
     * @param returnAddress The address pushed on the stack for RTI to resume at.
     * @param breakFlag True when the interrupt comes from BRK.
     */
    void enterInterrupt(int returnAddress, boolean breakFlag) {
        pushAddress(returnAddress);
        int pushedStatus = (statusRegister | UNUSED_FLAG) & ~BREAK_COMMAND;
        if (breakFlag) {
            pushedStatus |= BREAK_COMMAND;
        }
        push((byte) pushedStatus);
        setFlag(INTERRUPT_DISABLE, true);

        int vectorLow = nmiVectorChosen ? NMI_VECTOR_LOW : INTERRUPT_VECTOR_LOW;
        nmiPending &= !nmiVectorChosen;
        int lo = read(vectorLow) & BYTE_MASK;
        int hi = read((vectorLow + 1) & MAX_ADDRESS_VALUE) & BYTE_MASK;
        programCounter = (hi << BITS_PER_BYTE) | lo;
    }

    // --- Addressing Modes Resolution ---

    /**
     * Resolves the operand address of the current instruction, consuming its operand bytes, and records in
     * {@link #pageCrossed} whether indexing left the page of the base address.
     * @return The 16-bit effective address, or {@link CpuConstants#ACCUMULATOR_SENTINEL}.
     */
    private int resolveAddress(AddressingMode addressingMode) {
        pageCrossed = false;
        return switch (addressingMode) {
            case IMMEDIATE -> programCounter++;
            case ZERO_PAGE -> fetch() & BYTE_MASK;
            case ZERO_PAGE_X -> (fetch() + indexX) & BYTE_MASK;
            case ZERO_PAGE_Y -> (fetch() + indexY) & BYTE_MASK;
            case ABSOLUTE -> fetchAddress();
            case ABSOLUTE_X -> offsetAddress(fetchAddress(), indexX);
            case ABSOLUTE_Y -> offsetAddress(fetchAddress(), indexY);
            case RELATIVE -> {
                int offset = fetch();
                yield offsetAddress(programCounter, offset);
            }
            case INDIRECT -> readAddressWithinPage(fetchAddress());
            case INDIRECT_INDEXED -> offsetAddress(readAddressWithinPage(fetch() & BYTE_MASK), indexY);
            case INDEXED_INDIRECT -> readAddressWithinPage((fetch() + indexX) & BYTE_MASK);
            case ACCUMULATOR -> ACCUMULATOR_SENTINEL;
            default -> INITIAL_VALUE;
        };
    }

    private int fetchAddress() {
        int lo = fetch() & BYTE_MASK;
        int hi = fetch() & BYTE_MASK;
        return (hi << BITS_PER_BYTE) | lo;
    }

    private int offsetAddress(int base, int offset) {
        int effective = (base + offset) & MAX_ADDRESS_VALUE;
        pageCrossed = (base & 0xFF00) != (effective & 0xFF00);
        return effective;
    }

    /**
     * Reads a 16-bit address. When the pointer is the last byte of a page, the high byte comes from the start of
     * that same page: this is how zero page pointers wrap, and also the bug of the indirect JMP.
     */
    private int readAddressWithinPage(int pointer) {
        int lo = read(pointer) & BYTE_MASK;
        int hi = read((pointer & 0xFF00) | ((pointer + 1) & BYTE_MASK)) & BYTE_MASK;
        return (hi << BITS_PER_BYTE) | lo;
    }

    public void sync(StateStream state) {
        accumulator = state.sync(accumulator);
        indexX = state.sync(indexX);
        indexY = state.sync(indexY);
        programCounter = state.sync(programCounter);
        stackPointer = state.sync(stackPointer);
        statusRegister = state.sync(statusRegister);
        pageCrossed = state.sync(pageCrossed);
        cyclesRemaining = state.sync(cyclesRemaining);
        stallCycles = state.sync(stallCycles);
        effectPending = state.sync(effectPending);
        interruptDetected = state.sync(interruptDetected);
        interruptSamplingSkipped = state.sync(interruptSamplingSkipped);
        nmiVectorChosen = state.sync(nmiVectorChosen);
        nmiPending = state.sync(nmiPending);
        irqLine = state.sync(irqLine);
    }
}
