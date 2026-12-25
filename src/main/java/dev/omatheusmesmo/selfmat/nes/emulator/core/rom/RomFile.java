package dev.omatheusmesmo.selfmat.nes.emulator.core.rom;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * A file that holds a ROM, either on its own or inside a zip archive.
 */
public final class RomFile {

    private static final String ROM = ".nes";
    private static final String ARCHIVE = ".zip";

    private RomFile() {
    }

    /** @return Whether the name of the file is the one of a ROM or of an archive that may hold one. */
    public static boolean isCandidate(Path file) {
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        return name.endsWith(ROM) || name.endsWith(ARCHIVE);
    }

    /**
     * @return The content of the ROM, which is the first one when the archive holds several.
     * @throws IOException If the file cannot be read or is an archive without ROMs.
     */
    public static InputStream open(Path file) throws IOException {
        InputStream input = new BufferedInputStream(Files.newInputStream(file));
        if (!file.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(ARCHIVE)) {
            return input;
        }
        ZipInputStream archive = new ZipInputStream(input);
        try {
            for (ZipEntry entry = archive.getNextEntry(); entry != null; entry = archive.getNextEntry()) {
                if (entry.getName().toLowerCase(Locale.ROOT).endsWith(ROM)) {
                    return archive;
                }
            }
        } catch (IOException | IllegalArgumentException e) {
            archive.close();
            throw new IOException("The archive cannot be read", e);
        }
        archive.close();
        throw new IOException("There is no ROM in the archive");
    }
}
