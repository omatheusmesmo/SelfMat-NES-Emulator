package dev.omatheusmesmo.selfmat.nes.emulator.ui.sdl;

import java.nio.file.Path;

/**
 * Something the user did, translated from the SDL event structures.
 */
public sealed interface Event {

    record Quit() implements Event {
    }

    record FocusLost() implements Event {
    }

    /** @param scancode The physical key, as an SDL scancode. */
    record Key(int scancode, boolean down, boolean repeat) implements Event {
    }

    /** @param button The button, as an SDL gamepad button named after its position. */
    record PadButton(int button, boolean down) implements Event {
    }

    /** A move, or a click when pressed is set, in canvas coordinates. */
    record Pointer(float x, float y, boolean pressed) implements Event {
    }

    record Wheel(float amount) implements Event {
    }

    record FileDropped(Path path) implements Event {
    }
}
