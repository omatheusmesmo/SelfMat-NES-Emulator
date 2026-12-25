package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import dev.omatheusmesmo.selfmat.nes.emulator.core.input.Button;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Turns what is held on the keyboard and on the gamepads into the buttons of the two controllers. The first gamepad
 * to connect plays as the first player and the next one as the second. The others wait for one of them to leave.
 */
final class Inputs {

    private static final int VERTICAL = Button.UP.mask() | Button.DOWN.mask();
    private static final int HORIZONTAL = Button.LEFT.mask() | Button.RIGHT.mask();

    private final Bindings bindings;
    private final Set<Integer> heldKeys = new HashSet<>();
    private final Map<Integer, Set<Integer>> heldOnPads = new LinkedHashMap<>();
    private final Integer[] padOfPlayer = new Integer[Bindings.PLAYERS];

    Inputs(Bindings bindings) {
        this.bindings = bindings;
    }

    void key(int scancode, boolean down) {
        change(heldKeys, scancode, down);
    }

    void pad(int id, int code, boolean down) {
        if (heldOnPads.containsKey(id)) {
            change(heldOnPads.get(id), code, down);
        }
    }

    void connect(int id) {
        heldOnPads.putIfAbsent(id, new HashSet<>());
        fillPlayers();
    }

    /** @return Whether a player was using that gamepad. */
    boolean disconnect(int id) {
        heldOnPads.remove(id);
        Optional<Integer> player = playerOf(id);
        player.ifPresent(index -> padOfPlayer[index] = null);
        fillPlayers();
        return player.isPresent();
    }

    /** @return The player, from 0, that uses a gamepad. */
    Optional<Integer> playerOf(int id) {
        for (int player = 0; player < padOfPlayer.length; player++) {
            if (padOfPlayer[player] != null && padOfPlayer[player] == id) {
                return Optional.of(player);
            }
        }
        return Optional.empty();
    }

    /** Forgets what is held, so a key that opened a game is not also its first input. */
    void releaseAll() {
        heldKeys.clear();
        heldOnPads.values().forEach(Set::clear);
    }

    /**
     * @return The held buttons of a player, as a combination of {@link Button#mask()}. Opposite directions cancel
     * out: the original controller cannot press both, and many games misbehave when it happens.
     */
    int buttons(int player) {
        int buttons = 0;
        for (int key : heldKeys) {
            buttons |= bindings.key(player, key).map(Button::mask).orElse(0);
        }
        if (padOfPlayer[player] != null) {
            for (int code : heldOnPads.get(padOfPlayer[player])) {
                buttons |= bindings.pad(player, code).map(Button::mask).orElse(0);
            }
        }
        return withoutOpposites(withoutOpposites(buttons, VERTICAL), HORIZONTAL);
    }

    /** @return Whether anybody holds the key or the gamepad button, unless it plays a console button. */
    boolean isHeld(int scancode, int padCode) {
        if (heldKeys.contains(scancode) && !bindings.usesKey(scancode)) {
            return true;
        }
        for (int player = 0; player < padOfPlayer.length; player++) {
            Integer pad = padOfPlayer[player];
            if (pad != null && heldOnPads.get(pad).contains(padCode) && bindings.pad(player, padCode).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private void fillPlayers() {
        for (int player = 0; player < padOfPlayer.length; player++) {
            if (padOfPlayer[player] == null) {
                padOfPlayer[player] = heldOnPads.keySet().stream()
                        .filter(id -> playerOf(id).isEmpty()).findFirst().orElse(null);
            }
        }
    }

    private static void change(Set<Integer> held, int code, boolean down) {
        if (down) {
            held.add(code);
        } else {
            held.remove(code);
        }
    }

    private static int withoutOpposites(int buttons, int axis) {
        return (buttons & axis) == axis ? buttons & ~axis : buttons;
    }
}
