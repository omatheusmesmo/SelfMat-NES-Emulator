package dev.omatheusmesmo.selfmat.nes.emulator.core.apu;

/**
 * The sources of sound, as someone who listens would tell them apart.
 */
public enum Channel {
    PULSE_1("Pulse 1"),
    PULSE_2("Pulse 2"),
    TRIANGLE("Triangle"),
    NOISE("Noise"),
    SAMPLES("Samples"),
    CARTRIDGE("Cartridge");

    private final String label;

    Channel(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    int mask() {
        return 1 << ordinal();
    }
}
