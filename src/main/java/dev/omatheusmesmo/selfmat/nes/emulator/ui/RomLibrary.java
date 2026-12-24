package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.FileVisitOption;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * The ROMs found in a folder and which one is chosen.
 */
final class RomLibrary {

    private static final int MAX_DEPTH = 4;

    private List<RomEntry> entries = List.of();
    private int selected;

    /**
     * Shows the ROMs of a folder and its subfolders, or the folder of the given ROM with that ROM chosen.
     * @return The folder now shown.
     */
    Path open(Path location) {
        Path target = location.toAbsolutePath();
        Path folder = Files.isDirectory(target) ? target : target.getParent();
        entries = scan(folder);
        selected = 0;
        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i).path().equals(target)) {
                selected = i;
            }
        }
        return folder;
    }

    List<RomEntry> entries() {
        return entries;
    }

    int selectedIndex() {
        return selected;
    }

    Optional<RomEntry> selected() {
        return entries.isEmpty() ? Optional.empty() : Optional.of(entries.get(selected));
    }

    void select(int index) {
        selected = Math.clamp(index, 0, Math.max(0, entries.size() - 1));
    }

    private static List<RomEntry> scan(Path folder) {
        try (Stream<Path> files = Files.find(folder, MAX_DEPTH,
                (path, attributes) -> attributes.isRegularFile() && isRom(path), FileVisitOption.FOLLOW_LINKS)) {
            return files.map(RomEntry::read).flatMap(Optional::stream)
                    .sorted(Comparator.comparing(RomEntry::title, String.CASE_INSENSITIVE_ORDER).thenComparing(RomEntry::path))
                    .toList();
        } catch (IOException | UncheckedIOException e) {
            return List.of();
        }
    }

    private static boolean isRom(Path path) {
        return path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".nes");
    }
}
