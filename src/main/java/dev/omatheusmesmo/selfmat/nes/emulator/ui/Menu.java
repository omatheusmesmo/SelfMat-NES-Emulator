package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

/**
 * A list of options shown over the paused game, one of which is selected.
 */
final class Menu {

    /**
     * @param state What the option shows next to its label, asked again on every frame.
     * @param choose What happens when the user confirms the option.
     * @param adjust What happens when the user moves it one step to the left (-1) or to the right (1).
     * @param picture What to show on the screen while the option is selected, or null to leave the game there.
     */
    record Option(String label, Supplier<String> state, Runnable choose, IntConsumer adjust, int[] picture) {
    }

    private final String heading;
    private final String title;
    private final List<Option> options = new ArrayList<>();
    private int selected;

    /** @param heading What the menu is about, or null for the main menu of the game. */
    Menu(String heading) {
        this(heading, null);
    }

    /** @param title What to show in large letters, or null for the name of the game. */
    Menu(String heading, String title) {
        this.heading = heading;
        this.title = title;
    }

    Menu add(String label, Runnable choose) {
        return add(label, () -> "", choose);
    }

    Menu add(String label, Supplier<String> state, Runnable choose) {
        return add(label, state, choose, steps -> { });
    }

    Menu add(String label, Supplier<String> state, Runnable choose, IntConsumer adjust) {
        options.add(new Option(label, state, choose, adjust, null));
        return this;
    }

    Menu add(String label, String state, int[] picture, Runnable choose) {
        options.add(new Option(label, () -> state, choose, steps -> { }, picture));
        return this;
    }

    String heading() {
        return heading;
    }

    String title() {
        return title;
    }

    List<Option> options() {
        return options;
    }

    int selected() {
        return selected;
    }

    /** @return What the selected option shows on the screen, or null. */
    int[] picture() {
        return options.get(selected).picture();
    }

    void select(int index) {
        selected = index;
    }

    /** Moves the selection, from one end of the list to the other when it goes past it. */
    void move(int steps) {
        selected = Math.floorMod(selected + steps, options.size());
    }

    void choose() {
        options.get(selected).choose().run();
    }

    void adjust(int steps) {
        options.get(selected).adjust().accept(steps);
    }
}
