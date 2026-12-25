package dev.omatheusmesmo.selfmat.nes.emulator.netplay;

import dev.omatheusmesmo.selfmat.nes.emulator.core.input.Controller;

/**
 * What a player holds during a frame, as combinations of the masks of the buttons.
 */
record Buttons(int pressed, int turbo) {

    static final Buttons NONE = new Buttons(0, 0);

    void applyTo(Controller controller) {
        controller.setPressed(pressed);
        controller.setTurbo(turbo);
    }
}
