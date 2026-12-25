package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.sunsoft;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class Sunsoft5bAudioTest {

    private static final int TONE_ONLY_ON_A = 0b111110;
    private static final int NOTHING_ENABLED = 0b111111;
    private static final int CYCLES_PER_TICK = 16;
    private static final int RAMP_TICKS = 32;

    private final Sunsoft5bAudio audio = new Sunsoft5bAudio();

    @BeforeEach
    void reset() {
        audio.reset();
    }

    private void write(int register, int value) {
        audio.select(register);
        audio.write(value);
    }

    private void runTicks(int ticks) {
        for (int cycle = 0; cycle < ticks * CYCLES_PER_TICK; cycle++) {
            audio.clock();
        }
    }

    @Test
    @DisplayName("a tone lasts 32 CPU cycles for each unit of its period")
    void toneFrequency() {
        write(0x0, 10);
        write(0x7, TONE_ONLY_ON_A);
        write(0x8, 0x0F);

        int changes = 0;
        double previous = audio.level();
        for (int cycle = 0; cycle < 32 * 10 * 50; cycle++) {
            audio.clock();
            changes += audio.level() != previous ? 1 : 0;
            previous = audio.level();
        }
        assertEquals(2 * 50, changes);
    }

    @Test
    @DisplayName("each volume step is 3 dB and volume 0 is silent")
    void logarithmicVolume() {
        write(0x7, NOTHING_ENABLED);
        write(0x8, 15);
        runTicks(1);
        double loudest = audio.level();
        write(0x8, 14);
        runTicks(1);
        assertEquals(-3, 20 * Math.log10(audio.level() / loudest), 0.001);
        write(0x8, 0);
        runTicks(1);
        assertEquals(0, audio.level());
    }

    @Test
    @DisplayName("after the first ramp the envelope repeats, bounces or holds")
    void envelopeShapes() {
        assertEnvelope(0x0, false, false);
        assertEnvelope(0x4, false, false);
        assertEnvelope(0x8, true, true);
        assertEnvelope(0x9, false, false);
        assertEnvelope(0xA, false, true);
        assertEnvelope(0xB, true, true);
        assertEnvelope(0xC, false, false);
        assertEnvelope(0xD, true, true);
        assertEnvelope(0xE, true, false);
        assertEnvelope(0xF, false, false);
    }

    private void assertEnvelope(int shape, boolean loudAfterRamp, boolean loudAfterTwoRamps) {
        write(0x7, NOTHING_ENABLED);
        write(0x8, 0x10);
        write(0xB, 1);
        write(0xD, shape);

        runTicks(RAMP_TICKS + 1);
        assertEquals(loudAfterRamp, audio.level() > 0.3, "shape " + shape + " after one ramp");
        runTicks(RAMP_TICKS);
        assertEquals(loudAfterTwoRamps, audio.level() > 0.3, "shape " + shape + " after two ramps");
    }

    @Test
    @DisplayName("a selection with the upper bits set blocks the writes")
    void writeProtection() {
        write(0x7, NOTHING_ENABLED);
        audio.select(0x18);
        audio.write(15);
        runTicks(1);
        assertEquals(0, audio.level());
        write(0x8, 15);
        runTicks(1);
        assertTrue(audio.level() > 0);
    }
}
