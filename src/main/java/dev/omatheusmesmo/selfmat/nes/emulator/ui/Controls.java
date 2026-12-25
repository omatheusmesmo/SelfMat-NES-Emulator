package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import java.util.Map;
import java.util.Optional;

/**
 * What the keyboard and the gamepads do outside the game. Keys are SDL scancodes, so they stay in place whatever the
 * keyboard layout is.
 */
final class Controls {

    static final int BACKSPACE_KEY = 0x2A;

    private static final int ENTER_KEY = 0x28;
    private static final int KEYPAD_ENTER_KEY = 0x58;
    private static final int REWIND_KEY = 0x15;
    private static final int FAST_KEY = 0x2B;
    private static final int MENU_KEY = 0x29;
    private static final int FULLSCREEN_KEY = 0x44;

    private static final Map<Integer, Command> KEY_COMMANDS = Map.ofEntries(
            Map.entry(0x52, Command.UP),
            Map.entry(0x51, Command.DOWN),
            Map.entry(0x50, Command.LEFT),
            Map.entry(0x4F, Command.RIGHT),
            Map.entry(0x4B, Command.PAGE_UP),
            Map.entry(0x4E, Command.PAGE_DOWN),
            Map.entry(0x4A, Command.FIRST),
            Map.entry(0x4D, Command.LAST),
            Map.entry(ENTER_KEY, Command.CONFIRM),
            Map.entry(0x2C, Command.CONFIRM),
            Map.entry(0x1B, Command.CONFIRM),
            Map.entry(0x12, Command.CHOOSE_FOLDER));

    private static final Map<Integer, Command> GLOBAL_KEY_COMMANDS = Map.ofEntries(
            Map.entry(MENU_KEY, Command.MENU),
            Map.entry(FULLSCREEN_KEY, Command.FULLSCREEN),
            Map.entry(0x06, Command.NEXT_FILTER),
            Map.entry(0x3E, Command.SAVE_STATE),
            Map.entry(0x41, Command.LOAD_STATE),
            Map.entry(0x10, Command.MUTE),
            Map.entry(0x45, Command.SCREENSHOT),
            Map.entry(0x43, Command.DEBUGGER),
            Map.entry(0x3F, Command.TURN_DISK),
            Map.entry(0x13, Command.FREEZE),
            Map.entry(0x37, Command.NEXT_FRAME));

    private static final Map<Integer, Command> PAD_COMMANDS = Map.ofEntries(
            Map.entry(PadCode.SOUTH, Command.CONFIRM),
            Map.entry(PadCode.EAST, Command.CONFIRM),
            Map.entry(PadCode.START, Command.CONFIRM),
            Map.entry(PadCode.UP, Command.UP),
            Map.entry(PadCode.DOWN, Command.DOWN),
            Map.entry(PadCode.LEFT, Command.LEFT),
            Map.entry(PadCode.RIGHT, Command.RIGHT),
            Map.entry(PadCode.LEFT_STICK_UP, Command.UP),
            Map.entry(PadCode.LEFT_STICK_DOWN, Command.DOWN),
            Map.entry(PadCode.LEFT_STICK_LEFT, Command.LEFT),
            Map.entry(PadCode.LEFT_STICK_RIGHT, Command.RIGHT),
            Map.entry(PadCode.LEFT_SHOULDER, Command.PAGE_UP),
            Map.entry(PadCode.RIGHT_SHOULDER, Command.PAGE_DOWN));

    /** The guide button, and the top one for gamepads whose guide button belongs to the system. */
    private static final Map<Integer, Command> GLOBAL_PAD_COMMANDS = Map.of(
            PadCode.NORTH, Command.MENU,
            PadCode.GUIDE, Command.MENU);

    private Controls() {
    }

    /** @return The speed asked for by what is being held. */
    static Speed speed(Inputs inputs) {
        if (inputs.isHeld(REWIND_KEY, PadCode.LEFT_TRIGGER)) {
            return Speed.REWIND;
        }
        return inputs.isHeld(FAST_KEY, PadCode.RIGHT_TRIGGER) ? Speed.FAST : Speed.NORMAL;
    }

    static boolean isConfirmKey(int scancode) {
        return scancode == ENTER_KEY || scancode == KEYPAD_ENTER_KEY;
    }

    /** @return Whether the key always controls the interface, so it cannot play. */
    static boolean isReservedKey(int scancode) {
        return scancode == MENU_KEY || scancode == FULLSCREEN_KEY;
    }

    /**
     * @param playing Whether the game has the input. Only a few commands work then.
     */
    static Optional<Command> keyCommand(int scancode, boolean playing) {
        return command(GLOBAL_KEY_COMMANDS, KEY_COMMANDS, scancode, playing);
    }

    static Optional<Command> padCommand(int button, boolean playing) {
        return command(GLOBAL_PAD_COMMANDS, PAD_COMMANDS, button, playing);
    }

    private static Optional<Command> command(Map<Integer, Command> global, Map<Integer, Command> menu, int code, boolean playing) {
        Command command = global.get(code);
        return Optional.ofNullable(command == null && !playing ? menu.get(code) : command);
    }
}
