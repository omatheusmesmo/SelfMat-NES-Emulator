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

    /** Text typed or pasted between {@link Window#startTyping()} and {@link Window#stopTyping()}. */
    record Text(String text) implements Event {
    }

    record PadConnected(int pad) implements Event {
    }

    record PadDisconnected(int pad) implements Event {
    }

    /**
     * A button, or a stick or trigger pushed past its middle.
     * @param pad The gamepad, as an SDL joystick id.
     * @param code An SDL gamepad button, named after its position, or the {@link #axisCode} of a direction.
     */
    record PadButton(int pad, int code, boolean down) implements Event {

        private static final int FIRST_AXIS_CODE = 0x100;

        /** @param axis An SDL gamepad axis. The positive direction of the sticks is right or down. */
        public static int axisCode(int axis, boolean positive) {
            return FIRST_AXIS_CODE + axis * 2 + (positive ? 1 : 0);
        }
    }

    /** A move, or a click when pressed is set, in canvas coordinates. */
    record Pointer(float x, float y, boolean pressed) implements Event {
    }

    record Wheel(float amount) implements Event {
    }

    /** A file or a folder that was dropped on the window or chosen in the file explorer of the system. */
    record FileChosen(Path path) implements Event {
    }

    /** The system could not show its file explorer. */
    record PickerFailed(String reason) implements Event {
    }
}
