package dev.omatheusmesmo.selfmat.nes.emulator.core.input;

/**
 * The buttons of a standard NES controller, in the order the hardware reports them.
 */
public enum Button {
    A, B, SELECT, START, UP, DOWN, LEFT, RIGHT;

    /** @return The bit that stands for this button in a combination of buttons. */
    public int mask() {
        return 1 << ordinal();
    }
}
