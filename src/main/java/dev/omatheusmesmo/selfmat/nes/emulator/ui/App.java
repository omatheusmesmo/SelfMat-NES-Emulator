package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import dev.omatheusmesmo.selfmat.nes.emulator.core.apu.Apu;
import dev.omatheusmesmo.selfmat.nes.emulator.ui.sdl.Event;
import dev.omatheusmesmo.selfmat.nes.emulator.ui.sdl.Speaker;
import dev.omatheusmesmo.selfmat.nes.emulator.ui.sdl.Window;

import java.io.IOException;
import java.nio.file.Path;

/**
 * The application: turns input into changes of what is shown and which game runs. The selected ROM of the
 * library plays silently as its own preview, and choosing it starts it again with sound.
 */
public final class App {

    enum Mode {
        LIBRARY, PLAYING, PAUSED
    }

    private static final String TITLE = "SelfMat NES";
    private static final int ROWS_PER_PAGE = 8;
    private static final double PREVIEW_DELAY_SECONDS = 0.25;
    private static final double MAX_STEP_SECONDS = 0.1;
    private static final double NANOS_PER_SECOND = 1e9;

    private final Window window;
    private final Settings settings;
    private final Speaker speaker = new Speaker(Apu.SAMPLE_RATE);
    private final RomLibrary library = new RomLibrary();
    private final Bindings bindings = new Bindings();
    private final Inputs inputs = new Inputs(bindings);
    private final Stage stage;

    private Mode mode = Mode.LIBRARY;
    private PauseMenu menu = PauseMenu.RESUME;
    private GameSession session;
    private String failure;
    private double untilPreview;
    private boolean running = true;

    App(Window window, Settings settings) {
        this.window = window;
        this.settings = settings;
        this.stage = new Stage(window.canvas());
        window.setIcon(Wordmark.icon(), Wordmark.iconSize());
    }

    /**
     * Opens the window and runs until the user closes it.
     * @param location A ROM to play or a folder to browse, or null to show the last folder.
     */
    public static void run(Path location) {
        try (Window window = new Window(TITLE)) {
            App app = new App(window, new Settings(Settings.defaultFile()));
            app.start(location);
            app.loop();
        }
    }

    void start(Path location) {
        if (location != null) {
            open(location);
        } else {
            settings.folder().ifPresent(this::open);
        }
    }

    private void loop() {
        long previous = System.nanoTime();
        while (running) {
            long now = System.nanoTime();
            window.pollEvents(this::handle);
            frame(Math.min((now - previous) / NANOS_PER_SECOND, MAX_STEP_SECONDS));
            previous = now;
        }
        stopSession();
    }

    /**
     * Advances the interface and draws it once.
     */
    void frame(double seconds) {
        if (mode == Mode.LIBRARY && session == null && failure == null) {
            untilPreview -= seconds;
            if (untilPreview <= 0) {
                library.selected().filter(RomEntry::isSupported).ifPresent(rom -> startSession(rom, null));
            }
        }
        if (session != null && session.failure() != null) {
            failure = session.failure();
            stopSession();
            showLibrary();
        }
        stage.draw(this, seconds);
    }

    void handle(Event event) {
        boolean playing = mode == Mode.PLAYING;
        switch (event) {
            case Event.Quit ignored -> running = false;
            case Event.FocusLost ignored -> inputs.releaseAll();
            case Event.Key key -> {
                if (!key.repeat()) {
                    inputs.key(key.scancode(), key.down());
                }
                if (key.down() && !(playing && bindings.usesKey(key.scancode()))) {
                    Controls.keyCommand(key.scancode(), playing)
                            .filter(command -> !key.repeat() || command.repeats()).ifPresent(this::execute);
                }
            }
            case Event.PadConnected pad -> inputs.connect(pad.pad());
            case Event.PadDisconnected pad -> {
                if (inputs.disconnect(pad.pad()) && playing) {
                    setPaused(true);
                }
            }
            case Event.PadButton pad -> {
                inputs.pad(pad.pad(), pad.code(), pad.down());
                if (pad.down()) {
                    Controls.padCommand(pad.code(), playing).ifPresent(this::execute);
                }
            }
            case Event.Pointer pointer -> point(pointer);
            case Event.Wheel wheel -> {
                if (mode == Mode.LIBRARY) {
                    select(library.selectedIndex() - Math.round(wheel.amount()));
                }
            }
            case Event.FileDropped dropped -> open(dropped.path());
        }
        if (mode == Mode.PLAYING) {
            session.hold(inputs.buttons(0), inputs.buttons(1));
        }
    }

    Mode mode() {
        return mode;
    }

    RomLibrary library() {
        return library;
    }

    PauseMenu menu() {
        return menu;
    }

    GameSession session() {
        return session;
    }

    /** @return Why the selected ROM cannot run, or null. */
    String failure() {
        return failure;
    }

    boolean crt() {
        return settings.crt();
    }

    private void execute(Command command) {
        switch (command) {
            case FULLSCREEN -> window.toggleFullscreen();
            case TOGGLE_CRT -> settings.setCrt(!settings.crt());
            default -> {
                if (mode == Mode.LIBRARY) {
                    executeInLibrary(command);
                } else {
                    executeInGame(command);
                }
            }
        }
    }

    private void executeInLibrary(Command command) {
        int current = library.selectedIndex();
        switch (command) {
            case UP -> select(current - 1);
            case DOWN -> select(current + 1);
            case PAGE_UP -> select(current - ROWS_PER_PAGE);
            case PAGE_DOWN -> select(current + ROWS_PER_PAGE);
            case FIRST -> select(0);
            case LAST -> select(Integer.MAX_VALUE);
            case CONFIRM -> play();
            case CHOOSE_FOLDER -> window.chooseFolder();
            default -> { }
        }
    }

    private void executeInGame(Command command) {
        switch (command) {
            case MENU -> setPaused(mode == Mode.PLAYING);
            case UP -> menu = menu.move(-1);
            case DOWN -> menu = menu.move(1);
            case CONFIRM -> choose(menu);
            default -> { }
        }
    }

    private void choose(PauseMenu option) {
        switch (option) {
            case RESUME -> setPaused(false);
            case RESTART -> {
                session.reset();
                setPaused(false);
            }
            case CRT -> settings.setCrt(!settings.crt());
            case FULLSCREEN -> window.toggleFullscreen();
            case LIBRARY -> {
                stopSession();
                showLibrary();
            }
        }
    }

    private void point(Event.Pointer pointer) {
        if (mode == Mode.LIBRARY && pointer.pressed()) {
            stage.rowAt(pointer.x(), pointer.y(), library.entries().size()).ifPresent(row -> {
                if (row == library.selectedIndex()) {
                    play();
                } else {
                    select(row);
                }
            });
        } else if (mode == Mode.PAUSED) {
            stage.menuItemAt(pointer.x(), pointer.y()).ifPresent(option -> {
                menu = option;
                if (pointer.pressed()) {
                    choose(option);
                }
            });
        }
    }

    private void open(Path location) {
        stopSession();
        failure = null;
        settings.setFolder(library.open(location));
        showLibrary();
        if (library.isSelected(location)) {
            play();
        }
    }

    private void select(int index) {
        int previous = library.selectedIndex();
        library.select(index);
        if (library.selectedIndex() != previous) {
            stopSession();
            failure = null;
            untilPreview = PREVIEW_DELAY_SECONDS;
        }
    }

    private void play() {
        library.selected().filter(RomEntry::isSupported).ifPresent(rom -> {
            stopSession();
            failure = null;
            startSession(rom, speaker);
            if (session != null) {
                mode = Mode.PLAYING;
                inputs.releaseAll();
                window.setTitle(rom.title() + " - " + TITLE);
            }
        });
    }

    private void showLibrary() {
        mode = Mode.LIBRARY;
        untilPreview = 0;
        window.setTitle(TITLE);
    }

    private void setPaused(boolean paused) {
        mode = paused ? Mode.PAUSED : Mode.PLAYING;
        menu = PauseMenu.RESUME;
        inputs.releaseAll();
        session.setPaused(paused);
    }

    private void startSession(RomEntry rom, Speaker output) {
        try {
            session = new GameSession(rom, output);
        } catch (IOException | RuntimeException e) {
            failure = String.valueOf(e.getMessage());
        }
    }

    private void stopSession() {
        if (session != null) {
            session.stop();
            session = null;
        }
    }

}
