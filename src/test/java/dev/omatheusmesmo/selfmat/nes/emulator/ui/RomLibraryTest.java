package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RomLibraryTest {

    private static final int MMC3 = 4;
    private static final int UNSUPPORTED_MAPPER = 5;

    @TempDir
    Path folder;

    private final RomLibrary library = new RomLibrary();

    @Test
    @DisplayName("a folder shows its valid ROMs and those of its subfolders, sorted by title")
    void scansFolder() throws IOException {
        rom("zelda like.nes", MMC3);
        Files.createDirectories(folder.resolve("more"));
        rom("more/Arkanoid.NES", UNSUPPORTED_MAPPER);
        Files.writeString(folder.resolve("notes.nes"), "this is not a ROM image");
        Files.writeString(folder.resolve("readme.txt"), "hello");

        library.open(folder);

        assertEquals(List.of("Arkanoid", "zelda like"), library.entries().stream().map(RomEntry::title).toList());
        assertFalse(library.entries().get(0).isSupported());
        assertTrue(library.entries().get(1).isSupported());
        assertEquals("MMC3", library.entries().get(1).board());
    }

    @Test
    @DisplayName("opening a ROM shows its folder with that ROM chosen")
    void selectsOpenedRom() throws IOException {
        rom("a.nes", MMC3);
        Path wanted = rom("b.nes", MMC3);

        assertEquals(folder, library.open(wanted));

        assertEquals("b", library.selected().orElseThrow().title());
    }

    @Test
    @DisplayName("the selection stops at both ends and an empty folder selects nothing")
    void selectionIsBounded() throws IOException {
        library.open(folder);
        library.select(3);
        assertTrue(library.selected().isEmpty());

        rom("a.nes", MMC3);
        rom("b.nes", MMC3);
        library.open(folder);
        library.select(Integer.MAX_VALUE);
        assertEquals(1, library.selectedIndex());
        library.select(-5);
        assertEquals(0, library.selectedIndex());
    }

    @Test
    @DisplayName("titles drop the extension, the underscores and the dump tags")
    void cleansTitles() {
        assertEquals("Super Game 2", RomEntry.titleOf(Path.of("Super_Game 2 (USA) [!].nes")));
        assertEquals("[!]", RomEntry.titleOf(Path.of("[!].nes")));
    }

    private Path rom(String name, int mapper) throws IOException {
        byte[] header = {'N', 'E', 'S', 0x1A, 2, 1, (byte) (mapper << 4), 0, 0, 0, 0, 0, 0, 0, 0, 0};
        return Files.write(folder.resolve(name), header);
    }
}
