package dev.omatheusmesmo.selfmat.nes.emulator.ui.sdl;

import java.util.Locale;

/**
 * The ways to draw the console picture. Each one is a shader with the same name in lower case.
 */
public enum VideoFilter {
    CRT("Television"),
    COMPOSITE("Television, old cable"),
    ARCADE("Arcade monitor"),
    SCANLINES("Scanlines"),
    LCD("Handheld LCD"),
    SMOOTH("Smooth shapes"),
    SHARP("Sharp pixels");

    private final String label;

    VideoFilter(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    /** @return The filter some places further in the list, which starts again after the last one. */
    public VideoFilter move(int steps) {
        return values()[Math.floorMod(ordinal() + steps, values().length)];
    }

    String resource() {
        return "/ui/shaders/" + name().toLowerCase(Locale.ROOT) + ".spv";
    }
}
