package dev.omatheusmesmo.selfmat.nes.emulator.core.disk;

import dev.omatheusmesmo.selfmat.nes.emulator.core.Nes;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.ICartridge;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.RomLoader;
import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DiskSystemTest {

    private static final int READ = 0x2D;
    private static final int READ_BLOCK = READ | 0x40;
    private static final int WRITE = 0x29;
    private static final int WRITE_BLOCK = WRITE | 0x40;
    private static final int WRITE_CHECKSUM = WRITE_BLOCK | 0x10;
    private static final int FRAME_CYCLES = 29_780;
    private static final int SWAP_CYCLES = 2_000_000;

    @TempDir
    Path directory;

    private final RamAdapter adapter = adapter(side("ONE"), side("TWO"));

    private static byte[] side(String name) {
        ByteArrayOutputStream side = new ByteArrayOutputStream();
        side.writeBytes("\u0001*NINTENDO-HVC*".getBytes(StandardCharsets.ISO_8859_1));
        side.writeBytes(Arrays.copyOf(name.getBytes(StandardCharsets.ISO_8859_1), 41));
        side.writeBytes(new byte[] {2, 1});
        side.writeBytes(new byte[] {3, 0, 7, 'F', 'I', 'L', 'E', ' ', ' ', ' ', ' ', 0, 0x60, 3, 0, 0});
        side.writeBytes(new byte[] {4, 10, 20, 30});
        return Arrays.copyOf(side.toByteArray(), DiskImage.SIDE_BYTES);
    }

    private static RamAdapter adapter(byte[]... sides) {
        ByteArrayOutputStream file = new ByteArrayOutputStream();
        for (byte[] side : sides) {
            file.writeBytes(side);
        }
        byte[] content = file.toByteArray();
        try {
            DiskImage image = DiskImage.read(Arrays.copyOf(content, 16), new ByteArrayInputStream(content, 16, content.length));
            RamAdapter adapter = new RamAdapter(new byte[RamAdapter.BIOS_BYTES], image);
            adapter.cpuWrite(0x4023, (byte) 0x83);
            return adapter;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private void write(int address, int value) {
        adapter.cpuWrite(address, (byte) value);
    }

    private int read(int address) {
        return adapter.cpuRead(address) & 0xFF;
    }

    private void run(int cycles) {
        for (int i = 0; i < cycles; i++) {
            adapter.clock();
        }
    }

    private void waitForByte() {
        for (int cycles = 0; !adapter.irqPending(); cycles++) {
            assertTrue(cycles < 20 * FRAME_CYCLES, "no byte came");
            adapter.clock();
        }
    }

    private void startDisk(int control) {
        write(0x4025, 0x26);
        write(0x4025, control);
        for (int cycles = 0; (read(0x4032) & 0b010) != 0; cycles++) {
            assertTrue(cycles < 10 * FRAME_CYCLES, "the disk never got ready");
            adapter.clock();
        }
    }

    /** Reads the next block as the BIOS does, with an interrupt for each byte. */
    private byte[] readBlock(int length) {
        write(0x4025, READ_BLOCK | 0x80);
        byte[] block = new byte[length];
        for (int i = 0; i < length; i++) {
            waitForByte();
            block[i] = (byte) read(0x4031);
        }
        for (int i = 0; i < 2; i++) {
            waitForByte();
            read(0x4031);
        }
        assertEquals(0, read(0x4030) & 0x10, "wrong checksum");
        write(0x4025, READ);
        return block;
    }

    private void writeBlock(int... block) {
        run(150 * 122);
        write(0x4024, 0x80);
        write(0x4025, WRITE_BLOCK | 0x80);
        waitForByte();
        for (int value : block) {
            write(0x4024, value);
            waitForByte();
        }
        write(0x4025, WRITE_CHECKSUM | 0x80);
        for (int i = 0; i < 2; i++) {
            waitForByte();
            write(0x4024, 0);
        }
        write(0x4025, WRITE);
    }

    private String nameOfSide() {
        startDisk(READ);
        return new String(readBlock(56), 15, 3, StandardCharsets.ISO_8859_1);
    }

    @Test
    @DisplayName("the blocks of a side come by one after the other, with their checksums")
    void readsBlocks() {
        assertEquals("ONE", nameOfSide());
        assertArrayEquals(new byte[] {2, 1}, readBlock(2));
        assertEquals(7, readBlock(16)[2]);
        assertArrayEquals(new byte[] {4, 10, 20, 30}, readBlock(4));
    }

    @Test
    @DisplayName("a damaged block is noticed")
    void noticesDamage() {
        byte[] disk = adapter.saveMemory();
        for (int i = 0; i < disk.length / 2; i++) {
            if (disk[i] == 'O' && disk[i + 1] == 'N') {
                disk[i] = 'X';
            }
        }

        startDisk(READ);
        write(0x4025, READ_BLOCK | 0x80);
        for (int i = 0; i < 58; i++) {
            waitForByte();
            read(0x4031);
        }

        assertEquals(0x10, read(0x4030) & 0x10);
    }

    @Test
    @DisplayName("what a game writes can be read again, and is what the save file keeps")
    void writesBlocks() {
        startDisk(READ);
        readBlock(56);
        readBlock(2);
        readBlock(16);
        write(0x4025, WRITE);
        writeBlock(4, 99, 98, 97);
        byte[] saved = adapter.saveMemory().clone();

        RamAdapter other = adapter(side("ONE"), side("TWO"));
        System.arraycopy(saved, 0, other.saveMemory(), 0, saved.length);
        StateStream state = StateStream.saving();
        other.sync(state);
        adapter.sync(StateStream.loading(state.toByteArray()));

        startDisk(READ);
        readBlock(56);
        readBlock(2);
        readBlock(16);
        assertArrayEquals(new byte[] {4, 99, 98, 97}, readBlock(4));
    }

    @Test
    @DisplayName("changing the side takes the disk out for a moment")
    void changesSide() {
        assertEquals("ONE", nameOfSide());

        adapter.drive().insert(1);

        assertEquals(0b111, read(0x4032) & 0b111);
        run(SWAP_CYCLES);
        assertEquals(0, read(0x4032) & 0b101);
        assertEquals("TWO", nameOfSide());
    }

    @Test
    @DisplayName("at the end of the disk the head goes back to the start")
    void rewinds() {
        startDisk(READ);
        int cycles = 0;
        while ((read(0x4030) & 0x40) == 0) {
            adapter.clock();
            cycles++;
        }
        assertTrue(cycles > 9_000_000, "a side takes more than five seconds");
        assertEquals(0b010, read(0x4032) & 0b010);
        run(100_000);
        assertEquals(0, read(0x4032) & 0b010);
        assertEquals("ONE", new String(readBlock(56), 15, 3, StandardCharsets.ISO_8859_1));
    }

    @Test
    @DisplayName("a saved state continues in the middle of a block")
    void savesInTheMiddle() {
        startDisk(READ);
        write(0x4025, READ_BLOCK | 0x80);
        waitForByte();
        StateStream saved = StateStream.saving();
        adapter.sync(saved);
        run(FRAME_CYCLES);
        StateStream later = StateStream.saving();
        adapter.sync(later);
        run(3 * FRAME_CYCLES);

        adapter.sync(StateStream.loading(saved.toByteArray()));
        run(FRAME_CYCLES);

        StateStream again = StateStream.saving();
        adapter.sync(again);
        assertArrayEquals(later.toByteArray(), again.toByteArray());
    }

    @Test
    @DisplayName("the timer interrupts once or over and over, until it is acknowledged")
    void timer() {
        write(0x4020, 100);
        write(0x4021, 0);
        write(0x4022, 2);
        run(100);
        assertFalse(adapter.irqPending());
        run(1);
        assertTrue(adapter.irqPending());
        assertEquals(1, read(0x4030) & 1);
        run(1000);
        assertFalse(adapter.irqPending());

        write(0x4022, 3);
        run(101);
        read(0x4030);
        run(101);
        assertTrue(adapter.irqPending());
        write(0x4023, 0);
        assertFalse(adapter.irqPending());
        write(0x4022, 3);
        run(1000);
        assertFalse(adapter.irqPending());
    }

    /** @return How many times the sound crosses its middle on the way up, in one second. */
    private int pitchOfSound() {
        run(200_000);
        double middle = 0;
        double[] levels = new double[1_789_773];
        for (int i = 0; i < levels.length; i++) {
            adapter.clock();
            levels[i] = adapter.audioLevel();
            middle += levels[i] / levels.length;
        }
        int crossings = 0;
        for (int i = 1; i < levels.length; i++) {
            if (levels[i - 1] < middle && levels[i] >= middle) {
                crossings++;
            }
        }
        return crossings;
    }

    @Test
    @DisplayName("the wave sounds at the pitch that the game asks for, and the second unit bends it")
    void sound() {
        write(0x4089, 0x80);
        for (int i = 0; i < 64; i++) {
            write(0x4040 + i, i < 32 ? 63 : 0);
        }
        assertEquals(0x40 | 63, read(0x4040));
        write(0x4089, 0);
        write(0x4080, 0x80 | 32);
        write(0x4082, 1031 & 0xFF);
        write(0x4083, 1031 >> 8);

        assertEquals(440, pitchOfSound(), 1);

        write(0x4084, 0x80 | 16);
        write(0x4085, 32);
        assertEquals(660, pitchOfSound(), 20);
    }

    @Test
    @DisplayName("an envelope lowers the volume step by step")
    void envelope() {
        write(0x408A, 1);
        write(0x4080, 0x80 | 10);
        write(0x4083, 0);
        write(0x4080, 3);
        assertEquals(10, read(0x4090) & 0x3F);
        run(8 * 4 * 2 * 4 + 1);
        assertEquals(6, read(0x4090) & 0x3F);
        run(FRAME_CYCLES);
        assertEquals(0, read(0x4090) & 0x3F);
    }

    @Test
    @DisplayName("a disk game loads with the BIOS that the player has, and says so when it is missing")
    void loadsWithBios() throws IOException {
        Path games = Files.createDirectory(directory.resolve("games"));
        Path other = Files.createDirectory(directory.resolve("other"));
        ByteArrayOutputStream file = new ByteArrayOutputStream();
        file.writeBytes(new byte[] {'F', 'D', 'S', 0x1A, 2, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0});
        file.writeBytes(side("ONE"));
        file.writeBytes(side("TWO"));
        String game = Files.write(games.resolve("Game.fds"), file.toByteArray()).toString();
        byte[] bios = new byte[RamAdapter.BIOS_BYTES];
        bios[0x1FFD] = (byte) 0xE0;

        IOException missing = assertThrows(IOException.class, () -> new RomLoader(other).loadRom(game));
        assertTrue(missing.getMessage().contains("disksys.rom"));
        Files.write(other.resolve("disksys.rom"), bios);
        ICartridge cartridge = new RomLoader(other).loadRom(game);
        Files.write(games.resolve("disksys.rom"), new byte[10]);
        assertThrows(IOException.class, () -> new RomLoader(other).loadRom(game));

        assertEquals(2, assertInstanceOf(RamAdapter.class, cartridge.getMapper()).drive().sides());
        assertEquals(0xE000, new Nes(cartridge).cpu().registers().programCounter());
    }
}
