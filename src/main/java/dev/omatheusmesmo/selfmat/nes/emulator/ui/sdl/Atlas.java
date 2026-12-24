package dev.omatheusmesmo.selfmat.nes.emulator.ui.sdl;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.zip.GZIPInputStream;

/**
 * The alpha texture with every glyph and shape of the interface, plus the font metrics. Written by
 * {@code tools/build-ui-assets.py}.
 */
final class Atlas {

    private static final String RESOURCE = "/ui/atlas.gz";
    private static final int FIRST_CHARACTER = ' ';
    private static final int LAST_CHARACTER = 0xFF;

    /**
     * A character: its rectangle in the texture, its offset from the pen position and how far it moves the pen.
     */
    record Glyph(int x, int y, int width, int height, float left, float top, float advance) {
    }

    record Style(float ascent, float lineHeight, Glyph[] glyphs) {

        /** Characters missing from the font are shown as question marks. */
        Glyph glyph(char character) {
            if (character >= FIRST_CHARACTER && character <= LAST_CHARACTER && glyphs[character - FIRST_CHARACTER] != null) {
                return glyphs[character - FIRST_CHARACTER];
            }
            return glyphs['?' - FIRST_CHARACTER];
        }
    }

    final int width;
    final int height;
    final int oversampling;
    final int solidX;
    final int solidY;
    final int discX;
    final int discY;
    final int glowX;
    final int glowY;
    final byte[] alpha;
    private final Style[] styles;

    private Atlas(DataInputStream input) throws IOException {
        width = input.readInt();
        height = input.readInt();
        oversampling = input.readInt();
        solidX = input.readInt();
        solidY = input.readInt();
        discX = input.readInt();
        discY = input.readInt();
        glowX = input.readInt();
        glowY = input.readInt();
        styles = new Style[input.readInt()];
        for (int i = 0; i < styles.length; i++) {
            styles[i] = readStyle(input);
        }
        alpha = input.readNBytes(width * height);
    }

    static Atlas load() {
        try (InputStream resource = Atlas.class.getResourceAsStream(RESOURCE);
             DataInputStream input = new DataInputStream(new BufferedInputStream(new GZIPInputStream(resource)))) {
            return new Atlas(input);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    Style style(Font font) {
        return styles[font.ordinal()];
    }

    private static Style readStyle(DataInputStream input) throws IOException {
        float ascent = input.readFloat();
        float lineHeight = input.readFloat();
        Glyph[] glyphs = new Glyph[LAST_CHARACTER - FIRST_CHARACTER + 1];
        int count = input.readInt();
        for (int i = 0; i < count; i++) {
            int character = input.readInt();
            Glyph glyph = new Glyph(input.readInt(), input.readInt(), input.readInt(), input.readInt(),
                    input.readFloat(), input.readFloat(), input.readFloat());
            if (character <= LAST_CHARACTER) {
                glyphs[character - FIRST_CHARACTER] = glyph;
            }
        }
        return new Style(ascent, lineHeight, glyphs);
    }
}
