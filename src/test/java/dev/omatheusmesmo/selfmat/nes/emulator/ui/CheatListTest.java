package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CheatListTest {

    @TempDir
    Path directory;

    @Test
    @DisplayName("cheats come back with their names and only the chosen ones in use")
    void survivesRestart() throws IOException {
        Path rom = directory.resolve("Game.nes");
        CheatList cheats = new CheatList(rom);
        cheats.add(CheatList.parse("sxiopo Infinite lives", true).orElseThrow());
        cheats.add(CheatList.parse(" 0075:09 ", true).orElseThrow());
        cheats.add(CheatList.parse("GOSSIP", true).orElseThrow());
        cheats.toggle(1);
        cheats.remove(2);
        cheats.add(CheatList.parse("SXIOPO Endless lives", true).orElseThrow());

        CheatList loaded = new CheatList(rom);

        assertEquals(cheats.entries(), loaded.entries());
        assertEquals(List.of("0075:09", "Endless lives"), loaded.entries().stream().map(CheatList.Entry::name).toList());
        assertEquals(1, loaded.inUse().size());
    }

    @Test
    @DisplayName("lines that make no sense are skipped")
    void skipsNonsense() throws IOException {
        Files.writeString(directory.resolve("Game.cheats"), "+ SXIOPO\n\nhello\n- \n+ 12\n- GOSSIP Tip\n");

        CheatList cheats = new CheatList(directory.resolve("Game.nes"));

        assertEquals(List.of("SXIOPO", "Tip"), cheats.entries().stream().map(CheatList.Entry::name).toList());
        assertTrue(cheats.entries().getFirst().on());
    }
}
