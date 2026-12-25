package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class ControlsTest {

    private static final int ALL_CODES = 512;
    private static final int ESCAPE = 0x29;

    private final Bindings bindings = new Bindings();

    @Test
    @DisplayName("both players can press every console button on the keyboard, and turbo too on a gamepad")
    void coversEveryButton() {
        for (int player = 0; player < Bindings.PLAYERS; player++) {
            Set<Control> onKeyboard = new HashSet<>();
            Set<Control> onGamepad = new HashSet<>();
            for (int code = 0; code < ALL_CODES; code++) {
                bindings.key(player, code).ifPresent(onKeyboard::add);
                bindings.pad(player, code).ifPresent(onGamepad::add);
            }
            onKeyboard.addAll(Set.of(Control.TURBO_A, Control.TURBO_B));
            assertEquals(Set.of(Control.values()), onKeyboard);
            assertEquals(Set.of(Control.values()), onGamepad);
        }
    }

    @Test
    @DisplayName("while playing, no key or button is both a console button and a command")
    void gameInputNeverTriggersCommands() {
        for (int code = 0; code < ALL_CODES; code++) {
            if (bindings.usesKey(code)) {
                assertEquals(Optional.empty(), Controls.keyCommand(code, true));
            }
            if (bindings.pad(0, code).isPresent()) {
                assertEquals(Optional.empty(), Controls.padCommand(code, true));
            }
        }
        assertEquals(Optional.of(Command.MENU), Controls.keyCommand(ESCAPE, true));
    }

    @Test
    @DisplayName("the players share no key")
    void playersShareNoKey() {
        for (int code = 0; code < ALL_CODES; code++) {
            assertFalse(bindings.key(0, code).isPresent() && bindings.key(1, code).isPresent());
        }
    }
}
