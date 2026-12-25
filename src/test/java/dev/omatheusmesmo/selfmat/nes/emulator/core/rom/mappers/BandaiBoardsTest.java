package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Checks the boards of Bandai, and talks to their serial memories one bit at a time, as the games do. */
class BandaiBoardsTest extends BoardTest {

    private static final int CLOCK = 0x20;
    private static final int DATA = 0x40;
    private static final int DEVICE_WRITE = 0xA0;
    private static final int DEVICE_READ = 0xA1;

    private void lines(boolean clock, boolean data) {
        write(0x800D, (clock ? CLOCK : 0) | (data ? DATA : 0));
    }

    private boolean line() {
        return (mapper.cpuRead(0x6000) & 0x10) != 0;
    }

    private void start() {
        lines(false, true);
        lines(true, true);
        lines(true, false);
        lines(false, false);
    }

    private void stop() {
        lines(false, false);
        lines(true, false);
        lines(true, true);
    }

    private boolean clockBit(boolean bit) {
        lines(false, bit);
        lines(true, bit);
        boolean answer = line();
        lines(false, bit);
        return answer;
    }

    /** @return Whether the chip confirmed the byte. */
    private boolean send(int value) {
        for (int bit = 7; bit >= 0; bit--) {
            clockBit((value >> bit & 1) != 0);
        }
        return !clockBit(true);
    }

    private int receive(boolean last) {
        int value = 0;
        for (int bit = 0; bit < 8; bit++) {
            value = value << 1 | (clockBit(true) ? 1 : 0);
        }
        clockBit(last);
        return value;
    }

    @Test
    @DisplayName("the large serial memory keeps bytes, reads them in sequence and only answers to its own code")
    void largeEeprom() throws IOException {
        load(16);
        start();
        assertTrue(send(DEVICE_WRITE));
        assertTrue(send(0xFE));
        assertTrue(send(0x12));
        assertTrue(send(0xC5));
        assertTrue(send(0x81));
        stop();

        start();
        assertTrue(send(DEVICE_WRITE));
        assertTrue(send(0xFE));
        start();
        assertTrue(send(DEVICE_READ));
        assertArrayEquals(new int[] {0x12, 0xC5, 0x81}, new int[] {receive(false), receive(false), receive(true)});
        assertTrue(line());
        stop();

        start();
        assertFalse(send(0x50));
        byte[] saved = mapper.saveMemory();
        assertEquals(256, saved.length);
        assertArrayEquals(new byte[] {(byte) 0x81, 0x12, (byte) 0xC5}, new byte[] {saved[0], saved[0xFE], saved[0xFF]});
    }

    @Test
    @DisplayName("the small serial memory takes its address first, with the direction")
    void smallEeprom() throws IOException {
        load(159);
        start();
        assertTrue(send(0x15 << 1));
        assertTrue(send(0x9A));
        stop();
        start();
        assertTrue(send(0x15 << 1 | 1));
        assertEquals(0x9A, receive(true));
        stop();

        assertEquals(128, mapper.saveMemory().length);
        assertEquals((byte) 0x9A, mapper.saveMemory()[0x15]);
    }

    @Test
    @DisplayName("the newer chip starts its counter from the latch, and the older one writes it directly")
    void counters() throws IOException {
        load(159);
        write(0x8008, 3);
        write(0x8002, 40);
        write(0x800B, 0x02);
        write(0x800C, 0x01);
        write(0x800A, 1);
        assertPrg(6, 7, 30, 31);
        assertChr(0, 1, 40, 3, 4, 5, 6, 7);
        assertEquals(0x103, cyclesUntilIrq(1000));
        write(0x800A, 1);
        assertFalse(mapper.irqPending());
        assertEquals(0x103, cyclesUntilIrq(1000));

        load(16);
        write(0x6008, 3);
        write(0x600A, 1);
        write(0x600B, 9);
        write(0x600C, 0);
        assertPrg(6, 7, 30, 31);
        assertEquals(10, cyclesUntilIrq(1000));
    }

    @Test
    @DisplayName("mapper 153 has more program and a RAM that must be enabled")
    void batteryRam() throws IOException {
        load(153, 32, 0);
        assertPrg(0, 1, 30, 31);
        write(0x8003, 1);
        write(0x8008, 2);
        assertPrg(36, 37, 62, 63);

        write(0x6000, 5);
        write(0x800D, 0x20);
        assertEquals(0, mapper.cpuRead(0x6000));
        write(0x6000, 5);
        assertEquals(5, mapper.cpuRead(0x6000));
        assertPrg(36, 37, 62, 63);
    }
}
