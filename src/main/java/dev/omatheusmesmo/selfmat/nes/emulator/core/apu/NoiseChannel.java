package dev.omatheusmesmo.selfmat.nes.emulator.core.apu;

import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

/**
 * The noise channel: a 15-bit linear feedback shift register with a volume envelope.
 */
final class NoiseChannel {

    private static final int[] PERIODS = {
            4, 8, 16, 32, 64, 96, 128, 160, 202, 254, 380, 508, 762, 1016, 2034, 4068
    };
    private static final int FEEDBACK_BIT = 14;

    private final LengthCounter length = new LengthCounter();
    private final Envelope envelope = new Envelope();

    private int shiftRegister = 1;
    private boolean shortMode;
    private int period = PERIODS[0];
    private int timer;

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
                period = PERIODS[value & 0x0F];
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
