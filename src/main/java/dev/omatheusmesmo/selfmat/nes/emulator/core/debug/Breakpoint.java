package dev.omatheusmesmo.selfmat.nes.emulator.core.debug;

/**
 * A reason to stop the game: the CPU is about to do something with an address.
 */
public record Breakpoint(Kind kind, int address) {

    public enum Kind {
        EXECUTE, READ, WRITE
    }
}
