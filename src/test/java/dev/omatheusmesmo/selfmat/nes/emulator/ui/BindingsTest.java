package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import dev.omatheusmesmo.selfmat.nes.emulator.core.input.Button;
import dev.omatheusmesmo.selfmat.nes.emulator.ui.Bindings.Device;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BindingsTest {

    private static final int KEY_X = 0x1B;
    private static final int KEY_Z = 0x1D;
    private static final int KEY_H = 0x0B;
    private static final int KEY_Q = 0x14;

    private final Bindings bindings = new Bindings();

    @Test
    @DisplayName("a new key replaces the old one")
    void replacesKey() {
        bindings.bind(0, Device.KEYBOARD, Button.A, KEY_Q);

        assertEquals(Optional.of(Button.A), bindings.key(0, KEY_Q));
        assertEquals(Optional.empty(), bindings.key(0, KEY_X));
        assertEquals(Optional.of(KEY_Q), bindings.codeOf(0, Device.KEYBOARD, Button.A));
    }

    @Test
    @DisplayName("a key in use is taken from the other button, and from the other player on the shared keyboard")
    void takesKeyInUse() {
        bindings.bind(0, Device.KEYBOARD, Button.A, KEY_Z);
        assertEquals(Optional.empty(), bindings.codeOf(0, Device.KEYBOARD, Button.B));

        bindings.bind(0, Device.KEYBOARD, Button.B, KEY_H);
        assertEquals(Optional.empty(), bindings.codeOf(1, Device.KEYBOARD, Button.A));
    }

    @Test
    @DisplayName("gamepads are separate: the same button may do something else for each player")
    void gamepadsAreIndependent() {
        bindings.bind(1, Device.GAMEPAD, Button.A, PadCode.SOUTH);

        assertEquals(Optional.of(Button.A), bindings.pad(1, PadCode.SOUTH));
        assertEquals(Optional.of(Button.B), bindings.pad(0, PadCode.SOUTH));
    }

    @Test
    @DisplayName("the stick stays a D-pad when the D-pad changes, unless a direction gets another button")
    void stickFollowsBindings() {
        bindings.bind(0, Device.GAMEPAD, Button.UP, PadCode.LEFT_SHOULDER);
        assertEquals(Optional.of(Button.UP), bindings.pad(0, PadCode.LEFT_STICK_UP));

        bindings.bind(0, Device.GAMEPAD, Button.A, PadCode.LEFT_STICK_UP);
        assertEquals(Optional.of(Button.A), bindings.pad(0, PadCode.LEFT_STICK_UP));
    }

    @Test
    @DisplayName("bindings survive a trip through the settings, and damaged ones are ignored")
    void restoresText() {
        bindings.bind(0, Device.KEYBOARD, Button.A, KEY_Z);
        String text = bindings.format(0, Device.KEYBOARD);

        Bindings other = new Bindings();
        other.restore(0, Device.KEYBOARD, text);
        for (String damaged : new String[] {"A", "A=x", "JUMP=4", "="}) {
            other.restore(0, Device.KEYBOARD, damaged);
        }

        assertEquals(text, other.format(0, Device.KEYBOARD));
        other.reset(0, Device.KEYBOARD);
        assertEquals(new Bindings().format(0, Device.KEYBOARD), other.format(0, Device.KEYBOARD));
    }
}
