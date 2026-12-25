package dev.omatheusmesmo.selfmat.nes.emulator.core.cheat;

import java.util.List;

/**
 * Sits between the CPU and the memory and applies the cheats in use.
 */
public final class CheatDevice {

    private static final int ADDRESSES = 0x10000;
    private static final int RAM_END = 0x2000;
    private static final int RAM_MASK = 0x07FF;

    private final Cheat[][] cheatsAt = new Cheat[ADDRESSES][];

    public CheatDevice(List<Cheat> cheats) {
        for (Cheat cheat : cheats) {
            cheatsAt[cheat.address()] = cheats.stream().filter(other -> other.address() == cheat.address()).toArray(Cheat[]::new);
        }
    }

    /**
     * @param original The value in the memory.
     * @return The value that the CPU must see.
     */
    public byte read(int address, byte original) {
        Cheat[] cheats = cheatsAt[address < RAM_END ? address & RAM_MASK : address];
        if (cheats == null) {
            return original;
        }
        byte value = original;
        for (Cheat cheat : cheats) {
            byte replaced = cheat.apply(original);
            value = replaced == original ? value : replaced;
        }
        return value;
    }
}
