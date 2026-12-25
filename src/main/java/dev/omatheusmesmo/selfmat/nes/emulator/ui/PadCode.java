package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import dev.omatheusmesmo.selfmat.nes.emulator.ui.sdl.Event;

import java.util.List;

/**
 * Names of the gamepad codes that the interface refers to. See {@link Event.PadButton} for how they are formed.
 */
final class PadCode {

    static final int SOUTH = 0;
    static final int EAST = 1;
    static final int NORTH = 3;
    static final int GUIDE = 5;
    static final int START = 6;
    static final int LEFT_SHOULDER = 9;
    static final int RIGHT_SHOULDER = 10;
    static final int UP = 11;
    static final int DOWN = 12;
    static final int LEFT = 13;
    static final int RIGHT = 14;
    static final int LEFT_TRIGGER = Event.PadButton.axisCode(4, true);
    static final int RIGHT_TRIGGER = Event.PadButton.axisCode(5, true);
    static final int LEFT_STICK_LEFT = Event.PadButton.axisCode(0, false);
    static final int LEFT_STICK_RIGHT = Event.PadButton.axisCode(0, true);
    static final int LEFT_STICK_UP = Event.PadButton.axisCode(1, false);
    static final int LEFT_STICK_DOWN = Event.PadButton.axisCode(1, true);

    private static final List<String> BUTTON_NAMES = List.of("Bottom button", "Right button", "Left button", "Top button",
            "Back", "Guide", "Start", "Left stick", "Right stick", "L1", "R1", "D-pad up", "D-pad down", "D-pad left", "D-pad right");
    private static final List<String> AXIS_NAMES = List.of("Left stick left", "Left stick right", "Left stick up", "Left stick down",
            "Right stick left", "Right stick right", "Right stick up", "Right stick down", "L2", "L2", "R2", "R2");

    private PadCode() {
    }

    /** Buttons are named after their position, because the letters on them change with the brand. */
    static String nameOf(int code) {
        int axis = code - Event.PadButton.axisCode(0, false);
        List<String> names = axis < 0 ? BUTTON_NAMES : AXIS_NAMES;
        int index = axis < 0 ? code : axis;
        return index < names.size() ? names.get(index) : "Button " + (code + 1);
    }

    /** @return Whether the button always opens the menu, so it cannot play. */
    static boolean opensMenu(int code) {
        return code == GUIDE || code == NORTH;
    }
}
