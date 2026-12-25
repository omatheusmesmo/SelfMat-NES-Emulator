package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import dev.omatheusmesmo.selfmat.nes.emulator.ui.sdl.Event;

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
    static final int LEFT_STICK_LEFT = Event.PadButton.axisCode(0, false);
    static final int LEFT_STICK_RIGHT = Event.PadButton.axisCode(0, true);
    static final int LEFT_STICK_UP = Event.PadButton.axisCode(1, false);
    static final int LEFT_STICK_DOWN = Event.PadButton.axisCode(1, true);

    private PadCode() {
    }
}
