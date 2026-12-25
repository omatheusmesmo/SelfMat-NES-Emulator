package dev.omatheusmesmo.selfmat.nes.emulator.core.ppu;

/**
 * What the PPU is using its bus for. Cartridges with their own picture logic treat each kind of fetch differently.
 */
public enum PpuPhase {
    /** Tiles of the next scanline, whose first two are fetched at the end of the current one. */
    BACKGROUND_FETCHES,
    /** The point of a visible scanline at which a cartridge can tell that it has begun. */
    SCANLINE_START,
    /** Patterns of the sprites of the next scanline. */
    SPRITE_FETCHES,
    /** The picture is complete, and the bus is free for the CPU. */
    PICTURE_END
}
