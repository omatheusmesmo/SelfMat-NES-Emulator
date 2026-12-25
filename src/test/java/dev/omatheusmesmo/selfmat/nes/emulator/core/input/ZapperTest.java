package dev.omatheusmesmo.selfmat.nes.emulator.core.input;

import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.Ppu;
import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.PpuBus;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.InesImage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ZapperTest {

    private static final int LIGHT_MISSING = 0x08;
    private static final int TRIGGER = 0x10;
    private static final int SCANLINES = 262;

    @TempDir
    Path directory;

    private final Zapper zapper = new Zapper();
    private Ppu ppu;

    @BeforeEach
    void createPpu() throws IOException {
        ppu = new Ppu(new PpuBus(InesImage.load(directory, 1, 1, 0, 0)));
    }

    @Test
    @DisplayName("white is seen for 26 scanlines from the place where the gun points, and darker shades for less")
    void lightLasts() {
        zapper.aimAt(128, 100);

        assertEquals(26, linesOfLight(0xFFFFFF), 1);
        assertEquals(24, linesOfLight(0xADADAD), 1);
        assertEquals(19, linesOfLight(0x666666), 1);
        assertEquals(0, linesOfLight(0x000000));
    }

    @Test
    @DisplayName("nothing is seen before the beam arrives, nor with the gun away from the screen")
    void seesOnlyWhatTheBeamDrew() {
        zapper.aimAt(128, 100);
        goTo(90);
        Arrays.fill(ppu.frameBuffer(), 0xFFFFFF);
        assertEquals(LIGHT_MISSING, zapper.read(ppu));
        goTo(105);
        Arrays.fill(ppu.frameBuffer(), 0xFFFFFF);
        assertEquals(0, zapper.read(ppu));
        zapper.aimAway();
        assertEquals(LIGHT_MISSING, zapper.read(ppu));
    }

    @Test
    @DisplayName("the trigger switch closes for some frames and goes back by itself")
    void trigger() {
        zapper.pullTrigger();
        zapper.startFrame();
        int frames = 0;
        while ((zapper.read(ppu) & TRIGGER) != 0) {
            zapper.startFrame();
            frames++;
        }
        assertEquals(5, frames);
    }

    /** The PPU draws its own background color all the time, so the picture is painted again before each line. */
    private int linesOfLight(int color) {
        int lines = 0;
        for (int line = 0; line < SCANLINES; line++) {
            goTo(line);
            Arrays.fill(ppu.frameBuffer(), color);
            if ((zapper.read(ppu) & LIGHT_MISSING) == 0) {
                lines++;
            }
        }
        return lines;
    }

    private void goTo(int line) {
        do {
            ppu.clock();
        } while (ppu.scanline() != line || ppu.dot() != 340);
    }
}
