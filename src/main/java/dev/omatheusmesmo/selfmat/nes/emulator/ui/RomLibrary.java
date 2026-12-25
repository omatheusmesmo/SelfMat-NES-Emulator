package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import java.io.IOException;
import java.nio.file.FileVisitOption;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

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

    /** @return Whether the chosen entry is the given file. */
    boolean isSelected(Path file) {
        return selected().filter(rom -> rom.path().equals(file.toAbsolutePath())).isPresent();
    }

    void select(int index) {
        selected = Math.clamp(index, 0, Math.max(0, entries.size() - 1));
    }

    /**
     * Folders that cannot be read and links that lead back to a parent folder are skipped.
     */
    private static List<RomEntry> scan(Path folder) {
        List<RomEntry> found = new ArrayList<>();
        try {
            Files.walkFileTree(folder, Set.of(FileVisitOption.FOLLOW_LINKS), MAX_DEPTH, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
                    if (attributes.isRegularFile() && isRom(file)) {
                        RomEntry.read(file).ifPresent(found::add);
                    }
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFileFailed(Path file, IOException failure) {
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult postVisitDirectory(Path directory, IOException failure) {
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException e) {
            System.err.println("Could not read " + folder + ": " + e.getMessage());
        }
        found.sort(Comparator.comparing(RomEntry::title, String.CASE_INSENSITIVE_ORDER).thenComparing(RomEntry::path));
        return List.copyOf(found);
    }

    private static boolean isRom(Path path) {
        return path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".nes");
    }
}
