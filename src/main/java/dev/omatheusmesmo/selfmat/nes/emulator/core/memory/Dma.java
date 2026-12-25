package dev.omatheusmesmo.selfmat.nes.emulator.core.memory;

import dev.omatheusmesmo.selfmat.nes.emulator.core.apu.Apu;
import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

/**
 * The two units of the 2A03 that take the bus from the CPU: one copies a page to the sprite memory and the other
 * fetches the samples of the DMC. They can only read in one half of the APU cycle and write in the other, and wait
 * when it is not their turn. Both can work at the same time, and the samples go first when both want to read.
 */
final class Dma {

    private static final int PAGE_SIZE = 256;
    private static final int SPRITE_DATA_REGISTER = 0x2004;

    private final Bus bus;
    private final Apu apu;

    private boolean copying;
    /** Whether the CPU has already stopped for the copy, which takes one cycle. */
    private boolean halted;
    private int source;
    private int copied;
    private byte held;
    private boolean holding;

    Dma(Bus bus, Apu apu) {
        this.bus = bus;
        this.apu = apu;
    }

    /** Copies a page of CPU memory to the sprite memory from the next cycle in which the CPU can stop. */
    void copyPage(int page) {
        copying = true;
        halted = false;
        holding = false;
        copied = 0;
        source = page * PAGE_SIZE;
    }

    /**
     * Uses one cycle that the CPU was about to spend reading, if there is something to do. In the cycles in which no
     * unit uses the bus the CPU repeats its read, and the device notices.
     * @return False when the CPU keeps the cycle.
     */
    boolean run(int cpuAddress) {
        boolean sampling = apu.wantsSample();
        if (!sampling && !copying) {
            return false;
        }
        boolean canRead = apu.isGetCycle();
        if (sampling && canRead && apu.isReadyForSample()) {
            apu.loadSample(bus.readForDma(apu.sampleAddress(), cpuAddress));
        } else {
            if (sampling) {
                apu.waitForSample();
            }
            copyOrWait(canRead, cpuAddress);
        }
        halted = copying;
        return true;
    }

    private void copyOrWait(boolean canRead, int cpuAddress) {
        if (halted && canRead) {
            held = bus.readForDma(source + copied, cpuAddress);
            holding = true;
        } else if (holding) {
            bus.write(SPRITE_DATA_REGISTER, held);
            holding = false;
            copied++;
            copying = copied < PAGE_SIZE;
        } else {
            bus.read(cpuAddress);
        }
    }

    void sync(StateStream state) {
        copying = state.sync(copying);
        halted = state.sync(halted);
        source = state.sync(source);
        copied = state.sync(copied);
        held = (byte) state.sync(held);
        holding = state.sync(holding);
    }
}
