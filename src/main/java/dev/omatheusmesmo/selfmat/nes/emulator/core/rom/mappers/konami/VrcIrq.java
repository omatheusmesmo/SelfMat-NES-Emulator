package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.konami;

import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

/**
 * The interrupt counter that Konami put in the VRC4 and later chips. It counts up from a latch and asks for an
 * interrupt when it overflows. It can count CPU cycles, or scanlines without looking at the PPU: a scanline has 341
 * dots and a CPU cycle has 3, so a prescaler takes 3 from 341 on each cycle and keeps the remainder.
 */
final class VrcIrq {

    private static final int DOTS_PER_SCANLINE = 341;
    private static final int DOTS_PER_CYCLE = 3;
    private static final int MAX_COUNT = 0xFF;

    private static final int ENABLE_AFTER_ACKNOWLEDGE = 0b001;
    private static final int ENABLE = 0b010;
    private static final int CYCLE_MODE = 0b100;

    private int latch;
    private int counter;
    private int prescaler;
    private boolean enabled;
    private boolean enabledAfterAcknowledge;
    private boolean cycleMode;
    private boolean pending;

    void setLatch(int value) {
        latch = value;
    }

    void setLatchLow(int value) {
        latch = latch & 0xF0 | value & 0x0F;
    }

    void setLatchHigh(int value) {
        latch = latch & 0x0F | (value & 0x0F) << 4;
    }

    void writeControl(int value) {
        enabledAfterAcknowledge = (value & ENABLE_AFTER_ACKNOWLEDGE) != 0;
        enabled = (value & ENABLE) != 0;
        cycleMode = (value & CYCLE_MODE) != 0;
        pending = false;
        prescaler = DOTS_PER_SCANLINE;
        if (enabled) {
            counter = latch;
        }
    }

    void acknowledge() {
        pending = false;
        enabled = enabledAfterAcknowledge;
    }

    void reset() {
        latch = 0;
        writeControl(0);
    }

    boolean pending() {
        return pending;
    }

    void clock() {
        if (!enabled) {
            return;
        }
        if (cycleMode) {
            count();
            return;
        }
        prescaler -= DOTS_PER_CYCLE;
        if (prescaler <= 0) {
            prescaler += DOTS_PER_SCANLINE;
            count();
        }
    }

    private void count() {
        if (counter == MAX_COUNT) {
            counter = latch;
            pending = true;
        } else {
            counter++;
        }
    }

    void sync(StateStream state) {
        latch = state.sync(latch);
        counter = state.sync(counter);
        prescaler = state.sync(prescaler);
        enabled = state.sync(enabled);
        enabledAfterAcknowledge = state.sync(enabledAfterAcknowledge);
        cycleMode = state.sync(cycleMode);
        pending = state.sync(pending);
    }
}
