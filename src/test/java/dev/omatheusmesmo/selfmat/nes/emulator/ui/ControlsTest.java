package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import dev.omatheusmesmo.selfmat.nes.emulator.core.input.Button;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ControlsTest {

    private static final int ALL_CODES = 512;
    private static final int ESCAPE = 0x29;

    @Test
    @DisplayName("every console button can be pressed on the keyboard and on a gamepad")
    void coversEveryButton() {
        Set<Button> onKeyboard = new HashSet<>();
        Set<Button> onGamepad = new HashSet<>();
        for (int code = 0; code < ALL_CODES; code++) {
            Controls.keyButton(code).ifPresent(onKeyboard::add);
            Controls.padButton(code).ifPresent(onGamepad::add);
        }

        assertEquals(Set.of(Button.values()), onKeyboard);
        assertEquals(Set.of(Button.values()), onGamepad);
    }

    @Test
    @DisplayName("while playing, no key or button is both a console button and a command")
    void gameInputNeverTriggersCommands() {
        for (int code = 0; code < ALL_CODES; code++) {
            if (Controls.keyButton(code).isPresent()) {
                assertEquals(Optional.empty(), Controls.keyCommand(code, true));
            }
            if (Controls.padButton(code).isPresent()) {
                assertEquals(Optional.empty(), Controls.padCommand(code, true));
            }
        }
        assertEquals(Optional.of(Command.MENU), Controls.keyCommand(ESCAPE, true));
    }
}
