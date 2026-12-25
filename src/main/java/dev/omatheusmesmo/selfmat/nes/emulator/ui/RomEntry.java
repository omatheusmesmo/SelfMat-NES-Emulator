package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import dev.omatheusmesmo.selfmat.nes.emulator.core.disk.DiskImage;
import dev.omatheusmesmo.selfmat.nes.emulator.core.disk.RamAdapter;
import dev.omatheusmesmo.selfmat.nes.emulator.core.Region;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.MapperManager;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.NESFileHeader;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.RomFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * A ROM file in the library, described by its header.
 * @param diskSides How many sides its disks have, or 0 for a cartridge.
 */
record RomEntry(Path path, String title, int mapper, int prgKilobytes, int chrKilobytes, boolean battery,
                Region region, boolean zapper, int diskSides) {

    private static final int HEADER_BYTES = 16;
    private static final Pattern TAGS = Pattern.compile("[(\\[]([^)\\]]*)[)\\]]");
    private static final Set<String> PAL_PLACES = Set.of("E", "Europe", "PAL", "A", "Australia", "France", "Germany",
            "Italy", "Spain", "Sweden", "Scandinavia", "United Kingdom", "UK", "Netherlands");
    private static final Set<String> NTSC_PLACES = Set.of("U", "USA", "J", "Japan", "World", "NTSC");
    private static final Map<Integer, String> BOARDS = Map.ofEntries(
            Map.entry(0, "NROM"), Map.entry(1, "MMC1"), Map.entry(2, "UxROM"), Map.entry(3, "CNROM"),
            Map.entry(4, "MMC3"), Map.entry(5, "MMC5"), Map.entry(7, "AxROM"), Map.entry(9, "MMC2"), Map.entry(10, "MMC4"),
            Map.entry(11, "Color Dreams"), Map.entry(21, "VRC4"), Map.entry(22, "VRC2"),
            Map.entry(23, "VRC2/4"), Map.entry(24, "VRC6"), Map.entry(25, "VRC2/4"), Map.entry(26, "VRC6"),
            Map.entry(34, "BNROM"), Map.entry(66, "GxROM"), Map.entry(69, "FME-7"), Map.entry(71, "Camerica"),
            Map.entry(118, "TxSROM"), Map.entry(119, "TQROM"), Map.entry(206, "DxROM"));

    /**
     * @return The entry, or empty when the file is not a readable iNES image.
     */
    static Optional<RomEntry> read(Path path) {
        try (InputStream input = RomFile.open(path)) {
            byte[] start = input.readNBytes(HEADER_BYTES);
            if (DiskImage.matches(start)) {
                return Optional.of(new RomEntry(path, titleOf(path), RamAdapter.MAPPER_NUMBER, 0, 0, true, Region.NTSC, false,
                        DiskImage.read(start, input).sides()));
            }
            List<Byte> bytes = new ArrayList<>(HEADER_BYTES);
            for (byte value : start) {
                bytes.add(value);
            }
            if (bytes.size() < HEADER_BYTES) {
                return Optional.empty();
            }
            NESFileHeader header = new NESFileHeader(bytes);
            if (!header.isValid()) {
                return Optional.empty();
            }
            return Optional.of(new RomEntry(path, titleOf(path), header.getMapperNumber(),
                    header.getPrgRomSize(), header.getChrRomSize(), header.usesBattery(),
                    header.getRegion().orElseGet(() -> regionOf(path)), header.usesZapper(), 0));
        } catch (IOException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    boolean isSupported() {
        return isDisk() || MapperManager.isSupported(mapper);
    }

    boolean isDisk() {
        return diskSides > 0;
    }

    /**
     * @return The path that the files of the game, such as its saves, take their names from. A disk game gets names of
     * its own, because the same game often exists as a cartridge too, and may be in the same folder.
     */
    Path filesPath() {
        return isDisk() ? SafeFile.nextTo(path, ".fds.disk") : path;
    }

    String board() {
        return isDisk() ? "Disk System" : BOARDS.getOrDefault(mapper, "Mapper " + mapper);
    }

    /**
     * Guesses the version of the console from the tags of a file name, since most headers do not tell it. A game sold
     * everywhere was made for NTSC.
     */
    static Region regionOf(Path path) {
        Set<String> places = TAGS.matcher(path.getFileName().toString()).results()
                .flatMap(tag -> Arrays.stream(tag.group(1).split(", *"))).collect(Collectors.toSet());
        boolean european = places.stream().anyMatch(PAL_PLACES::contains);
        return european && places.stream().noneMatch(NTSC_PLACES::contains) ? Region.PAL : Region.NTSC;
    }

    /**
     * Turns a file name into a title, without the extension and the region and dump tags in brackets.
     */
    static String titleOf(Path path) {
        String name = path.getFileName().toString().replaceFirst("(?i)\\.(nes|fds|zip)$", "");
        String title = name.replaceAll("[(\\[][^)\\]]*[)\\]]", " ").replace('_', ' ').replaceAll("\\s+", " ").strip();
        return title.isEmpty() ? name : title;
    }
}
