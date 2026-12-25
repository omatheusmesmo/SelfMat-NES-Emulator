package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import dev.omatheusmesmo.selfmat.nes.emulator.core.input.Button;
import dev.omatheusmesmo.selfmat.nes.emulator.core.input.Controller;

import java.awt.event.FocusEvent;
import java.awt.event.FocusListener;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.util.Map;

/**
 * Drives a controller from the keyboard: arrows, X for A, Z for B, Enter for Start and Backspace for Select.
 */
final class KeyboardInput extends KeyAdapter implements FocusListener {

    private static final Map<Integer, Button> KEYS = Map.of(
            KeyEvent.VK_X, Button.A,
            KeyEvent.VK_Z, Button.B,
            KeyEvent.VK_BACK_SPACE, Button.SELECT,
            KeyEvent.VK_ENTER, Button.START,
            KeyEvent.VK_UP, Button.UP,
            KeyEvent.VK_DOWN, Button.DOWN,
            KeyEvent.VK_LEFT, Button.LEFT,
            KeyEvent.VK_RIGHT, Button.RIGHT);

    private Controller controller = new Controller();

    void connect(Controller controller) {
        this.controller = controller;
    }

    @Override
    public void keyPressed(KeyEvent event) {
        update(event, true);
    }

    @Override
    public void keyReleased(KeyEvent event) {
        update(event, false);
    }

    @Override
    public void focusGained(FocusEvent event) {
    }

    /**
     * Releases everything, because the key release event goes to whichever window has the focus by then.
     */
    @Override
    public void focusLost(FocusEvent event) {
        controller.releaseAll();
    }

    private void update(KeyEvent event, boolean down) {
        Button button = KEYS.get(event.getKeyCode());
        if (button != null) {
            controller.setPressed(button, down);
        }
    }
}
