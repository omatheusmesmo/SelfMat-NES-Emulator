package dev.omatheusmesmo.selfmat.nes.emulator.core.apu;

import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

/**
 * The noise channel: a 15-bit linear feedback shift register with a volume envelope.
 */
final class NoiseChannel {

    static final int[] NTSC_PERIODS = {
            4, 8, 16, 32, 64, 96, 128, 160, 202, 254, 380, 508, 762, 1016, 2034, 4068
    };
    static final int[] PAL_PERIODS = {
            4, 8, 14, 30, 60, 88, 118, 148, 188, 236, 354, 472, 708, 944, 1890, 3778
    };
    private static final int FEEDBACK_BIT = 14;

    private final LengthCounter length = new LengthCounter();
    private final Envelope envelope = new Envelope();

    private int shiftRegister = 1;
    private boolean shortMode;
    private final int[] periods;
    private int period;
    private int timer;

    /** @param periods The CPU cycles between steps for each value of the register. */
    NoiseChannel(int[] periods) {
        this.periods = periods;
        this.period = periods[0];
    }

    LengthCounter length() {
        return length;
    }

    /**
     * @param register The register inside the channel, from 0 to 3. Register 1 does not exist.
     */
    void write(int register, int value) {
        switch (register) {
            case 0 -> {
                length.setHalted((value & 0x20) != 0);
                envelope.write(value);
            }
            case 2 -> {
                shortMode = (value & 0x80) != 0;
                period = periods[value & 0x0F];
            }
            case 3 -> {
                length.load(value);
                envelope.restart();
            }
            default -> { }
        }
    }

    /**
     * Advances the generator. Called every CPU cycle. Short mode taps bit 6, giving a metallic tone.
     */
    void clockTimer() {
        if (timer > 0) {
            timer--;
            return;
        }
        timer = period - 1;
        int tap = shortMode ? 6 : 1;
        int feedback = (shiftRegister ^ shiftRegister >> tap) & 1;
        shiftRegister = shiftRegister >> 1 | feedback << FEEDBACK_BIT;
    }

    void clockQuarterFrame() {
        envelope.clockQuarterFrame();
    }

    void clockHalfFrame() {
        length.clockHalfFrame();
    }

    int output() {
        return length.isActive() && (shiftRegister & 1) == 0 ? envelope.volume() : 0;
    }

    void sync(StateStream state) {
        length.sync(state);
        envelope.sync(state);
        shiftRegister = state.sync(shiftRegister);
        shortMode = state.sync(shortMode);
        period = state.sync(period);
        timer = state.sync(timer);
    }
}
