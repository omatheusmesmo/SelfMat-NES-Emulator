package dev.omatheusmesmo.selfmat.nes.emulator.ui.sdl;

/**
 * Thrown when the SDL3 library is not installed.
 */
public final class SdlNotFoundException extends RuntimeException {

    SdlNotFoundException() {
        super("The SDL3 library was not found. Install it with your package manager, for example: pacman -S sdl3, apt install libsdl3-0 or brew install sdl3");
    }
}
