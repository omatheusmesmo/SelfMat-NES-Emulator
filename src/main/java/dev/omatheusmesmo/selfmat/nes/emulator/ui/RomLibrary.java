package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.RomFile;

import java.io.IOException;
import java.nio.file.FileVisitOption;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

/**
 * The ROMs found in the folders of the user and which one is chosen. Folders are read in the background, because the
 * ones with thousands of files, or on another computer, take a while.
 */
final class RomLibrary {

    private static final int MAX_DEPTH = 4;

    private final Executor background;
    private final AtomicReference<Findings> latest = new AtomicReference<>();
    private final List<RomEntry> opened = new ArrayList<>();
    private List<RomEntry> entries = List.of();
    private int selected;
    private int searches;
    private boolean looking;

    RomLibrary() {
        this(search -> Thread.ofPlatform().name("library").daemon().start(search));
    }

    RomLibrary(Executor background) {
        this.background = background;
    }

    /**
     * Starts to look for the ROMs of the folders and their subfolders. They replace the ones shown now when
     * {@link #update} finds that the search is over.
     */
    void lookIn(List<Path> folders) {
        looking = true;
        int number = ++searches;
        background.execute(() -> latest.accumulateAndGet(new Findings(number, scan(folders)),
                (one, other) -> one == null || other.number() > one.number() ? other : one));
    }

    /** @return Whether a search has just ended, and changed the entries. The chosen one stays chosen if it is still there. */
    boolean update() {
        Findings findings = latest.getAndSet(null);
        if (findings == null || findings.number() != searches) {
            return false;
        }
        looking = false;
        show(findings.entries());
        return true;
    }

    /** @return Whether there is a search going on. */
    boolean isLooking() {
        return looking;
    }

    /** Chooses a ROM, which stays in the library until the end of this run if none of the folders has it. */
    void open(RomEntry rom) {
        opened.add(rom);
        show(entries);
        select(entries.stream().map(RomEntry::path).toList().indexOf(rom.path()));
    }

    /** @return How many of the entries are in the folder. */
    long count(Path folder) {
        return entries.stream().filter(rom -> rom.path().startsWith(folder)).count();
    }

    private void show(List<RomEntry> found) {
        Optional<Path> chosen = selected().map(RomEntry::path);
        Map<Path, RomEntry> unique = new LinkedHashMap<>();
        Stream.concat(found.stream(), opened.stream()).forEach(rom -> unique.putIfAbsent(rom.path(), rom));
        entries = unique.values().stream()
                .sorted(Comparator.comparing(RomEntry::title, String.CASE_INSENSITIVE_ORDER).thenComparing(RomEntry::path)).toList();
        int index = chosen.map(entries.stream().map(RomEntry::path).toList()::indexOf).orElse(-1);
        select(index < 0 ? selected : index);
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

    /**
     * Folders that cannot be read and links that lead back to a parent folder are skipped.
     */
    private static List<RomEntry> scan(List<Path> folders) {
        List<RomEntry> found = new ArrayList<>();
        folders.forEach(folder -> scan(folder, found));
        return found;
    }

    private static void scan(Path folder, List<RomEntry> found) {
        try {
            Files.walkFileTree(folder, Set.of(FileVisitOption.FOLLOW_LINKS), MAX_DEPTH, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
                    if (attributes.isRegularFile() && RomFile.isCandidate(file)) {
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
    }

    private record Findings(int number, List<RomEntry> entries) {
    }
}
