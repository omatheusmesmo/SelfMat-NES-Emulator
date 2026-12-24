package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import dev.omatheusmesmo.selfmat.nes.emulator.ui.sdl.Canvas;

/**
 * The name and the icon, drawn as console tiles: 8 by 8 pixels, three colors and transparent. SELFMAT is the name of
 * the family, banded by scanline in colors of the console being emulated, and the plain letters name the console.
 */
final class Wordmark {

    static final int TILE = 8;

    private static final String[][] FAMILY = {
            {".#####..", "###.###.", "###.....", ".#####..", "....###.", "###.###.", ".#####..", "........"},
            {"#######.", "###.....", "###.....", "######..", "###.....", "###.....", "#######.", "........"},
            {"###.....", "###.....", "###.....", "###.....", "###.....", "###.....", "#######.", "........"},
            {"#######.", "###.....", "###.....", "######..", "###.....", "###.....", "###.....", "........"},
            {"##...##.", "###.###.", "#######.", "#######.", "##.#.##.", "##...##.", "##...##.", "........"},
            {".#####..", "###.###.", "###.###.", "#######.", "###.###.", "###.###.", "###.###.", "........"},
            {"#######.", "#######.", "..###...", "..###...", "..###...", "..###...", "..###...", "........"},
    };
    private static final String[][] CONSOLE = {
            {"##...##.", "###..##.", "####.##.", "#######.", "##.####.", "##..###.", "##...##.", "........"},
            FAMILY[1],
            FAMILY[0],
    };

    private static final int[] BANDS = {
            Theme.CREAM, Theme.CREAM, Theme.CREAM, Theme.CORAL, Theme.CORAL, Theme.VIOLET, Theme.VIOLET, Theme.VIOLET
    };
    private static final int[] PLAIN = {
            Theme.TEXT, Theme.TEXT, Theme.TEXT, Theme.TEXT, Theme.TEXT, Theme.TEXT, Theme.TEXT, Theme.TEXT
    };
    private static final int WORD_GAP = 4;
    private static final int ICON_SCALE = 6;
    private static final int ICON_MARGIN = 8;
    private static final int OPAQUE = 0xFF000000;

    private Wordmark() {
    }

    /**
     * Draws the name with its top left corner at the given point.
     * @param pixel The size of one tile pixel.
     */
    static void draw(Canvas canvas, float x, float y, float pixel, float alpha) {
        drawWord(canvas, FAMILY, BANDS, x, y, pixel, alpha);
        drawWord(canvas, CONSOLE, PLAIN, x + (FAMILY.length * TILE + WORD_GAP) * pixel, y, pixel, alpha);
    }

    /**
     * Draws the first letter alone, which is the symbol of the family.
     */
    static void drawSymbol(Canvas canvas, float x, float y, float pixel, float alpha) {
        drawTile(canvas, FAMILY[0], BANDS, x, y, pixel, alpha);
    }

    private static void drawWord(Canvas canvas, String[][] word, int[] colors, float x, float y, float pixel, float alpha) {
        for (int letter = 0; letter < word.length; letter++) {
            drawTile(canvas, word[letter], colors, x + letter * TILE * pixel, y, pixel, alpha);
        }
    }

    private static void drawTile(Canvas canvas, String[] tile, int[] colors, float x, float y, float pixel, float alpha) {
        for (int row = 0; row < TILE; row++) {
            for (int column = 0; column < TILE; column++) {
                if (tile[row].charAt(column) == '#') {
                    canvas.rectangle(x + column * pixel, y + row * pixel, pixel, pixel, colors[row], alpha);
                }
            }
        }
    }

    static int iconSize() {
        return TILE * ICON_SCALE + 2 * ICON_MARGIN;
    }

    /**
     * @return The window icon as 0xAARRGGBB pixels: the first letter on the ground color.
     */
    static int[] icon() {
        int size = iconSize();
        int[] pixels = new int[size * size];
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                int column = Math.floorDiv(x - ICON_MARGIN - ICON_SCALE / 2, ICON_SCALE);
                int row = Math.floorDiv(y - ICON_MARGIN - ICON_SCALE / 2, ICON_SCALE);
                boolean inside = column >= 0 && column < TILE && row >= 0 && row < TILE;
                boolean drawn = inside && FAMILY[0][row].charAt(column) == '#';
                pixels[y * size + x] = OPAQUE | (drawn ? BANDS[row] : Theme.GROUND);
            }
        }
        return pixels;
    }
}
