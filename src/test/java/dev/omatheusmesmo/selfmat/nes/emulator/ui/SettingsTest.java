package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SettingsTest {

    @TempDir
    Path directory;

    @Test
    @DisplayName("settings survive a restart, and a folder that no longer exists is forgotten")
    void remembers() throws IOException {
        Path file = directory.resolve("new/settings.properties");
        Path games = Files.createDirectory(directory.resolve("games"));
        Settings settings = new Settings(file);
        assertTrue(settings.crt());

        settings.setFolder(games);
        settings.setCrt(false);

        assertEquals(Optional.of(games), new Settings(file).folder());
        assertFalse(new Settings(file).crt());
        Files.delete(games);
        assertEquals(Optional.empty(), new Settings(file).folder());
    }

    @Test
    @DisplayName("the volume stays between silence and full, whatever is asked for or written in the file")
    void boundsVolume() throws IOException {
        Path file = directory.resolve("settings.properties");
        Settings settings = new Settings(file);
        assertEquals(100, settings.volume());
        settings.setVolume(-10);
        assertEquals(0, new Settings(file).volume());
        settings.setVolume(110);
        assertEquals(100, new Settings(file).volume());
        Files.writeString(file, "sound.volume=loud");
        assertEquals(100, new Settings(file).volume());
    }
}
