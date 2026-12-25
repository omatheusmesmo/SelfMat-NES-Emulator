package dev.omatheusmesmo.selfmat.nes.emulator.core.apu;

import dev.omatheusmesmo.selfmat.nes.emulator.core.Region;
import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

import java.util.Set;

/**
 * The NES Audio Processing Unit (NTSC 2A03): two pulse channels, triangle, noise and DMC, plus the frame
 * counter that clocks their envelopes and durations. One {@link #clock} is one CPU cycle.
 */
public final class Apu {

    /** Rate of the samples returned by {@link #drainSamples}, in Hz. */
    public static final int SAMPLE_RATE = 44_100;

    private static final int CHANNEL_REGISTERS_END = 0x13;
    private static final int STATUS_REGISTER = 0x15;
    private static final int FRAME_COUNTER_REGISTER = 0x17;

    /** The frame counter starts with the console, while the CPU is still going through its reset sequence. */
    private static final int CYCLES_BEFORE_FIRST_INSTRUCTION = 7;
    private static final int RESTART_DELAY_ON_EVEN_CYCLE = 3;
    private static final int RESTART_DELAY_ON_ODD_CYCLE = 4;

    /** The numbers that change with the version of the console. The steps of the frame counter are in CPU cycles. */
    public record Timing(double cpuFrequency, int firstQuarter, int secondQuarter, int thirdQuarter, int fourStepEnd,
                         int fiveStepEnd, int[] noisePeriods, int[] dmcPeriods) {

        public Timing(Region region) {
            this(region.cpuFrequency(), region.hasPalSound() ? 8313 : 7457, region.hasPalSound() ? 16627 : 14913,
                    region.hasPalSound() ? 24939 : 22371, region.hasPalSound() ? 33253 : 29829,
                    region.hasPalSound() ? 41565 : 37281, region.hasPalSound() ? NoiseChannel.PAL_PERIODS : NoiseChannel.NTSC_PERIODS,
                    region.hasPalSound() ? DmcChannel.PAL_PERIODS : DmcChannel.NTSC_PERIODS);
        }
    }

    private final Timing timing;
    private final PulseChannel pulse1 = new PulseChannel(1);
    private final PulseChannel pulse2 = new PulseChannel(0);
    private final TriangleChannel triangle = new TriangleChannel();
    private final NoiseChannel noise;
    private final DmcChannel dmc;
    private final Mixer mixer = new Mixer();
    private final SampleBuffer samples;

    private int mutedChannels;
    private boolean oddCycle;
    private int frameCycle = CYCLES_BEFORE_FIRST_INSTRUCTION;
    private boolean fiveStepMode;
    private boolean frameIrqInhibited;
    private boolean frameIrqPending;
    /** Whether the status has been read since the frame IRQ flag was last cleared. */
    private boolean frameIrqAcknowledged;

    public Apu(Timing timing) {
        this.timing = timing;
        this.noise = new NoiseChannel(timing.noisePeriods());
        this.dmc = new DmcChannel(timing.dmcPeriods());
        this.samples = new SampleBuffer(timing.cpuFrequency());
    }

    /**
     * Advances the APU by one CPU cycle.
     * @param cartridgeLevel The sound made by the cartridge, which the board adds to the output of the console.
     */
    public void clock(double cartridgeLevel) {
        if (frameIrqAcknowledged && !oddCycle) {
            frameIrqAcknowledged = false;
            frameIrqPending = false;
        }
        clockFrameCounter();
        pulse1.length().applyWrites();
        pulse2.length().applyWrites();
        triangle.length().applyWrites();
        noise.length().applyWrites();
        triangle.clockTimer();
        noise.clockTimer();
        dmc.clockTimer();
        if (oddCycle) {
            pulse1.clockTimer();
            pulse2.clockTimer();
        }
        oddCycle = !oddCycle;
        int firstPulse = heard(Channel.PULSE_1, pulse1.output());
        int secondPulse = heard(Channel.PULSE_2, pulse2.output());
        double level = mixer.level(firstPulse, secondPulse, heard(Channel.TRIANGLE, triangle.output()),
                heard(Channel.NOISE, noise.output()), heard(Channel.SAMPLES, dmc.output()));
        samples.add(isMuted(Channel.CARTRIDGE) ? level : level + cartridgeLevel, Mixer.pulseDifference(firstPulse, secondPulse));
    }

    /**
     * Chooses which sources reach the audio. The game cannot notice: a muted channel goes on working.
     */
    public void setMuted(Set<Channel> channels) {
        mutedChannels = channels.stream().mapToInt(Channel::mask).sum();
    }

    private boolean isMuted(Channel channel) {
        return (mutedChannels & channel.mask()) != 0;
    }

    private int heard(Channel channel, int output) {
        return isMuted(channel) ? 0 : output;
    }

    /**
     * Silences every channel and restarts the frame counter, as the console's reset button does.
     */
    public void reset() {
        writeRegister(STATUS_REGISTER, (byte) 0);
        frameIrqPending = false;
        frameIrqAcknowledged = false;
        frameCycle = CYCLES_BEFORE_FIRST_INSTRUCTION;
        oddCycle = false;
    }

    /**
     * Writes an APU register as seen by the CPU.
     * @param register The offset from $4000. Offsets that belong to other devices are ignored.
     */
    public void writeRegister(int register, byte data) {
        int value = data & 0xFF;
        if (register <= CHANNEL_REGISTERS_END) {
            writeChannel(register >> 2, register & 0b11, value);
        } else if (register == STATUS_REGISTER) {
            pulse1.length().setEnabled((value & 0x01) != 0);
            pulse2.length().setEnabled((value & 0x02) != 0);
            triangle.length().setEnabled((value & 0x04) != 0);
            noise.length().setEnabled((value & 0x08) != 0);
            dmc.setEnabled((value & 0x10) != 0, isGetCycle());
        } else if (register == FRAME_COUNTER_REGISTER) {
            writeFrameCounter(value);
        }
    }

    /**
     * Reads $4015: which channels are still playing and which IRQs are pending. Acknowledges the frame IRQ, whose flag
     * goes away when the next get cycle begins.
     */
    public byte readStatus() {
        int status = (pulse1.length().isActive() ? 0x01 : 0)
                | (pulse2.length().isActive() ? 0x02 : 0)
                | (triangle.length().isActive() ? 0x04 : 0)
                | (noise.length().isActive() ? 0x08 : 0)
                | (dmc.isActive() ? 0x10 : 0)
                | (frameIrqPending ? 0x40 : 0)
                | (dmc.irqPending() ? 0x80 : 0);
        frameIrqAcknowledged = true;
        return (byte) status;
    }

    /**
     * @return True while the frame counter or the DMC holds the CPU IRQ line.
     */
    public boolean irqPending() {
        return frameIrqPending && !frameIrqInhibited || dmc.irqPending();
    }

    /**
     * @return True in the first half of an APU cycle, in which a DMA can read, and false in the second one, in which it
     * can write.
     */
    public boolean isGetCycle() {
        return oddCycle;
    }

    /** @return Whether the DMC needs the bus to fetch a sample. */
    public boolean wantsSample() {
        return dmc.wantsSample();
    }

    /** @return Whether the DMC has already waited for the cycles that it needs after the CPU stops. */
    public boolean isReadyForSample() {
        return dmc.isReadyForSample();
    }

    /** Spends a cycle in which the CPU is stopped and the sample cannot be read yet. */
    public void waitForSample() {
        dmc.waitForSample();
    }

    public int sampleAddress() {
        return dmc.sampleAddress();
    }

    public void loadSample(byte sample) {
        dmc.loadSample(sample & 0xFF);
    }

    /**
     * Moves the audio produced since the last call into the given array, as signed 16-bit mono.
     * @return The number of samples copied.
     */
    public int drainSamples(short[] target) {
        return samples.drain(target);
    }

    /**
     * Like {@link #drainSamples(short[])}, and also takes how much louder the first pulse channel was than the second
     * one, for those who want to place them apart.
     */
    public int drainSamples(short[] target, short[] pulseDifference) {
        return samples.drain(target, pulseDifference);
    }

    private void writeChannel(int channel, int register, int value) {
        switch (channel) {
            case 0 -> pulse1.write(register, value);
            case 1 -> pulse2.write(register, value);
            case 2 -> triangle.write(register, value);
            case 3 -> noise.write(register, value);
            default -> dmc.write(register, value);
        }
    }

    /**
     * Restarts the sequence a few cycles later. Five-step mode also clocks every unit right away.
     */
    private void writeFrameCounter(int value) {
        fiveStepMode = (value & 0x80) != 0;
        frameIrqInhibited = (value & 0x40) != 0;
        if (frameIrqInhibited) {
            frameIrqPending = false;
        }
        frameCycle = -(oddCycle ? RESTART_DELAY_ON_ODD_CYCLE : RESTART_DELAY_ON_EVEN_CYCLE);
        if (fiveStepMode) {
            clockQuarterFrame();
            clockHalfFrame();
        }
    }

    /**
     * Four-step mode ends with an IRQ. Five-step mode is longer, never raises it and skips one quarter. The flag is set
     * in three cycles in a row, and the inhibit bit only has a say in the last one.
     */
    private void clockFrameCounter() {
        frameCycle++;
        int end = fiveStepMode ? timing.fiveStepEnd() : timing.fourStepEnd();
        if (frameCycle == timing.firstQuarter() || frameCycle == timing.thirdQuarter()) {
            clockQuarterFrame();
        } else if (frameCycle == timing.secondQuarter() || frameCycle == end) {
            clockQuarterFrame();
            clockHalfFrame();
        }
        if (frameCycle >= timing.fourStepEnd() - 1 && !fiveStepMode) {
            frameIrqPending = frameCycle <= end || !frameIrqInhibited;
        }
        if (frameCycle > end) {
            frameCycle = 0;
        }
    }

    private void clockQuarterFrame() {
        pulse1.clockQuarterFrame();
        pulse2.clockQuarterFrame();
        triangle.clockQuarterFrame();
        noise.clockQuarterFrame();
    }

    private void clockHalfFrame() {
        pulse1.clockHalfFrame();
        pulse2.clockHalfFrame();
        triangle.clockHalfFrame();
        noise.clockHalfFrame();
    }

    public void sync(StateStream state) {
        pulse1.sync(state);
        pulse2.sync(state);
        triangle.sync(state);
        noise.sync(state);
        dmc.sync(state);
        mixer.sync(state);
        samples.sync(state);
        oddCycle = state.sync(oddCycle);
        frameCycle = state.sync(frameCycle);
        fiveStepMode = state.sync(fiveStepMode);
        frameIrqInhibited = state.sync(frameIrqInhibited);
        frameIrqPending = state.sync(frameIrqPending);
        frameIrqAcknowledged = state.sync(frameIrqAcknowledged);
    }
}
