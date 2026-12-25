package dev.omatheusmesmo.selfmat.nes.emulator.core.rom;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RomFileTest {

    @TempDir
    Path directory;

    @Test
    @DisplayName("a ROM loads the same from an archive, whatever else is in there")
    void loadsFromArchive() throws IOException {
        byte[] rom = InesImage.build(4, 2, 0x10, 0);
        Path archive = zip("Game.ZIP", new String[] {"readme.txt", "folder/Game.NES", "Other.nes"}, new byte[][] {{1, 2}, rom, {3}});

        ICartridge cartridge = new RomLoader().loadRom(archive.toString());

        ICartridge plain = new RomLoader().loadRom(Files.write(directory.resolve("Game.nes"), rom).toString());
        assertArrayEquals(plain.prgRomData(), cartridge.prgRomData());
        assertArrayEquals(plain.chrRomData(), cartridge.chrRomData());
    }

    @Test
    @DisplayName("archives without a ROM and files that are no archive are refused")
    void refusesOtherArchives() throws IOException {
        Path empty = zip("empty.zip", new String[] {"readme.txt"}, new byte[][] {{1}});
        Path fake = Files.write(directory.resolve("fake.zip"), InesImage.build(1, 1, 0, 0));

        assertThrows(IOException.class, () -> RomFile.open(empty));
        assertThrows(IOException.class, () -> RomFile.open(fake));
    }

    private Path zip(String name, String[] names, byte[][] contents) throws IOException {
        Path file = directory.resolve(name);
        try (OutputStream output = Files.newOutputStream(file); ZipOutputStream archive = new ZipOutputStream(output)) {
            for (int i = 0; i < names.length; i++) {
                archive.putNextEntry(new ZipEntry(names[i]));
                archive.write(contents[i]);
            }
        }
        return file;
    }
}
