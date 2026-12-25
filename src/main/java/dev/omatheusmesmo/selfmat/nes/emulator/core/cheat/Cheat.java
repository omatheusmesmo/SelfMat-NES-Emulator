package dev.omatheusmesmo.selfmat.nes.emulator.core.cheat;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Replaces what the CPU reads from an address, as the Game Genie did between the cartridge and the console.
 * @param compare The value that must be there for the cheat to work, so it leaves other banks alone, or -1 for any.
 */
public record Cheat(int address, int compare, int value) {

    public static final int ANY_VALUE = -1;

    private static final String LETTERS = "APZLGITYEOXUKSVN";
    private static final Pattern GAME_GENIE = Pattern.compile("[" + LETTERS + "]{6}|[" + LETTERS + "]{8}");
    private static final Pattern RAW = Pattern.compile("([0-9A-F]{4})(?:\\?([0-9A-F]{2}))?:([0-9A-F]{2})");
    private static final int PROGRAM_START = 0x8000;
    private static final int RAM_END = 0x2000;
    private static final int CARTRIDGE_START = 0x6000;
    private static final int RAM_MASK = 0x07FF;

    /**
     * @param code A Game Genie code of six or eight letters, or an address and a value in hexadecimal such as
     * {@code 0075:09}, with the expected value in the middle if there is one, such as {@code 94A7?03:02}.
     */
    public static Optional<Cheat> parse(String code) {
        if (GAME_GENIE.matcher(code).matches()) {
            return Optional.of(decode(code));
        }
        Matcher raw = RAW.matcher(code);
        if (!raw.matches()) {
            return Optional.empty();
        }
        int address = hex(raw.group(1));
        int compare = raw.group(2) == null ? ANY_VALUE : hex(raw.group(2));
        Cheat cheat = new Cheat(address < RAM_END ? address & RAM_MASK : address, compare, hex(raw.group(3)));
        return address < RAM_END || address >= CARTRIDGE_START ? Optional.of(cheat) : Optional.empty();
    }

    /**
     * Each letter stands for four bits, and the device spread them over the address and the values so that similar
     * codes would not do similar things.
     */
    private static Cheat decode(String code) {
        int[] n = code.chars().map(LETTERS::indexOf).toArray();
        int address = PROGRAM_START | (n[3] & 7) << 12 | (n[5] & 7) << 8 | (n[4] & 8) << 8 | (n[2] & 7) << 4
                | (n[1] & 8) << 4 | n[4] & 7 | n[3] & 8;
        int last = n[n.length - 1];
        int value = (n[1] & 7) << 4 | (n[0] & 8) << 4 | n[0] & 7 | last & 8;
        if (n.length == 6) {
            return new Cheat(address, ANY_VALUE, value);
        }
        return new Cheat(address, (n[7] & 7) << 4 | (n[6] & 8) << 4 | n[6] & 7 | n[5] & 8, value);
    }

    private static int hex(String digits) {
        return Integer.parseInt(digits, 16);
    }

    byte apply(byte original) {
        return compare == ANY_VALUE || compare == (original & 0xFF) ? (byte) value : original;
    }
}
