package dev.omatheusmesmo.selfmat.nes.emulator.ui.sdl;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;

import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_SHORT;

/**
 * Plays signed 16-bit stereo samples on the default audio device. Never blocks, so the picture keeps its pace
 * whatever the device does, and stays silent when there is no device.
 */
public final class Speaker {

    private static final int DEFAULT_PLAYBACK_DEVICE = 0xFFFFFFFF;
    private static final int FORMAT_S16LE = 0x8010;
    private static final int SIDES = 2;
    private static final int BYTES_PER_MOMENT = SIDES * Short.BYTES;

    private final Arena arena = Arena.ofAuto();
    private final MemorySegment stream;
    private final MemorySegment buffer;
    private final int cushionBytes;
    private final int maxQueuedBytes;

    public Speaker(int sampleRate) {
        buffer = arena.allocate(JAVA_SHORT, (long) SIDES * (sampleRate / 10));
        cushionBytes = sampleRate / 25 * BYTES_PER_MOMENT;
        maxQueuedBytes = sampleRate / 8 * BYTES_PER_MOMENT;
        stream = open(sampleRate);
    }

    /**
     * Queues samples. When the queue ran dry it first gets a little silence, which absorbs timing jitter.
     * When it is too long the samples are dropped, which keeps the sound close to the picture.
     * @param samples The samples of the left and right sides, in turns.
     * @param count How many moments there are, each with one sample for each side.
     */
    public synchronized void play(short[] samples, int count) {
        if (Sdl.isNull(stream)) {
            return;
        }
        int queued = Sdl.getAudioStreamQueued(stream);
        if (queued == 0) {
            buffer.fill((byte) 0);
            Sdl.putAudioStreamData(stream, buffer, cushionBytes);
        }
        if (queued < maxQueuedBytes) {
            MemorySegment.copy(samples, 0, buffer, JAVA_SHORT, 0, count * SIDES);
            Sdl.putAudioStreamData(stream, buffer, count * BYTES_PER_MOMENT);
        }
    }

    /**
     * Louder steps are larger than quieter ones, because that is how the ear hears them as equal.
     * @param percent The volume, from 0 to 100.
     */
    public synchronized void setVolume(int percent) {
        if (!Sdl.isNull(stream)) {
            float share = percent / 100f;
            Sdl.setAudioStreamGain(stream, share * share);
        }
    }

    /** Drops what is still waiting to be played. */
    public synchronized void silence() {
        if (!Sdl.isNull(stream)) {
            Sdl.clearAudioStream(stream);
        }
    }

    private MemorySegment open(int sampleRate) {
        try {
            Sdl.init(Sdl.INIT_AUDIO);
        } catch (IllegalStateException e) {
            System.err.println("Audio is disabled: " + e.getMessage());
            return MemorySegment.NULL;
        }
        MemorySegment specification = arena.allocateFrom(JAVA_INT, FORMAT_S16LE, SIDES, sampleRate);
        MemorySegment opened = Sdl.openAudioDeviceStream(DEFAULT_PLAYBACK_DEVICE, specification);
        if (Sdl.isNull(opened)) {
            System.err.println("Audio is disabled: " + Sdl.getError());
        } else {
            Sdl.resumeAudioStreamDevice(opened);
        }
        return opened;
    }
}
