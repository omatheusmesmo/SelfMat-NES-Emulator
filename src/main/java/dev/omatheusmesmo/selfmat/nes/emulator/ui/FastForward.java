package dev.omatheusmesmo.selfmat.nes.emulator.ui;

/**
 * How many times faster than the console {@link Speed#FAST} is.
 */
enum FastForward {
    DOUBLE(2), QUADRUPLE(4), OCTUPLE(8);

    private final int factor;

    FastForward(int factor) {
        this.factor = factor;
    }

    int factor() {
        return factor;
    }

    String label() {
        return factor + "x";
    }
}
