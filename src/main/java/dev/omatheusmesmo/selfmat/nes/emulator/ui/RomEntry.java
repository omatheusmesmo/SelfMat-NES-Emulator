package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.MapperManager;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.NESFileHeader;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A ROM file in the library, described by its header.
 */
record RomEntry(Path path, String title, int mapper, int prgKilobytes, int chrKilobytes, boolean battery) {

    private static final int HEADER_BYTES = 16;
    private static final Map<Integer, String> BOARDS = Map.of(
            0, "NROM", 1, "MMC1", 2, "UxROM", 3, "CNROM", 4, "MMC3", 7, "AxROM", 11, "Color Dreams", 34, "BNROM", 66, "GxROM");

    /**
     * @return The entry, or empty when the file is not a readable iNES image.
     */
    static Optional<RomEntry> read(Path path) {
        try (InputStream input = Files.newInputStream(path)) {
            List<Byte> bytes = new ArrayList<>(HEADER_BYTES);
            for (byte value : input.readNBytes(HEADER_BYTES)) {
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
                    header.getPrgRomSize(), header.getChrRomSize(), header.usesBattery()));
        } catch (IOException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    boolean isSupported() {
        return MapperManager.isSupported(mapper);
    }

    String board() {
        return BOARDS.getOrDefault(mapper, "Mapper " + mapper);
    }

    /**
     * Turns a file name into a title, without the extension and the region and dump tags in brackets.
     */
    static String titleOf(Path path) {
        String name = path.getFileName().toString().replaceFirst("(?i)\\.nes$", "");
        String title = name.replaceAll("[(\\[][^)\\]]*[)\\]]", " ").replace('_', ' ').replaceAll("\\s+", " ").strip();
        return title.isEmpty() ? name : title;
    }
}
