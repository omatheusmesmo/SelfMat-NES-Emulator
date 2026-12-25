package dev.omatheusmesmo.selfmat.nes.emulator.ui;

/**
 * What a key or button means outside the game.
 */
enum Command {
    UP, DOWN, LEFT, RIGHT, PAGE_UP, PAGE_DOWN, FIRST, LAST, CONFIRM, MENU, CHOOSE_FOLDER, FULLSCREEN, NEXT_FILTER, SAVE_STATE, LOAD_STATE, MUTE, SCREENSHOT, DEBUGGER, TURN_DISK, FREEZE, NEXT_FRAME;

    /**
     * @return Whether holding the key goes on doing it, as when moving through a list.
     */
    boolean repeats() {
        return this == UP || this == DOWN || this == LEFT || this == RIGHT || this == PAGE_UP || this == PAGE_DOWN
                || this == NEXT_FRAME;
    }
}
