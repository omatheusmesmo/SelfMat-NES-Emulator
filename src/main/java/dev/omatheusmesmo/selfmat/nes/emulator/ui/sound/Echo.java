package dev.omatheusmesmo.selfmat.nes.emulator.ui.sound;

/**
 * The place where the sound is heard.
 */
public enum Echo {
    OFF("Off", 0, 0),
    ROOM("Room", 0.16, 0.70),
    HALL("Hall", 0.26, 0.86);

    private final String label;
    private final double amount;
    private final double persistence;

    Echo(String label, double amount, double persistence) {
        this.label = label;
        this.amount = amount;
        this.persistence = persistence;
    }

    public String label() {
        return label;
    }

    /** @return How loud the echo is next to the sound. */
    double amount() {
        return amount;
    }

    /** @return The share of the echo that comes back from the walls each time. */
    double persistence() {
        return persistence;
    }
}
