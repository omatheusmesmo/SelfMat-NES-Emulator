package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import dev.omatheusmesmo.selfmat.nes.emulator.core.input.Button;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InputsTest {

    private static final int KEY_X = 0x1B;
    private static final int KEY_LEFT = 0x50;
    private static final int KEY_RIGHT = 0x4F;
    private static final int KEY_H = 0x0B;
    private static final int PAD_RIGHT = 14;

    private final Inputs inputs = new Inputs(new Bindings());

    @Test
    @DisplayName("each gamepad plays as its own player, and the keyboard keeps working next to them")
    void gamepadsArePlayers() {
        inputs.connect(70);
        inputs.connect(71);

        inputs.pad(70, PadCode.EAST, true);
        inputs.pad(71, PadCode.START, true);
        inputs.key(KEY_RIGHT, true);
        inputs.key(KEY_H, true);

        assertEquals(Button.A.mask() | Button.RIGHT.mask(), inputs.buttons(0));
        assertEquals(Button.START.mask() | Button.A.mask(), inputs.buttons(1));
    }

    @Test
    @DisplayName("a direction stays pressed while either the stick or the directional pad holds it")
    void stickAndPadHoldTogether() {
        inputs.connect(1);
        inputs.pad(1, PAD_RIGHT, true);
        inputs.pad(1, PadCode.LEFT_STICK_RIGHT, true);

        inputs.pad(1, PAD_RIGHT, false);
        assertEquals(Button.RIGHT.mask(), inputs.buttons(0));

        inputs.pad(1, PadCode.LEFT_STICK_RIGHT, false);
        assertEquals(0, inputs.buttons(0));
    }

    @Test
    @DisplayName("opposite directions cancel out, and the one that is still held comes back")
    void oppositeDirectionsCancel() {
        inputs.key(KEY_LEFT, true);
        inputs.key(KEY_RIGHT, true);
        inputs.key(KEY_X, true);
        assertEquals(Button.A.mask(), inputs.buttons(0));

        inputs.key(KEY_RIGHT, false);
        assertEquals(Button.A.mask() | Button.LEFT.mask(), inputs.buttons(0));
    }

    @Test
    @DisplayName("a gamepad that leaves releases its buttons and its place goes to the one that waits")
    void replacesDisconnectedGamepad() {
        inputs.connect(1);
        inputs.connect(2);
        inputs.connect(3);
        inputs.pad(1, PadCode.EAST, true);
        assertEquals(Optional.empty(), inputs.playerOf(3));

        assertTrue(inputs.disconnect(1));

        assertEquals(0, inputs.buttons(0));
        assertEquals(Optional.of(0), inputs.playerOf(3));
        assertEquals(Optional.of(1), inputs.playerOf(2));
        assertFalse(inputs.disconnect(1));
    }

    @Test
    @DisplayName("turbo buttons are told apart from the held ones")
    void separatesTurbo() {
        inputs.connect(1);
        inputs.pad(1, PadCode.RIGHT_SHOULDER, true);
        inputs.pad(1, PadCode.SOUTH, true);

        assertEquals(Button.B.mask(), inputs.buttons(0));
        assertEquals(Button.A.mask(), inputs.turboButtons(0));
        assertEquals(0, inputs.turboButtons(1));
    }
}
