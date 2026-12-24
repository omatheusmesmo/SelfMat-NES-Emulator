package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import dev.omatheusmesmo.selfmat.nes.emulator.core.input.Button;

import java.util.Map;
import java.util.Optional;

/**
 * Maps the keyboard and gamepads. Keys are SDL scancodes, so they stay in place whatever the keyboard layout is.
 */
final class Controls {

    private static final Map<Integer, Button> KEY_BUTTONS = Map.of(
            0x1B, Button.A,
            0x1D, Button.B,
            0x2A, Button.SELECT,
            0xE5, Button.SELECT,
            0x28, Button.START,
            0x52, Button.UP,
            0x51, Button.DOWN,
            0x50, Button.LEFT,
            0x4F, Button.RIGHT);

    private static final Map<Integer, Command> KEY_COMMANDS = Map.ofEntries(
            Map.entry(0x52, Command.UP),
            Map.entry(0x51, Command.DOWN),
            Map.entry(0x4B, Command.PAGE_UP),
            Map.entry(0x4E, Command.PAGE_DOWN),
            Map.entry(0x4A, Command.FIRST),
            Map.entry(0x4D, Command.LAST),
            Map.entry(0x28, Command.CONFIRM),
            Map.entry(0x2C, Command.CONFIRM),
            Map.entry(0x1B, Command.CONFIRM),
            Map.entry(0x12, Command.CHOOSE_FOLDER));

    private static final Map<Integer, Command> GLOBAL_KEY_COMMANDS = Map.of(
            0x29, Command.MENU,
            0x44, Command.FULLSCREEN,
            0x06, Command.TOGGLE_CRT);

    private static final Map<Integer, Button> PAD_BUTTONS = Map.of(
            0, Button.B,
            1, Button.A,
            4, Button.SELECT,
            6, Button.START,
            11, Button.UP,
            12, Button.DOWN,
            13, Button.LEFT,
            14, Button.RIGHT);

    private static final Map<Integer, Command> PAD_COMMANDS = Map.of(
            0, Command.CONFIRM,
            1, Command.CONFIRM,
            6, Command.CONFIRM,
            11, Command.UP,
            12, Command.DOWN);

    /** The guide button, and the top one for gamepads whose guide button belongs to the system. */
    private static final Map<Integer, Command> GLOBAL_PAD_COMMANDS = Map.of(
            3, Command.MENU,
            5, Command.MENU);

    private Controls() {
    }

    static Optional<Button> keyButton(int scancode) {
        return Optional.ofNullable(KEY_BUTTONS.get(scancode));
    }

    static Optional<Button> padButton(int button) {
        return Optional.ofNullable(PAD_BUTTONS.get(button));
    }

    /**
     * @param playing Whether the game has the input. Only the keys it does not use are commands then.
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
