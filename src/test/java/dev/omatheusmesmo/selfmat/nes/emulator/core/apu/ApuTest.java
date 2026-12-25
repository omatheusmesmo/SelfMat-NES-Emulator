package dev.omatheusmesmo.selfmat.nes.emulator.core.apu;

import dev.omatheusmesmo.selfmat.nes.emulator.core.Region;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Drives the APU only through its registers and checks the status register, the IRQ line and the audio.
 */
class ApuTest {

    private static final int STATUS = 0x15;
    private static final int FRAME_COUNTER = 0x17;
    private static final int CPU_FREQUENCY = 1_789_773;
    private static final int CPU_CYCLES_PER_CHUNK = CPU_FREQUENCY / 20;
    private static final int FRAME_IRQ = 0x40;
    private static final int DMC_IRQ = 0x80;

    private Apu apu;
    private int dmcFetches;

    @BeforeEach
    void powerOn() {
        dmcFetches = 0;
        apu = new Apu(new Apu.Timing(Region.NTSC));
        write(FRAME_COUNTER, 0x40);
    }

    private void write(int register, int value) {
        apu.writeRegister(register, (byte) value);
    }

    private void clock(int cycles) {
        for (int i = 0; i < cycles; i++) {
            apu.clock(0);
            if (apu.wantsSample()) {
                feedSample();
            }
        }
    }

    /** Stands in for the DMA unit, with a CPU that can always stop. */
    private void feedSample() {
        if (apu.isGetCycle() && apu.isReadyForSample()) {
            dmcFetches++;
            apu.loadSample((byte) 0xFF);
        } else {
            apu.waitForSample();
        }
    }

    private int status() {
        return apu.readStatus() & 0xFF;
    }

    /**
     * Records half a second, after letting the previous settings fade out for a moment.
     */
    private double[] record() {
        short[] chunk = new short[Apu.SAMPLE_RATE / 10];
        clock(CPU_CYCLES_PER_CHUNK);
        apu.drainSamples(chunk);
        double[] audio = new double[Apu.SAMPLE_RATE];
        int length = 0;
        for (int i = 0; i < 10; i++) {
            clock(CPU_CYCLES_PER_CHUNK);
            int count = apu.drainSamples(chunk);
            for (int j = 0; j < count; j++) {
                audio[length++] = chunk[j];
            }
        }
        return java.util.Arrays.copyOf(audio, length);
    }

    private static double loudness(double[] audio) {
        double sum = 0;
        for (double sample : audio) {
            sum += sample * sample;
        }
        return Math.sqrt(sum / audio.length);
    }

    private static double frequency(double[] audio) {
        int risingCrossings = 0;
        for (int i = 1; i < audio.length; i++) {
            if (audio[i - 1] < 0 && audio[i] >= 0) {
                risingCrossings++;
            }
        }
        return (double) risingCrossings * Apu.SAMPLE_RATE / audio.length;
    }

    @Test
    @DisplayName("a pulse with period 253 plays the note A4 at 440 Hz")
    void pulsePitch() {
        write(STATUS, 0x01);
        write(0x00, 0xBF);
        write(0x02, 253);
        write(0x03, 0);

        double[] audio = record();

        assertEquals(440, frequency(audio), 4);
        assertTrue(loudness(audio) > 1000);
    }

    @Test
    @DisplayName("the triangle plays one octave below a pulse with the same period")
    void trianglePitch() {
        write(STATUS, 0x04);
        write(0x08, 0xFF);
        write(0x0A, 253);
        write(0x0B, 0);

        double[] audio = record();

        assertEquals(220, frequency(audio), 4);
        assertTrue(loudness(audio) > 1000);
    }

    @Test
    @DisplayName("noise is audible and has no steady pitch at the note frequencies")
    void noiseIsAudible() {
        write(STATUS, 0x08);
        write(0x0C, 0x3F);
        write(0x0E, 0x04);
        write(0x0F, 0);

        double[] audio = record();

        assertTrue(loudness(audio) > 500);
        assertTrue(frequency(audio) > 1000);
    }

    @Test
    @DisplayName("a muted channel is not heard, and the game cannot tell")
    void mutedChannel() {
        write(STATUS, 0x08);
        write(0x0C, 0x3F);
        write(0x0E, 0x04);
        write(0x0F, 0);
        apu.setMuted(EnumSet.of(Channel.NOISE));

        assertEquals(0, loudness(record()), 1);
        assertEquals(0x08, status());

        apu.setMuted(EnumSet.of(Channel.TRIANGLE));
        assertTrue(loudness(record()) > 500);
    }

    @Test
    @DisplayName("the difference between the pulses tells which one plays")
    void pulseDifference() {
        short[] sound = new short[Apu.SAMPLE_RATE / 10];
        short[] difference = new short[sound.length];
        for (int pulse = 0; pulse < 2; pulse++) {
            write(STATUS, 1 << pulse);
            write(4 * pulse, 0xBF);
            write(4 * pulse + 2, 0xFD);
            write(4 * pulse + 3, 0);
            clock(CPU_CYCLES_PER_CHUNK);
            apu.drainSamples(sound, difference);
            clock(CPU_CYCLES_PER_CHUNK);
            int count = apu.drainSamples(sound, difference);

            double agreement = 0;
            for (int i = 0; i < count; i++) {
                agreement += (double) sound[i] * difference[i];
            }
            assertEquals(pulse == 0 ? 1 : -1, Math.signum(agreement), "pulse " + pulse);
        }
    }

    @Test
    @DisplayName("the audio is silent while no channel plays")
    void silence() {
        assertEquals(0, loudness(record()), 1);
    }

    @Test
    @DisplayName("the APU produces audio at the advertised sample rate")
    void sampleRate() {
        assertEquals(Apu.SAMPLE_RATE / 2, record().length, 5);
    }

    @Test
    @DisplayName("the length counter ends the note after its number of half frames")
    void lengthCounter() {
        write(STATUS, 0x01);
        write(0x00, 0x1F);
        write(0x03, 3 << 3);

        clock(15_000);
        assertEquals(0x01, status());
        clock(15_000);
        assertEquals(0x00, status());
    }

    @Test
    @DisplayName("disabling a channel cuts its note, and notes are ignored while it is disabled")
    void disablingChannel() {
        write(STATUS, 0x0F);
        for (int register : new int[]{0x03, 0x07, 0x0B, 0x0F}) {
            write(register, 0x08);
        }
        assertEquals(0x0F, status());

        write(STATUS, 0x05);
        assertEquals(0x05, status());

        write(0x07, 0x08);
        assertEquals(0x05, status());
    }

    @Test
    @DisplayName("the envelope fades a note out")
    void envelopeDecays() {
        write(STATUS, 0x01);
        write(0x00, 0x80);
        write(0x02, 253);
        write(0x03, 1 << 3);
        clock(30_000);
        apu.drainSamples(new short[Apu.SAMPLE_RATE]);

        record();

        assertEquals(0, loudness(record()), 1);
        assertEquals(0x01, status() & 0x01);
    }

    @Test
    @DisplayName("the sweep raises the pitch over time")
    void sweepUp() {
        write(STATUS, 0x01);
        write(0x00, 0xBF);
        write(0x01, 0xF9 + 2);
        write(0x02, 0xFF);
        write(0x03, 1);

        double before = frequency(record());
        double after = frequency(record());

        assertTrue(after > before * 1.2, before + " Hz, then " + after + " Hz");
    }

    @Test
    @DisplayName("four-step mode raises an IRQ every frame until the status is read")
    void frameIrq() {
        write(FRAME_COUNTER, 0x00);
        clock(29_800);
        assertFalse(apu.irqPending());

        clock(100);
        assertTrue(apu.irqPending());
        assertEquals(FRAME_IRQ, status());
        clock(2);
        assertFalse(apu.irqPending());
    }

    @Test
    @DisplayName("neither the inhibit bit nor five-step mode allow the frame IRQ")
    void frameIrqDisabled() {
        write(FRAME_COUNTER, 0x40);
        clock(80_000);
        assertFalse(apu.irqPending());

        write(FRAME_COUNTER, 0x80);
        clock(80_000);
        assertFalse(apu.irqPending());
    }

    @Test
    @DisplayName("the DMC fetches its whole sample and then raises its IRQ")
    void dmcPlaysSample() {
        write(0x10, 0x8F);
        write(0x13, 1);
        write(STATUS, 0x10);
        assertEquals(0x10, status());

        clock(54 * 8 * 18);

        assertEquals(17, dmcFetches);
        assertEquals(DMC_IRQ, status());
        write(STATUS, 0x00);
        assertFalse(apu.irqPending());
    }

    @Test
    @DisplayName("a looping DMC sample restarts and never raises the IRQ")
    void dmcLoops() {
        write(0x10, 0x4F);
        write(0x13, 0);
        write(STATUS, 0x10);

        clock(54 * 8 * 10);

        assertTrue(dmcFetches >= 10);
        assertEquals(0x10, status());
    }

    @Test
    @DisplayName("the mixer output is within 0 and 1 and matches the documented full-volume pulse level")
    void mixerRange() {
        assertEquals(0, new Mixer().level(0, 0, 0, 0, 0));
        assertEquals(0.258, new Mixer().level(15, 15, 0, 0, 0), 0.001);
        assertTrue(new Mixer().level(15, 15, 15, 15, 127) <= 1.01);
    }
}
