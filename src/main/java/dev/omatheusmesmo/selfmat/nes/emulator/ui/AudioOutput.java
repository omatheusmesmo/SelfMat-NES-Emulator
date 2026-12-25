package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import dev.omatheusmesmo.selfmat.nes.emulator.core.apu.Apu;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.SourceDataLine;

/**
 * Plays the APU samples on the default audio device. Never blocks, so the picture keeps its pace whatever the
 * device does, and stays silent when there is no device.
 */
final class AudioOutput implements AutoCloseable {

    private static final int BYTES_PER_SAMPLE = 2;
    private static final int LINE_BYTES = Apu.SAMPLE_RATE / 8 * BYTES_PER_SAMPLE;
    private static final int CUSHION_BYTES = Apu.SAMPLE_RATE / 25 * BYTES_PER_SAMPLE;

    private final short[] samples = new short[Apu.SAMPLE_RATE / 10];
    private final byte[] bytes = new byte[samples.length * BYTES_PER_SAMPLE];
    private final SourceDataLine line = openLine();

    void play(Apu apu) {
        int count = apu.drainSamples(samples);
        if (line == null) {
            return;
        }
        if (line.available() == line.getBufferSize()) {
            line.write(new byte[CUSHION_BYTES], 0, CUSHION_BYTES);
        }
        for (int i = 0; i < count; i++) {
            bytes[i * BYTES_PER_SAMPLE] = (byte) samples[i];
            bytes[i * BYTES_PER_SAMPLE + 1] = (byte) (samples[i] >> 8);
        }
        line.write(bytes, 0, Math.min(count * BYTES_PER_SAMPLE, line.available()));
    }

    @Override
    public void close() {
        if (line != null) {
            line.close();
        }
    }

    private static SourceDataLine openLine() {
        AudioFormat format = new AudioFormat(Apu.SAMPLE_RATE, BYTES_PER_SAMPLE * 8, 1, true, false);
        try {
            SourceDataLine line = AudioSystem.getSourceDataLine(format);
            line.open(format, LINE_BYTES);
            line.start();
            return line;
        } catch (LineUnavailableException | IllegalArgumentException e) {
            System.err.println("Audio is disabled: " + e.getMessage());
            return null;
        }
    }
}
