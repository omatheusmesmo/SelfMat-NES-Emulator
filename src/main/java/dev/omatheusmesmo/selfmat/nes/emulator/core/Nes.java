package dev.omatheusmesmo.selfmat.nes.emulator.core;

import dev.omatheusmesmo.selfmat.nes.emulator.core.cpu.CPU;
import dev.omatheusmesmo.selfmat.nes.emulator.core.memory.Bus;
import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.Ppu;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.ICartridge;

/**
 * The console: owns the components and the master clock that keeps them in step.
 * One {@link #clock()} is one PPU dot. The CPU runs at one third of the PPU rate, which mirrors the
 * NTSC hardware where the PPU divides the master crystal by 4 and the CPU divides it by 12.
 */
public final class Nes {

    private static final int PPU_DOTS_PER_CPU_CYCLE = 3;

    private final Bus bus;
    private final CPU cpu;
    private final Ppu ppu;

    private long masterClock;
    private long cpuCycles;

    /**
     * Builds a console with the given cartridge inserted and the CPU already reset through its vector.
     * @param cartridge The game cartridge to run.
     */
    public Nes(ICartridge cartridge) {
        this.bus = new Bus(cartridge);
        this.cpu = new CPU(bus);
        this.ppu = new Ppu();
    }

    /**
     * Advances the whole machine by one PPU dot. The CPU is clocked on the first dot and on every third
     * dot after it. The relative alignment of CPU and PPU at power-on varies on real hardware.
     */
    public void clock() {
        ppu.clock();
        if (masterClock % PPU_DOTS_PER_CPU_CYCLE == 0) {
            cpu.clock();
            cpuCycles++;
        }
        masterClock++;
    }

    /**
     * Runs the machine until the PPU finishes its current frame.
     */
    public void runFrame() {
        long target = ppu.frameCount() + 1;
        while (ppu.frameCount() < target) {
            clock();
        }
    }

    /**
     * Resets the CPU and the PPU timing and clears both clock counters.
     */
    public void reset() {
        cpu.reset();
        ppu.reset();
        masterClock = 0;
        cpuCycles = 0;
    }

    /** @return The number of PPU dots clocked since the last reset. */
    public long masterClock() {
        return masterClock;
    }

    /** @return The number of CPU cycles clocked since the last reset. */
    public long cpuCycles() {
        return cpuCycles;
    }

    /** @return The CPU. */
    public CPU cpu() {
        return cpu;
    }

    /** @return The PPU. */
    public Ppu ppu() {
        return ppu;
    }

    /** @return The system bus. */
    public Bus bus() {
        return bus;
    }
}
