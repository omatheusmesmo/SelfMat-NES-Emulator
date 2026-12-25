package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import java.util.zip.ZipException;

/**
 * The saved states of a game, in numbered files next to its ROM. Each one also holds the picture of its moment.
 */
final class StateSlots {

    /** A moment of the game: what was on the screen, as 0xRRGGBB pixels, and the state of the console. */
    record Moment(int[] picture, byte[] console) {
    }

    /** The slot where the game is left when the user closes it. The numbered ones follow. */
    static final int LAST_SESSION = 0;
    static final int LAST_SLOT = 5;

    private static final int SIGNATURE = 0x534D4E53;
    /** Must grow when the state of any component changes, because old files would load as garbage. */
    private static final int VERSION = 4;
    private static final String DAMAGED = "The file is damaged";
    private static final int MAX_PIXELS = 1 << 20;
    private static final int MAX_CONSOLE_BYTES = 1 << 24;

    private final Path rom;
    private final long romChecksum;

    StateSlots(Path rom, long romChecksum) {
        this.rom = rom;
        this.romChecksum = romChecksum;
    }

    /** @return When the slot was saved, or empty if it was never used. */
    Optional<LocalDateTime> savedAt(int slot) {
        try {
            return Optional.of(LocalDateTime.ofInstant(Files.getLastModifiedTime(fileOf(slot)).toInstant(), ZoneId.systemDefault()));
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    void save(int slot, Moment moment) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream output = new DataOutputStream(new GZIPOutputStream(bytes))) {
            output.writeInt(SIGNATURE);
            output.writeInt(VERSION);
            output.writeLong(romChecksum);
            output.writeInt(moment.picture().length);
            for (int pixel : moment.picture()) {
                output.writeInt(pixel);
            }
            output.writeInt(moment.console().length);
            output.write(moment.console());
        }
        SafeFile.write(fileOf(slot), bytes.toByteArray());
    }

    /**
     * @throws IOException If the file cannot be read, is damaged, or belongs to another ROM or version. The message
     * is fit for the user.
     */
    Moment load(int slot) throws IOException {
        try (DataInputStream input = new DataInputStream(new GZIPInputStream(Files.newInputStream(fileOf(slot))))) {
            if (input.readInt() != SIGNATURE) {
                throw new IOException("Not a saved state");
            }
            if (input.readInt() != VERSION) {
                throw new IOException("Saved by another version");
            }
            if (input.readLong() != romChecksum) {
                throw new IOException("Saved with another ROM");
            }
            int[] picture = new int[length(input, MAX_PIXELS)];
            for (int i = 0; i < picture.length; i++) {
                picture[i] = input.readInt();
            }
            byte[] console = input.readNBytes(length(input, MAX_CONSOLE_BYTES));
            if (input.read() != -1) {
                throw new IOException(DAMAGED);
            }
            return new Moment(picture, console);
        } catch (EOFException | ZipException e) {
            throw new IOException(DAMAGED, e);
        }
    }

    private static int length(DataInputStream input, int limit) throws IOException {
        int length = input.readInt();
        if (length < 0 || length > limit) {
            throw new IOException(DAMAGED);
        }
        return length;
    }

    private Path fileOf(int slot) {
        return SafeFile.nextTo(rom, slot == LAST_SESSION ? ".last" : ".state" + slot);
    }
}
