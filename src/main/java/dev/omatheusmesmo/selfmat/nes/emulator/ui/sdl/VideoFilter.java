package dev.omatheusmesmo.selfmat.nes.emulator.ui.sdl;

import java.util.Locale;

/**
 * The ways to draw the console picture. Each one is a shader with the same name in lower case.
 */
public enum VideoFilter {
    CRT("Television", true),
    COMPOSITE("Television, old cable", true),
    ARCADE("Arcade monitor", false),
    SCANLINES("Scanlines", false),
    LCD("Handheld LCD", false),
    SMOOTH("Smooth shapes", false),
    RELIEF("Shapes in relief", false),
    SHARP("Sharp pixels", false);

    /** How much the curved filters bend the picture. These must match {@code curve} in {@code common.glsl}. */
    public static final float CURVE_ACROSS = 0.016f;
    public static final float CURVE_DOWN = 0.024f;

    private final String label;
    private final boolean curved;

    VideoFilter(String label, boolean curved) {
        this.label = label;
        this.curved = curved;
    }

    /** @return Whether the picture is bent like the glass of a television. */
    public boolean isCurved() {
        return curved;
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
