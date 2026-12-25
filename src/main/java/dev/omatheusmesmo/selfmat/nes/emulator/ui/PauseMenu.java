package dev.omatheusmesmo.selfmat.nes.emulator.ui;

/**
 * The options of the pause menu, in the order they are shown.
 */
enum PauseMenu {
    RESUME("Resume"),
    RESTART("Restart game"),
    CRT("CRT screen"),
    FULLSCREEN("Fullscreen"),
    LIBRARY("Back to library");

    private final String label;

    PauseMenu(String label) {
        this.label = label;
    }

    String label() {
        return label;
    }

    PauseMenu move(int steps) {
        return values()[Math.floorMod(ordinal() + steps, values().length)];
    }
}
