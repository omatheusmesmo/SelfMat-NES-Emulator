package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import dev.omatheusmesmo.selfmat.nes.emulator.core.Region;
import dev.omatheusmesmo.selfmat.nes.emulator.ui.sdl.VideoFilter;
import dev.omatheusmesmo.selfmat.nes.emulator.ui.sound.SoundProfile;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Properties;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * What the interface remembers between runs. A file that cannot be read or written is not worth stopping for.
 */
final class Settings {

    private static final String FOLDERS = "library.folders";
    /** The only folder that the first versions remembered. */
    private static final String FOLDER = "library.folder";
    private static final String REGION = "region.";
    private static final String ZAPPER = "zapper.";
    private static final String TONE = "sound.tone";
    private static final String STEREO = "sound.stereo";
    private static final String ECHO = "sound.echo";
    private static final String VOLUME = "sound.volume";
    private static final String MUTED = "sound.muted";
    private static final int MAX_VOLUME = 100;
    private static final String FAST_FORWARD = "speed.fastforward";
    private static final String FILTER = "screen.filter";
    private static final String ASPECT_RATIO = "screen.aspect";
    private static final String MARGIN = "screen.margin";
    private static final String HIDE_EDGES = "screen.hideedges";
    private static final String WHOLE_PIXELS = "screen.wholepixels";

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

    /** @return The folders of the library, even those that are not there now, as on a drive that is not connected. */
    List<Path> folders() {
        return values.getProperty(FOLDERS, values.getProperty(FOLDER, "")).lines().map(Path::of).toList();
    }

    void addFolder(Path folder) {
        if (!folders().contains(folder)) {
            setFolders(Stream.concat(folders().stream(), Stream.of(folder)));
        }
    }

    void removeFolder(Path folder) {
        setFolders(folders().stream().filter(other -> !other.equals(folder)));
    }

    private void setFolders(Stream<Path> folders) {
        set(FOLDERS, folders.map(Path::toString).collect(Collectors.joining("\n")));
    }

    FastForward fastForward() {
        return choice(FAST_FORWARD, FastForward.QUADRUPLE);
    }

    void setFastForward(FastForward speed) {
        set(FAST_FORWARD, speed.name());
    }

    VideoFilter filter() {
        return choice(FILTER, VideoFilter.CRT);
    }

    void setFilter(VideoFilter filter) {
        set(FILTER, filter.name());
    }

    AspectRatio aspectRatio() {
        return choice(ASPECT_RATIO, AspectRatio.TELEVISION);
    }

    void setAspectRatio(AspectRatio ratio) {
        set(ASPECT_RATIO, ratio.name());
    }

    Margin margin() {
        return choice(MARGIN, Margin.SMALL);
    }

    void setMargin(Margin margin) {
        set(MARGIN, margin.name());
    }

    /** @return Whether to leave out the rows that televisions hid behind their frame. */
    boolean hidesEdges() {
        return Boolean.parseBoolean(values.getProperty(HIDE_EDGES, "false"));
    }

    void setHidesEdges(boolean enabled) {
        set(HIDE_EDGES, Boolean.toString(enabled));
    }

    /** @return Whether each row of the picture must take the same whole number of rows of the screen. */
    boolean wholePixels() {
        return Boolean.parseBoolean(values.getProperty(WHOLE_PIXELS, "false"));
    }

    void setWholePixels(boolean enabled) {
        set(WHOLE_PIXELS, Boolean.toString(enabled));
    }

    private <E extends Enum<E>> E choice(String key, E standard) {
        return find(key, standard.getDeclaringClass()).orElse(standard);
    }

    private <E extends Enum<E>> Optional<E> find(String key, Class<E> type) {
        String name = values.getProperty(key);
        return Arrays.stream(type.getEnumConstants()).filter(value -> value.name().equals(name)).findFirst();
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
        return find(REGION + rom.getFileName(), Region.class);
    }

    void setRegion(Path rom, Region region) {
        set(REGION + rom.getFileName(), region.name());
    }

    /** @return Whether the user wants a light gun for a game, if they ever said so. */
    Optional<Boolean> zapper(Path rom) {
        return Optional.ofNullable(values.getProperty(ZAPPER + rom.getFileName())).map(Boolean::valueOf);
    }

    void setZapper(Path rom, boolean connected) {
        set(ZAPPER + rom.getFileName(), Boolean.toString(connected));
    }

    SoundProfile sound() {
        SoundProfile original = SoundProfile.ORIGINAL;
        return new SoundProfile(choice(TONE, original.tone()), choice(STEREO, original.stereo()), choice(ECHO, original.echo()));
    }

    void setSound(SoundProfile profile) {
        set(TONE, profile.tone().name());
        set(STEREO, profile.stereo().name());
        set(ECHO, profile.echo().name());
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
