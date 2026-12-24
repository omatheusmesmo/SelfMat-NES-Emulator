package dev.omatheusmesmo.selfmat.nes.emulator.ui.sdl;

import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.Ppu;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_BYTE;
import static java.lang.foreign.ValueLayout.JAVA_FLOAT;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_LONG;

/**
 * Draws the interface. Everything except the console picture comes from one texture, so shapes and text are
 * collected as quads in Java and handed to the GPU in very few native calls.
 * Coordinates are logical: the window is always at least {@link #MIN_WIDTH} by {@link #MIN_HEIGHT} units.
 */
public final class Canvas {

    public static final float MIN_WIDTH = 1280;
    public static final float MIN_HEIGHT = 800;

    static final long COLOR_OFFSET = 2 * Float.BYTES;
    static final long TEXTURE_OFFSET = 6 * Float.BYTES;

    private static final int FLOATS_PER_VERTEX = 8;
    private static final int VERTICES_PER_QUAD = 4;
    private static final int INDICES_PER_QUAD = 6;
    private static final int MAX_QUADS = 8192;
    private static final int SHAPE_RADIUS = 64;
    private static final int SHADER_DESCRIPTION_BYTES = 56;
    private static final int RENDER_STATE_DESCRIPTION_BYTES = 64;
    private static final int FRAGMENT_STAGE = 1;
    private static final String ELLIPSIS = "...";

    private final Arena arena = Arena.ofAuto();
    private final MemorySegment renderer;
    private final MemorySegment device;
    private final MemorySegment crtShader;
    private final MemorySegment crtParameters = arena.allocate(4 * Float.BYTES, 16);
    private final Atlas atlas = Atlas.load();
    private final MemorySegment atlasTexture;
    private final MemorySegment picture;
    private final MemorySegment picturePixels = arena.allocate(JAVA_INT, Ppu.SCREEN_WIDTH * Ppu.SCREEN_HEIGHT);

    private final float[] vertices = new float[MAX_QUADS * VERTICES_PER_QUAD * FLOATS_PER_VERTEX];
    private final MemorySegment vertexBuffer = arena.allocate(JAVA_FLOAT, vertices.length);
    private final MemorySegment indices = createIndices();
    private final MemorySegment outputWidth = arena.allocate(JAVA_INT);
    private final MemorySegment outputHeight = arena.allocate(JAVA_INT);

    private int quads;
    private float scale = 1;
    private float width = MIN_WIDTH;
    private float height = MIN_HEIGHT;

    Canvas(MemorySegment window) {
        device = Sdl.supportsShaders() ? Sdl.createGpuDevice(Sdl.GPU_SHADERFORMAT_SPIRV) : MemorySegment.NULL;
        MemorySegment gpuRenderer = Sdl.isNull(device) ? MemorySegment.NULL : Sdl.createGpuRenderer(device, window);
        renderer = Sdl.isNull(gpuRenderer) ? Sdl.createRenderer(window) : gpuRenderer;
        crtShader = Sdl.isNull(gpuRenderer) ? MemorySegment.NULL : createCrtShader();
        Sdl.setRenderVSync(renderer, 1);
        Sdl.setRenderDrawBlendMode(renderer, Sdl.BLENDMODE_BLEND);
        atlasTexture = createAtlasTexture();
        picture = Sdl.createTexture(renderer, Sdl.PIXELFORMAT_XRGB8888, Sdl.TEXTUREACCESS_STREAMING,
                Ppu.SCREEN_WIDTH, Ppu.SCREEN_HEIGHT);
        Sdl.setTextureBlendMode(picture, Sdl.BLENDMODE_BLEND);
    }

    /** @return Whether the CRT effect is available on this machine. */
    public boolean supportsCrt() {
        return !Sdl.isNull(crtShader);
    }

    public float width() {
        return width;
    }

    public float height() {
        return height;
    }

    /** @return Logical units per window unit, to convert mouse positions. */
    float unitsPerPixel() {
        return 1 / scale;
    }

    /**
     * Starts a frame filled with one color, adapting to the current window size.
     */
    public void begin(int background) {
        Sdl.getRenderOutputSize(renderer, outputWidth, outputHeight);
        int pixelWidth = Math.max(1, outputWidth.get(JAVA_INT, 0));
        int pixelHeight = Math.max(1, outputHeight.get(JAVA_INT, 0));
        scale = Math.min(pixelWidth / MIN_WIDTH, pixelHeight / MIN_HEIGHT);
        width = pixelWidth / scale;
        height = pixelHeight / scale;
        rectangle(0, 0, width, height, background, 1);
    }

    /**
     * Finishes the frame and waits for the display.
     */
    public void end() {
        flush();
        Sdl.renderPresent(renderer);
    }

    public void rectangle(float x, float y, float w, float h, int color, float alpha) {
        gradient(x, y, w, h, color, alpha, color, alpha);
    }

    /** Fills a rectangle blending from the top color to the bottom one. */
    public void gradient(float x, float y, float w, float h, int top, float topAlpha, int bottom, float bottomAlpha) {
        float u = atlas.solidX + 4;
        float v = atlas.solidY + 4;
        quad(x, y, w, h, u, v, u, v, top, topAlpha, bottom, bottomAlpha);
    }

    public void rounded(float x, float y, float w, float h, float radius, int color, float alpha) {
        float r = Math.min(radius, Math.min(w, h) / 2);
        float left = atlas.discX;
        float top = atlas.discY;
        float middleX = left + SHAPE_RADIUS;
        float middleY = top + SHAPE_RADIUS;
        float right = middleX + SHAPE_RADIUS;
        float bottom = middleY + SHAPE_RADIUS;
        quad(x, y, r, r, left, top, middleX, middleY, color, alpha, color, alpha);
        quad(x + w - r, y, r, r, middleX, top, right, middleY, color, alpha, color, alpha);
        quad(x, y + h - r, r, r, left, middleY, middleX, bottom, color, alpha, color, alpha);
        quad(x + w - r, y + h - r, r, r, middleX, middleY, right, bottom, color, alpha, color, alpha);
        rectangle(x + r, y, w - 2 * r, h, color, alpha);
        rectangle(x, y + r, r, h - 2 * r, color, alpha);
        rectangle(x + w - r, y + r, r, h - 2 * r, color, alpha);
    }

    /** Draws a rounded box with a border, by covering a larger box with a smaller one. */
    public void bordered(float x, float y, float w, float h, float radius, float border, int line, int fill, float alpha) {
        rounded(x, y, w, h, radius, line, alpha);
        rounded(x + border, y + border, w - 2 * border, h - 2 * border, radius - border, fill, alpha);
    }

    /** Draws a soft light centered at the given point. */
    public void glow(float centerX, float centerY, float radiusX, float radiusY, int color, float alpha) {
        float size = 2 * SHAPE_RADIUS;
        quad(centerX - radiusX, centerY - radiusY, 2 * radiusX, 2 * radiusY,
                atlas.glowX, atlas.glowY, atlas.glowX + size, atlas.glowY + size, color, alpha, color, alpha);
    }

    /**
     * Writes one line of text with its top left corner at the given point.
     * @return The x coordinate where the text ends.
     */
    public float text(Font font, String text, float x, float y, int color, float alpha) {
        Atlas.Style style = atlas.style(font);
        float pen = x;
        for (int i = 0; i < text.length(); i++) {
            Atlas.Glyph glyph = style.glyph(text.charAt(i));
            float left = Math.round((pen + glyph.left()) * scale) / scale;
            float top = Math.round((y + glyph.top()) * scale) / scale;
            quad(left, top, (float) glyph.width() / atlas.oversampling, (float) glyph.height() / atlas.oversampling,
                    glyph.x(), glyph.y(), glyph.x() + glyph.width(), glyph.y() + glyph.height(), color, alpha, color, alpha);
            pen += glyph.advance();
        }
        return pen;
    }

    public float textWidth(Font font, String text) {
        Atlas.Style style = atlas.style(font);
        float total = 0;
        for (int i = 0; i < text.length(); i++) {
            total += style.glyph(text.charAt(i)).advance();
        }
        return total;
    }

    public float lineHeight(Font font) {
        return atlas.style(font).lineHeight();
    }

    /** Shortens a text with an ellipsis until it fits. */
    public String fit(Font font, String text, float maxWidth) {
        if (textWidth(font, text) <= maxWidth) {
            return text;
        }
        int length = text.length();
        while (length > 0 && textWidth(font, text.substring(0, length) + ELLIPSIS) > maxWidth) {
            length--;
        }
        return text.substring(0, length).stripTrailing() + ELLIPSIS;
    }

    /** Replaces the console picture. */
    public void updatePicture(int[] pixels) {
        MemorySegment.copy(pixels, 0, picturePixels, JAVA_INT, 0, pixels.length);
        Sdl.updateTexture(picture, picturePixels, Ppu.SCREEN_WIDTH * Integer.BYTES);
    }

    /**
     * Draws the console picture.
     * @param crt How strong the CRT effect is, from 0 to 1. Ignored when it is not supported.
     */
    public void picture(float x, float y, float w, float h, float radius, float crt, float alpha) {
        flush();
        if (supportsCrt()) {
            crtParameters.setAtIndex(JAVA_FLOAT, 0, w * scale);
            crtParameters.setAtIndex(JAVA_FLOAT, 1, h * scale);
            crtParameters.setAtIndex(JAVA_FLOAT, 2, radius * scale);
            crtParameters.setAtIndex(JAVA_FLOAT, 3, crt);
            Sdl.setGpuRenderStateFragmentUniforms(crtShader, crtParameters);
            Sdl.setGpuRenderState(renderer, crtShader);
        }
        quad(x, y, w, h, 0, 0, atlas.width, atlas.height, 0xFFFFFF, alpha, 0xFFFFFF, alpha);
        flush(picture);
        if (supportsCrt()) {
            Sdl.setGpuRenderState(renderer, MemorySegment.NULL);
        }
    }

    private void quad(float x, float y, float w, float h, float u0, float v0, float u1, float v1,
                      int top, float topAlpha, int bottom, float bottomAlpha) {
        if (quads == MAX_QUADS) {
            flush();
        }
        int offset = quads * VERTICES_PER_QUAD * FLOATS_PER_VERTEX;
        vertex(offset, x, y, top, topAlpha, u0, v0);
        vertex(offset + FLOATS_PER_VERTEX, x + w, y, top, topAlpha, u1, v0);
        vertex(offset + 2 * FLOATS_PER_VERTEX, x + w, y + h, bottom, bottomAlpha, u1, v1);
        vertex(offset + 3 * FLOATS_PER_VERTEX, x, y + h, bottom, bottomAlpha, u0, v1);
        quads++;
    }

    private void vertex(int offset, float x, float y, int color, float alpha, float u, float v) {
        vertices[offset] = x * scale;
        vertices[offset + 1] = y * scale;
        vertices[offset + 2] = ((color >> 16) & 0xFF) / 255f;
        vertices[offset + 3] = ((color >> 8) & 0xFF) / 255f;
        vertices[offset + 4] = (color & 0xFF) / 255f;
        vertices[offset + 5] = alpha;
        vertices[offset + 6] = u / atlas.width;
        vertices[offset + 7] = v / atlas.height;
    }

    private void flush() {
        flush(atlasTexture);
    }

    private void flush(MemorySegment texture) {
        if (quads == 0) {
            return;
        }
        int vertexCount = quads * VERTICES_PER_QUAD;
        MemorySegment.copy(vertices, 0, vertexBuffer, JAVA_FLOAT, 0, vertexCount * FLOATS_PER_VERTEX);
        Sdl.renderGeometry(renderer, texture, vertexBuffer, FLOATS_PER_VERTEX * Float.BYTES, vertexCount,
                indices, quads * INDICES_PER_QUAD);
        quads = 0;
    }

    private MemorySegment createIndices() {
        MemorySegment segment = arena.allocate(JAVA_INT, MAX_QUADS * INDICES_PER_QUAD);
        int[] corners = {0, 1, 2, 0, 2, 3};
        for (int i = 0; i < MAX_QUADS * INDICES_PER_QUAD; i++) {
            segment.setAtIndex(JAVA_INT, i, i / INDICES_PER_QUAD * VERTICES_PER_QUAD + corners[i % INDICES_PER_QUAD]);
        }
        return segment;
    }

    private MemorySegment createAtlasTexture() {
        int[] pixels = new int[atlas.alpha.length];
        for (int i = 0; i < pixels.length; i++) {
            pixels[i] = (atlas.alpha[i] & 0xFF) << 24 | 0xFFFFFF;
        }
        MemorySegment texture = Sdl.createTexture(renderer, Sdl.PIXELFORMAT_RGBA32, Sdl.TEXTUREACCESS_STATIC,
                atlas.width, atlas.height);
        try (Arena temporary = Arena.ofConfined()) {
            Sdl.updateTexture(texture, temporary.allocateFrom(JAVA_INT, pixels), atlas.width * Integer.BYTES);
        }
        Sdl.setTextureBlendMode(texture, Sdl.BLENDMODE_BLEND);
        return texture;
    }

    /**
     * @return The render state that draws with the CRT shader, or NULL when the driver rejects it.
     */
    private MemorySegment createCrtShader() {
        byte[] code = readShader();
        MemorySegment description = arena.allocate(SHADER_DESCRIPTION_BYTES, Long.BYTES);
        description.set(JAVA_LONG, 0, code.length);
        description.set(ADDRESS, 8, arena.allocateFrom(JAVA_BYTE, code));
        description.set(ADDRESS, 16, arena.allocateFrom("main"));
        description.set(JAVA_INT, 24, Sdl.GPU_SHADERFORMAT_SPIRV);
        description.set(JAVA_INT, 28, FRAGMENT_STAGE);
        description.set(JAVA_INT, 32, 1);
        description.set(JAVA_INT, 44, 1);
        MemorySegment shader = Sdl.createGpuShader(device, description);
        if (Sdl.isNull(shader)) {
            return MemorySegment.NULL;
        }
        MemorySegment stateDescription = arena.allocate(RENDER_STATE_DESCRIPTION_BYTES, Long.BYTES);
        stateDescription.set(ADDRESS, 0, shader);
        return Sdl.createGpuRenderState(renderer, stateDescription);
    }

    private static byte[] readShader() {
        try (InputStream input = Canvas.class.getResourceAsStream("/ui/crt.spv")) {
            return input.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
