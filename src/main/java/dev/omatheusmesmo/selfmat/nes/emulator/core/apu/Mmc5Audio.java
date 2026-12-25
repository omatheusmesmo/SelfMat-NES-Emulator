package dev.omatheusmesmo.selfmat.nes.emulator.core.apu;

import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

/**
 * The sound of the MMC5: two pulse channels like those of the console, without the sweep, and a level that the game
 * sets directly to play recorded sound.
 */
public final class Mmc5Audio {

    /** The board inverts its channels, which are as loud as those of the console. */
    private static final double PULSE_STEP = -0.01;
    private static final double RECORDED_STEP = -0.0045;
    private static final int CYCLES_PER_ENVELOPE_CLOCK = 7457;

    private static final int PULSES_END = 0x07;
    private static final int RECORDED_MODE = 0x10;
    private static final int RECORDED_LEVEL = 0x11;
    private static final int STATUS = 0x15;

    private final PulseChannel pulse1 = PulseChannel.withoutSweep();
    private final PulseChannel pulse2 = PulseChannel.withoutSweep();
    private int recordedLevel;
    private boolean followsReads;
    private boolean irqEnabled;
    private boolean endReached;
    private boolean oddCycle;
    private int envelopeCycle;

    public void clock() {
        envelopeCycle++;
        if (envelopeCycle == CYCLES_PER_ENVELOPE_CLOCK) {
            envelopeCycle = 0;
            clockEnvelopeAndLength(pulse1);
            clockEnvelopeAndLength(pulse2);
        }
        pulse1.length().applyWrites();
        pulse2.length().applyWrites();
        if (oddCycle) {
            pulse1.clockTimer();
            pulse2.clockTimer();
        }
        oddCycle = !oddCycle;
    }

    private static void clockEnvelopeAndLength(PulseChannel pulse) {
        pulse.clockQuarterFrame();
        pulse.clockHalfFrame();
    }

    public double level() {
        return (pulse1.output() + pulse2.output()) * PULSE_STEP + recordedLevel * RECORDED_STEP;
    }

    /**
     * @param register The offset from $5000, up to $15.
     */
    public void write(int register, int value) {
        if (register <= PULSES_END) {
            (register < 4 ? pulse1 : pulse2).write(register & 0b11, value);
            return;
        }
        switch (register) {
            case RECORDED_MODE -> {
                followsReads = (value & 0x01) != 0;
                irqEnabled = (value & 0x80) != 0;
            }
            case RECORDED_LEVEL -> {
                if (!followsReads) {
                    play(value);
                }
            }
            case STATUS -> {
                pulse1.length().setEnabled((value & 0b01) != 0);
                pulse2.length().setEnabled((value & 0b10) != 0);
            }
            default -> { }
        }
    }

    /**
     * @param register The offset from $5000. Reading $5010 acknowledges the interrupt.
     */
    public int read(int register) {
        if (register == STATUS) {
            return (pulse1.length().isActive() ? 0b01 : 0) | (pulse2.length().isActive() ? 0b10 : 0);
        }
        if (register == RECORDED_MODE) {
            int status = irqPending() ? 0x80 : 0;
            endReached = false;
            return status;
        }
        return 0;
    }

    /**
     * Shows the chip a byte that the CPU read from $8000-$BFFF. In one of its modes it plays all of them.
     */
    public void onProgramRead(int value) {
        if (followsReads) {
            play(value);
        }
    }

    public boolean irqPending() {
        return irqEnabled && endReached;
    }

    /**
     * Zero is not a level but the end of a recording.
     */
    private void play(int value) {
        endReached = value == 0;
        if (!endReached) {
            recordedLevel = value;
        }
    }

    public void reset() {
        for (int register = 0; register <= PULSES_END; register++) {
            write(register, 0);
        }
        write(STATUS, 0);
        write(RECORDED_MODE, 0);
        recordedLevel = 0;
        endReached = false;
    }

    public void sync(StateStream state) {
        pulse1.sync(state);
        pulse2.sync(state);
        recordedLevel = state.sync(recordedLevel);
        followsReads = state.sync(followsReads);
        irqEnabled = state.sync(irqEnabled);
        endReached = state.sync(endReached);
        oddCycle = state.sync(oddCycle);
        envelopeCycle = state.sync(envelopeCycle);
    }
}
