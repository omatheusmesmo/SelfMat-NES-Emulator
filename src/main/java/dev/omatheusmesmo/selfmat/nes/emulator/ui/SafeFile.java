package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Writes files that the user would not like to lose.
 */
final class SafeFile {

    private SafeFile() {
    }

    /** Replaces the file in one step, so a crash in the middle leaves the previous one intact. */
    static void write(Path file, byte[] content) throws IOException {
        Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
        Files.write(temporary, content);
        Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
    }

    /** @return The file that goes with a ROM: in the same folder and with another extension. */
    static Path nextTo(Path rom, String extension) {
        String name = rom.getFileName().toString();
        int dot = name.lastIndexOf('.');
        return rom.resolveSibling((dot > 0 ? name.substring(0, dot) : name) + extension);
    }
}
