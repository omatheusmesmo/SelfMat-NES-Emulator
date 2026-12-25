package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import dev.omatheusmesmo.selfmat.nes.emulator.core.Region;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.AclEntry;
import java.nio.file.attribute.AclEntryPermission;
import java.nio.file.attribute.AclEntryType;
import java.nio.file.attribute.AclFileAttributeView;
import java.nio.file.attribute.PosixFilePermission;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

class RomLibraryTest {

    private static final int MMC3 = 4;
    private static final int UNSUPPORTED_MAPPER = 100;

    @TempDir
    Path folder;

    private final RomLibrary library = new RomLibrary(Runnable::run);

    @Test
    @DisplayName("a folder shows its valid ROMs and those of its subfolders, sorted by title")
    void scansFolder() throws IOException {
        rom("zelda like.nes", MMC3);
        Files.createDirectories(folder.resolve("more"));
        rom("more/Arkanoid.NES", UNSUPPORTED_MAPPER);
        Files.writeString(folder.resolve("notes.nes"), "this is not a ROM image");
        Files.writeString(folder.resolve("readme.txt"), "hello");

        look(folder);

        assertEquals(List.of("Arkanoid", "zelda like"), titles());
        assertFalse(library.entries().get(0).isSupported());
        assertTrue(library.entries().get(1).isSupported());
        assertEquals("MMC3", library.entries().get(1).board());
    }

    @Test
    @DisplayName("a game in two folders of the library, one inside the other, shows once")
    void joinsFolders() throws IOException {
        Path inside = Files.createDirectory(folder.resolve("inside"));
        rom("b.nes", MMC3);
        rom("inside/a.nes", MMC3);

        look(folder, inside, folder.resolve("missing"));

        assertEquals(List.of("a", "b"), titles());
        assertEquals(1, library.count(inside));
        assertEquals(2, library.count(folder));
    }

    @Test
    @DisplayName("an opened game is chosen and stays in the library, whatever the folders have")
    void keepsOpenedGame() throws IOException {
        Path elsewhere = Files.createDirectory(folder.resolve("elsewhere"));
        Path games = Files.createDirectory(folder.resolve("games"));
        rom("games/a.nes", MMC3);
        rom("games/z.nes", MMC3);
        look(games);

        library.open(RomEntry.read(rom("elsewhere/m.nes", MMC3)).orElseThrow());
        assertEquals("m", library.selected().orElseThrow().title());

        rom("games/b.nes", MMC3);
        look(games);
        assertEquals(List.of("a", "b", "m", "z"), titles());
        assertEquals("m", library.selected().orElseThrow().title());
        assertEquals(1, library.count(elsewhere));
    }

    @Test
    @DisplayName("only the last search counts, whatever the order in which they end")
    void ignoresOldSearches() throws IOException {
        List<Runnable> searches = new ArrayList<>();
        RomLibrary slow = new RomLibrary(searches::add);
        rom("a.nes", MMC3);
        slow.lookIn(List.of(folder));
        slow.lookIn(List.of());

        searches.get(1).run();
        assertTrue(slow.isLooking());
        assertTrue(slow.update());
        searches.get(0).run();

        assertFalse(slow.update());
        assertFalse(slow.isLooking());
        assertEquals(List.of(), slow.entries());
    }

    @Test
    @DisplayName("a link back to the folder and an unreadable subfolder do not hide the other ROMs")
    void survivesBrokenSubfolders() throws IOException {
        Path wanted = rom("a.nes", MMC3);
        Files.createSymbolicLink(folder.resolve("loop"), folder);
        Path locked = Files.createDirectory(folder.resolve("locked"));

        whileUnreadable(locked, () -> look(folder));

        assertTrue(library.entries().stream().anyMatch(rom -> rom.path().equals(wanted)));
    }

    @Test
    @DisplayName("the selection stops at both ends and an empty folder selects nothing")
    void selectionIsBounded() throws IOException {
        look(folder);
        library.select(3);
        assertTrue(library.selected().isEmpty());

        rom("a.nes", MMC3);
        rom("b.nes", MMC3);
        look(folder);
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

    @Test
    @DisplayName("European names mean a PAL console, unless the game was also sold elsewhere")
    void guessesRegion() {
        for (String name : List.of("Game (E).nes", "Game (Europe) (Rev 1).nes", "Game (France, Germany).nes", "Game [PAL].zip")) {
            assertEquals(Region.PAL, RomEntry.regionOf(Path.of(name)), name);
        }
        for (String name : List.of("Game.nes", "Game (U).nes", "Game (USA, Europe).nes", "Europe.nes", "Game (E-Rated).nes")) {
            assertEquals(Region.NTSC, RomEntry.regionOf(Path.of(name)), name);
        }
    }

    @Test
    @DisplayName("a file with an impossible size in its header does not hide the other games")
    void skipsImpossibleSizes() throws IOException {
        byte[] header = Files.readAllBytes(rom("good.nes", 0));
        header[4] = (byte) 0xFF;
        header[7] = 0x08;
        header[9] = 0x0F;
        Files.write(folder.resolve("bad.nes"), header);

        assertEquals(Optional.empty(), RomEntry.read(folder.resolve("bad.nes")));
        assertTrue(RomEntry.read(folder.resolve("good.nes")).isPresent());
    }

    private void look(Path... folders) {
        library.lookIn(List.of(folders));
        assertTrue(library.update());
    }

    private List<String> titles() {
        return library.entries().stream().map(RomEntry::title).toList();
    }

    private Path rom(String name, int mapper) throws IOException {
        byte[] header = {'N', 'E', 'S', 0x1A, 2, 1, (byte) (mapper << 4), (byte) (mapper & 0xF0),
                0, 0, 0, 0, 0, 0, 0, 0};
        return Files.write(folder.resolve(name), header);
    }

    /** Windows has access lists where the other systems have permissions. */
    private static void whileUnreadable(Path directory, Runnable action) throws IOException {
        AclFileAttributeView accessList = Files.getFileAttributeView(directory, AclFileAttributeView.class);
        if (accessList == null) {
            Set<PosixFilePermission> permissions = Files.getPosixFilePermissions(directory);
            Files.setPosixFilePermissions(directory, Set.of());
            runIfUnreadable(directory, action);
            Files.setPosixFilePermissions(directory, permissions);
        } else {
            List<AclEntry> entries = accessList.getAcl();
            accessList.setAcl(List.of(AclEntry.newBuilder()
                    .setType(AclEntryType.DENY)
                    .setPrincipal(accessList.getOwner())
                    .setPermissions(AclEntryPermission.LIST_DIRECTORY)
                    .build()));
            runIfUnreadable(directory, action);
            accessList.setAcl(entries);
        }
    }

    /** An administrator can read every folder, which leaves nothing to test. */
    private static void runIfUnreadable(Path directory, Runnable action) {
        assumeFalse(Files.isReadable(directory));
        action.run();
    }
}
