package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.konami;

import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.BankedMapper;
import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

/**
 * Mapper 73: the VRC3, used by Salamander. Its counter has 16 bits, or 8 when the game asks for it, and counts CPU cycles.
 */
final class Vrc3Mapper extends BankedMapper {

    private static final int ENABLE_AFTER_ACKNOWLEDGE = 0b001;
    private static final int ENABLE = 0b010;
    private static final int SHORT_COUNTER = 0b100;
    private static final int LOW_BYTE = 0x00FF;
    private static final int ALL_BITS = 0xFFFF;

    private int latch;
    private int counter;
    private boolean enabled;
    private boolean enabledAfterAcknowledge;
    private boolean shortCounter;
    private boolean irqPending;

    Vrc3Mapper(int mapperNumber, int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring) {
        super(mapperNumber, prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring);
    }

    @Override
    public void reset() {
        latch = 0;
        counter = 0;
        enabled = false;
        enabledAfterAcknowledge = false;
        shortCounter = false;
        irqPending = false;
        mapPrg(0, 2, 0);
        mapPrg(2, 2, LAST_BANK);
        mapChr(0, CHR_WINDOWS, 0);
    }

    @Override
    protected void writeRegister(int address, int value) {
        int register = address >> 12;
        switch (register) {
            case 0x8, 0x9, 0xA, 0xB -> {
                int shift = (register & 0b11) * 4;
                latch = latch & ~(0x0F << shift) | (value & 0x0F) << shift;
            }
            case 0xC -> {
                enabledAfterAcknowledge = (value & ENABLE_AFTER_ACKNOWLEDGE) != 0;
                enabled = (value & ENABLE) != 0;
                shortCounter = (value & SHORT_COUNTER) != 0;
                irqPending = false;
                if (enabled) {
                    counter = latch;
                }
            }
            case 0xD -> {
                enabled = enabledAfterAcknowledge;
                irqPending = false;
            }
            case 0xF -> mapPrg(0, 2, value & 0x0F);
            default -> { }
        }
    }

    @Override
    public void clock() {
        if (!enabled) {
            return;
        }
        int bits = shortCounter ? LOW_BYTE : ALL_BITS;
        if ((counter & bits) == bits) {
            counter = counter & ~bits | latch & bits;
            irqPending = true;
        } else {
            counter++;
        }
    }

    @Override
    public boolean irqPending() {
        return irqPending;
    }

    @Override
    public void sync(StateStream state) {
        super.sync(state);
        latch = state.sync(latch);
        counter = state.sync(counter);
        enabled = state.sync(enabled);
        enabledAfterAcknowledge = state.sync(enabledAfterAcknowledge);
        shortCounter = state.sync(shortCounter);
        irqPending = state.sync(irqPending);
    }
}
