package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.MapperManager;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.NESFileHeader;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.RomFile;

import java.io.IOException;
import java.io.InputStream;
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
        String name = path.getFileName().toString().replaceFirst("(?i)\\.(nes|zip)$", "");
        String title = name.replaceAll("[(\\[][^)\\]]*[)\\]]", " ").replace('_', ' ').replaceAll("\\s+", " ").strip();
        return title.isEmpty() ? name : title;
    }
}
