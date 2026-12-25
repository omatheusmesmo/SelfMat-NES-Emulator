package dev.omatheusmesmo.selfmat.nes.emulator.ui.sdl;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * The connected gamepads. Sticks and triggers behave as buttons, one for each direction.
 */
final class Gamepads {

    private static final int PRESS_THRESHOLD = 16000;
    /** Lower than the other threshold, so a stick resting near it does not flicker. */
    private static final int RELEASE_THRESHOLD = 12000;

    /**
     * For controllers that SDL does not know: the usual order of buttons, and directions from a hat or from the first
     * two axes. SDL replaces the first field with the identity of the device.
     */
    private static final String GENERIC_MAPPING = "unknown,Generic controller,a:b0,b:b1,x:b2,y:b3,leftshoulder:b4,"
            + "rightshoulder:b5,back:b6,start:b7,leftstick:b8,rightstick:b9,dpup:h0.1,dpright:h0.2,dpdown:h0.4,"
            + "dpleft:h0.8,leftx:a0,lefty:a1,";

    private final Map<Integer, MemorySegment> open = new HashMap<>();
    private final Map<Integer, Set<Integer>> pushed = new HashMap<>();

    /**
     * Starts to listen to a controller. SDL announces the ones it knows twice, as a joystick and as a gamepad.
     * @return Whether it is a new gamepad.
     */
    boolean connect(int id) {
        if (open.containsKey(id)) {
            return false;
        }
        if (!Sdl.isGamepad(id)) {
            try (Arena arena = Arena.ofConfined()) {
                Sdl.setGamepadMapping(id, arena.allocateFrom(GENERIC_MAPPING));
            }
        }
        MemorySegment gamepad = Sdl.openGamepad(id);
        if (Sdl.isNull(gamepad)) {
            System.err.println("Could not use a controller: " + Sdl.getError());
            return false;
        }
        open.put(id, gamepad);
        pushed.put(id, new HashSet<>());
        return true;
    }

    void disconnect(int id) {
        MemorySegment gamepad = open.remove(id);
        pushed.remove(id);
        if (gamepad != null) {
            Sdl.closeGamepad(gamepad);
        }
    }

    /**
     * Reports the directions that this movement presses or releases.
     */
    void moveAxis(int id, int axis, int value, Consumer<Event> listener) {
        if (open.containsKey(id)) {
            push(id, Event.PadButton.axisCode(axis, false), -value, listener);
            push(id, Event.PadButton.axisCode(axis, true), value, listener);
        }
    }

    private void push(int id, int code, int distance, Consumer<Event> listener) {
        Set<Integer> held = pushed.get(id);
        if (distance > PRESS_THRESHOLD && held.add(code)) {
            listener.accept(new Event.PadButton(id, code, true));
        } else if (distance < RELEASE_THRESHOLD && held.remove(code)) {
            listener.accept(new Event.PadButton(id, code, false));
        }
    }
}
