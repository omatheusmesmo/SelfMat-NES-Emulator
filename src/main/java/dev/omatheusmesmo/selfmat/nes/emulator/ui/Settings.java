package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import dev.omatheusmesmo.selfmat.nes.emulator.core.Region;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Optional;
import java.util.Properties;

/**
 * What the interface remembers between runs. A file that cannot be read or written is not worth stopping for.
 */
final class Settings {

    private static final String FOLDER = "library.folder";
    private static final String REGION = "region.";
    private static final String VOLUME = "sound.volume";
    private static final String MUTED = "sound.muted";
    private static final int MAX_VOLUME = 100;
    private static final String CRT = "screen.crt";

    private final Path file;
    private final Properties values = new Properties();

    Settings(Path file) {
        this.file = file;
        if (Files.exists(file)) {
            try (Reader reader = Files.newBufferedReader(file)) {
                values.load(reader);
            } catch (IOException | IllegalArgumentException e) {
                System.err.println("Could not read " + file + ": " + e.getMessage());
            }
        }
    }

    static Path defaultFile() {
        String configured = System.getenv("XDG_CONFIG_HOME");
        Path base = configured == null || configured.isBlank()
                ? Path.of(System.getProperty("user.home"), ".config") : Path.of(configured);
        return base.resolve("selfmat-nes").resolve("settings.properties");
    }

    Optional<Path> folder() {
        return Optional.ofNullable(values.getProperty(FOLDER)).map(Path::of).filter(Files::isDirectory);
    }

    void setFolder(Path folder) {
        set(FOLDER, folder.toString());
    }

    boolean crt() {
        return Boolean.parseBoolean(values.getProperty(CRT, "true"));
    }

    void setCrt(boolean enabled) {
        set(CRT, Boolean.toString(enabled));
    }

    /** @return The volume of the sound, from 0 to 100. */
    int volume() {
        try {
            return Math.clamp(Integer.parseInt(values.getProperty(VOLUME, "")), 0, MAX_VOLUME);
        } catch (NumberFormatException e) {
            return MAX_VOLUME;
        }
    }

    void setVolume(int percent) {
        set(VOLUME, Integer.toString(Math.clamp(percent, 0, MAX_VOLUME)));
    }

    /** @return The version of the console that the user chose for a game, if they did. */
    Optional<Region> region(Path rom) {
        String name = values.getProperty(REGION + rom.getFileName());
        return Arrays.stream(Region.values()).filter(region -> region.name().equals(name)).findFirst();
    }

    void setRegion(Path rom, Region region) {
        set(REGION + rom.getFileName(), region.name());
    }

    boolean muted() {
        return Boolean.parseBoolean(values.getProperty(MUTED, "false"));
    }

    void setMuted(boolean muted) {
        set(MUTED, Boolean.toString(muted));
    }

    Optional<String> controls(int player, Bindings.Device device) {
        return Optional.ofNullable(values.getProperty(controlsKey(player, device)));
    }

    void setControls(int player, Bindings.Device device, String controls) {
        set(controlsKey(player, device), controls);
    }

    private static String controlsKey(int player, Bindings.Device device) {
        return "controls.player" + (player + 1) + "." + device.label();
    }

    private void set(String key, String value) {
        values.setProperty(key, value);
        try {
            Files.createDirectories(file.getParent());
            try (Writer writer = Files.newBufferedWriter(file)) {
                values.store(writer, null);
            }
        } catch (IOException e) {
            System.err.println("Could not write " + file + ": " + e.getMessage());
        }
    }
}
