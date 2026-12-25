package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import dev.omatheusmesmo.selfmat.nes.emulator.ui.sdl.Event;
import dev.omatheusmesmo.selfmat.nes.emulator.ui.sdl.Window;

import java.io.OutputStream;
import java.io.PrintStream;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * The guided tour of the emulator, scene by scene. It drives the real interface by pressing its keys, waits for the
 * narrator to finish each line, and writes when each chapter and each line starts.
 */
public final class Tour {

    private static final int ENTER = 0x28;
    private static final int ESCAPE = 0x29;
    private static final int TAB = 0x2B;
    private static final int RIGHT = 0x4F;
    private static final int LEFT = 0x50;
    private static final int DOWN = 0x51;
    private static final int UP = 0x52;
    private static final int C = 0x06;
    private static final int F = 0x09;
    private static final int P = 0x13;
    private static final int R = 0x15;
    private static final int S = 0x16;
    private static final int X = 0x1B;
    private static final int PERIOD = 0x37;
    private static final int F5 = 0x3E;
    private static final int F10 = 0x43;

    private static final int FILTERS = 8;
    private static final String ENDLESS_SHIPS = "6A08:02 Endless ships";

    private final Path folder;
    private final Path games;
    private final Map<String, Double> durations = new HashMap<>();
    private final Settings settings;
    private final App app;
    private final Recorder recorder;
    private final Pilot pilot = new Pilot();
    private final PrintWriter chapters;
    private final PrintWriter cues;
    private double silentFrom;

    private Tour(Path folder, Window window) throws Exception {
        this.folder = folder;
        games = folder.resolve("home/Games");
        for (String line : Files.readAllLines(folder.resolve("voice/durations.txt"))) {
            String[] parts = line.split(" ");
            durations.put(parts[0], Double.parseDouble(parts[1]));
        }
        settings = new Settings(folder.resolve("settings.properties"));
        app = new App(window, settings);
        recorder = new Recorder(app, window, pilot::press, folder.resolve("tour.mkv"), folder.resolve("tour.pcm"));
        chapters = new PrintWriter(folder.resolve("chapters.txt").toFile());
        cues = new PrintWriter(folder.resolve("cues.txt").toFile());
    }

    /** @param args The folder that record.sh prepares. */
    public static void main(String[] args) throws Exception {
        System.setOut(new PrintStream(OutputStream.nullOutputStream()));
        try (Window window = new Window("Tour")) {
            Tour tour = new Tour(Path.of(args[0]), window);
            tour.record();
        }
        System.exit(0);
    }

    private void record() throws Exception {
        app.start(null);
        recorder.start();
        try (recorder; chapters; cues) {
            firstRun();
            library();
            play();
            looks();
            pauseMenu();
            theEnd();
        }
        System.err.printf("%.1f seconds, with %d repeated pictures%n", recorder.now(), recorder.repeated());
    }

    private void firstRun() throws Exception {
        chapter("start");
        stay(.6);
        say("start");
        finishLine();

        chapter("folder");
        say("folder");
        double[] times = Files.readAllLines(folder.resolve("explorer.txt")).stream().mapToDouble(Double::parseDouble).toArray();
        recorder.insert(folder.resolve("explorer.mkv"), times[0], times[1], times[2], () -> app.handle(new Event.FileChosen(games)));
    }

    private void library() throws Exception {
        chapter("library");
        stay(.2);
        say("library");
        for (String game : List.of("manhole", "spritecans")) {
            while (!isSelected(game)) {
                tap(DOWN);
                stay(.2);
            }
            stay(2.4);
        }
        while (!isSelected("BladeBuster")) {
            tap(UP);
            stay(.16);
        }
        stay(2.6);

        chapter("menu");
        say("menu");
        tap(ESCAPE);
        stay(2.4);
        goTo("Add a folder");
        stay(1.1);
        open("Folders");
        stay(.7);
        finishLine();
        leaveMenus(2);
        stay(.4);
    }

    private void play() throws Exception {
        chapter("play");
        say("play");
        stay(.9);
        tap(ENTER);
        stay(3.6);
        tap(ENTER);
        stay(1.2);
        tap(ENTER);
        stay(1.5);
        pilot.fly();
        stay(4.5);

        chapter("rewind");
        pilot.rest();
        say("rewind");
        stay(.7);
        hold(R, 3.2);
        pilot.fly();
        stay(1.2);

        chapter("cheats");
        pilot.rest();
        say("cheats");
        tap(ESCAPE);
        stay(.4);
        open("Cheats");
        open("Add a code");
        for (char letter : ENDLESS_SHIPS.toCharArray()) {
            app.handle(new Event.Text(String.valueOf(letter)));
            stay(.07);
        }
        stay(.3);
        tap(ENTER);
        stay(1.1);
        finishLine();
        leaveMenus(2);
        pilot.fly();
        stay(.8);

        chapter("speed");
        say("speed");
        hold(TAB, 2.7);
        stay(.5);
        pilot.rest();
        tap(P);
        stay(1.2);
        for (int i = 0; i < 8; i++) {
            tap(PERIOD);
            stay(.2);
        }
        finishLine();
        tap(P);
        pilot.fly();
    }

    private void looks() throws Exception {
        chapter("filters");
        say("filters");
        for (int filter = 1; filter <= FILTERS; filter++) {
            finishLine();
            tap(C);
            say("f" + filter);
            stay(1.45);
        }
        pilot.rest();

        chapter("states");
        tap(F5);
        say("states");
        stay(1.2);
        pilot.fly();
        stay(1.4);
        pilot.rest();
        tap(ESCAPE);
        stay(.8);
        open("Load state");
        stay(2);
        tap(ENTER);
        stay(.9);
        finishLine();
        tap(ESCAPE);
        stay(.4);
    }

    private void pauseMenu() throws Exception {
        chapter("sound");
        say("sound1");
        open("Sound");
        change("Tone", "Television speaker");
        listen();
        say("sound2");
        open("Sound");
        change("Tone", "As the console");
        goTo("Stereo");
        tap(RIGHT);
        stay(.3);
        change("Echo", "Room");
        listen();

        chapter("screen");
        say("screen");
        open("Screen");
        goTo("Shape");
        for (int i = 0; i < settings.aspectRatio().getDeclaringClass().getEnumConstants().length; i++) {
            tap(RIGHT);
            stay(.65);
        }
        goTo("Margin");
        tap(RIGHT);
        stay(.6);
        tap(LEFT);
        stay(.3);
        finishLine();
        leaveMenus(1);

        chapter("controls");
        say("controls");
        open("Controls");
        stay(.3);
        for (String device : List.of("Player 1 keyboard", "Player 1 gamepad")) {
            open(device);
            for (int i = 0; i < 5; i++) {
                tap(DOWN);
                stay(.1);
            }
            leaveMenus(1);
        }
        finishLine();
        leaveMenus(1);

        chapter("online");
        say("online");
        open("Play online");
        stay(1.2);
        tap(DOWN);
        finishLine();
        leaveMenus(1);

        chapter("debugger");
        say("debugger");
        tap(ESCAPE);
        stay(.6);
        tap(F10);
        stay(2.2);
        for (int i = 0; i < 12; i++) {
            tap(S);
            stay(.13);
        }
        for (int i = 0; i < 3; i++) {
            tap(F);
            stay(.35);
        }
        finishLine();
        tap(F10);
        stay(.3);

        chapter("console");
        say("console");
        tap(ESCAPE);
        stay(.6);
        goTo("Console");
        stay(1);
        tap(ENTER);
        finishLine();
        stay(1.6);
    }

    private void theEnd() throws Exception {
        chapter("end");
        tap(ESCAPE);
        stay(.4);
        goTo("Back to library");
        stay(.1);
        tap(ENTER);
        stay(.9);
        say("end");
        recorder.draw(folder.resolve("end.png"), .9, silentFrom - recorder.now() + 1.8);
    }

    /** Leaves the menus to hear the game for a moment, and comes back to the first one. */
    private void listen() throws Exception {
        finishLine();
        leaveMenus(2);
        pilot.fly();
        stay(2.8);
        pilot.rest();
        tap(ESCAPE);
        stay(.4);
    }

    private boolean isSelected(String game) {
        return app.library().selected().filter(rom -> rom.title().equals(game)).isPresent();
    }

    private void chapter(String name) throws Exception {
        finishLine();
        chapters.printf(Locale.ROOT, "%.2f %s%n", recorder.now(), name);
        System.err.printf("%.1f %s%n", recorder.now(), name);
    }

    /** Starts a line of the narrator when the one before is over. */
    private void say(String line) throws Exception {
        finishLine();
        cues.printf(Locale.ROOT, "%.3f %s%n", recorder.now(), line);
        silentFrom = recorder.now() + durations.get(line);
    }

    private void finishLine() throws Exception {
        double pause = .25;
        stay(Math.max(0, silentFrom + pause - recorder.now()));
    }

    private void stay(double seconds) throws Exception {
        recorder.film(seconds);
    }

    private void tap(int key) throws Exception {
        hold(key, .07);
    }

    private void hold(int key, double seconds) throws Exception {
        press(key, true);
        stay(seconds);
        press(key, false);
    }

    private void press(int key, boolean down) {
        app.handle(new Event.Key(key, down, false));
    }

    private void leaveMenus(int count) throws Exception {
        for (int i = 0; i < count; i++) {
            tap(ESCAPE);
            stay(.3);
        }
    }

    private void open(String option) throws Exception {
        goTo(option);
        stay(.3);
        tap(ENTER);
        stay(.7);
    }

    private void goTo(String option) throws Exception {
        List<String> labels = app.menu().options().stream().map(Menu.Option::label).toList();
        int wanted = labels.indexOf(option);
        if (wanted < 0) {
            throw new IllegalStateException("There is no " + option + " in " + labels);
        }
        while (app.menu().selected() != wanted) {
            tap(wanted > app.menu().selected() ? DOWN : UP);
            stay(.16);
        }
    }

    private void change(String option, String value) throws Exception {
        goTo(option);
        Menu menu = app.menu();
        for (int tries = 0; !menu.options().get(menu.selected()).state().get().equals(value); tries++) {
            if (tries > menu.options().size() * 2) {
                throw new IllegalStateException(option + " has no " + value);
            }
            tap(RIGHT);
            stay(.4);
        }
    }

    /** Plays BladeBuster well enough for a video: shoots all the time and moves around the middle of the screen. */
    private final class Pilot {

        private static final int FARTHEST = 3;

        private final Random random = new Random(4);
        private boolean flying;
        private int pictures;
        private int direction;
        private int place;

        void fly() {
            flying = true;
        }

        void rest() {
            flying = false;
            Tour.this.press(X, false);
            turn(0);
        }

        void press() {
            if (!flying) {
                return;
            }
            pictures++;
            Tour.this.press(X, pictures % 4 < 2);
            if (pictures % 9 == 0) {
                place += direction == LEFT ? -1 : direction == RIGHT ? 1 : 0;
                turn(choose());
            }
        }

        private int choose() {
            if (pictures % 72 == 0) {
                return DOWN;
            }
            if (Math.abs(place) >= FARTHEST) {
                return place < 0 ? RIGHT : LEFT;
            }
            return random.nextBoolean() ? LEFT : RIGHT;
        }

        private void turn(int next) {
            if (direction != 0) {
                Tour.this.press(direction, false);
            }
            direction = next;
            if (direction != 0) {
                Tour.this.press(direction, true);
            }
        }
    }
}
