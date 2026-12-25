package dev.omatheusmesmo.selfmat.nes.emulator.core;

import dev.omatheusmesmo.selfmat.nes.emulator.core.apu.Apu;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.RomLoader;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RegionTest {

    @Test
    @DisplayName("each console gives the game its own time between pictures")
    void cyclesPerFrame() throws Exception {
        assertEquals(29_780.5, cyclesPerFrame(Region.NTSC), 0.2);
        assertEquals(33_247.5, cyclesPerFrame(Region.PAL), 0.2);
        assertEquals(35_464, cyclesPerFrame(Region.DENDY), 0.2);
    }

    @Test
    @DisplayName("each console shows its pictures at the speed of its television")
    void framesPerSecond() {
        assertEquals(60.0988, Region.NTSC.framesPerSecond(), 0.0001);
        assertEquals(50.0070, Region.PAL.framesPerSecond(), 0.0001);
        assertEquals(50.0070, Region.DENDY.framesPerSecond(), 0.0001);
    }

    @Test
    @DisplayName("a state saved on one console does not load on another")
    void statesBelongToARegion() throws Exception {
        byte[] state = console(Region.PAL).saveState();
        assertThrows(IllegalArgumentException.class, () -> console(Region.NTSC).loadState(state));
    }

    @Test
    @DisplayName("the sound of each console lasts as long as its pictures")
    void soundKeepsUpWithThePicture() throws Exception {
        for (Region region : Region.values()) {
            Nes nes = console(region);
            short[] samples = new short[Apu.SAMPLE_RATE / 10];
            int total = 0;
            for (int i = 0; i < 100; i++) {
                nes.runFrame();
                total += nes.apu().drainSamples(samples);
            }
            assertEquals(Apu.SAMPLE_RATE * 100 / region.framesPerSecond(), total, 20, region.name());
        }
    }

    private static double cyclesPerFrame(Region region) throws Exception {
        Nes nes = console(region);
        for (int i = 0; i < 10; i++) {
            nes.runFrame();
        }
        long start = nes.cpuCycles();
        for (int i = 0; i < 20; i++) {
            nes.runFrame();
        }
        return (nes.cpuCycles() - start) / 20.0;
    }

    private static Nes console(Region region) throws Exception {
        String rom = Paths.get(RegionTest.class.getResource("/nestest/nestest.nes").toURI()).toString();
        return new Nes(new RomLoader().loadRom(rom), region);
    }
}
