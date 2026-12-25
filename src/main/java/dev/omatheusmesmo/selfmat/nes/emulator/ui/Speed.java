package dev.omatheusmesmo.selfmat.nes.emulator.ui;

/**
 * How time goes by in the game.
 */
enum Speed {
    NORMAL, FAST, REWIND;

    /** How many times faster than the console {@link #FAST} is. */
    static final int FAST_FACTOR = 4;
}
