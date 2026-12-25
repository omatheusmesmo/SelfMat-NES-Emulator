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
    /** The step of an interrupt entry in which the hardware chooses the vector to read. */
    private static final int VECTOR_CHOICE_STEP = 4;

    /** What the access on the bus is for. */
    private enum Stage {
        /** Fetches the opcode. */
        OPCODE,
        /** Fetches the operand, or follows the sequence of an instruction that has one of its own. */
        OPERAND,
        /** Reads from the page of the base address, because the index took it out and the sum is not complete yet. */
        PAGE_FIX,
        READ,
        /** Writes back the value as it was, while the new one is computed. */
        WRITE_BACK,
        WRITE
    }

    private Stage stage = Stage.OPCODE;
    /** The accesses that the current instruction has completed after its opcode. */
    private int step;
    private Mnemonic mnemonic = Mnemonic.NOP;
    private AddressingMode mode = AddressingMode.IMPLIED;

    private int busAddress;
    private int busValue;
    private boolean writing;
    /** Whether this is a cycle in which the CPU looks at its interrupt lines. */
    private boolean polling;

    /** The first byte of an operand, or a pointer in the zero page. */
    private int low;
    private int address;
    private int value;
    /** Whether a DMA has stopped the CPU just before the current access. */
    private boolean suspended;

    private boolean interruptDetected;
    private boolean enteringInterrupt;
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
     * What the reset line does, at power-on and when the button is pressed: the CPU goes through the steps of an
     * interrupt, but it cannot write what it pushes, and jumps to the reset vector. The other registers survive.
     */
    public void reset() {
        stackPointer = stackPointer - BYTES_PUSHED_BY_INTERRUPT & BYTE_MASK;
        statusRegister |= INTERRUPT_DISABLE | UNUSED_FLAG;
        interruptDetected = false;
        enteringInterrupt = false;
        suspended = false;
        nmiVectorChosen = false;
        nmiPending = false;

        // Reset vector: read 16-bit address from 0xFFFC
        int lo = bus.read(RESET_VECTOR_LOW) & BYTE_MASK;
        int hi = bus.read(RESET_VECTOR_HIGH) & BYTE_MASK;
        jumpTo(hi << BITS_PER_BYTE | lo);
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
     * Simulates one clock cycle, which is always one access to the bus. A DMA can only suspend the CPU when it is
     * about to read.
     * @throws IllegalStateException if the CPU gets to an opcode that would stop a real one.
     */
    public void clock() {
        if (!writing && bus.runsDma(busAddress)) {
            suspended = true;
            return;
        }
        if (polling) {
            interruptDetected |= isInterruptRequested();
        }
        if (step == VECTOR_CHOICE_STEP && mnemonic == Mnemonic.BRK) {
            nmiVectorChosen = nmiPending;
        }
        int data = busValue;
        if (writing) {
            bus.write(busAddress, (byte) busValue);
        } else {
            data = bus.read(busAddress) & BYTE_MASK;
        }
        advance(data);
        suspended = false;
    }

    private boolean isInterruptRequested() {
        return nmiPending || (irqLine && !isFlagSet(INTERRUPT_DISABLE));
    }

    // --- The next access ---

    private void read(int address) {
        busAddress = address;
        writing = false;
        polling = false;
    }

    /** Reads in the last cycle of an instruction, which is when it looks for interrupts. */
    private void readLast(int address) {
        read(address);
        polling = true;
    }

    private void write(int address, int value) {
        busAddress = address;
        busValue = value;
        writing = true;
        polling = false;
    }

    private void writeLast(int address, int value) {
        write(address, value);
        polling = true;
    }

    private void readStack() {
        read(STACK_PAGE_START + stackPointer);
    }

    private void pull() {
        stackPointer = stackPointer + 1 & BYTE_MASK;
        readStack();
    }

    private void push(int value) {
        write(STACK_PAGE_START + stackPointer, value);
        stackPointer = stackPointer - 1 & BYTE_MASK;
    }

    /** Makes the instruction at this address the next one. */
    void jumpTo(int address) {
        programCounter = address;
        finish();
    }

    private void finish() {
        stage = Stage.OPCODE;
        step = 0;
        read(programCounter);
    }

    private void incrementProgramCounter() {
        programCounter = programCounter + 1 & MAX_ADDRESS_VALUE;
    }

    // --- What follows each access ---

    /** Decides what the CPU does next, now that an access has ended with this value on the bus. */
    private void advance(int data) {
        step++;
        switch (stage) {
            case OPCODE -> decode(data);
            case OPERAND -> advanceOperand(data);
            case PAGE_FIX -> access();
            case READ -> {
                if (mnemonic.access() == Mnemonic.Access.MODIFY) {
                    stage = Stage.WRITE_BACK;
                    value = data;
                    write(address, data);
                } else {
                    instructionSet.read(mnemonic, data);
                    finish();
                }
            }
            case WRITE_BACK -> {
                stage = Stage.WRITE;
                writeLast(address, instructionSet.modify(mnemonic, value));
            }
            case WRITE -> finish();
        }
    }

    /** An interrupt takes the place of the instruction that was about to start, with the sequence of BRK. */
    private void decode(int data) {
        enteringInterrupt = interruptDetected;
        interruptDetected = false;
        decodeOpcode(enteringInterrupt ? BRK_OPCODE : data);
        if (mode == AddressingMode.UNKNOWN) {
            throw new IllegalStateException(String.format("Unknown opcode: 0x%02X at PC: 0x%04X", data, programCounter));
        }
        if (!enteringInterrupt) {
            incrementProgramCounter();
        }
        stage = Stage.OPERAND;
        read(programCounter);
        polling = switch (mnemonic) {
            case BRK, RTI, RTS, PHA, PHP, PLA, PLP -> false;
            default -> mode == AddressingMode.IMPLIED || mode == AddressingMode.ACCUMULATOR
                    || mode == AddressingMode.IMMEDIATE || mode == AddressingMode.RELATIVE;
        };
    }

    private void decodeOpcode(int opcode) {
        InstructionMetadata metadata = Opcodes.getInstructionMetadata(opcode);
        mnemonic = metadata.mnemonic();
        mode = metadata.addressingMode();
    }

    private void advanceOperand(int data) {
        switch (mnemonic) {
            case BRK -> enterInterrupt(data);
            case JSR -> callSubroutine(data);
            case RTS -> returnFromSubroutine(data);
            case RTI -> returnFromInterrupt(data);
            case JMP -> jump(data);
            case PHA -> pushRegister(accumulator);
            case PHP -> pushRegister(statusRegister | BREAK_COMMAND | UNUSED_FLAG);
            case PLA, PLP -> pullRegister(data);
            default -> resolveAddress(data);
        }
    }

    private void resolveAddress(int data) {
        if (step == 2 && mode != AddressingMode.IMPLIED && mode != AddressingMode.ACCUMULATOR) {
            incrementProgramCounter();
        }
        switch (mode) {
            case IMPLIED, ACCUMULATOR -> {
                instructionSet.run(mnemonic);
                finish();
            }
            case IMMEDIATE -> {
                instructionSet.read(mnemonic, data);
                finish();
            }
            case RELATIVE -> branch(data);
            case ZERO_PAGE -> access(data);
            case ZERO_PAGE_X -> indexZeroPage(data, indexX);
            case ZERO_PAGE_Y -> indexZeroPage(data, indexY);
            case ABSOLUTE, ABSOLUTE_X, ABSOLUTE_Y -> {
                if (step == 2) {
                    low = data;
                    read(programCounter);
                } else {
                    incrementProgramCounter();
                    int base = data << BITS_PER_BYTE | low;
                    switch (mode) {
                        case ABSOLUTE_X -> index(base, indexX);
                        case ABSOLUTE_Y -> index(base, indexY);
                        default -> access(base);
                    }
                }
            }
            case INDEXED_INDIRECT -> {
                switch (step) {
                    case 2 -> readPointer(data);
                    case 3 -> readPointer(address + indexX & BYTE_MASK);
                    case 4 -> {
                        low = data;
                        readPointer(address + 1 & BYTE_MASK);
                    }
                    default -> access(data << BITS_PER_BYTE | low);
                }
            }
            case INDIRECT_INDEXED -> {
                switch (step) {
                    case 2 -> readPointer(data);
                    case 3 -> {
                        low = data;
                        readPointer(address + 1 & BYTE_MASK);
                    }
                    default -> index(data << BITS_PER_BYTE | low, indexY);
                }
            }
            default -> throw new IllegalStateException(mnemonic + " cannot use the mode " + mode);
        }
    }

    private void readPointer(int pointer) {
        address = pointer;
        read(pointer);
    }

    /** The CPU reads the address without the index while it adds it. */
    private void indexZeroPage(int data, int index) {
        if (step == 2) {
            readPointer(data);
        } else {
            access(address + index & BYTE_MASK);
        }
    }

    /**
     * The low byte of the sum is ready one cycle before the high one. An instruction that only reads bets that the page
     * is right and saves a cycle when it is. The others always wait.
     */
    private void index(int base, int index) {
        address = base + index & MAX_ADDRESS_VALUE;
        pageCrossed = (base & 0xFF00) != (address & 0xFF00);
        if (!pageCrossed && mnemonic.access() == Mnemonic.Access.READ) {
            access();
        } else {
            stage = Stage.PAGE_FIX;
            read(base & 0xFF00 | address & BYTE_MASK);
        }
    }

    private void access(int address) {
        this.address = address;
        pageCrossed = false;
        access();
    }

    private void access() {
        switch (mnemonic.access()) {
            case READ -> {
                stage = Stage.READ;
                readLast(address);
            }
            case MODIFY -> {
                stage = Stage.READ;
                read(address);
            }
            case WRITE -> {
                stage = Stage.WRITE;
                store();
            }
        }
    }

    private void store() {
        int stored = instructionSet.stored(mnemonic);
        switch (mnemonic) {
            case SHS -> {
                stackPointer = stored;
                storeWithHighByte(stored);
            }
            case SHA, SHX, SHY -> storeWithHighByte(stored);
            default -> writeLast(address, stored);
        }
    }

    /**
     * Stores the register ANDed with the high byte of the base address plus one, because both are on the same internal
     * bus. When the index crosses a page, the stored value also replaces the high byte of the target address. A DMA in
     * the previous cycle gives the bus the time to let the high byte go.
     */
    private void storeWithHighByte(int register) {
        int highBytePlusOne = (address >> BITS_PER_BYTE) + (pageCrossed ? 0 : 1);
        int stored = suspended ? register : register & highBytePlusOne & BYTE_MASK;
        writeLast(pageCrossed ? stored << BITS_PER_BYTE | address & BYTE_MASK : address, stored);
    }

    /**
     * Interrupts are not looked for in the third cycle, so a branch that is taken inside its page can make them wait
     * for one more instruction.
     */
    private void branch(int data) {
        switch (step) {
            case 2 -> {
                if (instructionSet.isBranchTaken(mnemonic)) {
                    address = programCounter + (byte) data & MAX_ADDRESS_VALUE;
                    read(programCounter);
                } else {
                    finish();
                }
            }
            case 3 -> {
                if ((address & 0xFF00) == (programCounter & 0xFF00)) {
                    jumpTo(address);
                } else {
                    readLast(programCounter & 0xFF00 | address & BYTE_MASK);
                }
            }
            default -> {
                jumpTo(address);
            }
        }
    }

    private void jump(int data) {
        switch (step) {
            case 2 -> {
                low = data;
                incrementProgramCounter();
                read(programCounter);
                polling = mode == AddressingMode.ABSOLUTE;
            }
            case 3 -> {
                address = data << BITS_PER_BYTE | low;
                if (mode == AddressingMode.ABSOLUTE) {
                    jumpTo(address);
                } else {
                    read(address);
                }
            }
            case 4 -> {
                low = data;
                readLast(address & 0xFF00 | address + 1 & BYTE_MASK);
            }
            default -> {
                jumpTo(data << BITS_PER_BYTE | low);
            }
        }
    }

    /** The second byte of the target is only read after the return address, which points at it, is on the stack. */
    private void callSubroutine(int data) {
        switch (step) {
            case 2 -> {
                low = data;
                incrementProgramCounter();
                readStack();
            }
            case 3 -> push(programCounter >> BITS_PER_BYTE);
            case 4 -> push(programCounter & BYTE_MASK);
            case 5 -> readLast(programCounter);
            default -> {
                jumpTo(data << BITS_PER_BYTE | low);
            }
        }
    }

    private void returnFromSubroutine(int data) {
        switch (step) {
            case 2 -> readStack();
            case 3 -> pull();
            case 4 -> {
                low = data;
                pull();
            }
            case 5 -> {
                programCounter = data << BITS_PER_BYTE | low;
                readLast(programCounter);
            }
            default -> {
                incrementProgramCounter();
                finish();
            }
        }
    }

    private void returnFromInterrupt(int data) {
        switch (step) {
            case 2 -> readStack();
            case 3 -> pull();
            case 4 -> {
                pullStatus(data);
                pull();
            }
            case 5 -> {
                low = data;
                pull();
                polling = true;
            }
            default -> {
                jumpTo(data << BITS_PER_BYTE | low);
            }
        }
    }

    private void pushRegister(int register) {
        if (step == 2) {
            push(register);
            polling = true;
        } else {
            finish();
        }
    }

    private void pullRegister(int data) {
        switch (step) {
            case 2 -> readStack();
            case 3 -> {
                pull();
                polling = true;
            }
            default -> {
                if (mnemonic == Mnemonic.PLP) {
                    pullStatus(data);
                } else {
                    accumulator = instructionSet.load(data);
                }
                finish();
            }
        }
    }

    /** The B flag only exists on the stack. */
    private void pullStatus(int data) {
        statusRegister = (data | UNUSED_FLAG) & ~BREAK_COMMAND;
    }

    /**
     * The sequence shared by BRK, IRQ and NMI. The pushed status has the Break bit only for BRK, which is how a handler
     * tells them apart. An NMI that arrives early enough takes over the entry and uses its vector. The end of the
     * sequence does not look for interrupts, so the first instruction of a handler always runs.
     */
    private void enterInterrupt(int data) {
        switch (step) {
            case 2 -> {
                if (!enteringInterrupt) {
                    incrementProgramCounter();
                }
                push(programCounter >> BITS_PER_BYTE);
            }
            case 3 -> push(programCounter & BYTE_MASK);
            case 4 -> push((statusRegister | UNUSED_FLAG) & ~BREAK_COMMAND | (enteringInterrupt ? 0 : BREAK_COMMAND));
            case 5 -> {
                setFlag(INTERRUPT_DISABLE, true);
                nmiPending &= !nmiVectorChosen;
                address = nmiVectorChosen ? NMI_VECTOR_LOW : INTERRUPT_VECTOR_LOW;
                read(address);
            }
            case 6 -> {
                low = data;
                read(address + 1);
            }
            default -> {
                jumpTo(data << BITS_PER_BYTE | low);
            }
        }
    }

    /** What the registers hold. The program counter is at the next instruction once the current one has finished. */
    public record Registers(int accumulator, int x, int y, int programCounter, int stackPointer, int status) {
    }

    public Registers registers() {
        return new Registers(accumulator, indexX, indexY, programCounter, stackPointer, statusRegister);
    }

    /** @return Whether the last instruction has finished and the next one has not started. */
    public boolean isBetweenInstructions() {
        return stage == Stage.OPCODE;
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

    public void sync(StateStream state) {
        accumulator = state.sync(accumulator);
        indexX = state.sync(indexX);
        indexY = state.sync(indexY);
        programCounter = state.sync(programCounter);
        stackPointer = state.sync(stackPointer);
        statusRegister = state.sync(statusRegister);
        pageCrossed = state.sync(pageCrossed);
        stage = state.sync(stage, Stage.values());
        step = state.sync(step);
        mnemonic = state.sync(mnemonic, Mnemonic.values());
        mode = state.sync(mode, AddressingMode.values());
        busAddress = state.sync(busAddress);
        busValue = state.sync(busValue);
        writing = state.sync(writing);
        polling = state.sync(polling);
        low = state.sync(low);
        address = state.sync(address);
        value = state.sync(value);
        suspended = state.sync(suspended);
        interruptDetected = state.sync(interruptDetected);
        enteringInterrupt = state.sync(enteringInterrupt);
        nmiVectorChosen = state.sync(nmiVectorChosen);
        nmiPending = state.sync(nmiPending);
        irqLine = state.sync(irqLine);
    }
}
