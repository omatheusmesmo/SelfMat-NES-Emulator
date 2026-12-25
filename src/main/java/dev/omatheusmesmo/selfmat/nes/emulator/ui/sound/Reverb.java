package dev.omatheusmesmo.selfmat.nes.emulator.ui.sound;

/**
 * An echo in the way of Schroeder and Moorer: parallel delays that feed themselves, whose lengths share no rhythm, and
 * then two filters that spread what comes out until no single repetition can be told apart.
 */
final class Reverb {

    private static final int[] COMB_LENGTHS = {1116, 1188, 1277, 1356, 1422, 1491};
    private static final int[] SPREADER_LENGTHS = {556, 225};
    private static final double SPREAD = 0.5;
    /** Walls return high frequencies weaker than low ones. */
    private static final double DAMPING = 0.35;

    private final double[][] combs = new double[COMB_LENGTHS.length][];
    private final int[] combPositions = new int[COMB_LENGTHS.length];
    private final double[] combMemories = new double[COMB_LENGTHS.length];
    private final double[][] spreaders = new double[SPREADER_LENGTHS.length][];
    private final int[] spreaderPositions = new int[SPREADER_LENGTHS.length];
    private final double persistence;

    /**
     * @param offset Samples to add to each length, so that the echo of each ear is different.
     */
    Reverb(double persistence, int offset) {
        this.persistence = persistence;
        for (int i = 0; i < combs.length; i++) {
            combs[i] = new double[COMB_LENGTHS[i] + offset];
        }
        for (int i = 0; i < spreaders.length; i++) {
            spreaders[i] = new double[SPREADER_LENGTHS[i] + offset];
        }
    }

    double apply(double input) {
        double sum = 0;
        for (int i = 0; i < combs.length; i++) {
            double[] delay = combs[i];
            int position = combPositions[i];
            double delayed = delay[position];
            sum += delayed;
            combMemories[i] = delayed * (1 - DAMPING) + combMemories[i] * DAMPING;
            delay[position] = input + combMemories[i] * persistence;
            combPositions[i] = position + 1 == delay.length ? 0 : position + 1;
        }
        double output = sum / combs.length;
        for (int i = 0; i < spreaders.length; i++) {
            double[] delay = spreaders[i];
            int position = spreaderPositions[i];
            double delayed = delay[position];
            delay[position] = output + delayed * SPREAD;
            output = delayed - output * SPREAD;
            spreaderPositions[i] = position + 1 == delay.length ? 0 : position + 1;
        }
        return output;
    }
}
