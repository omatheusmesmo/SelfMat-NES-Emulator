package dev.omatheusmesmo.selfmat.nes.emulator.core.apu;

import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

/**
 * Volume of the pulse and noise channels: either constant or a decay from 15 to 0, clocked every quarter frame.
 */
final class Envelope {

    private static final int MAX_VOLUME = 15;

    private boolean loop;
    private boolean constantVolume;
    private int period;
    private boolean restart;
    private int divider;
    private int decay;

    /**
     * @param value The channel's first register: bit 5 loop, bit 4 constant volume, bits 0-3 volume or period.
     */
    void write(int value) {
        loop = (value & 0x20) != 0;
        constantVolume = (value & 0x10) != 0;
        period = value & 0x0F;
    }

    void restart() {
        restart = true;
    }

    void clockQuarterFrame() {
        if (restart) {
            restart = false;
            decay = MAX_VOLUME;
            divider = period;
        } else if (divider > 0) {
            divider--;
        } else {
            divider = period;
            if (decay > 0) {
                decay--;
            } else if (loop) {
                decay = MAX_VOLUME;
            }
        }
    }

    int volume() {
        return constantVolume ? period : decay;
    }

    void sync(StateStream state) {
        loop = state.sync(loop);
        constantVolume = state.sync(constantVolume);
        period = state.sync(period);
        restart = state.sync(restart);
        divider = state.sync(divider);
        decay = state.sync(decay);
    }
}
