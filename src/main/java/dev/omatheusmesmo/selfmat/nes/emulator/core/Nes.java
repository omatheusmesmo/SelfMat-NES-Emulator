package dev.omatheusmesmo.selfmat.nes.emulator.core;

import dev.omatheusmesmo.selfmat.nes.emulator.core.apu.Apu;
import dev.omatheusmesmo.selfmat.nes.emulator.core.cheat.Cheat;
import dev.omatheusmesmo.selfmat.nes.emulator.core.cheat.CheatDevice;
import dev.omatheusmesmo.selfmat.nes.emulator.core.cpu.CPU;
import dev.omatheusmesmo.selfmat.nes.emulator.core.input.Controller;
import dev.omatheusmesmo.selfmat.nes.emulator.core.input.Zapper;
import dev.omatheusmesmo.selfmat.nes.emulator.core.memory.Bus;
import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.Ppu;
import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.PpuBus;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.ICartridge;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.Mapper;
import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

import java.util.List;

/**
 * The console: owns the components and the master clock that keeps them in step.
 * One {@link #clock()} is one PPU dot. The CPU runs at one third of the PPU rate, which mirrors the
 * NTSC hardware where the PPU divides the master crystal by 4 and the CPU divides it by 12.
 */
public final class Nes {

    private static final int PPU_DOTS_PER_CPU_CYCLE = 3;
    private static final int CYCLES_PER_EXTRA_DOT = 5;
    /** The dot of each CPU cycle at which the CPU samples the NMI line, counted from its bus access. */
    private static final int NMI_SAMPLE_DOT = 1;

    private final Region region;
    private final Mapper mapper;
    private final Bus bus;
    private final CPU cpu;
    private final Ppu ppu;
    private final Controller controller1 = new Controller();
    private final Controller controller2 = new Controller();
    private final Zapper zapper = new Zapper();

    /** Dots since the last CPU cycle. */
    private int cpuPhase;
    /** CPU cycles since the last one that lasted longer, in the regions that have them. */
    private int evenCycles;
    private long masterClock;
    private long cpuCycles;
    private boolean nmiAsserted;

    /**
     * Builds a console with the given cartridge inserted and the CPU already reset through its vector.
     * @param cartridge The game cartridge to run.
     */
    public Nes(ICartridge cartridge) {
        this(cartridge, Region.NTSC);
    }

    /**
     * @param region The version of the console.
     */
    public Nes(ICartridge cartridge, Region region) {
        this.region = region;
        this.mapper = cartridge.getMapper();
        this.ppu = new Ppu(new PpuBus(cartridge), region);
        this.bus = new Bus(cartridge, ppu, controller1, controller2, new Apu.Timing(region));
        this.cpu = new CPU(bus);
    }

    /**
     * Advances the whole machine by one PPU dot, or two where a CPU cycle lasts longer. The CPU is clocked on the first dot and on every third
     * dot after it. The relative alignment of CPU and PPU at power-on varies on real hardware.
     */
    public void clock() {
        if (cpuPhase == 0) {
            cpu.setIrqLine(mapper.irqPending() || bus.apu().irqPending());
            ppu.clock();
            bus.apu().clock(mapper.audioLevel());
            mapper.clock();
            cpu.clock();
            cpuCycles++;
        } else {
            ppu.clock();
            if (cpuPhase == NMI_SAMPLE_DOT) {
                updateNmi();
            }
        }
        cpuPhase++;
        if (cpuPhase == PPU_DOTS_PER_CPU_CYCLE) {
            cpuPhase = 0;
            if (region.hasUnevenCpuCycles()) {
                alignUnevenCycle();
            }
        }
        masterClock++;
    }

    /** Makes one of every five CPU cycles last one more dot. The CPU does nothing on that dot. */
    private void alignUnevenCycle() {
        evenCycles++;
        if (evenCycles == CYCLES_PER_EXTRA_DOT) {
            evenCycles = 0;
            ppu.clock();
            masterClock++;
        }
    }

    /**
     * Requests an NMI on the rising edge of the PPU output. The edge comes from the PPU entering vertical
     * blank or from the game enabling NMIs while already inside it. A status read that clears the flag before
     * the line is sampled hides the edge, as on hardware.
     */
    private void updateNmi() {
        boolean asserted = ppu.nmiAsserted();
        if (asserted && !nmiAsserted) {
            cpu.requestNmi();
        }
        nmiAsserted = asserted;
    }

    /**
     * Runs the machine until the PPU finishes its current frame.
     */
    public void runFrame() {
        long target = startFrame();
        while (ppu.frameCount() < target) {
            clock();
        }
    }

    /**
     * Prepares the controllers for a frame. {@link #runFrame()} already does it.
     * @return The frame count that ends it.
     */
    public long startFrame() {
        long target = ppu.frameCount() + 1;
        controller1.startFrame(target);
        controller2.startFrame(target);
        zapper.startFrame();
        return target;
    }

    /**
     * Runs until the CPU finishes an instruction, or its entry into an interrupt handler.
     */
    public void stepInstruction() {
        while (cpu.isBetweenInstructions()) {
            clockCpuCycle();
        }
        while (!cpu.isBetweenInstructions()) {
            clockCpuCycle();
        }
    }

    private void clockCpuCycle() {
        do {
            clock();
        } while (cpuPhase != 0);
    }

    /**
     * Resets the CPU, the PPU and the APU and clears both clock counters.
     */
    public void reset() {
        cpu.reset();
        ppu.reset();
        bus.apu().reset();
        cpuPhase = 0;
        evenCycles = 0;
        masterClock = 0;
        cpuCycles = 0;
        nmiAsserted = false;
    }

    /** @return The number of PPU dots clocked since the last reset. */
    public long masterClock() {
        return masterClock;
    }

    /** @return The number of CPU cycles clocked since the last reset. */
    public long cpuCycles() {
        return cpuCycles;
    }

    public Region region() {
        return region;
    }

    /** @return The CPU. */
    public CPU cpu() {
        return cpu;
    }

    /** @return The PPU. */
    public Ppu ppu() {
        return ppu;
    }

    /** @return The APU. */
    public Apu apu() {
        return bus.apu();
    }

    /** @return The controller in the first port. */
    public Controller controller1() {
        return controller1;
    }

    /** @return The controller in the second port. */
    public Controller controller2() {
        return controller2;
    }

    /** Plugs the light gun into the second port, or the second controller back. */
    public void connectZapper(boolean connected) {
        bus.setZapper(connected ? zapper : null);
    }

    /** @return The light gun, which only works while it is connected. */
    public Zapper zapper() {
        return zapper;
    }

    /** @return The system bus. */
    public Bus bus() {
        return bus;
    }

    /** Uses these cheats from now on, instead of the previous ones. */
    public void setCheats(List<Cheat> cheats) {
        bus.setCheats(cheats.isEmpty() ? null : new CheatDevice(cheats));
    }

    /**
     * @return Everything needed to continue later from this exact point, except the ROM itself.
     */
    public byte[] saveState() {
        StateStream state = StateStream.saving();
        sync(state);
        return state.toByteArray();
    }

    /**
     * Continues from a point saved by {@link #saveState()} with the same ROM. The picture only changes when the next
     * frame runs.
     * @throws IllegalArgumentException If the state does not fit this console, which then stays as it was.
     */
    public void loadState(byte[] saved) {
        byte[] current = saveState();
        try {
            restore(saved);
        } catch (RuntimeException e) {
            restore(current);
            throw new IllegalArgumentException("The saved state does not belong to this game", e);
        }
    }

    private void restore(byte[] saved) {
        StateStream state = StateStream.loading(saved);
        sync(state);
        if (!state.isFinished()) {
            throw new IllegalArgumentException("The state is longer than expected");
        }
    }

    private void sync(StateStream state) {
        if (state.sync(region, Region.values()) != region) {
            throw new IllegalArgumentException("The state belongs to another version of the console");
        }
        mapper.sync(state);
        bus.sync(state);
        cpu.sync(state);
        ppu.sync(state);
        controller1.sync(state);
        controller2.sync(state);
        cpuPhase = state.sync(cpuPhase);
        evenCycles = state.sync(evenCycles);
        masterClock = state.sync(masterClock);
        cpuCycles = state.sync(cpuCycles);
        nmiAsserted = state.sync(nmiAsserted);
    }
}
