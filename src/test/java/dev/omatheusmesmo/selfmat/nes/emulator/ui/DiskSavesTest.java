package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import dev.omatheusmesmo.selfmat.nes.emulator.core.Region;
import dev.omatheusmesmo.selfmat.nes.emulator.core.disk.DiskImage;
import dev.omatheusmesmo.selfmat.nes.emulator.core.disk.RamAdapter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DiskSavesTest {

    private static final byte[] OTHER_SAVE = {1, 2, 3};

    @TempDir
    Path directory;

    private RomEntry diskGame() throws IOException {
        Files.write(directory.resolve("disksys.rom"), new byte[RamAdapter.BIOS_BYTES]);
        byte[] disk = Arrays.copyOf("\u0001*NINTENDO-HVC*".getBytes(StandardCharsets.ISO_8859_1), DiskImage.SIDE_BYTES);
        return RomEntry.read(Files.write(directory.resolve("Game.fds"), disk)).orElseThrow();
    }

    @Test
    @DisplayName("a disk game leaves alone the saves of a cartridge with the same name")
    void hasOwnFiles() throws IOException {
        RomEntry game = diskGame();
        Path cartridgeSave = Files.write(directory.resolve("Game.sav"), OTHER_SAVE);

        GameSession session = new GameSession(game, Region.NTSC, null, true);
        session.saveState(1);
        session.stop();

        assertArrayEquals(OTHER_SAVE, Files.readAllBytes(cartridgeSave));
        assertEquals(Path.of("Game.fds.sav"), BatterySave.fileFor(game.filesPath()).getFileName());
        assertTrue(Files.exists(directory.resolve("Game.fds.state1")));
        assertFalse(Files.exists(directory.resolve("Game.state1")));
    }

    @Test
    @DisplayName("a file that is not a saved disk of the game is neither loaded nor overwritten")
    void refusesOtherSaves() throws IOException {
        RomEntry game = diskGame();
        Path save = Files.write(directory.resolve("Game.fds.sav"), OTHER_SAVE);

        assertThrows(IOException.class, () -> new GameSession(game, Region.NTSC, null, true));

        assertArrayEquals(OTHER_SAVE, Files.readAllBytes(save));
    }
}
