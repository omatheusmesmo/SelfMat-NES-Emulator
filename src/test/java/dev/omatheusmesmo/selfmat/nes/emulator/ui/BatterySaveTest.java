package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.ICartridge;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.InesImage;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class BatterySaveTest {

    private static final int BATTERY = 0x02;

    @TempDir
    Path directory;

    @Test
    @DisplayName("what the game writes at $6000 is there after the cartridge is loaded again")
    void survivesRestart() throws IOException {
        for (int mapper : new int[] {0, 1, 4, 5, 10, 69}) {
            Path rom = directory.resolve("mapper" + mapper + ".nes");
            ICartridge first = cartridge(mapper);
            unlockMemory(mapper, first);
            try (BatterySave save = new BatterySave(rom, first.getMapper().saveMemory())) {
                first.cpuWrite(0x6123, (byte) 0x42);
                save.store();
            }

            ICartridge second = cartridge(mapper);
            BatterySave.load(rom, second.getMapper().saveMemory());
            unlockMemory(mapper, second);

            assertEquals(0x42, second.cpuRead(0x6123), "mapper " + mapper);
        }
    }

    @Test
    @DisplayName("nothing is written until the game changes the memory")
    void untouchedMemoryLeavesNoFile() throws IOException {
        Path rom = directory.resolve("game.nes");
        try (BatterySave save = new BatterySave(rom, new byte[0x2000])) {
            save.store();
        }
        assertFalse(Files.exists(BatterySave.fileFor(rom)));
    }

    @Test
    @DisplayName("the last of many writes wins, and no temporary file is left behind")
    void lastWriteWins() throws IOException {
        Path rom = directory.resolve("Some Game (USA).nes");
        byte[] memory = new byte[0x2000];
        try (BatterySave save = new BatterySave(rom, memory)) {
            for (int i = 1; i <= 100; i++) {
                memory[0] = (byte) i;
                save.store();
            }
        }
        assertArrayEquals(memory, Files.readAllBytes(directory.resolve("Some Game (USA).sav")));
        try (Stream<Path> files = Files.list(directory)) {
            assertEquals(List.of("Some Game (USA).sav"), files.map(file -> file.getFileName().toString()).toList());
        }
    }

    @Test
    @DisplayName("a save of another size, as other emulators may write, fills what fits")
    void acceptsOtherSizes() throws IOException {
        Path rom = directory.resolve("game.nes");
        Files.write(BatterySave.fileFor(rom), new byte[] {1, 2, 3, 4});
        byte[] small = new byte[2];
        byte[] large = new byte[6];

        BatterySave.load(rom, small);
        BatterySave.load(rom, large);

        assertArrayEquals(new byte[] {1, 2}, small);
        assertArrayEquals(new byte[] {1, 2, 3, 4, 0, 0}, large);
    }

    @Test
    @DisplayName("a write that fails is tried again even if the game does not change the memory any more")
    void retriesAfterFailure() throws Exception {
        Path folder = Files.createDirectory(directory.resolve("games"));
        Path rom = folder.resolve("game.nes");
        byte[] memory = new byte[0x2000];
        try (BatterySave save = new BatterySave(rom, memory)) {
            Files.delete(folder);
            memory[7] = 1;
            save.store();
            Files.createDirectory(folder);
            for (int i = 0; i < 100 && !Files.exists(BatterySave.fileFor(rom)); i++) {
                Thread.sleep(10);
                save.store();
            }
        }
        assertArrayEquals(memory, Files.readAllBytes(BatterySave.fileFor(rom)));
    }

    private ICartridge cartridge(int mapper) throws IOException {
        return InesImage.load(directory, 8, 4, (mapper & 0x0F) << 4 | BATTERY, mapper & 0xF0);
    }

    private static void unlockMemory(int mapper, ICartridge cartridge) {
        switch (mapper) {
            case 5 -> {
                cartridge.cpuWrite(0x5102, (byte) 2);
                cartridge.cpuWrite(0x5103, (byte) 1);
            }
            case 69 -> {
                cartridge.cpuWrite(0x8000, (byte) 8);
                cartridge.cpuWrite(0xA000, (byte) 0xC0);
            }
            default -> { }
        }
    }
}
