package dev.omatheusmesmo.selfmat.nes.emulator.core.input;

import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * A standard NES controller: a shift register that captures the eight buttons while strobed and then
 * reports one per read. Buttons may be changed from another thread, usually the one delivering key events.
 */
public final class Controller {

    private static final int REPORT_AFTER_LAST_BUTTON = 0x80;

    private final AtomicInteger pressed = new AtomicInteger();
    private volatile int turbo;
    private boolean turboDown;
    private int shiftRegister;
    private boolean strobe;

    public void setPressed(Button button, boolean down) {
        pressed.updateAndGet(state -> down ? state | button.mask() : state & ~button.mask());
    }

    /** @param buttons Everything that is held now, as a combination of {@link Button#mask()}. */
    public void setPressed(int buttons) {
        pressed.set(buttons);
    }

    /** @param buttons What must be pressed and released over and over, as a combination like the other one. */
    public void setTurbo(int buttons) {
        turbo = buttons;
    }

    /**
     * Must be called before each frame. The turbo buttons change every two frames, because some games only read the
     * controller in one of them.
     */
    public void startFrame(long frame) {
        turboDown = (frame & 0b10) == 0;
    }

    private int held() {
        return turboDown ? pressed.get() | turbo : pressed.get();
    }

    /**
     * Sets the strobe line. While it is high the register keeps following the buttons.
     */
    public void setStrobe(boolean high) {
        if (strobe || high) {
            shiftRegister = held();
        }
        strobe = high;
    }

    /**
     * @return 1 when the next button is pressed, 0 otherwise. After all eight buttons it always returns 1.
     */
    public int read() {
        if (strobe) {
            return held() & 1;
        }
        int bit = shiftRegister & 1;
        shiftRegister = shiftRegister >> 1 | REPORT_AFTER_LAST_BUTTON;
        return bit;
    }

    public void sync(StateStream state) {
        shiftRegister = state.sync(shiftRegister);
        strobe = state.sync(strobe);
    }
}
