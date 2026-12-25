package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import dev.omatheusmesmo.selfmat.nes.emulator.core.cheat.Cheat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * The cheats of a game, in a text file next to its ROM. Each line is a code and its name, after a plus sign if the
 * cheat is in use or a minus sign if it is not.
 */
final class CheatList {

    /** @param name What the user calls the cheat, which is the code itself when they gave no name. */
    record Entry(String code, String name, Cheat cheat, boolean on) {

        Entry toggled() {
            return new Entry(code, name, cheat, !on);
        }

        private String line() {
            return (on ? "+ " : "- ") + code + (name.equals(code) ? "" : " " + name);
        }
    }

    private final Path file;
    private final List<Entry> entries = new ArrayList<>();

    CheatList(Path rom) {
        file = SafeFile.nextTo(rom, ".cheats");
        if (Files.exists(file)) {
            try {
                for (String line : Files.readAllLines(file)) {
                    if (line.length() > 2) {
                        parse(line.substring(1), line.charAt(0) == '+').ifPresent(entries::add);
                    }
                }
            } catch (IOException e) {
                System.err.println("Could not read " + file + ": " + e.getMessage());
            }
        }
    }

    /** @param text A code, which may be followed by a name. */
    static Optional<Entry> parse(String text, boolean on) {
        String[] parts = text.strip().split("\\s+", 2);
        String code = parts[0].toUpperCase(Locale.ROOT);
        String name = parts.length > 1 ? parts[1].strip() : code;
        return Cheat.parse(code).map(cheat -> new Entry(code, name, cheat, on));
    }

    List<Entry> entries() {
        return List.copyOf(entries);
    }

    List<Cheat> inUse() {
        return entries.stream().filter(Entry::on).map(Entry::cheat).toList();
    }

    /** Adds a cheat, instead of the one with the same code if there is one. */
    void add(Entry entry) throws IOException {
        entries.removeIf(other -> other.code().equals(entry.code()));
        entries.add(entry);
        save();
    }

    void toggle(int index) throws IOException {
        entries.set(index, entries.get(index).toggled());
        save();
    }

    void remove(int index) throws IOException {
        entries.remove(index);
        save();
    }

    private void save() throws IOException {
        String lines = entries.stream().map(entry -> entry.line() + "\n").collect(Collectors.joining());
        SafeFile.write(file, lines.getBytes(StandardCharsets.UTF_8));
    }
}
