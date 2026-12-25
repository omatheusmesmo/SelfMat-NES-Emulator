package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import dev.omatheusmesmo.selfmat.nes.emulator.ui.sdl.Canvas;
import dev.omatheusmesmo.selfmat.nes.emulator.ui.sdl.Speaker;
import dev.omatheusmesmo.selfmat.nes.emulator.ui.sdl.Window;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.invoke.MethodHandle;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_BYTE;
import static java.lang.foreign.ValueLayout.JAVA_INT;

/**
 * Films the window of the emulator at its real speed. When the computer falls behind, a picture is repeated, so that the
 * video never drifts away from the sound.
 */
final class Recorder implements AutoCloseable {

    static final int PICTURES_PER_SECOND = 30;

    private static final long PICTURE_NANOS = 1_000_000_000L / PICTURES_PER_SECOND;
    private static final double APP_STEP = 1 / 60.0;
    private static final int BYTES_PER_PIXEL = 4;
    private static final int WAITING_PICTURES = 60;
    private static final int FADE = 9;
    private static final int LINES_OF_THE_BEAM = 3;
    private static final byte[] END = new byte[0];

    private static final Linker LINKER = Linker.nativeLinker();
    private static final SymbolLookup SDL = SymbolLookup.libraryLookup(System.mapLibraryName("SDL3"), Arena.global());
    private static final MethodHandle READ_PIXELS = function("SDL_RenderReadPixels", FunctionDescriptor.of(ADDRESS, ADDRESS, ADDRESS));
    private static final MethodHandle DESTROY_SURFACE = function("SDL_DestroySurface", FunctionDescriptor.ofVoid(ADDRESS));
    private static final MethodHandle FORMAT_NAME = function("SDL_GetPixelFormatName", FunctionDescriptor.of(ADDRESS, JAVA_INT));
    private static final int SURFACE_SIZE = 48;

    private final App app;
    private final Runnable player;
    private final MemorySegment renderer;
    private final BlockingQueue<byte[]> pictures = new ArrayBlockingQueue<>(WAITING_PICTURES);
    private final Path video;
    private final Path sound;
    private Process encoder;
    private Thread writer;
    private long start;
    private int taken;
    private int repeated;
    private int width;
    private int height;
    private String pixels;
    private byte[] last;

    /** @param player Called before each picture, to press the buttons of the game. */
    Recorder(App app, Window window, Runnable player, Path video, Path sound) throws ReflectiveOperationException {
        this.app = app;
        this.player = player;
        this.video = video;
        this.sound = sound;
        Field field = Canvas.class.getDeclaredField("renderer");
        field.setAccessible(true);
        renderer = (MemorySegment) field.get(window.canvas());
    }

    void start() throws Exception {
        look();
        encoder = new ProcessBuilder("ffmpeg", "-y", "-v", "error", "-f", "rawvideo", "-pix_fmt", pixels, "-s", width + "x" + height,
                "-r", String.valueOf(PICTURES_PER_SECOND), "-i", "-", "-c:v", "libx264rgb", "-preset", "ultrafast", "-qp", "0",
                video.toString()).inheritIO().redirectInput(ProcessBuilder.Redirect.PIPE).start();
        writer = Thread.ofPlatform().name("video").start(this::write);
        start = System.nanoTime();
        Speaker.startTape(start);
    }

    /** @return The seconds of video taken until now. */
    double now() {
        return (double) taken / PICTURES_PER_SECOND;
    }

    int repeated() {
        return repeated;
    }

    /** Films the emulator for some time. */
    void film(double seconds) throws Exception {
        int target = taken + (int) Math.round(seconds * PICTURES_PER_SECOND);
        while (taken < target) {
            player.run();
            look();
            take(last);
            while (taken < target && start + (taken + 1) * PICTURE_NANOS < System.nanoTime()) {
                take(last);
                repeated++;
            }
        }
    }

    /**
     * Shows a part of another video, between two short fades. The emulator waits, and goes on behind it from the moment
     * when the same thing happens in both.
     * @param same What happens to the emulator at that moment.
     */
    void insert(Path clip, double from, double moment, double to, Runnable same) throws Exception {
        int total = (int) ((to - from) * PICTURES_PER_SECOND) - 2;
        int meeting = (int) ((moment - from) * PICTURES_PER_SECOND);
        byte[] before = last;
        try (InputStream frames = decode("-ss", String.valueOf(from), "-i", clip.toString())) {
            for (int i = 0; i < total; i++) {
                byte[] frame = frames.readNBytes(last.length);
                if (frame.length < last.length) {
                    throw new IOException("The clip has only " + i + " of " + total + " pictures");
                }
                if (i == meeting) {
                    same.run();
                }
                if (i >= meeting) {
                    look();
                }
                int left = total - i;
                take(i < FADE ? mix(before, frame, i + 1) : left <= FADE ? mix(last, frame, left) : frame);
            }
        }
    }

    /** Draws a picture over the emulator from top to bottom, like the console does, and keeps it there. */
    void draw(Path picture, double drawing, double total) throws Exception {
        byte[] card;
        try (InputStream frames = decode("-i", picture.toString())) {
            card = frames.readNBytes(last.length);
        }
        int row = width * BYTES_PER_PIXEL;
        int steps = (int) (drawing * PICTURES_PER_SECOND);
        for (int i = 1; i <= total * PICTURES_PER_SECOND; i++) {
            look();
            byte[] frame = last.clone();
            int line = Math.min(height, height * i / steps);
            System.arraycopy(card, 0, frame, 0, line * row);
            for (int pixel = line * row; pixel < Math.min(height, line + LINES_OF_THE_BEAM) * row; pixel += BYTES_PER_PIXEL) {
                paintBeam(frame, pixel);
            }
            take(frame);
        }
    }

    @Override
    public void close() throws Exception {
        Speaker.saveTape(sound, now());
        pictures.put(END);
        writer.join();
        if (encoder.waitFor() != 0) {
            throw new IOException("ffmpeg could not write " + video);
        }
    }

    private void paintBeam(byte[] frame, int pixel) {
        boolean redFirst = pixels.startsWith("rgb");
        frame[pixel] = (byte) (redFirst ? 0xEC : 0x64);
        frame[pixel + 1] = 0x6A;
        frame[pixel + 2] = (byte) (redFirst ? 0x64 : 0xEC);
    }

    private static byte[] mix(byte[] one, byte[] other, int part) {
        byte[] mixed = new byte[one.length];
        for (int i = 0; i < mixed.length; i++) {
            mixed[i] = (byte) (((one[i] & 0xFF) * (FADE + 1 - part) + (other[i] & 0xFF) * part) / (FADE + 1));
        }
        return mixed;
    }

    private void take(byte[] picture) throws InterruptedException {
        pictures.put(picture);
        taken++;
        long early = start + taken * PICTURE_NANOS - System.nanoTime();
        if (early > 0) {
            Thread.sleep(early / 1_000_000, (int) (early % 1_000_000));
        }
    }

    /** Lets the emulator run for the time of one picture, and keeps what it shows. */
    private void look() {
        app.frame(APP_STEP);
        app.frame(APP_STEP);
        try {
            MemorySegment surface = ((MemorySegment) READ_PIXELS.invokeExact(renderer, MemorySegment.NULL)).reinterpret(SURFACE_SIZE);
            if (pixels == null) {
                width = surface.get(JAVA_INT, 8);
                height = surface.get(JAVA_INT, 12);
                pixels = pixelsOf(surface.get(JAVA_INT, 4));
            }
            int size = width * height * BYTES_PER_PIXEL;
            last = surface.get(ADDRESS, 24).reinterpret(size).toArray(JAVA_BYTE);
            DESTROY_SURFACE.invokeExact(surface);
        } catch (Throwable e) {
            throw new IllegalStateException("The window could not be read", e);
        }
    }

    /** @return The name that ffmpeg gives to a pixel format of SDL. */
    private static String pixelsOf(int format) throws Throwable {
        String name = ((MemorySegment) FORMAT_NAME.invokeExact(format)).reinterpret(64).getString(0);
        return switch (name) {
            case "SDL_PIXELFORMAT_ABGR8888", "SDL_PIXELFORMAT_XBGR8888" -> "rgb0";
            case "SDL_PIXELFORMAT_ARGB8888", "SDL_PIXELFORMAT_XRGB8888" -> "bgr0";
            default -> throw new IllegalStateException("Unknown pixels: " + name);
        };
    }

    private InputStream decode(String... input) throws IOException {
        List<String> command = new ArrayList<>(List.of("ffmpeg", "-v", "fatal"));
        command.addAll(List.of(input));
        command.addAll(List.of("-f", "rawvideo", "-pix_fmt", pixels, "-"));
        Process decoder = new ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.INHERIT).start();
        return new BufferedInputStream(decoder.getInputStream());
    }

    private void write() {
        try (OutputStream out = encoder.getOutputStream()) {
            for (byte[] picture = pictures.take(); picture.length > 0; picture = pictures.take()) {
                out.write(picture);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static MethodHandle function(String name, FunctionDescriptor descriptor) {
        return LINKER.downcallHandle(SDL.findOrThrow(name), descriptor);
    }
}
