package dev.omatheusmesmo.selfmat.nes.emulator.ui.sdl;

import java.io.IOException;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemoryLayout;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Optional;
import java.util.stream.Stream;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_BOOLEAN;
import static java.lang.foreign.ValueLayout.JAVA_FLOAT;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_LONG;

/**
 * The part of the SDL3 C library that the interface needs, called through the Foreign Function and Memory API.
 * Each method is named after its SDL function. Functions newer than SDL 3.2 are optional.
 */
final class Sdl {

    static final int INIT_AUDIO = 0x10;
    static final int INIT_VIDEO = 0x20;
    static final int INIT_GAMEPAD = 0x2000;
    static final long WINDOW_RESIZABLE = 0x20;
    static final long WINDOW_HIGH_PIXEL_DENSITY = 0x2000;
    static final int PIXELFORMAT_XRGB8888 = 0x16161804;
    static final int PIXELFORMAT_RGBA32 = 0x16762004;
    static final int TEXTUREACCESS_STATIC = 0;
    static final int TEXTUREACCESS_STREAMING = 1;
    static final int BLENDMODE_BLEND = 1;
    static final int GPU_SHADERFORMAT_SPIRV = 2;
    static final int FOLDER_PICTURES = 5;

    /** The last one is where Homebrew installs it on Apple silicon, which macOS does not search. */
    private static final String[] LIBRARY_NAMES = {
            "libSDL3.so.0", "libSDL3.0.dylib", "SDL3.dll", "/opt/homebrew/lib/libSDL3.0.dylib"
    };
    private static final String[] BUNDLED_NAMES = {"libSDL3.so.0", "libSDL3.0.dylib"};
    private static final long MAX_STRING_BYTES = 1 << 16;

    private static final Linker LINKER = Linker.nativeLinker();
    private static final SymbolLookup LIBRARY = openLibrary();

    private static final MethodHandle INIT = function("SDL_Init", JAVA_BOOLEAN, JAVA_INT);
    private static final MethodHandle QUIT = procedure("SDL_Quit");
    private static final MethodHandle GET_ERROR = function("SDL_GetError", ADDRESS);
    private static final MethodHandle CREATE_WINDOW =
            function("SDL_CreateWindow", ADDRESS, ADDRESS, JAVA_INT, JAVA_INT, JAVA_LONG);
    private static final MethodHandle SET_WINDOW_TITLE = function("SDL_SetWindowTitle", JAVA_BOOLEAN, ADDRESS, ADDRESS);
    private static final MethodHandle SET_WINDOW_FULLSCREEN =
            function("SDL_SetWindowFullscreen", JAVA_BOOLEAN, ADDRESS, JAVA_BOOLEAN);
    private static final MethodHandle GET_WINDOW_PIXEL_DENSITY = function("SDL_GetWindowPixelDensity", JAVA_FLOAT, ADDRESS);
    private static final MethodHandle CREATE_SURFACE_FROM =
            function("SDL_CreateSurfaceFrom", ADDRESS, JAVA_INT, JAVA_INT, JAVA_INT, ADDRESS, JAVA_INT);
    private static final MethodHandle SET_WINDOW_ICON = function("SDL_SetWindowIcon", JAVA_BOOLEAN, ADDRESS, ADDRESS);
    private static final MethodHandle POLL_EVENT = function("SDL_PollEvent", JAVA_BOOLEAN, ADDRESS);
    private static final MethodHandle START_TEXT_INPUT = function("SDL_StartTextInput", JAVA_BOOLEAN, ADDRESS);
    private static final MethodHandle STOP_TEXT_INPUT = function("SDL_StopTextInput", JAVA_BOOLEAN, ADDRESS);
    private static final MethodHandle GET_CLIPBOARD_TEXT = function("SDL_GetClipboardText", ADDRESS);
    private static final MethodHandle FREE = procedure("SDL_free", ADDRESS);
    private static final MethodHandle GET_SCANCODE_NAME = function("SDL_GetScancodeName", ADDRESS, JAVA_INT);
    private static final MethodHandle CREATE_RENDERER = function("SDL_CreateRenderer", ADDRESS, ADDRESS, ADDRESS);
    private static final MethodHandle SET_RENDER_VSYNC = function("SDL_SetRenderVSync", JAVA_BOOLEAN, ADDRESS, JAVA_INT);
    private static final MethodHandle GET_RENDER_OUTPUT_SIZE =
            function("SDL_GetRenderOutputSize", JAVA_BOOLEAN, ADDRESS, ADDRESS, ADDRESS);
    private static final MethodHandle CREATE_TEXTURE =
            function("SDL_CreateTexture", ADDRESS, ADDRESS, JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT);
    private static final MethodHandle UPDATE_TEXTURE =
            function("SDL_UpdateTexture", JAVA_BOOLEAN, ADDRESS, ADDRESS, ADDRESS, JAVA_INT);
    private static final MethodHandle SET_TEXTURE_BLEND_MODE =
            function("SDL_SetTextureBlendMode", JAVA_BOOLEAN, ADDRESS, JAVA_INT);
    private static final MethodHandle SET_RENDER_DRAW_BLEND_MODE =
            function("SDL_SetRenderDrawBlendMode", JAVA_BOOLEAN, ADDRESS, JAVA_INT);
    private static final MethodHandle RENDER_GEOMETRY = function("SDL_RenderGeometryRaw", JAVA_BOOLEAN,
            ADDRESS, ADDRESS, ADDRESS, JAVA_INT, ADDRESS, JAVA_INT, ADDRESS, JAVA_INT, JAVA_INT, ADDRESS, JAVA_INT, JAVA_INT);
    private static final MethodHandle RENDER_PRESENT = function("SDL_RenderPresent", JAVA_BOOLEAN, ADDRESS);
    private static final MethodHandle GET_DEFAULT_CURSOR = function("SDL_GetDefaultCursor", ADDRESS);
    private static final MethodHandle CREATE_SYSTEM_CURSOR = function("SDL_CreateSystemCursor", ADDRESS, JAVA_INT);
    private static final MethodHandle SET_CURSOR = function("SDL_SetCursor", JAVA_BOOLEAN, ADDRESS);
    private static final MethodHandle OPEN_GAMEPAD = function("SDL_OpenGamepad", ADDRESS, JAVA_INT);
    private static final MethodHandle CLOSE_GAMEPAD = procedure("SDL_CloseGamepad", ADDRESS);
    private static final MethodHandle IS_GAMEPAD = function("SDL_IsGamepad", JAVA_BOOLEAN, JAVA_INT);
    private static final MethodHandle SET_GAMEPAD_MAPPING = function("SDL_SetGamepadMapping", JAVA_BOOLEAN, JAVA_INT, ADDRESS);
    private static final MethodHandle OPEN_AUDIO_DEVICE_STREAM =
            function("SDL_OpenAudioDeviceStream", ADDRESS, JAVA_INT, ADDRESS, ADDRESS, ADDRESS);
    private static final MethodHandle RESUME_AUDIO_STREAM_DEVICE =
            function("SDL_ResumeAudioStreamDevice", JAVA_BOOLEAN, ADDRESS);
    private static final MethodHandle PUT_AUDIO_STREAM_DATA =
            function("SDL_PutAudioStreamData", JAVA_BOOLEAN, ADDRESS, ADDRESS, JAVA_INT);
    private static final MethodHandle GET_AUDIO_STREAM_QUEUED = function("SDL_GetAudioStreamQueued", JAVA_INT, ADDRESS);
    private static final MethodHandle SET_AUDIO_STREAM_GAIN =
            function("SDL_SetAudioStreamGain", JAVA_BOOLEAN, ADDRESS, JAVA_FLOAT);
    private static final MethodHandle GET_USER_FOLDER = function("SDL_GetUserFolder", ADDRESS, JAVA_INT);
    private static final MethodHandle CLEAR_AUDIO_STREAM = function("SDL_ClearAudioStream", JAVA_BOOLEAN, ADDRESS);

    private static final MethodHandle SHOW_OPEN_FOLDER_DIALOG = LINKER.downcallHandle(
            LIBRARY.findOrThrow("SDL_ShowOpenFolderDialog"),
            FunctionDescriptor.ofVoid(ADDRESS, ADDRESS, ADDRESS, ADDRESS, JAVA_BOOLEAN));
    private static final MethodHandle SHOW_OPEN_FILE_DIALOG = LINKER.downcallHandle(
            LIBRARY.findOrThrow("SDL_ShowOpenFileDialog"),
            FunctionDescriptor.ofVoid(ADDRESS, ADDRESS, ADDRESS, ADDRESS, JAVA_INT, ADDRESS, JAVA_BOOLEAN));

    private static final Optional<MethodHandle> CREATE_GPU_RENDERER =
            optional("SDL_CreateGPURenderer", FunctionDescriptor.of(ADDRESS, ADDRESS, ADDRESS));
    private static final Optional<MethodHandle> CREATE_GPU_DEVICE =
            optional("SDL_CreateGPUDevice", FunctionDescriptor.of(ADDRESS, JAVA_INT, JAVA_BOOLEAN, ADDRESS));
    private static final Optional<MethodHandle> CREATE_GPU_SHADER =
            optional("SDL_CreateGPUShader", FunctionDescriptor.of(ADDRESS, ADDRESS, ADDRESS));
    private static final Optional<MethodHandle> CREATE_GPU_RENDER_STATE =
            optional("SDL_CreateGPURenderState", FunctionDescriptor.of(ADDRESS, ADDRESS, ADDRESS));
    private static final Optional<MethodHandle> SET_GPU_RENDER_STATE_FRAGMENT_UNIFORMS =
            optional("SDL_SetGPURenderStateFragmentUniforms",
                    FunctionDescriptor.of(JAVA_BOOLEAN, ADDRESS, JAVA_INT, ADDRESS, JAVA_INT));
    private static final Optional<MethodHandle> SET_GPU_RENDER_STATE =
            optional("SDL_SetGPURenderState", FunctionDescriptor.of(JAVA_BOOLEAN, ADDRESS, ADDRESS));

    private Sdl() {
    }

    static void init(int subsystems) {
        check(call(() -> (boolean) INIT.invokeExact(subsystems)), "SDL_Init");
    }

    static void quit() {
        call(() -> {
            QUIT.invokeExact();
            return null;
        });
    }

    static String getError() {
        return string(call(() -> (MemorySegment) GET_ERROR.invokeExact()));
    }

    static MemorySegment createWindow(MemorySegment title, int width, int height, long flags) {
        return require(call(() -> (MemorySegment) CREATE_WINDOW.invokeExact(title, width, height, flags)), "SDL_CreateWindow");
    }

    static void setWindowTitle(MemorySegment window, MemorySegment title) {
        call(() -> (boolean) SET_WINDOW_TITLE.invokeExact(window, title));
    }

    static void setWindowFullscreen(MemorySegment window, boolean fullscreen) {
        call(() -> (boolean) SET_WINDOW_FULLSCREEN.invokeExact(window, fullscreen));
    }

    static float getWindowPixelDensity(MemorySegment window) {
        return call(() -> (float) GET_WINDOW_PIXEL_DENSITY.invokeExact(window));
    }

    static MemorySegment createSurfaceFrom(int width, int height, int format, MemorySegment pixels, int pitch) {
        return call(() -> (MemorySegment) CREATE_SURFACE_FROM.invokeExact(width, height, format, pixels, pitch));
    }

    static void setWindowIcon(MemorySegment window, MemorySegment surface) {
        call(() -> (boolean) SET_WINDOW_ICON.invokeExact(window, surface));
    }

    static boolean pollEvent(MemorySegment event) {
        return call(() -> (boolean) POLL_EVENT.invokeExact(event));
    }

    static MemorySegment createRenderer(MemorySegment window) {
        return require(call(() -> (MemorySegment) CREATE_RENDERER.invokeExact(window, MemorySegment.NULL)), "SDL_CreateRenderer");
    }

    static boolean setRenderVSync(MemorySegment renderer, int interval) {
        return call(() -> (boolean) SET_RENDER_VSYNC.invokeExact(renderer, interval));
    }

    static void getRenderOutputSize(MemorySegment renderer, MemorySegment width, MemorySegment height) {
        call(() -> (boolean) GET_RENDER_OUTPUT_SIZE.invokeExact(renderer, width, height));
    }

    static MemorySegment createTexture(MemorySegment renderer, int format, int access, int width, int height) {
        return require(call(() -> (MemorySegment) CREATE_TEXTURE.invokeExact(renderer, format, access, width, height)),
                "SDL_CreateTexture");
    }

    static void updateTexture(MemorySegment texture, MemorySegment pixels, int pitch) {
        call(() -> (boolean) UPDATE_TEXTURE.invokeExact(texture, MemorySegment.NULL, pixels, pitch));
    }

    static void setTextureBlendMode(MemorySegment texture, int mode) {
        call(() -> (boolean) SET_TEXTURE_BLEND_MODE.invokeExact(texture, mode));
    }

    static void setRenderDrawBlendMode(MemorySegment renderer, int mode) {
        call(() -> (boolean) SET_RENDER_DRAW_BLEND_MODE.invokeExact(renderer, mode));
    }

    static void renderGeometry(MemorySegment renderer, MemorySegment texture, MemorySegment vertices, int vertexBytes,
                               int vertexCount, MemorySegment indices, int indexCount) {
        MemorySegment colors = vertices.asSlice(Canvas.COLOR_OFFSET);
        MemorySegment coordinates = vertices.asSlice(Canvas.TEXTURE_OFFSET);
        call(() -> (boolean) RENDER_GEOMETRY.invokeExact(renderer, texture, vertices, vertexBytes, colors, vertexBytes,
                coordinates, vertexBytes, vertexCount, indices, indexCount, Integer.BYTES));
    }

    static void renderPresent(MemorySegment renderer) {
        call(() -> (boolean) RENDER_PRESENT.invokeExact(renderer));
    }

    static void startTextInput(MemorySegment window) {
        call(() -> (boolean) START_TEXT_INPUT.invokeExact(window));
    }

    static void stopTextInput(MemorySegment window) {
        call(() -> (boolean) STOP_TEXT_INPUT.invokeExact(window));
    }

    static String getClipboardText() {
        MemorySegment text = call(() -> (MemorySegment) GET_CLIPBOARD_TEXT.invokeExact());
        String copy = string(text);
        call(() -> {
            FREE.invokeExact(text);
            return null;
        });
        return copy;
    }

    static void setAudioStreamGain(MemorySegment stream, float gain) {
        call(() -> (boolean) SET_AUDIO_STREAM_GAIN.invokeExact(stream, gain));
    }

    static String getUserFolder(int folder) {
        return string(call(() -> (MemorySegment) GET_USER_FOLDER.invokeExact(folder)));
    }

    static String getScancodeName(int scancode) {
        return string(call(() -> (MemorySegment) GET_SCANCODE_NAME.invokeExact(scancode)));
    }

    static MemorySegment openGamepad(int id) {
        return call(() -> (MemorySegment) OPEN_GAMEPAD.invokeExact(id));
    }

    static void closeGamepad(MemorySegment gamepad) {
        call(() -> {
            CLOSE_GAMEPAD.invokeExact(gamepad);
            return null;
        });
    }

    static boolean isGamepad(int id) {
        return call(() -> (boolean) IS_GAMEPAD.invokeExact(id));
    }

    static boolean setGamepadMapping(int id, MemorySegment mapping) {
        return call(() -> (boolean) SET_GAMEPAD_MAPPING.invokeExact(id, mapping));
    }

    static MemorySegment openAudioDeviceStream(int device, MemorySegment specification) {
        return call(() -> (MemorySegment) OPEN_AUDIO_DEVICE_STREAM.invokeExact(
                device, specification, MemorySegment.NULL, MemorySegment.NULL));
    }

    static void resumeAudioStreamDevice(MemorySegment stream) {
        call(() -> (boolean) RESUME_AUDIO_STREAM_DEVICE.invokeExact(stream));
    }

    static MemorySegment getDefaultCursor() {
        return call(() -> (MemorySegment) GET_DEFAULT_CURSOR.invokeExact());
    }

    static MemorySegment createSystemCursor(int shape) {
        return call(() -> (MemorySegment) CREATE_SYSTEM_CURSOR.invokeExact(shape));
    }

    static void setCursor(MemorySegment cursor) {
        call(() -> (boolean) SET_CURSOR.invokeExact(cursor));
    }

    static void putAudioStreamData(MemorySegment stream, MemorySegment data, int length) {
        call(() -> (boolean) PUT_AUDIO_STREAM_DATA.invokeExact(stream, data, length));
    }

    static int getAudioStreamQueued(MemorySegment stream) {
        return call(() -> (int) GET_AUDIO_STREAM_QUEUED.invokeExact(stream));
    }

    static void clearAudioStream(MemorySegment stream) {
        call(() -> (boolean) CLEAR_AUDIO_STREAM.invokeExact(stream));
    }

    /**
     * @param callback Address of a C function that receives the chosen folders, possibly on another thread.
     */
    static void showOpenFolderDialog(MemorySegment callback, MemorySegment window) {
        call(() -> {
            SHOW_OPEN_FOLDER_DIALOG.invokeExact(callback, MemorySegment.NULL, window, MemorySegment.NULL, false);
            return null;
        });
    }

    /**
     * @param callback Address of a C function that receives the chosen file, possibly on another thread.
     * @param filters Pairs of C strings, a name and its extensions, which must outlive the dialog.
     */
    static void showOpenFileDialog(MemorySegment callback, MemorySegment window, MemorySegment filters, int count) {
        call(() -> {
            SHOW_OPEN_FILE_DIALOG.invokeExact(callback, MemorySegment.NULL, window, filters, count, MemorySegment.NULL, false);
            return null;
        });
    }

    /**
     * @return A C function pointer that calls the given static method.
     */
    static MemorySegment callback(MethodHandle target, FunctionDescriptor descriptor, Arena arena) {
        return LINKER.upcallStub(target, descriptor, arena);
    }

    /**
     * @return Whether this version of SDL can run custom shaders on its 2D renderer.
     */
    static boolean supportsShaders() {
        return CREATE_GPU_RENDERER.isPresent() && CREATE_GPU_DEVICE.isPresent() && CREATE_GPU_SHADER.isPresent()
                && CREATE_GPU_RENDER_STATE.isPresent() && SET_GPU_RENDER_STATE_FRAGMENT_UNIFORMS.isPresent()
                && SET_GPU_RENDER_STATE.isPresent();
    }

    static MemorySegment createGpuDevice(int shaderFormats) {
        return call(() -> (MemorySegment) CREATE_GPU_DEVICE.orElseThrow().invokeExact(shaderFormats, false, MemorySegment.NULL));
    }

    static MemorySegment createGpuRenderer(MemorySegment device, MemorySegment window) {
        return call(() -> (MemorySegment) CREATE_GPU_RENDERER.orElseThrow().invokeExact(device, window));
    }

    static MemorySegment createGpuShader(MemorySegment device, MemorySegment description) {
        return call(() -> (MemorySegment) CREATE_GPU_SHADER.orElseThrow().invokeExact(device, description));
    }

    static MemorySegment createGpuRenderState(MemorySegment renderer, MemorySegment description) {
        return call(() -> (MemorySegment) CREATE_GPU_RENDER_STATE.orElseThrow().invokeExact(renderer, description));
    }

    static void setGpuRenderStateFragmentUniforms(MemorySegment state, MemorySegment data) {
        int length = (int) data.byteSize();
        call(() -> (boolean) SET_GPU_RENDER_STATE_FRAGMENT_UNIFORMS.orElseThrow().invokeExact(state, 0, data, length));
    }

    static void setGpuRenderState(MemorySegment renderer, MemorySegment state) {
        call(() -> (boolean) SET_GPU_RENDER_STATE.orElseThrow().invokeExact(renderer, state));
    }

    static boolean isNull(MemorySegment pointer) {
        return pointer.address() == 0;
    }

    static String string(MemorySegment pointer) {
        return isNull(pointer) ? "" : pointer.reinterpret(MAX_STRING_BYTES).getString(0);
    }

    private static MemorySegment require(MemorySegment result, String function) {
        check(!isNull(result), function);
        return result;
    }

    private static void check(boolean success, String function) {
        if (!success) {
            throw new IllegalStateException(function + " failed: " + getError());
        }
    }

    /** The library of the system goes first, because it knows its desktop better than the one that comes with the emulator. */
    private static SymbolLookup openLibrary() {
        return Stream.concat(Arrays.stream(LIBRARY_NAMES), bundledLibraries())
                .map(Sdl::open)
                .flatMap(Optional::stream)
                .findFirst()
                .orElseThrow(SdlNotFoundException::new);
    }

    /** @return Where the library is in the packages with the native executable. */
    private static Stream<String> bundledLibraries() {
        return ProcessHandle.current().info().command().map(Path::of).map(Sdl::withoutLinks).map(Path::getParent).stream()
                .flatMap(folder -> Arrays.stream(BUNDLED_NAMES).map(folder::resolve))
                .map(Path::toString);
    }

    /** The library is next to the executable, and not next to a link to it, which is what macOS gives. */
    private static Path withoutLinks(Path program) {
        try {
            return program.toRealPath();
        } catch (IOException e) {
            return program;
        }
    }

    private static Optional<SymbolLookup> open(String library) {
        try {
            return Optional.of(SymbolLookup.libraryLookup(library, Arena.global()));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    private static MethodHandle function(String name, MemoryLayout result, MemoryLayout... parameters) {
        return LINKER.downcallHandle(LIBRARY.findOrThrow(name), FunctionDescriptor.of(result, parameters));
    }

    private static MethodHandle procedure(String name, ValueLayout... parameters) {
        return LINKER.downcallHandle(LIBRARY.findOrThrow(name), FunctionDescriptor.ofVoid(parameters));
    }

    private static Optional<MethodHandle> optional(String name, FunctionDescriptor descriptor) {
        return LIBRARY.find(name).map(symbol -> LINKER.downcallHandle(symbol, descriptor));
    }

    private static <T> T call(NativeCall<T> call) {
        try {
            return call.invoke();
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable e) {
            throw new IllegalStateException(e);
        }
    }

    @FunctionalInterface
    private interface NativeCall<T> {
        T invoke() throws Throwable;
    }
}
