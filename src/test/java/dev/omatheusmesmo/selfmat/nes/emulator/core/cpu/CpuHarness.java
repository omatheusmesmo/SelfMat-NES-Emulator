package dev.omatheusmesmo.selfmat.nes.emulator.core.cpu;

import dev.omatheusmesmo.selfmat.nes.emulator.core.memory.Bus;

import static dev.omatheusmesmo.selfmat.nes.emulator.core.cpu.CpuConstants.INTERRUPT_VECTOR_LOW;
import static dev.omatheusmesmo.selfmat.nes.emulator.core.cpu.CpuConstants.NMI_VECTOR_LOW;
import static dev.omatheusmesmo.selfmat.nes.emulator.core.cpu.CpuConstants.RESET_VECTOR_LOW;

/**
 * Wires a CPU to a real Bus backed by a {@link FlatCartridge}, with a small program
 * loaded into internal RAM and the reset vector pointing at it.
 * Test programs live in RAM ($0000-$07FF) because the cartridge is only needed for vectors.
 */
final class CpuHarness {

    static final int DEFAULT_ORIGIN = 0x0600;

    final FlatCartridge cartridge = new FlatCartridge();
    final Bus bus = new Bus(cartridge);
    final CPU cpu;

    private CpuHarness(int origin, int... program) {
        cartridge.setVector(RESET_VECTOR_LOW, origin);
        for (int i = 0; i < program.length; i++) {
            bus.write(origin + i, (byte) program[i]);
        }
        cpu = new CPU(bus);
    }

    static CpuHarness program(int... bytes) {
        return new CpuHarness(DEFAULT_ORIGIN, bytes);
    }

    static CpuHarness programAt(int origin, int... bytes) {
        return new CpuHarness(origin, bytes);
    }

    CpuHarness load(int address, int... bytes) {
        for (int i = 0; i < bytes.length; i++) {
            bus.write(address + i, (byte) bytes[i]);
        }
        return this;
    }

    CpuHarness interruptVector(int target) {
        cartridge.setVector(INTERRUPT_VECTOR_LOW, target);
        return this;
    }

    CpuHarness nmiVector(int target) {
        cartridge.setVector(NMI_VECTOR_LOW, target);
        return this;
    }

    /**
     * Executes an instruction, or enters an interrupt.
     * @return The CPU cycles that it took.
     */
    int step() {
        int cycles = 0;
        do {
            clock();
            cycles++;
        } while (!cpu.isBetweenInstructions());
        return cycles;
    }

    void clock() {
        bus.clock(0);
        cpu.clock();
    }

    int peek(int address) {
        return bus.read(address) & 0xFF;
    }
}
