package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.konami;

import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

/**
 * The three extra channels of the VRC6: two pulse waves and a sawtooth, added by a linear 6-bit converter.
 */
final class Vrc6Audio {

    /** At volume 15 a pulse is about as loud as one of the console. The output is inverted, as on the real board. */
    private static final double LEVEL_PER_STEP = -0.01;
    private static final int SAW_BLOCK = 0xB;
    private static final int FREQUENCY_REGISTER = 3;
    private static final int HALT = 0b001;
    private static final int FASTER_16_TIMES = 0b010;
    private static final int FASTER_256_TIMES = 0b100;

    private final Pulse pulse1 = new Pulse();
    private final Pulse pulse2 = new Pulse();
    private final Saw saw = new Saw();
    private boolean halted;
    private int periodShift;

    /**
     * @param block The first hexadecimal digit of the register address, from $9 to $B.
     */
    void write(int block, int register, int value) {
        if (register == FREQUENCY_REGISTER) {
            if (block == 0x9) {
                writeFrequencyControl(value);
            }
            return;
        }
        Channel channel = block == SAW_BLOCK ? saw : block == 0x9 ? pulse1 : pulse2;
        channel.write(register, value);
    }

    private void writeFrequencyControl(int value) {
        halted = (value & HALT) != 0;
        if ((value & FASTER_256_TIMES) != 0) {
            periodShift = 8;
        } else {
            periodShift = (value & FASTER_16_TIMES) != 0 ? 4 : 0;
        }
    }

    void reset() {
        writeFrequencyControl(0);
        for (Channel channel : new Channel[]{pulse1, pulse2, saw}) {
            for (int register = 0; register < FREQUENCY_REGISTER; register++) {
                channel.write(register, 0);
            }
        }
    }

    void clock() {
        if (!halted) {
            pulse1.clock(periodShift);
            pulse2.clock(periodShift);
            saw.clock(periodShift);
        }
    }

    double level() {
        return (pulse1.output() + pulse2.output() + saw.output()) * LEVEL_PER_STEP;
    }

    void sync(StateStream state) {
        pulse1.sync(state);
        pulse2.sync(state);
        saw.sync(state);
        halted = state.sync(halted);
        periodShift = state.sync(periodShift);
    }

    private abstract static class Channel {

        private int period;
        private int divider;
        private boolean enabled;

        abstract void writeControl(int value);

        abstract void advance();

        abstract void restart();

        final void write(int register, int value) {
            switch (register) {
                case 0 -> writeControl(value);
                case 1 -> period = period & 0xF00 | value;
                default -> {
                    period = period & 0x0FF | (value & 0x0F) << 8;
                    enabled = (value & 0x80) != 0;
                    if (!enabled) {
                        restart();
                    }
                }
            }
        }

        final void clock(int periodShift) {
            if (divider > 0) {
                divider--;
                return;
            }
            divider = period >> periodShift;
            if (enabled) {
                advance();
            }
        }

        final boolean isEnabled() {
            return enabled;
        }

        void sync(StateStream state) {
            period = state.sync(period);
            divider = state.sync(divider);
            enabled = state.sync(enabled);
        }
    }

    private static final class Pulse extends Channel {

        private static final int LAST_STEP = 15;

        private int volume;
        private int duty;
        private boolean constant;
        private int step = LAST_STEP;

        @Override
        void writeControl(int value) {
            volume = value & 0x0F;
            duty = value >> 4 & 0b111;
            constant = (value & 0x80) != 0;
        }

        @Override
        void advance() {
            step = step == 0 ? LAST_STEP : step - 1;
        }

        @Override
        void restart() {
            step = LAST_STEP;
        }

        int output() {
            return isEnabled() && (constant || step <= duty) ? volume : 0;
        }

        @Override
        void sync(StateStream state) {
            super.sync(state);
            volume = state.sync(volume);
            duty = state.sync(duty);
            constant = state.sync(constant);
            step = state.sync(step);
        }
    }

    /**
     * Adds the rate to an accumulator every second step and clears it on the last one, which draws a ramp.
     */
    private static final class Saw extends Channel {

        private static final int STEPS = 14;

        private int rate;
        private int step;
        private int accumulator;

        @Override
        void writeControl(int value) {
            rate = value & 0x3F;
        }

        @Override
        void advance() {
            step++;
            if (step == STEPS) {
                restart();
            } else if (step % 2 == 0) {
                accumulator = accumulator + rate & 0xFF;
            }
        }

        @Override
        void restart() {
            step = 0;
            accumulator = 0;
        }

        int output() {
            return accumulator >> 3;
        }

        @Override
        void sync(StateStream state) {
            super.sync(state);
            rate = state.sync(rate);
            step = state.sync(step);
            accumulator = state.sync(accumulator);
        }
    }
}
