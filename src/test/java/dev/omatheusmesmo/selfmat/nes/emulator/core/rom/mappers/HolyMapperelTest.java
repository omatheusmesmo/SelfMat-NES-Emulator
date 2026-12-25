package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers;

import dev.omatheusmesmo.selfmat.nes.emulator.core.Nes;
import dev.omatheusmesmo.selfmat.nes.emulator.core.memory.Bus;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.RomLoader;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Runs Holy Mapperel, the program with which Damian Yerrick tests cartridge boards. It finds out its own mapper by the
 * way it behaves, then checks the banks, the memories and the interrupts, and shows a code that is 0000 without errors.
 */
class HolyMapperelTest {

    private static final int MAX_FRAMES = 600;
    private static final int FRAMES_BETWEEN_CHECKS = 20;
    private static final int COLUMNS = 32;
    private static final int MAPPER_ROW = 4;
    private static final int RESULT_ROW = 8;
    /** The program shows other boards like these ones as this one, because they only differ in their size. */
    private static final int GXROM = 66;
    private static final Pattern FILE_NAME = Pattern.compile("M(\\d+)[_.].*\\.nes");
    private static final Pattern RESULT = Pattern.compile(".*: (\\w{4}) *");

    @TempDir
    Path directory;

    @TestFactory
    @DisplayName("the board tester finds nothing wrong in any mapper that it knows")
    Stream<DynamicTest> boards() throws IOException {
        return extractRoms().stream().map(rom -> DynamicTest.dynamicTest(rom.getFileName().toString(), () -> check(rom)));
    }

    private List<Path> extractRoms() throws IOException {
        List<Path> roms = new ArrayList<>();
        try (InputStream file = getClass().getResourceAsStream("/holy-mapperel/roms.zip");
             ZipInputStream archive = new ZipInputStream(file)) {
            for (ZipEntry entry = archive.getNextEntry(); entry != null; entry = archive.getNextEntry()) {
                roms.add(Files.write(directory.resolve(Path.of(entry.getName()).getFileName()), archive.readAllBytes()));
            }
        }
        return roms;
    }

    private static void check(Path rom) throws IOException {
        Matcher name = FILE_NAME.matcher(rom.getFileName().toString());
        assertTrue(name.matches());
        int mapper = Integer.parseInt(name.group(1));

        Nes nes = new Nes(new RomLoader().loadRom(rom.toString()));
        for (int frame = 0; frame < MAX_FRAMES; frame += FRAMES_BETWEEN_CHECKS) {
            for (int i = 0; i < FRAMES_BETWEEN_CHECKS; i++) {
                nes.runFrame();
            }
            byte[] moment = nes.saveState();
            Matcher result = RESULT.matcher(readRow(nes.bus(), RESULT_ROW));
            if (result.matches()) {
                assertEquals("0000", result.group(1));
                int detected = Integer.parseInt(readRow(nes.bus(), MAPPER_ROW).strip().substring(0, 3));
                assertTrue(detected == mapper || detected == GXROM, "detected as mapper " + detected);
                return;
            }
            nes.loadState(moment);
        }
        throw new AssertionError("No result after " + MAX_FRAMES + " frames");
    }

    /** The tile numbers of digits are their ASCII codes. The other letters are drawn and have no fixed tiles. */
    private static String readRow(Bus bus, int row) {
        int address = 0x2000 + row * COLUMNS;
        bus.read(0x2002);
        bus.write(0x2006, (byte) (address >> 8));
        bus.write(0x2006, (byte) address);
        bus.read(0x2007);
        StringBuilder text = new StringBuilder();
        for (int column = 0; column < COLUMNS; column++) {
            text.append((char) (bus.read(0x2007) & 0xFF));
        }
        return text.toString();
    }
}
