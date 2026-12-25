package dev.omatheusmesmo.selfmat.nes.emulator.ui;

/**
 * The room around a running game.
 */
enum Margin {
    NONE("None", 0),
    SMALL("Small", 8),
    LARGE("Large", 28);

    private final String label;
    private final float size;

    Margin(String label, float size) {
        this.label = label;
        this.size = size;
    }

    String label() {
        return label;
    }

    /** @return The least distance between the picture and the border of the window. */
    float size() {
        return size;
    }
}
