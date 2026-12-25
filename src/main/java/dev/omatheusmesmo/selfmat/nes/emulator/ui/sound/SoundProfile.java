package dev.omatheusmesmo.selfmat.nes.emulator.ui.sound;

/**
 * What the user chose to do to the sound.
 */
public record SoundProfile(Tone tone, Stereo stereo, Echo echo) {

    /** The sound of the console, untouched. */
    public static final SoundProfile ORIGINAL = new SoundProfile(Tone.CONSOLE, Stereo.OFF, Echo.OFF);
}
