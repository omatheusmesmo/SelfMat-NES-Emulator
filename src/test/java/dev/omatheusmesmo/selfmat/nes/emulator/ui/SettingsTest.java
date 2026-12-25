package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import dev.omatheusmesmo.selfmat.nes.emulator.ui.sdl.VideoFilter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SettingsTest {

    @TempDir
    Path directory;

    @Test
    @DisplayName("settings survive a restart")
    void remembers() {
        Path file = directory.resolve("new/settings.properties");
        Settings settings = new Settings(file);
        assertEquals(VideoFilter.CRT, settings.filter());

        settings.setFilter(VideoFilter.SMOOTH);
        settings.setFastForward(FastForward.OCTUPLE);

        assertEquals(VideoFilter.SMOOTH, new Settings(file).filter());
        assertEquals(FastForward.OCTUPLE, new Settings(file).fastForward());
    }

    @Test
    @DisplayName("the library keeps its folders in order and once each, even the ones that are not there now")
    void remembersFolders() {
        Path file = directory.resolve("settings.properties");
        Path games = directory.resolve("games");
        Path unplugged = directory.resolve("a drive, with = and # in its name");
        Settings settings = new Settings(file);
        settings.addFolder(games);
        settings.addFolder(unplugged);
        settings.addFolder(games);
        assertEquals(List.of(games, unplugged), new Settings(file).folders());

        settings.removeFolder(games);
        assertEquals(List.of(unplugged), new Settings(file).folders());
        settings.removeFolder(unplugged);
        assertEquals(List.of(), new Settings(file).folders());
    }

    @Test
    @DisplayName("the folder of the versions that had only one becomes the first of the library")
    void keepsOldFolder() throws IOException {
        Path file = directory.resolve("settings.properties");
        Properties old = new Properties();
        old.setProperty("library.folder", directory.resolve("old").toString());
        try (Writer writer = Files.newBufferedWriter(file)) {
            old.store(writer, null);
        }

        Settings settings = new Settings(file);
        assertEquals(List.of(directory.resolve("old")), settings.folders());
        settings.removeFolder(directory.resolve("old"));
        assertEquals(List.of(), new Settings(file).folders());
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
