package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import dev.omatheusmesmo.selfmat.nes.emulator.core.Region;
import dev.omatheusmesmo.selfmat.nes.emulator.core.apu.Apu;
import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.Ppu;
import dev.omatheusmesmo.selfmat.nes.emulator.netplay.Handshake;
import dev.omatheusmesmo.selfmat.nes.emulator.netplay.Invitation;
import dev.omatheusmesmo.selfmat.nes.emulator.ui.sdl.Event;
import dev.omatheusmesmo.selfmat.nes.emulator.ui.sdl.Speaker;
import dev.omatheusmesmo.selfmat.nes.emulator.ui.sdl.Window;
import dev.omatheusmesmo.selfmat.nes.emulator.ui.sound.SoundProfile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Predicate;

/**
 * The application: turns input into changes of what is shown and which game runs. The selected ROM of the
 * library plays silently as its own preview, and choosing it starts it again with sound.
 */
public final class App {

    enum Mode {
        LIBRARY, PLAYING, PAUSED, DEBUGGING
    }

    private static final String TITLE = "SelfMat NES";
    private static final int ROWS_PER_PAGE = 8;
    private static final double PREVIEW_DELAY_SECONDS = 0.25;
    private static final String ONLY_ALONE = "Not while playing online";
    private static final int MAX_TEXT = 60;
    private static final int VOLUME_STEP = 10;
    private static final DateTimeFormatter SCREENSHOT_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH.mm.ss.SSS");
    private static final double NOTICE_SECONDS = 2;
    private static final double MAX_STEP_SECONDS = 0.1;
    private static final double NANOS_PER_SECOND = 1e9;
    /** The screen sets the pace, up to 250 pictures a second. This is for the times when it does not, as in a hidden window. */
    private static final long SHORTEST_FRAME_NANOS = 4_000_000;

    private final Window window;
    private final Settings settings;
    private final Speaker speaker = new Speaker(Apu.SAMPLE_RATE);
    private final RomLibrary library = new RomLibrary();
    private final Bindings bindings = new Bindings();
    private final Inputs inputs = new Inputs(bindings);
    private final Stage stage;
    private final GameMenus gameMenus;
    private final DebuggerScreen debuggerScreen;

    private Mode mode = Mode.LIBRARY;
    private final Deque<Menu> menus = new ArrayDeque<>();
    private Capture capture;
    private Predicate<String> textEntry;
    private final StringBuilder typed = new StringBuilder();
    private int slot = StateSlots.LAST_SESSION + 1;
    private Speed speed = Speed.NORMAL;
    private boolean frozen;
    private String notice = "";
    private double noticeSeconds;
    private GameSession session;
    private Invitation invitation;
    private Menu invitationMenu;
    private String failure;
    private double untilPreview;
    private Path added;
    private int gamesBefore = -1;
    private boolean running = true;

    App(Window window, Settings settings) {
        this.window = window;
        this.settings = settings;
        this.debuggerScreen = new DebuggerScreen(this, window.canvas());
        this.stage = new Stage(window.canvas(), debuggerScreen);
        this.gameMenus = new GameMenus(this, window, settings, bindings);
        restoreControls();
        applyVolume();
        window.setIcon(Wordmark.icon(), Wordmark.iconSize());
    }

    /**
     * Opens the window and runs until the user closes it.
     * @param location A ROM to play or a folder to add to the library, or null to show the library.
     */
    public static void run(Path location) {
        try (Window window = new Window(TITLE)) {
            App app = new App(window, new Settings(Settings.defaultFile()));
            app.start(location);
            app.loop();
        }
    }

    void start(Path location) {
        if (location == null || !Files.isDirectory(location)) {
            lookForGames();
        }
        if (location != null) {
            open(location);
        }
    }

    private void restoreControls() {
        for (int player = 0; player < Bindings.PLAYERS; player++) {
            for (Bindings.Device device : Bindings.Device.values()) {
                int index = player;
                settings.controls(player, device).ifPresent(text -> bindings.restore(index, device, text));
            }
        }
    }

    private void loop() {
        frame(0);
        window.listenToGamepads();
        long previous = System.nanoTime();
        while (running) {
            long now = System.nanoTime();
            window.pollEvents(this::handle);
            frame(Math.min((now - previous) / NANOS_PER_SECOND, MAX_STEP_SECONDS));
            previous = now;
            LockSupport.parkNanos(now + SHORTEST_FRAME_NANOS - System.nanoTime());
        }
        stopSession();
    }

    /**
     * Advances the interface and draws it once.
     */
    void frame(double seconds) {
        noticeSeconds -= seconds;
        if (library.update()) {
            welcomeGames();
        }
        if (mode == Mode.LIBRARY && session == null && failure == null) {
            untilPreview -= seconds;
            if (untilPreview <= 0) {
                library.selected().filter(RomEntry::isSupported).ifPresent(rom -> startSession(rom, null));
            }
        }
        if (session != null && session.failure() != null) {
            failure = session.failure();
            stopSession();
            if (mode != Mode.LIBRARY) {
                showLibrary();
            }
        }
        if (session != null) {
            followSharing();
        }
        if (mode == Mode.PLAYING && session.isAtBreakpoint()) {
            openDebugger();
        }
        window.showCrosshair(mode == Mode.PLAYING && session.hasZapper());
        stage.draw(this, seconds);
    }

    void handle(Event event) {
        if (isAnswer(event) && capture != null) {
            answerCapture(event);
            return;
        }
        if (isAnswer(event) && textEntry != null) {
            answerTextEntry(event);
            return;
        }
        boolean playing = mode == Mode.PLAYING;
        switch (event) {
            case Event.Text ignored -> { }
            case Event.Quit ignored -> running = false;
            case Event.FocusLost ignored -> inputs.releaseAll();
            case Event.Key key -> {
                if (!key.repeat()) {
                    inputs.key(key.scancode(), key.down());
                }
                boolean taken = playing && bindings.usesKey(key.scancode())
                        || mode == Mode.DEBUGGING && key.down() && debuggerScreen.key(key.scancode());
                if (key.down() && !taken) {
                    Controls.keyCommand(key.scancode(), playing || mode == Mode.DEBUGGING)
                            .filter(command -> !key.repeat() || command.repeats()).ifPresent(this::execute);
                }
            }
            case Event.PadConnected pad -> inputs.connect(pad.pad());
            case Event.PadDisconnected pad -> {
                if (inputs.disconnect(pad.pad()) && playing) {
                    pause();
                }
            }
            case Event.PadButton pad -> {
                inputs.pad(pad.pad(), pad.code(), pad.down());
                if (pad.down()) {
                    Controls.padCommand(pad.code(), playing).ifPresent(this::execute);
                }
            }
            case Event.Pointer pointer when playing && session.hasZapper() -> {
                session.aim(stage.pixelAt(pointer.x(), pointer.y(), isPictureCurved()));
                if (pointer.pressed()) {
                    session.shoot();
                }
            }
            case Event.Pointer pointer -> point(pointer);
            case Event.Wheel wheel -> {
                if (mode == Mode.LIBRARY && menu() == null) {
                    select(library.selectedIndex() - Math.round(wheel.amount()));
                }
            }
            case Event.FileChosen chosen -> open(chosen.path());
            case Event.PickerFailed failed -> {
                System.err.println("The file explorer did not open: " + failed.reason());
                announce("The file explorer did not open");
            }
        }
        if (mode == Mode.PLAYING) {
            for (int player = 0; player < Bindings.PLAYERS; player++) {
                session.hold(player, inputs.buttons(player), inputs.turboButtons(player));
            }
            speed = session.isShared() ? Speed.NORMAL : Controls.speed(inputs);
            session.setSpeed(speed, settings.fastForward());
        }
    }

    Mode mode() {
        return mode;
    }

    RomLibrary library() {
        return library;
    }

    /** @return The menu on screen, or null while there is none. */
    Menu menu() {
        return menus.peek();
    }

    GameSession session() {
        return session;
    }

    /** @return Why the selected ROM cannot run, or null. */
    String failure() {
        return failure;
    }

    /** @return A message about what just happened. */
    String notice() {
        return notice;
    }

    boolean isNoticeVisible() {
        return noticeSeconds > 0;
    }

    /** @return How time goes by in the game on screen. */
    Speed speed() {
        return mode == Mode.PLAYING && !frozen ? speed : Speed.NORMAL;
    }

    /** @return Whether the game on screen is stopped without a menu, waiting to go on or to move one frame. */
    boolean isFrozen() {
        return mode == Mode.PLAYING && frozen;
    }

    Settings settings() {
        return settings;
    }

    void execute(Command command) {
        switch (command) {
            case FULLSCREEN -> window.toggleFullscreen();
            case NEXT_FILTER -> nextFilter();
            case MUTE -> toggleMute();
            case SCREENSHOT -> takeScreenshot();
            case DEBUGGER -> toggleDebugger();
            case TURN_DISK -> turnDisk();
            case SAVE_STATE -> saveState(slot);
            case LOAD_STATE -> loadState(slot);
            default -> {
                if (menu() != null) {
                    executeInMenu(command);
                } else if (mode == Mode.LIBRARY) {
                    executeInLibrary(command);
                } else {
                    executeInGame(command);
                }
            }
        }
    }

    private void turnDisk() {
        if (mode != Mode.LIBRARY && session.canChangeDisk()) {
            session.changeDisk(1);
            announce(session.diskSide());
        }
    }

    private boolean isPictureCurved() {
        return window.canvas().supportsFilters() && settings.filter().isCurved();
    }

    private void nextFilter() {
        if (window.canvas().supportsFilters()) {
            settings.setFilter(settings.filter().move(1));
            announce(settings.filter().label());
        }
    }

    void toggleMute() {
        settings.setMuted(!settings.muted());
        applyVolume();
        announce(settings.muted() ? "Muted" : "Volume " + settings.volume() + "%");
    }

    void changeVolume(int steps) {
        settings.setVolume(settings.volume() + steps * VOLUME_STEP);
        settings.setMuted(false);
        applyVolume();
    }

    void changeSound(SoundProfile profile) {
        settings.setSound(profile);
        session.setSound(profile);
    }

    private void applyVolume() {
        speaker.setVolume(settings.muted() ? 0 : settings.volume());
    }

    /** Keeps the picture of the game in the pictures of the user, or next to the ROM where there is no such folder. */
    private void takeScreenshot() {
        if (session == null) {
            return;
        }
        RomEntry rom = session.rom();
        try {
            Path folder = Window.picturesFolder().map(pictures -> pictures.resolve(TITLE)).orElse(rom.path().getParent());
            String name = rom.title() + " " + SCREENSHOT_TIME.format(LocalDateTime.now()) + ".png";
            Files.createDirectories(folder);
            Files.write(folder.resolve(name), Png.encode(session.copyPicture(), Ppu.SCREEN_WIDTH));
            announce("Screenshot saved in " + folder.getFileName());
        } catch (IOException e) {
            announce("The screenshot could not be saved");
        }
    }

    /** Saves the game and goes back to it. The slot becomes the one that the shortcut keys use. */
    void saveState(int target) {
        useState(target, "Saved in slot " + target, session -> session.saveState(target));
    }

    void loadState(int target) {
        if (isShared()) {
            announce(ONLY_ALONE);
            return;
        }
        String done = target == StateSlots.LAST_SESSION ? "Back to the last session" : "Loaded slot " + target;
        useState(target, done, session -> session.loadState(target));
    }

    private void useState(int target, String done, StateAction action) {
        if (mode == Mode.LIBRARY) {
            return;
        }
        try {
            action.apply(session);
            slot = Math.max(target, StateSlots.LAST_SESSION + 1);
            announce(done);
            if (mode == Mode.PAUSED) {
                resume();
            } else if (mode == Mode.DEBUGGING) {
                debuggerScreen.open();
            }
        } catch (NoSuchFileException e) {
            announce("Slot " + target + " is empty");
        } catch (IOException e) {
            announce(String.valueOf(e.getMessage()));
        }
    }

    void announce(String message) {
        notice = message;
        noticeSeconds = NOTICE_SECONDS;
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
            case MENU -> openMenu(gameMenus.library());
            default -> { }
        }
    }

    private void executeInGame(Command command) {
        if (command == Command.MENU && mode == Mode.DEBUGGING) {
            resume();
        } else if (command == Command.MENU) {
            pause();
        } else if (mode == Mode.PLAYING && command == Command.FREEZE) {
            setFrozen(!frozen);
        } else if (mode == Mode.PLAYING && command == Command.NEXT_FRAME) {
            advanceFrame();
        }
    }

    private void executeInMenu(Command command) {
        switch (command) {
            case MENU -> closeMenu();
            case UP -> menu().move(-1);
            case DOWN -> menu().move(1);
            case LEFT -> menu().adjust(-1);
            case RIGHT -> menu().adjust(1);
            case CONFIRM -> menu().choose();
            default -> { }
        }
    }

    private void setFrozen(boolean stopped) {
        if (isShared()) {
            announce(ONLY_ALONE);
            return;
        }
        frozen = stopped;
        session.setPaused(stopped);
    }

    private void advanceFrame() {
        if (frozen) {
            session.advanceFrame();
        } else {
            setFrozen(true);
        }
    }

    void openMenu(Menu menu) {
        menus.push(menu);
    }

    /** Goes back to the previous menu, or from the first one to the game or the library. */
    void closeMenu() {
        menus.pop();
        if (menus.isEmpty() && mode == Mode.PAUSED) {
            resume();
        }
    }

    private void resume() {
        menus.clear();
        capture = null;
        mode = Mode.PLAYING;
        frozen = false;
        inputs.releaseAll();
        session.setPaused(false);
    }

    private boolean isShared() {
        return session != null && session.isShared();
    }

    /** Waits for another player, with the game stopped at the moment that both will start from. */
    void invite() {
        try {
            show(Invitation.host(Handshake.DEFAULT_PORT, session.romChecksum(), session.region(), session.copyConsole()));
        } catch (IOException e) {
            announce("Port " + Handshake.DEFAULT_PORT + " is in use");
        }
    }

    void join(Invitation.Destination destination) {
        closeMenu();
        show(Invitation.join(destination, session.romChecksum()));
    }

    private void show(Invitation attempt) {
        invitation = attempt;
        invitationMenu = gameMenus.waiting(attempt.isHosting());
        openMenu(invitationMenu);
    }

    private void cancelInvitation() {
        if (invitation != null) {
            invitation.close();
            invitation = null;
        }
    }

    void stopSharing() {
        session.stopSharing();
        resume();
    }

    /** Starts the shared game when the other player comes, and goes on alone when they leave. */
    private void followSharing() {
        if (invitation != null && menu() != invitationMenu) {
            cancelInvitation();
        }
        if (invitation != null) {
            try {
                invitation.start().ifPresent(this::share);
            } catch (IOException e) {
                invitation = null;
                closeMenu();
                announce(e.getMessage());
            }
        }
        if (session == null) {
            return;
        }
        session.takeSharingEnd().ifPresent(this::announce);
        if (session.isWaitingForPlayer()) {
            announce("Waiting for the other player");
        }
    }

    /** The guest starts the game again, because its console must be like the one of the host and its saves must not change. */
    private void share(Handshake.Start start) {
        boolean hosting = invitation.isHosting();
        invitation = null;
        try {
            if (!hosting) {
                RomEntry rom = session.rom();
                stopSession();
                session = new GameSession(rom, start.region(), speaker, false);
                session.setSound(settings.sound());
            }
            session.setPaused(true);
            session.share(start);
            resume();
            announce("You are player " + (start.netplay().player() + 1));
        } catch (IOException | IllegalArgumentException e) {
            start.netplay().close();
            leaveGame();
            announce("The game could not be shared");
        }
    }

    private void toggleDebugger() {
        if (isShared()) {
            announce(ONLY_ALONE);
        } else if (mode == Mode.DEBUGGING) {
            resume();
        } else if (mode != Mode.LIBRARY) {
            openDebugger();
        }
    }

    /** Stops the game where it is and shows what the console is doing. Breakpoints stay when it goes on. */
    void openDebugger() {
        mode = Mode.DEBUGGING;
        menus.clear();
        inputs.releaseAll();
        session.setPaused(true);
        debuggerScreen.open();
    }

    void restart() {
        session.reset();
        resume();
    }

    /** Starts the game again on the next version of the console, and remembers it. */
    void changeRegion() {
        RomEntry rom = session.rom();
        Region[] regions = Region.values();
        Region next = regions[(session.region().ordinal() + 1) % regions.length];
        settings.setRegion(rom.path(), next);
        play();
        if (session == null) {
            showLibrary();
        } else {
            announce("Restarted as " + next);
        }
    }

    /** Swaps the second controller and the light gun, and remembers it for this game. */
    void changeSecondPort() {
        session.connectZapper(!session.hasZapper());
        settings.setZapper(session.rom().path(), session.hasZapper());
    }

    void leaveGame() {
        stopSession();
        showLibrary();
    }

    /** Waits for the key or gamepad button that will do what the control does. */
    void capture(int player, Bindings.Device device, Control control) {
        capture = new Capture(player, device, control);
    }

    /**
     * Lets the user write a text, which goes to the listener when they press Enter. It says whether the text is
     * accepted, and if not the user goes on writing.
     */
    void askText(Predicate<String> listener) {
        textEntry = listener;
        typed.setLength(0);
        window.startTyping();
    }

    boolean isAskingText() {
        return textEntry != null;
    }

    /** @return What the user has written so far. */
    String typed() {
        return typed.toString();
    }

    private void answerTextEntry(Event event) {
        switch (event) {
            case Event.Text text -> text.text().chars().filter(letter -> letter >= ' ' && letter <= '~')
                    .limit(MAX_TEXT - typed.length()).forEach(letter -> typed.append((char) letter));
            case Event.Key key when key.down() && key.scancode() == Controls.BACKSPACE_KEY ->
                    typed.setLength(Math.max(0, typed.length() - 1));
            case Event.Key key when key.down() && !key.repeat() && Controls.isConfirmKey(key.scancode()) -> {
                if (textEntry.test(typed())) {
                    stopTextEntry();
                }
            }
            case Event.Key key when key.down() && Controls.isReservedKey(key.scancode()) -> leaveTextEntry();
            case Event.PadButton pad when pad.down() -> leaveTextEntry();
            case Event.Pointer pointer when pointer.pressed() -> leaveTextEntry();
            default -> { }
        }
    }

    /** @return Whether a menu that waits for the user must get the event, instead of the rest of the interface. */
    private static boolean isAnswer(Event event) {
        return event instanceof Event.Key || event instanceof Event.Text || event instanceof Event.PadButton
                || event instanceof Event.Pointer;
    }

    private void leaveTextEntry() {
        stopTextEntry();
        if (!menus.isEmpty()) {
            closeMenu();
        }
    }

    private void stopTextEntry() {
        if (textEntry != null) {
            textEntry = null;
            window.stopTyping();
        }
    }

    boolean isCapturing(int player, Bindings.Device device, Control control) {
        return new Capture(player, device, control).equals(capture);
    }

    /**
     * Takes the event as the answer to {@link #capture}. Reserved keys cancel, and other devices are ignored.
     */
    private void answerCapture(Event event) {
        switch (event) {
            case Event.Key key when key.down() && Controls.isReservedKey(key.scancode()) -> capture = null;
            case Event.Key key when key.down() && !key.repeat() -> bind(Bindings.Device.KEYBOARD, key.scancode());
            case Event.PadButton pad when pad.down() && PadCode.opensMenu(pad.code()) -> capture = null;
            case Event.PadButton pad when pad.down() -> bind(Bindings.Device.GAMEPAD, pad.code());
            case Event.Pointer pointer when pointer.pressed() -> capture = null;
            default -> { }
        }
    }

    private void bind(Bindings.Device device, int code) {
        if (capture.device() == device) {
            bindings.bind(capture.player(), device, capture.control(), code);
            for (int player = 0; player < Bindings.PLAYERS; player++) {
                settings.setControls(player, device, bindings.format(player, device));
            }
            capture = null;
        }
    }

    private void point(Event.Pointer pointer) {
        if (menu() != null) {
            stage.menuItemAt(pointer.x(), pointer.y(), menu().options().size()).ifPresent(option -> {
                menu().select(option);
                if (pointer.pressed()) {
                    menu().choose();
                }
            });
        } else if (mode == Mode.LIBRARY && pointer.pressed() && library.entries().isEmpty()) {
            openMenu(gameMenus.library());
        } else if (mode == Mode.LIBRARY && pointer.pressed()) {
            stage.rowAt(pointer.x(), pointer.y(), library.entries().size()).ifPresent(row -> {
                if (row == library.selectedIndex()) {
                    play();
                } else {
                    select(row);
                }
            });
        }
    }

    private void open(Path location) {
        Path path = location.toAbsolutePath().normalize();
        if (Files.isDirectory(path)) {
            addFolder(path);
        } else {
            RomEntry.read(path).ifPresentOrElse(this::open, () -> announce("This file is not a game of the NES"));
        }
    }

    private void open(RomEntry rom) {
        stopSession();
        failure = null;
        library.open(rom);
        showLibrary();
        play();
    }

    /** The game on screen, if there is one, goes on. */
    private void addFolder(Path folder) {
        settings.addFolder(folder);
        added = folder;
        lookForGames();
        if (mode == Mode.LIBRARY) {
            menus.clear();
        }
    }

    void removeFolder(Path folder) {
        settings.removeFolder(folder);
        lookForGames();
        announce("The files are still in the folder");
    }

    void lookForNewGames() {
        gamesBefore = library.entries().size();
        lookForGames();
        closeMenu();
    }

    private void lookForGames() {
        library.lookIn(settings.folders());
    }

    /** Shows what a search has found, and starts the preview of another game when the chosen one has changed. */
    private void welcomeGames() {
        if (added != null) {
            announce(games(library.count(added)) + " in " + GameMenus.nameOf(added));
            added = null;
        } else if (gamesBefore >= 0) {
            announce(games(library.entries().size() - gamesBefore).replace(" game", " new game"));
        }
        gamesBefore = -1;
        boolean same = session != null && library.selected().filter(session.rom()::equals).isPresent();
        if (mode == Mode.LIBRARY && !same) {
            stopSession();
            failure = null;
            untilPreview = 0;
        }
    }

    static String games(long count) {
        return count == 1 ? "1 game" : (count <= 0 ? "No" : count) + " games";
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
                session.setSound(settings.sound());
                session.connectZapper(settings.zapper(rom.path()).orElse(rom.zapper()));
                mode = Mode.PLAYING;
                frozen = false;
                menus.clear();
                inputs.releaseAll();
                window.setTitle(rom.title() + " - " + TITLE);
            }
        });
    }

    private void showLibrary() {
        mode = Mode.LIBRARY;
        capture = null;
        stopTextEntry();
        menus.clear();
        untilPreview = 0;
        window.setTitle(TITLE);
    }

    private void pause() {
        mode = Mode.PAUSED;
        menus.clear();
        openMenu(gameMenus.main());
        inputs.releaseAll();
        session.setPaused(true);
    }

    private void startSession(RomEntry rom, Speaker output) {
        try {
            session = new GameSession(rom, settings.region(rom.path()).orElse(rom.region()), output);
        } catch (IOException | RuntimeException e) {
            failure = String.valueOf(e.getMessage());
        }
    }

    private void stopSession() {
        cancelInvitation();
        if (session != null) {
            session.stop();
            session = null;
        }
    }

    private interface StateAction {
        void apply(GameSession session) throws IOException;
    }

    private record Capture(int player, Bindings.Device device, Control control) {
    }
}
