package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import dev.omatheusmesmo.selfmat.nes.emulator.core.input.Button;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Which key or gamepad button plays each button of the two controllers. Keys are SDL scancodes, so they stay in
 * place whatever the keyboard layout is.
 */
final class Bindings {

    static final int PLAYERS = 2;

    private static final List<Map<Integer, Button>> DEFAULT_KEYS = List.of(
            Map.of(
                    0x1B, Button.A,
                    0x1D, Button.B,
                    0x2A, Button.SELECT,
                    0xE5, Button.SELECT,
                    0x28, Button.START,
                    0x52, Button.UP,
                    0x51, Button.DOWN,
                    0x50, Button.LEFT,
                    0x4F, Button.RIGHT),
            Map.of(
                    0x0B, Button.A,
                    0x0A, Button.B,
                    0x17, Button.SELECT,
                    0x1C, Button.START,
                    0x1A, Button.UP,
                    0x16, Button.DOWN,
                    0x04, Button.LEFT,
                    0x07, Button.RIGHT));

    private static final Map<Integer, Button> DEFAULT_PAD = Map.ofEntries(
            Map.entry(0, Button.B),
            Map.entry(1, Button.A),
            Map.entry(4, Button.SELECT),
            Map.entry(6, Button.START),
            Map.entry(11, Button.UP),
            Map.entry(12, Button.DOWN),
            Map.entry(13, Button.LEFT),
            Map.entry(14, Button.RIGHT),
            Map.entry(PadCode.LEFT_STICK_UP, Button.UP),
            Map.entry(PadCode.LEFT_STICK_DOWN, Button.DOWN),
            Map.entry(PadCode.LEFT_STICK_LEFT, Button.LEFT),
            Map.entry(PadCode.LEFT_STICK_RIGHT, Button.RIGHT));

    Optional<Button> key(int player, int scancode) {
        return Optional.ofNullable(DEFAULT_KEYS.get(player).get(scancode));
    }

    /** @param code The button or stick direction, as in {@link PadCode}. */
    Optional<Button> pad(int player, int code) {
        return Optional.ofNullable(DEFAULT_PAD.get(code));
    }

    boolean usesKey(int scancode) {
        return key(0, scancode).isPresent() || key(1, scancode).isPresent();
    }
}
