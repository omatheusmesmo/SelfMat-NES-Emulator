package dev.omatheusmesmo.selfmat.nes.emulator.core.debug;

import dev.omatheusmesmo.selfmat.nes.emulator.core.Nes;
import dev.omatheusmesmo.selfmat.nes.emulator.core.cpu.CPU;
import dev.omatheusmesmo.selfmat.nes.emulator.core.cpu.opcode.AddressingMode;
import dev.omatheusmesmo.selfmat.nes.emulator.core.cpu.opcode.InstructionMetadata;
import dev.omatheusmesmo.selfmat.nes.emulator.core.cpu.opcode.Mnemonic;
import dev.omatheusmesmo.selfmat.nes.emulator.core.cpu.opcode.Opcodes;

import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.BooleanSupplier;

/**
 * Runs a console piece by piece. It works out what each instruction is going to do before it runs, so the console has
 * no extra work when nobody is watching. It does not see the accesses of the stack and of the DMA.
 */
public final class Debugger {

    private static final int RAM_END = 0x2000;
    private static final int RAM_MASK = 0x07FF;
    /** How long to wait for a subroutine to return. Some never do. */
    private static final long PATIENCE_CYCLES = 2_000_000;

    private final Nes nes;
    private final Set<Breakpoint> breakpoints = new LinkedHashSet<>();
    private Breakpoint reached;

    public Debugger(Nes nes) {
        this.nes = nes;
    }

    public Nes nes() {
        return nes;
    }

    public Set<Breakpoint> breakpoints() {
        return breakpoints;
    }

    /** Adds the breakpoint, or removes it if it was there. */
    public void toggle(Breakpoint breakpoint) {
        if (!breakpoints.remove(breakpoint)) {
            breakpoints.add(breakpoint);
        }
    }

    /** @return The breakpoint that stopped the game the last time it ran, if any did. */
    public Optional<Breakpoint> reached() {
        return Optional.ofNullable(reached);
    }

    /** Runs what is left of the frame. @return Whether it got to the end, instead of stopping at a breakpoint. */
    public boolean runFrame() {
        reached = null;
        if (breakpoints.isEmpty()) {
            nes.runFrame();
            return true;
        }
        long target = nes.startFrame();
        return !runUntil(() -> nes.ppu().frameCount() >= target);
    }

    public void step() {
        reached = null;
        nes.stepInstruction();
    }

    /** Runs one instruction, and also the whole subroutine if it calls one. */
    public void stepOver() {
        CPU.Registers before = nes.cpu().registers();
        boolean call = nextInstruction().mnemonic() == Mnemonic.JSR;
        step();
        if (call) {
            int next = before.programCounter() + 3 & 0xFFFF;
            runPatiently(() -> nes.cpu().registers().programCounter() == next
                    && nes.cpu().registers().stackPointer() == before.stackPointer());
        }
    }

    /** Runs until the current subroutine or interrupt handler returns. */
    public void stepOut() {
        reached = null;
        int stack = nes.cpu().registers().stackPointer();
        boolean[] returning = new boolean[1];
        runPatiently(() -> {
            boolean returned = returning[0] && nes.cpu().registers().stackPointer() > stack;
            Mnemonic next = nextInstruction().mnemonic();
            returning[0] = next == Mnemonic.RTS || next == Mnemonic.RTI;
            return returned;
        });
    }

    private void runPatiently(BooleanSupplier done) {
        long limit = nes.cpuCycles() + PATIENCE_CYCLES;
        if (!done.getAsBoolean()) {
            runUntil(() -> done.getAsBoolean() || nes.cpuCycles() > limit);
        }
    }

    /** Runs at least one instruction, so a game can go on from a breakpoint. @return Whether one was reached. */
    private boolean runUntil(BooleanSupplier done) {
        do {
            nes.stepInstruction();
            reached = findReached();
        } while (reached == null && !done.getAsBoolean());
        return reached != null;
    }

    private Breakpoint findReached() {
        if (breakpoints.isEmpty()) {
            return null;
        }
        int programCounter = nes.cpu().registers().programCounter();
        Mnemonic mnemonic = nextInstruction().mnemonic();
        OptionalInt target = target();
        for (Breakpoint breakpoint : breakpoints) {
            boolean isReached = switch (breakpoint.kind()) {
                case EXECUTE -> breakpoint.address() == programCounter;
                case READ -> reads(mnemonic) && isAt(target, breakpoint);
                case WRITE -> writes(mnemonic) && isAt(target, breakpoint);
            };
            if (isReached) {
                return breakpoint;
            }
        }
        return null;
    }

    /** The RAM of the console repeats four times. */
    private static boolean isAt(OptionalInt target, Breakpoint breakpoint) {
        return target.isPresent() && withoutMirrors(target.getAsInt()) == withoutMirrors(breakpoint.address());
    }

    private static int withoutMirrors(int address) {
        return address < RAM_END ? address & RAM_MASK : address;
    }

    private InstructionMetadata nextInstruction() {
        return Opcodes.getInstructionMetadata(peek(nes.cpu().registers().programCounter()));
    }

    /** @return The address of the data that the next instruction uses, if it uses any in memory. */
    public OptionalInt target() {
        CPU.Registers registers = nes.cpu().registers();
        InstructionMetadata instruction = nextInstruction();
        int low = peek(registers.programCounter() + 1);
        int absolute = peek(registers.programCounter() + 2) << 8 | low;
        boolean jumps = instruction.mnemonic() == Mnemonic.JMP || instruction.mnemonic() == Mnemonic.JSR;
        if (jumps && instruction.addressingMode() == AddressingMode.ABSOLUTE) {
            return OptionalInt.empty();
        }
        return switch (instruction.addressingMode()) {
            case ZERO_PAGE -> OptionalInt.of(low);
            case ZERO_PAGE_X -> OptionalInt.of(low + registers.x() & 0xFF);
            case ZERO_PAGE_Y -> OptionalInt.of(low + registers.y() & 0xFF);
            case ABSOLUTE, INDIRECT -> OptionalInt.of(absolute);
            case ABSOLUTE_X -> OptionalInt.of(absolute + registers.x() & 0xFFFF);
            case ABSOLUTE_Y -> OptionalInt.of(absolute + registers.y() & 0xFFFF);
            case INDEXED_INDIRECT -> OptionalInt.of(pointer(low + registers.x() & 0xFF));
            case INDIRECT_INDEXED -> OptionalInt.of(pointer(low) + registers.y() & 0xFFFF);
            default -> OptionalInt.empty();
        };
    }

    private int pointer(int zeroPage) {
        return peek(zeroPage + 1 & 0xFF) << 8 | peek(zeroPage);
    }

    private int peek(int address) {
        return Math.max(0, nes.bus().peek(address & 0xFFFF));
    }

    private static boolean writes(Mnemonic mnemonic) {
        return switch (mnemonic) {
            case STA, STX, STY, SAX, SHA, SHS, SHX, SHY -> true;
            default -> changesMemory(mnemonic);
        };
    }

    private static boolean reads(Mnemonic mnemonic) {
        return changesMemory(mnemonic) || !writes(mnemonic);
    }

    private static boolean changesMemory(Mnemonic mnemonic) {
        return switch (mnemonic) {
            case ASL, LSR, ROL, ROR, INC, DEC, SLO, RLA, SRE, RRA, DCP, ISB -> true;
            default -> false;
        };
    }
}
