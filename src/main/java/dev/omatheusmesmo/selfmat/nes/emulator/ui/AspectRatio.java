package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.Ppu;

/**
 * The shape of the picture.
 */
enum AspectRatio {
    /** NES pixels are slightly wider than tall on a television: 8 by 7. */
    TELEVISION("Television, 8:7 pixels", (float) Ppu.SCREEN_WIDTH / Ppu.SCREEN_HEIGHT * 8 / 7),
    STANDARD("4:3", 4f / 3),
    SQUARE("Square pixels", (float) Ppu.SCREEN_WIDTH / Ppu.SCREEN_HEIGHT);

    private final String label;
    private final float value;

    AspectRatio(String label, float value) {
        this.label = label;
        this.value = value;
    }

    String label() {
        return label;
    }

    /** @return The width of the picture divided by its height. */
    float value() {
        return value;
    }

    AspectRatio move(int steps) {
        return values()[Math.floorMod(ordinal() + steps, values().length)];
    }
}
