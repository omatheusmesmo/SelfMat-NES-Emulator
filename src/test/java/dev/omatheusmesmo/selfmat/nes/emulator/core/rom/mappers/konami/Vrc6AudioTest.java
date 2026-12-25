package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.konami;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

class Vrc6AudioTest {

    private final Vrc6Audio audio = new Vrc6Audio();

    /** @return The output in steps of the converter, without the inversion. */
    private int steps() {
        return (int) Math.round(-audio.level() * 100);
    }

    private int cyclesWithSound(int cycles) {
        int loud = 0;
        for (int cycle = 0; cycle < cycles; cycle++) {
            audio.clock();
            loud += steps() > 0 ? 1 : 0;
        }
        return loud;
    }

    @Test
    @DisplayName("a pulse repeats every 16 steps and stays on for as many of them as its duty says")
    void pulseDuty() {
        audio.write(0x9, 0, 0x3F);
        audio.write(0x9, 1, 9);
        audio.write(0x9, 2, 0x80);

        assertEquals(4 * 10, cyclesWithSound(16 * 10));
        audio.write(0x9, 0, 0x8F);
        assertEquals(16 * 10, cyclesWithSound(16 * 10));
    }

    @Test
    @DisplayName("the sawtooth climbs six times and falls on the last of its 14 steps")
    void sawSteps() {
        audio.write(0xB, 0, 0x08);
        audio.write(0xB, 2, 0x80);

        int[] ramp = new int[15];
        for (int step = 0; step < ramp.length; step++) {
            ramp[step] = steps();
            audio.clock();
        }
        assertArrayEquals(new int[]{0, 0, 1, 1, 2, 2, 3, 3, 4, 4, 5, 5, 6, 6, 0}, ramp);
    }

    @Test
    @DisplayName("the halt bit freezes the waves in their current state")
    void halt() {
        audio.write(0xB, 0, 0x08);
        audio.write(0xB, 2, 0x80);
        cyclesWithSound(4);
        audio.write(0x9, 3, 1);
        cyclesWithSound(100);
        assertEquals(2, steps());
    }
}
