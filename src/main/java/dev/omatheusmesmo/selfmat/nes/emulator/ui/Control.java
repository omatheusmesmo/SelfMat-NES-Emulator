package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import dev.omatheusmesmo.selfmat.nes.emulator.core.input.Button;

/**
 * What a key or a gamepad button can do in the game: hold a button of the console, or press it many times a second.
 */
enum Control {
    A("A", Button.A, false),
    B("B", Button.B, false),
    TURBO_A("Turbo A", Button.A, true),
    TURBO_B("Turbo B", Button.B, true),
    SELECT("Select", Button.SELECT, false),
    START("Start", Button.START, false),
    UP("Up", Button.UP, false),
    DOWN("Down", Button.DOWN, false),
    LEFT("Left", Button.LEFT, false),
    RIGHT("Right", Button.RIGHT, false);

    private final String label;
    private final Button button;
    private final boolean turbo;

    Control(String label, Button button, boolean turbo) {
        this.label = label;
        this.button = button;
        this.turbo = turbo;
    }

    String label() {
        return label;
    }

    Button button() {
        return button;
    }

    boolean isTurbo() {
        return turbo;
    }
}
