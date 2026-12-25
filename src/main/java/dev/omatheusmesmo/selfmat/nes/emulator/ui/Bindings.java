package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import dev.omatheusmesmo.selfmat.nes.emulator.core.input.Button;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Which key or gamepad button plays each button of the two controllers. Keys are SDL scancodes, so they stay in
 * place whatever the keyboard layout is, and gamepad buttons are the codes of {@link PadCode}.
 */
final class Bindings {

    enum Device {
        KEYBOARD("keyboard", "Press a key"),
        GAMEPAD("gamepad", "Press a button");

        private final String label;
        private final String prompt;

        Device(String label, String prompt) {
            this.label = label;
            this.prompt = prompt;
        }

        String label() {
            return label;
        }

        String prompt() {
            return prompt;
        }
    }

    static final int PLAYERS = 2;

    private static final String FIRST_KEYBOARD = "A=27 B=29 SELECT=42 START=40 UP=82 DOWN=81 LEFT=80 RIGHT=79";
    private static final String SECOND_KEYBOARD = "A=11 B=10 SELECT=23 START=28 UP=26 DOWN=22 LEFT=4 RIGHT=7";
    private static final String GAMEPAD = "A=1 B=0 SELECT=4 START=6 UP=11 DOWN=12 LEFT=13 RIGHT=14";

    /** The left stick is a second D-pad, except for the directions that the user gave to another button. */
    private static final Map<Integer, Button> STICK = Map.of(
            PadCode.LEFT_STICK_UP, Button.UP,
            PadCode.LEFT_STICK_DOWN, Button.DOWN,
            PadCode.LEFT_STICK_LEFT, Button.LEFT,
            PadCode.LEFT_STICK_RIGHT, Button.RIGHT);

    private final Map<Slot, Map<Integer, Button>> buttons = new LinkedHashMap<>();

    Bindings() {
        for (int player = 0; player < PLAYERS; player++) {
            for (Device device : Device.values()) {
                reset(player, device);
            }
        }
    }

    Optional<Button> key(int player, int scancode) {
        return Optional.ofNullable(of(player, Device.KEYBOARD).get(scancode));
    }

    Optional<Button> pad(int player, int code) {
        Button button = of(player, Device.GAMEPAD).get(code);
        return Optional.ofNullable(button == null ? STICK.get(code) : button);
    }

    boolean usesKey(int scancode) {
        return key(0, scancode).isPresent() || key(1, scancode).isPresent();
    }

    Optional<Integer> codeOf(int player, Device device, Button button) {
        return of(player, device).entrySet().stream()
                .filter(entry -> entry.getValue() == button).map(Map.Entry::getKey).findFirst();
    }

    /**
     * Gives a key or gamepad button to a console button, taking it from the one that had it. The keyboard is shared,
     * so a key is also taken from the other player.
     */
    void bind(int player, Device device, Button button, int code) {
        if (device == Device.KEYBOARD) {
            for (int other = 0; other < PLAYERS; other++) {
                of(other, device).remove(code);
            }
        }
        of(player, device).values().removeIf(button::equals);
        of(player, device).put(code, button);
    }

    void reset(int player, Device device) {
        String defaults = device == Device.GAMEPAD ? GAMEPAD : player == 0 ? FIRST_KEYBOARD : SECOND_KEYBOARD;
        buttons.put(new Slot(player, device), parse(defaults).orElseThrow());
    }

    /** @return The codes as text, to be read back by {@link #restore}. */
    String format(int player, Device device) {
        return of(player, device).entrySet().stream()
                .map(entry -> entry.getValue() + "=" + entry.getKey()).collect(Collectors.joining(" "));
    }

    /** Uses the codes of a text, unless it is not valid. */
    void restore(int player, Device device, String text) {
        parse(text).ifPresent(codes -> buttons.put(new Slot(player, device), codes));
    }

    private Map<Integer, Button> of(int player, Device device) {
        return buttons.get(new Slot(player, device));
    }

    private static Optional<Map<Integer, Button>> parse(String text) {
        Map<Integer, Button> codes = new LinkedHashMap<>();
        try {
            for (String part : text.split(" ")) {
                if (!part.isEmpty()) {
                    int separator = part.indexOf('=');
                    codes.put(Integer.parseInt(part.substring(separator + 1)), Button.valueOf(part.substring(0, Math.max(0, separator))));
                }
            }
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
        return Optional.of(codes);
    }

    private record Slot(int player, Device device) {
    }
}
