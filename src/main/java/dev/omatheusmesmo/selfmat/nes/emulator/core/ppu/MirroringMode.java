package dev.omatheusmesmo.selfmat.nes.emulator.core.ppu;

/**
 * Represents the different PPU nametable mirroring modes.
 */
public enum MirroringMode {
    /** $2000 and $2400 share one physical bank, $2800 and $2C00 the other. Used by games that scroll vertically. */
    HORIZONTAL,

    /** $2000 and $2800 share one physical bank, $2400 and $2C00 the other. Used by games that scroll horizontally. */
    VERTICAL,

    /** All four virtual nametables map to the same physical VRAM bank. */
    SINGLE_SCREEN_LOWER,

    /** All four virtual nametables map to the other physical VRAM bank. */
    SINGLE_SCREEN_UPPER,

    /** The cartridge provides extra VRAM for four distinct screens. Rare. */
    FOUR_SCREEN
}
