package dev.omatheusmesmo.selfmat.nes.emulator.ui.sound;

import java.util.List;

/**
 * Turns the sound of the console into the stereo sound that the user chose. Only one thread may process, while any
 * other may change the profile.
 */
public final class SoundEffects {

    private static final int EAR_OFFSET = 23;

    private volatile SoundProfile wanted = SoundProfile.ORIGINAL;
    private SoundProfile current = SoundProfile.ORIGINAL;
    private Ear left = new Ear(current, 0);
    private Ear right = new Ear(current, EAR_OFFSET);

    public void setProfile(SoundProfile profile) {
        wanted = profile;
    }

    /**
     * @param sound What the console plays.
     * @param difference How much louder the first pulse channel is than the second one.
     * @param stereo Receives the result, with the samples of the left and right sides in turns.
     */
    public void process(short[] sound, short[] difference, int count, short[] stereo) {
        SoundProfile profile = wanted;
        if (!profile.equals(current)) {
            current = profile;
            left = new Ear(profile, 0);
            right = new Ear(profile, EAR_OFFSET);
        }
        double width = current.stereo().width();
        for (int i = 0; i < count; i++) {
            double side = difference[i] * width;
            stereo[2 * i] = left.hear(sound[i] + side);
            stereo[2 * i + 1] = right.hear(sound[i] - side);
        }
    }

    /** One side of the sound, with the memory of its filters. */
    private static final class Ear {

        private final List<Biquad> filters;
        private final double gain;
        private final double echoAmount;
        private final Reverb reverb;

        Ear(SoundProfile profile, int offset) {
            filters = profile.tone().createFilters();
            gain = profile.tone().gain();
            echoAmount = profile.echo().amount();
            reverb = profile.echo() == Echo.OFF ? null : new Reverb(profile.echo().persistence(), offset);
        }

        short hear(double input) {
            double output = input * gain;
            for (Biquad filter : filters) {
                output = filter.apply(output);
            }
            if (reverb != null) {
                output += reverb.apply(output) * echoAmount;
            }
            return (short) Math.clamp(Math.round(output), Short.MIN_VALUE, Short.MAX_VALUE);
        }
    }
}
