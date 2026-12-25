package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import dev.omatheusmesmo.selfmat.nes.emulator.core.Nes;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.RomLoader;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RewindTest {

    private Nes nes;

    @BeforeEach
    void loadConsole() throws Exception {
        String rom = Paths.get(getClass().getResource("/nestest/nestest.nes").toURI()).toString();
        nes = new Nes(new RomLoader().loadRom(rom));
    }

    @Test
    @DisplayName("steps back through the exact states of the past, the latest first")
    void restoresThePast() {
        Rewind rewind = new Rewind(1 << 20);
        List<byte[]> past = new ArrayList<>();
        for (int frame = 0; frame < 40; frame++) {
            nes.runFrame();
            rewind.record(nes);
            if (frame % Rewind.FRAMES_BETWEEN_STATES == 0) {
                past.add(nes.saveState());
            }
        }
        for (byte[] state : past.reversed()) {
            assertTrue(rewind.stepBack(nes));
            assertArrayEquals(state, nes.saveState());
        }
        assertFalse(rewind.stepBack(nes));
    }

    @Test
    @DisplayName("forgets the oldest states when its memory is full")
    void forgetsTheOldest() {
        Rewind rewind = new Rewind(20_000);
        for (int frame = 0; frame < 400; frame++) {
            nes.runFrame();
            rewind.record(nes);
        }
        int steps = 0;
        while (rewind.stepBack(nes)) {
            steps++;
        }
        assertTrue(steps > 1 && steps < 200, steps + " steps");
        assertTrue(nes.ppu().frameCount() > 10);
    }

    @Test
    @DisplayName("faster sound keeps its shape in fewer samples")
    void speedsUpSound() {
        short[] samples = {10, 20, 30, 40, -10, -20, -30, -40, 7};
        assertEquals(2, GameSession.speedUp(samples, samples.length, 4));
        assertEquals(25, samples[0]);
        assertEquals(-25, samples[1]);
    }
}
