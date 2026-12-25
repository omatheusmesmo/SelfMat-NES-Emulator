package dev.omatheusmesmo.selfmat.nes.emulator.ui.sound;

import dev.omatheusmesmo.selfmat.nes.emulator.core.apu.Apu;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SoundEffectsTest {

    private static final int SECOND = Apu.SAMPLE_RATE;
    private static final int LEFT = 0;
    private static final int RIGHT = 1;

    @Test
    @DisplayName("the original profile gives both sides exactly the sound of the console")
    void originalIsUntouched() {
        short[] sound = wave(440, 9000);
        short[] stereo = process(SoundProfile.ORIGINAL, sound, wave(300, 5000));

        for (int i = 0; i < SECOND; i++) {
            assertEquals(sound[i], stereo[2 * i + LEFT]);
            assertEquals(sound[i], stereo[2 * i + RIGHT]);
        }
    }

    @Test
    @DisplayName("stereo moves the pulses apart, and both sides together are still the original sound")
    void stereoKeepsTheMix() {
        short[] firstPulse = wave(440, 9000);
        short[] stereo = process(new SoundProfile(Tone.CONSOLE, Stereo.WIDE, Echo.OFF), firstPulse, firstPulse);

        assertTrue(loudness(stereo, LEFT, 0) > 3 * loudness(stereo, RIGHT, 0));
        for (int i = 0; i < SECOND; i++) {
            assertEquals(firstPulse[i], (stereo[2 * i + LEFT] + stereo[2 * i + RIGHT]) / 2.0, 1);
        }
    }

    @Test
    @DisplayName("each tone changes the frequencies that it promises")
    void tones() {
        assertTrue(gain(Tone.TELEVISION, 60) < 0.2);
        assertEquals(Tone.TELEVISION.gain(), gain(Tone.TELEVISION, 1000), 0.05);
        assertTrue(gain(Tone.TELEVISION, 12_000) < 0.3);

        assertEquals(1, gain(Tone.SOFT, 200), 0.02);
        assertTrue(gain(Tone.SOFT, 12_000) < 0.3);

        assertTrue(gain(Tone.BASS, 60) > 2 * gain(Tone.BASS, 2000));
    }

    @Test
    @DisplayName("an echo goes on after the sound, differs between the sides, and dies away")
    void echoDiesAway() {
        short[] burst = new short[4 * SECOND];
        System.arraycopy(wave(440, 9000), 0, burst, 0, SECOND / 2);

        for (Echo echo : new Echo[] {Echo.ROOM, Echo.HALL}) {
            short[] stereo = process(new SoundProfile(Tone.CONSOLE, Stereo.OFF, echo), burst, new short[burst.length]);

            assertTrue(loudness(stereo, LEFT, SECOND / 2) > 20, echo.name());
            assertTrue(loudness(stereo, LEFT, 3 * SECOND) < 2, echo.name());
            assertTrue(isDifferent(stereo, SECOND / 2), echo.name());
        }
    }

    @Test
    @DisplayName("sound at full strength never wraps around, with any choice")
    void neverOverflows() {
        short[] loud = new short[SECOND];
        for (int i = 0; i < loud.length; i++) {
            loud[i] = i / 100 % 2 == 0 ? Short.MAX_VALUE : Short.MIN_VALUE;
        }
        short[] stereo = process(new SoundProfile(Tone.CONSOLE, Stereo.WIDE, Echo.OFF), loud, loud);
        for (int i = 0; i < SECOND; i++) {
            assertEquals(Integer.signum(loud[i]), Integer.signum(stereo[2 * i + LEFT]));
        }
    }

    private static double gain(Tone tone, double frequency) {
        short[] stereo = process(new SoundProfile(tone, Stereo.OFF, Echo.OFF), wave(frequency, 9000), new short[SECOND]);
        return loudness(stereo, LEFT, SECOND / 2) / (9000 / Math.sqrt(2));
    }

    private static short[] process(SoundProfile profile, short[] sound, short[] difference) {
        SoundEffects effects = new SoundEffects();
        effects.setProfile(profile);
        short[] stereo = new short[2 * sound.length];
        effects.process(sound, difference, sound.length, stereo);
        return stereo;
    }

    private static short[] wave(double frequency, double amplitude) {
        short[] samples = new short[SECOND];
        for (int i = 0; i < samples.length; i++) {
            samples[i] = (short) (amplitude * Math.sin(2 * Math.PI * frequency * i / SECOND));
        }
        return samples;
    }

    /** @return The root mean square of a tenth of a second. */
    private static double loudness(short[] stereo, int side, int start) {
        double sum = 0;
        for (int i = start; i < start + SECOND / 10; i++) {
            double sample = stereo[2 * i + side];
            sum += sample * sample;
        }
        return Math.sqrt(sum / (SECOND / 10.0));
    }

    private static boolean isDifferent(short[] stereo, int start) {
        for (int i = start; i < start + SECOND / 10; i++) {
            if (stereo[2 * i + LEFT] != stereo[2 * i + RIGHT]) {
                return true;
            }
        }
        return false;
    }
}
