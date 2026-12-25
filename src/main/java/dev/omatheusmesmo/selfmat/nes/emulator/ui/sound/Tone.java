package dev.omatheusmesmo.selfmat.nes.emulator.ui.sound;

import java.util.List;
import java.util.function.Supplier;

/**
 * What the sound seems to come out of.
 */
public enum Tone {
    CONSOLE("As the console", 1, List::of),
    TELEVISION("Television speaker", 1.3, () -> List.of(Biquad.highPass(190), Biquad.lowPass(4_800))),
    SOFT("Soft", 1, () -> List.of(Biquad.lowPass(5_500))),
    BASS("Deep bass", 0.72, () -> List.of(Biquad.lowShelf(170, 8)));

    private final String label;
    private final double gain;
    private final Supplier<List<Biquad>> filters;

    Tone(String label, double gain, Supplier<List<Biquad>> filters) {
        this.label = label;
        this.gain = gain;
        this.filters = filters;
    }

    public String label() {
        return label;
    }

    double gain() {
        return gain;
    }

    List<Biquad> createFilters() {
        return filters.get();
    }
}
