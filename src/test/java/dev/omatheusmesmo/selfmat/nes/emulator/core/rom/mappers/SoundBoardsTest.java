package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers;

import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.MirroringMode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Checks the boards of Namco, and the VRC7, against their documented registers. */
class SoundBoardsTest extends BoardTest {

    private static final int WAVES = 0x00;
    private static final int LAST_CHANNEL = 0x78;
    private static final int CYCLES_PER_UPDATE = 15;

    private void select(int register, int value) {
        write(0x8000, register);
        write(0x8001, value);
    }

    @Test
    @DisplayName("mapper 76 has four pattern windows of 2 KB")
    void largeWindows() throws IOException {
        load(76);
        select(0, 60);
        select(2, 5);
        select(3, 6);
        select(4, 7);
        select(5, 8);
        select(6, 3);
        select(7, 4);

        assertChr(10, 11, 12, 13, 14, 15, 16, 17);
        assertPrg(3, 4, 30, 31);
    }

    @Test
    @DisplayName("mappers 88 and 154 give each pattern table its own half of the ROM")
    void splitPatterns() throws IOException {
        for (int number : new int[] {88, 154}) {
            load(number);
            select(0, 0x44);
            select(1, 0x06);
            select(2, 0x01);
            select(5, 0x42);
            assertChr(4, 5, 6, 7, 0x41, chr(5), chr(6), 0x42);
        }
        write(0x8000, 0x40);
        assertEquals(MirroringMode.SINGLE_SCREEN_UPPER, mapper.getMirroringMode());
        write(0x8000, 0x00);
        assertEquals(MirroringMode.SINGLE_SCREEN_LOWER, mapper.getMirroringMode());
    }

    private int chr(int window) {
        return mapper.ppuRead(window * 0x400);
    }

    @Test
    @DisplayName("mapper 95 chooses the nametables with a bit of its pattern banks")
    void patternNametables() throws IOException {
        load(95);
        select(0, 0x20 | 4);
        select(1, 6);

        assertEquals(4, chr(0));
        assertEquals(6, chr(2));
        assertEquals(1, mapper.nametableBank(0));
        assertEquals(1, mapper.nametableBank(1));
        assertEquals(0, mapper.nametableBank(2));
        assertEquals(0, mapper.nametableBank(3));
    }

    @Test
    @DisplayName("mapper 210 only changes the mirroring once the game uses those bits")
    void namco175() throws IOException {
        load(210);
        MirroringMode wired = mapper.getMirroringMode();
        write(0x8800, 9);
        write(0xE000, 5);
        write(0xE800, 6);
        write(0xF000, 7);

        assertPrg(5, 6, 7, 31);
        assertChr(0, 9, 2, 3, 4, 5, 6, 7);
        assertEquals(wired, mapper.getMirroringMode());
        write(0xE000, 0xC5);
        assertEquals(MirroringMode.HORIZONTAL, mapper.getMirroringMode());
        write(0xE000, 0x05);
        assertEquals(MirroringMode.SINGLE_SCREEN_LOWER, mapper.getMirroringMode());
    }

    @Test
    @DisplayName("the Namco 163 shows the ROM or the memory of the console in any window")
    void namco163Windows() throws IOException {
        load(19);
        byte[] vram = new byte[0x1000];
        write(0xC000, 0xE0);
        write(0xC800, 0xE1);
        write(0xD000, 0xE0);
        write(0xD800, 9);
        mapper.writeNametable(0x405, (byte) 77, vram);
        mapper.writeNametable(0xC05, (byte) 78, vram);
        write(0x8800, 0xE1);
        write(0xE800, 0x40 | 6);
        assertEquals((byte) (0xE1 % 128), mapper.ppuRead(0x405));

        write(0xE800, 6);

        assertEquals(77, mapper.ppuRead(0x405));
        assertEquals(77, mapper.readNametable(0x405, vram));
        assertEquals(0, mapper.readNametable(0x005, vram));
        assertEquals(9, mapper.readNametable(0xC05, vram));
        assertPrg(0, 6, 30, 31);
    }

    @Test
    @DisplayName("the Namco 163 counts up to $7FFF, and its RAM needs a key")
    void namco163CounterAndRam() throws IOException {
        load(19);
        write(0x5000, 0xF0);
        write(0x5800, 0xFF);
        assertEquals(15, cyclesUntilIrq(100));
        assertEquals((byte) 0xFF, mapper.cpuRead(0x5000));
        write(0x5800, 0x7F);
        assertFalse(mapper.irqPending());
        assertEquals(NEVER, cyclesUntilIrq(0x10000));

        write(0x6000, 1);
        write(0xF800, 0x42);
        write(0x6000, 2);
        write(0x6800, 3);
        assertEquals(2, mapper.cpuRead(0x6000));
        assertEquals(0, mapper.cpuRead(0x6800));
    }

    @Test
    @DisplayName("the Namco 163 plays the wave in its memory, which is saved with the RAM")
    void namco163Sound() throws IOException {
        load(19);
        writeSound(WAVES, 0x8F, 0x18);
        writeSound(LAST_CHANNEL, 0, 0, 0, 0, 0xFC | 1, 0, WAVES, 0x0F);

        double[] levels = new double[8];
        for (int update = 0; update < levels.length; update++) {
            for (int cycle = 0; cycle < CYCLES_PER_UPDATE; cycle++) {
                mapper.clock();
            }
            levels[update] = mapper.audioLevel();
        }
        double peak = levels[3];
        assertTrue(peak > 0);
        assertArrayEquals(new double[] {0, 0, -peak, peak, 0, 0, -peak, peak}, levels, 1e-9);

        write(0xF800, 0x80 | 0x7F);
        assertEquals(0x0F, mapper.cpuRead(0x4800));
        assertEquals((byte) 0x8F, mapper.cpuRead(0x4800));
        assertEquals(0x2000 + 128, mapper.saveMemory().length);
        assertEquals((byte) 0x8F, mapper.saveMemory()[0x2000]);

        write(0xE000, 0x40);
        assertEquals(0, mapper.audioLevel());
    }

    private void writeSound(int address, int... values) {
        write(0xF800, 0x80 | address);
        write(0x4800, values);
    }

    @Test
    @DisplayName("the VRC7 takes its registers from the address lines of both of its boards")
    void vrc7Registers() throws IOException {
        load(85);
        for (int line : new int[] {0x08, 0x10}) {
            write(0x8000, line);
            write(0x8000 | line, 4);
            write(0x9000, 5);
            write(0xA000 | line, 50);
            write(0xD000, 51);
            assertPrg(line, 4, 5, 31);
            assertChr(0, 50, 2, 3, 4, 5, 51, 7);
            write(0xE000 | line, 0xF0);
            write(0xF000, 0b110);
            assertEquals(16, cyclesUntilIrq(100));
            write(0xF000 | line, 0);
            assertFalse(mapper.irqPending());
        }
        write(0x6000, 7);
        write(0xE000, 0x81);
        assertEquals(0, mapper.cpuRead(0x6000));
        write(0x6000, 7);
        assertEquals(7, mapper.cpuRead(0x6000));
        assertEquals(MirroringMode.HORIZONTAL, mapper.getMirroringMode());
    }

    @Test
    @DisplayName("the VRC7 plays a note with the right pitch and volume, and lets it fade")
    void vrc7Sound() throws IOException {
        load(85);
        int[] sine = {0x21, 0x21, 0x3F, 0x00, 0xF0, 0xF0, 0x0F, 0x0F};
        for (int register = 0; register < sine.length; register++) {
            writeFm(register, sine[register]);
        }
        writeFm(0x30, 0x00);
        writeFm(0x10, 0x00);
        writeFm(0x20, 0x10 | 4 << 1 | 1);
        listen(20_000);
        int cyclesPerWave = 128 * 36;

        double loud = listen(10 * cyclesPerWave);
        assertEquals(10, waves, 1);
        writeFm(0x30, 0x02);
        listen(cyclesPerWave);
        double quiet = listen(cyclesPerWave);
        assertEquals(0.20, loud, 0.01);
        assertEquals(6, 20 * Math.log10(loud / quiet), 0.2);

        writeFm(0x20, 4 << 1 | 1);
        listen(200_000);
        assertEquals(0, listen(cyclesPerWave));
        writeFm(0x20, 0x10 | 4 << 1 | 1);
        listen(20_000);
        assertTrue(listen(cyclesPerWave) > 0);
        write(0xE000, 0x40);
        assertEquals(0, listen(cyclesPerWave));
    }

    private int waves;

    private void writeFm(int register, int value) {
        write(0x9010, register);
        write(0x9030, value);
    }

    /** Counts the waves, and @return the peak of the sound. */
    private double listen(int cycles) {
        waves = 0;
        double peak = 0;
        double last = mapper.audioLevel();
        for (int cycle = 0; cycle < cycles; cycle++) {
            mapper.clock();
            double level = mapper.audioLevel();
            waves += last < 0 && level >= 0 ? 1 : 0;
            peak = Math.max(peak, level);
            last = level;
        }
        return peak;
    }
}
