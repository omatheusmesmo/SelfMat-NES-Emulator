package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import dev.omatheusmesmo.selfmat.nes.emulator.core.Region;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.InesImage;
import dev.omatheusmesmo.selfmat.nes.emulator.ui.StateSlots.Moment;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Optional;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StateSlotsTest {

    private static final long ROM_CHECKSUM = 0xCAFEBABEL;

    @TempDir
    Path directory;

    private Path rom;
    private StateSlots slots;
    private Moment moment;

    @BeforeEach
    void prepare() {
        rom = directory.resolve("Game.nes");
        slots = new StateSlots(rom, ROM_CHECKSUM);
        byte[] console = new byte[5000];
        new Random(1).nextBytes(console);
        moment = new Moment(new Random(2).ints(300).toArray(), console);
    }

    @Test
    @DisplayName("a slot gives back the picture and the console, and leaves the other slots alone")
    void keepsMoments() throws IOException {
        slots.save(2, moment);

        Moment loaded = slots.load(2);

        assertArrayEquals(moment.picture(), loaded.picture());
        assertArrayEquals(moment.console(), loaded.console());
        assertTrue(slots.savedAt(2).isPresent());
        assertEquals(Optional.empty(), slots.savedAt(1));
        assertThrows(NoSuchFileException.class, () -> slots.load(1));
    }

    @Test
    @DisplayName("a state of another ROM with the same name is refused")
    void refusesOtherRom() throws IOException {
        slots.save(1, moment);
        IOException refusal = assertThrows(IOException.class, () -> new StateSlots(rom, 7).load(1));
        assertEquals("Saved with another ROM", refusal.getMessage());
    }

    @Test
    @DisplayName("any damage to the file is noticed")
    void noticesDamage() throws IOException {
        slots.save(1, moment);
        Path file = directory.resolve("Game.state1");
        byte[] intact = Files.readAllBytes(file);
        for (int length : new int[] {0, 5, 30, intact.length / 2, intact.length - 1}) {
            Files.write(file, Arrays.copyOf(intact, length));
            assertThrows(IOException.class, () -> slots.load(1), "cut to " + length);
        }
        for (int position = 10; position < intact.length; position += 97) {
            byte[] changed = intact.clone();
            changed[position] ^= 0x10;
            Files.write(file, changed);
            assertNeverWrong("changed at " + position);
        }
    }

    /** Some bits of a compressed file mean nothing, so a change may also have no effect at all. */
    private void assertNeverWrong(String change) {
        try {
            Moment loaded = slots.load(1);
            assertArrayEquals(moment.picture(), loaded.picture(), change);
            assertArrayEquals(moment.console(), loaded.console(), change);
        } catch (IOException refused) {
            assertNotNull(refused.getMessage());
        }
    }

    @Test
    @DisplayName("a session shows the picture of the state it loads, even while paused")
    void sessionLoadsState() throws IOException {
        Files.write(rom, InesImage.build(2, 1, 0, 0));
        GameSession session = new GameSession(RomEntry.read(rom).orElseThrow(), Region.PAL, null);
        try {
            session.setPaused(true);
            session.saveState(3);
            int[] saved = session.states().load(3).picture();
            session.takePicture(new int[saved.length]);

            session.loadState(3);

            int[] shown = new int[saved.length];
            assertTrue(session.takePicture(shown));
            assertArrayEquals(saved, shown);
        } finally {
            session.stop();
        }
    }
}
