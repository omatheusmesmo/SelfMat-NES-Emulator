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
     */
    record Option(String label, Supplier<String> state, Runnable choose, IntConsumer adjust) {
    }

    private final String heading;
    private final List<Option> options = new ArrayList<>();
    private int selected;

    /** @param heading What the menu is about, or null for the main menu of the game. */
    Menu(String heading) {
        this.heading = heading;
    }

    Menu add(String label, Runnable choose) {
        return add(label, () -> "", choose);
    }

    Menu add(String label, Supplier<String> state, Runnable choose) {
        return add(label, state, choose, steps -> { });
    }

    Menu add(String label, Supplier<String> state, Runnable choose, IntConsumer adjust) {
        options.add(new Option(label, state, choose, adjust));
        return this;
    }

    String heading() {
        return heading;
    }

    List<Option> options() {
        return options;
    }

    int selected() {
        return selected;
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
