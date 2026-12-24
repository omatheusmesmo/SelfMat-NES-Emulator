package dev.omatheusmesmo.selfmat.nes.emulator.core.ppu;

/**
 * Converts the 6-bit color numbers of the PPU into RGB. The NES outputs a composite signal and has no
 * official RGB values, so this is one widely used approximation of the NTSC 2C02 output.
 */
final class NesPalette {

    private static final int COLORS = 64;
    private static final int EMPHASIS_COMBINATIONS = 8;
    private static final double EMPHASIS_ATTENUATION = 0.746;

    private static final int[] BASE = {
            0x545454, 0x001E74, 0x081090, 0x300088, 0x440064, 0x5C0030, 0x540400, 0x3C1800,
            0x202A00, 0x083A00, 0x004000, 0x003C00, 0x00323C, 0x000000, 0x000000, 0x000000,
            0x989698, 0x084CC4, 0x3032EC, 0x5C1EE4, 0x8814B0, 0xA01464, 0x982220, 0x783C00,
            0x545A00, 0x287200, 0x087C00, 0x007628, 0x006678, 0x000000, 0x000000, 0x000000,
            0xECEEEC, 0x4C9AEC, 0x787CEC, 0xB062EC, 0xE454EC, 0xEC58B4, 0xEC6A64, 0xD48820,
            0xA0AA00, 0x74C400, 0x4CD020, 0x38CC6C, 0x38B4CC, 0x3C3C3C, 0x000000, 0x000000,
            0xECEEEC, 0xA8CCEC, 0xBCBCEC, 0xD4B2EC, 0xECAEEC, 0xECAED4, 0xECB4B0, 0xE4C490,
            0xCCD278, 0xB4DE78, 0xA8E290, 0x98E2B4, 0xA0D6E4, 0xA0A2A0, 0x000000, 0x000000
    };

    private static final int[] RGB = buildEmphasisTable();

    private NesPalette() {
    }

    /**
     * @param color The 6-bit color number read from palette RAM.
     * @param emphasis The three emphasis bits of PPUMASK: bit 0 red, bit 1 green, bit 2 blue.
     * @return The color as 0xRRGGBB.
     */
    static int rgb(int color, int emphasis) {
        return RGB[emphasis * COLORS + color];
    }

    private static int[] buildEmphasisTable() {
        int[] table = new int[COLORS * EMPHASIS_COMBINATIONS];
        for (int emphasis = 0; emphasis < EMPHASIS_COMBINATIONS; emphasis++) {
            for (int color = 0; color < COLORS; color++) {
                int red = attenuate((BASE[color] >> 16) & 0xFF, (emphasis & 0b110) != 0);
                int green = attenuate((BASE[color] >> 8) & 0xFF, (emphasis & 0b101) != 0);
                int blue = attenuate(BASE[color] & 0xFF, (emphasis & 0b011) != 0);
                table[emphasis * COLORS + color] = (red << 16) | (green << 8) | blue;
            }
        }
        return table;
    }

    private static int attenuate(int component, boolean dimmed) {
        return dimmed ? (int) (component * EMPHASIS_ATTENUATION) : component;
    }
}
