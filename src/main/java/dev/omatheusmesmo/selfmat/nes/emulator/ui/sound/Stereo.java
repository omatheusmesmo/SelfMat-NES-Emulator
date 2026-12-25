package dev.omatheusmesmo.selfmat.nes.emulator.ui.sound;

/**
 * How far apart the two pulse channels are. The console only has one speaker, so this is an invention.
 */
public enum Stereo {
    OFF("Off", 0),
    NARROW("Narrow", 0.3),
    WIDE("Wide", 0.7);

    private final String label;
    private final double width;

    Stereo(String label, double width) {
        this.label = label;
        this.width = width;
    }

    public String label() {
        return label;
    }

    double width() {
        return width;
    }
}
