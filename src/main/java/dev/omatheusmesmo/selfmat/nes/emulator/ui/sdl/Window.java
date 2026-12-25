package dev.omatheusmesmo.selfmat.nes.emulator.ui.sdl;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.MemorySegment;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.nio.file.Path;
import java.util.Optional;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Consumer;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_BOOLEAN;
import static java.lang.foreign.ValueLayout.JAVA_BYTE;
import static java.lang.foreign.ValueLayout.JAVA_FLOAT;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_SHORT;

/**
 * The application window, its canvas and its input. Must be created and used on the main thread.
 */
public final class Window implements AutoCloseable {

    private static final int EVENT_BYTES = 128;

    private static final int QUIT = 0x100;
    private static final int FOCUS_LOST = 0x20F;
    private static final int KEY_DOWN = 0x300;
    private static final int KEY_UP = 0x301;
    private static final int TEXT_INPUT = 0x303;
    private static final int MOUSE_MOTION = 0x400;
    private static final int MOUSE_BUTTON_DOWN = 0x401;
    private static final int MOUSE_WHEEL = 0x403;
    private static final int JOYSTICK_ADDED = 0x605;
    private static final int GAMEPAD_AXIS_MOTION = 0x650;
    private static final int GAMEPAD_BUTTON_DOWN = 0x651;
    private static final int GAMEPAD_BUTTON_UP = 0x652;
    private static final int GAMEPAD_ADDED = 0x653;
    private static final int GAMEPAD_REMOVED = 0x654;
    private static final int DROP_FILE = 0x1000;

    /** Control, or Command on a Mac, on either side of the keyboard. */
    private static final int PASTE_MODIFIERS = 0x0CC0;

    private static final int CROSSHAIR_CURSOR = 3;
    private static final int WINDOW_WIDTH = 1280;
    private static final int WINDOW_HEIGHT = 800;

    private static final Queue<Event> ANSWERS = new ConcurrentLinkedQueue<>();
    private static final MemorySegment ANSWER_CALLBACK = createAnswerCallback();
    private static final MemorySegment GAME_FILTERS = strings("Games of the NES", "nes;fds;zip", "All files", "*");
    private static final int GAME_FILTER_COUNT = 2;

    private final Arena arena = Arena.ofAuto();
    private final MemorySegment event = arena.allocate(EVENT_BYTES, Long.BYTES);
    private final MemorySegment handle;
    private final Canvas canvas;
    private final Gamepads gamepads = new Gamepads();
    private boolean fullscreen;
    private boolean typing;
    private MemorySegment crosshair;
    private boolean crosshairShown;

    public Window(String title) {
        Sdl.init(Sdl.INIT_VIDEO);
        handle = Sdl.createWindow(arena.allocateFrom(title), WINDOW_WIDTH, WINDOW_HEIGHT,
                Sdl.WINDOW_RESIZABLE | Sdl.WINDOW_HIGH_PIXEL_DENSITY);
        canvas = new Canvas(handle);
    }

    /** Looks for gamepads, which takes longer than opening the window. Those that are there arrive as events. */
    public void listenToGamepads() {
        Sdl.init(Sdl.INIT_GAMEPAD);
    }

    public Canvas canvas() {
        return canvas;
    }

    /** Turns the mouse pointer into a crosshair, or back. */
    public void showCrosshair(boolean shown) {
        if (shown == crosshairShown) {
            return;
        }
        crosshairShown = shown;
        if (crosshair == null) {
            crosshair = Sdl.createSystemCursor(CROSSHAIR_CURSOR);
        }
        Sdl.setCursor(shown && !Sdl.isNull(crosshair) ? crosshair : Sdl.getDefaultCursor());
    }

    public void setTitle(String title) {
        try (Arena temporary = Arena.ofConfined()) {
            Sdl.setWindowTitle(handle, temporary.allocateFrom(title));
        }
    }

    /**
     * @param pixels A square image as 0xAARRGGBB pixels.
     */
    public void setIcon(int[] pixels, int size) {
        byte[] bytes = new byte[pixels.length * Integer.BYTES];
        for (int i = 0; i < pixels.length; i++) {
            bytes[i * 4] = (byte) (pixels[i] >> 16);
            bytes[i * 4 + 1] = (byte) (pixels[i] >> 8);
            bytes[i * 4 + 2] = (byte) pixels[i];
            bytes[i * 4 + 3] = (byte) (pixels[i] >> 24);
        }
        MemorySegment data = arena.allocateFrom(JAVA_BYTE, bytes);
        MemorySegment surface = Sdl.createSurfaceFrom(size, size, Sdl.PIXELFORMAT_RGBA32, data, size * Integer.BYTES);
        if (!Sdl.isNull(surface)) {
            Sdl.setWindowIcon(handle, surface);
        }
    }

    /** @return The folder where the user keeps their pictures, if the system has one. */
    public static Optional<Path> picturesFolder() {
        String folder = Sdl.getUserFolder(Sdl.FOLDER_PICTURES);
        return folder.isEmpty() ? Optional.empty() : Optional.of(Path.of(folder));
    }

    /** Reports text from now on, next to the keys that write it. */
    public void startTyping() {
        typing = true;
        Sdl.startTextInput(handle);
    }

    public void stopTyping() {
        typing = false;
        Sdl.stopTextInput(handle);
    }

    private boolean isPaste() {
        boolean modified = (event.get(JAVA_SHORT, 32) & PASTE_MODIFIERS) != 0;
        return typing && modified && event.get(JAVA_INT, 28) == 'v' && event.get(JAVA_BOOLEAN, 36);
    }

    /** @return The name of a key in the current keyboard layout, or its number when it has none. */
    public static String keyName(int scancode) {
        String name = Sdl.getScancodeName(scancode);
        return name.isEmpty() ? "Key " + scancode : name;
    }

    public void toggleFullscreen() {
        fullscreen = !fullscreen;
        Sdl.setWindowFullscreen(handle, fullscreen);
    }

    /**
     * Opens the file explorer of the system to choose a folder. The choice arrives later as a {@link Event.FileChosen}.
     */
    public void chooseFolder() {
        Sdl.showOpenFolderDialog(ANSWER_CALLBACK, handle);
    }

    /**
     * Opens the file explorer of the system to choose a game. The choice arrives later as a {@link Event.FileChosen}.
     */
    public void chooseGame() {
        Sdl.showOpenFileDialog(ANSWER_CALLBACK, handle, GAME_FILTERS, GAME_FILTER_COUNT);
    }

    /**
     * Delivers everything that happened since the last call.
     */
    public void pollEvents(Consumer<Event> listener) {
        for (Event answer = ANSWERS.poll(); answer != null; answer = ANSWERS.poll()) {
            listener.accept(answer);
        }
        while (Sdl.pollEvent(event)) {
            int type = event.get(JAVA_INT, 0);
            Event translated = translate(type);
            if (translated != null) {
                listener.accept(translated);
            }
            if (type == GAMEPAD_AXIS_MOTION) {
                gamepads.moveAxis(event.get(JAVA_INT, 16), event.get(JAVA_BYTE, 20), event.get(JAVA_SHORT, 24), listener);
            }
        }
    }

    @Override
    public void close() {
        Sdl.quit();
    }

    /**
     * Reads the fields of the C structure that belongs to each event type.
     * @return The event, or null when the interface has no use for it.
     */
    private Event translate(int type) {
        return switch (type) {
            case QUIT -> new Event.Quit();
            case FOCUS_LOST -> new Event.FocusLost();
            case TEXT_INPUT -> new Event.Text(Sdl.string(event.get(ADDRESS, 24)));
            case KEY_DOWN, KEY_UP -> isPaste() ? new Event.Text(Sdl.getClipboardText()) :
                    new Event.Key(event.get(JAVA_INT, 24), event.get(JAVA_BOOLEAN, 36), event.get(JAVA_BOOLEAN, 37));
            case MOUSE_MOTION -> pointer(false);
            case MOUSE_BUTTON_DOWN -> pointer(true);
            case MOUSE_WHEEL -> new Event.Wheel(event.get(JAVA_FLOAT, 28));
            case GAMEPAD_BUTTON_DOWN, GAMEPAD_BUTTON_UP ->
                    new Event.PadButton(event.get(JAVA_INT, 16), event.get(JAVA_BYTE, 20), event.get(JAVA_BOOLEAN, 21));
            case JOYSTICK_ADDED, GAMEPAD_ADDED -> gamepads.connect(event.get(JAVA_INT, 16)) ?
                    new Event.PadConnected(event.get(JAVA_INT, 16)) : null;
            case GAMEPAD_REMOVED -> {
                gamepads.disconnect(event.get(JAVA_INT, 16));
                yield new Event.PadDisconnected(event.get(JAVA_INT, 16));
            }
            case DROP_FILE -> new Event.FileChosen(Path.of(Sdl.string(event.get(ADDRESS, 40))));
            default -> null;
        };
    }

    private static MemorySegment strings(String... values) {
        MemorySegment array = Arena.global().allocate(ADDRESS, values.length);
        for (int i = 0; i < values.length; i++) {
            array.setAtIndex(ADDRESS, i, Arena.global().allocateFrom(values[i]));
        }
        return array;
    }

    private static MemorySegment createAnswerCallback() {
        try {
            MethodHandle target = MethodHandles.lookup().findStatic(Window.class, "fileChosen",
                    MethodType.methodType(void.class, MemorySegment.class, MemorySegment.class, int.class));
            return Sdl.callback(target, FunctionDescriptor.ofVoid(ADDRESS, ADDRESS, JAVA_INT), Arena.global());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * Called from C with a null-terminated array of paths, which is null on failure and empty when cancelled.
     */
    private static void fileChosen(MemorySegment userData, MemorySegment paths, int filter) {
        if (Sdl.isNull(paths)) {
            ANSWERS.add(new Event.PickerFailed(Sdl.getError()));
            return;
        }
        String first = Sdl.string(paths.reinterpret(ADDRESS.byteSize()).get(ADDRESS, 0));
        if (!first.isEmpty()) {
            ANSWERS.add(new Event.FileChosen(Path.of(first)));
        }
    }

    private Event.Pointer pointer(boolean pressed) {
        float units = canvas.unitsPerPixel() * Sdl.getWindowPixelDensity(handle);
        return new Event.Pointer(event.get(JAVA_FLOAT, 28) * units, event.get(JAVA_FLOAT, 32) * units, pressed);
    }
}
