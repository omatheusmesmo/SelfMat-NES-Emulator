package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Keeps the memory that a battery preserves inside the cartridge, in a file next to the ROM. It holds the raw
 * memory, as other emulators do, so saves can be exchanged with them.
 */
final class BatterySave implements AutoCloseable {

    private static final String EXTENSION = ".sav";

    private final Path file;
    private final byte[] memory;
    private final ExecutorService writer = Executors.newSingleThreadExecutor(Thread.ofVirtual().name("battery-save").factory());
    private volatile byte[] stored;

    /**
     * Fills the memory with what the file holds, if there is one.
     * @param memory The memory of the cartridge, only read by the thread that calls {@link #store()}.
     */
    BatterySave(Path rom, byte[] memory) throws IOException {
        this.file = fileFor(rom);
        this.memory = memory;
        load(rom, memory);
        this.stored = memory.clone();
    }

    static Path fileFor(Path rom) {
        String name = rom.getFileName().toString();
        int dot = name.lastIndexOf('.');
        return rom.resolveSibling((dot > 0 ? name.substring(0, dot) : name) + EXTENSION);
    }

    /**
     * Fills the memory without ever writing the file back.
     */
    static void load(Path rom, byte[] memory) throws IOException {
        Path file = fileFor(rom);
        if (Files.exists(file)) {
            byte[] saved = Files.readAllBytes(file);
            System.arraycopy(saved, 0, memory, 0, Math.min(saved.length, memory.length));
        }
    }

    /**
     * Writes the memory if the game changed it since the last time. Returns at once: the disk has its own thread.
     */
    void store() {
        if (!Arrays.equals(memory, stored)) {
            byte[] snapshot = memory.clone();
            stored = snapshot;
            writer.execute(() -> write(snapshot));
        }
    }

    /** Waits for the last write to reach the disk. */
    @Override
    public void close() {
        writer.close();
    }

    /**
     * Replaces the file in one step, so a crash in the middle leaves the previous save intact. A failure is
     * forgotten, so the next store tries again.
     */
    private void write(byte[] snapshot) {
        Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
        try {
            Files.write(temporary, snapshot);
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            stored = null;
            System.err.println("Could not save the game to " + file + ": " + e.getMessage());
        }
    }
}
