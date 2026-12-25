package dev.omatheusmesmo.selfmat.nes.emulator.core.state;

import java.nio.ByteBuffer;
import java.util.Arrays;

/**
 * Carries the state of the console out of its components or back into them. Each component describes its state once,
 * with statements such as {@code timer = state.sync(timer)}, and the same description saves and loads: saving returns
 * the value it was given, and loading returns the saved one.
 */
public final class StateStream {

    private static final int INITIAL_BYTES = 32 * 1024;

    private final boolean loading;
    private ByteBuffer buffer;

    private StateStream(ByteBuffer buffer, boolean loading) {
        this.buffer = buffer;
        this.loading = loading;
    }

    public static StateStream saving() {
        return new StateStream(ByteBuffer.allocate(INITIAL_BYTES), false);
    }

    public static StateStream loading(byte[] state) {
        return new StateStream(ByteBuffer.wrap(state), true);
    }

    /** @return A copy of everything saved so far. */
    public byte[] toByteArray() {
        return Arrays.copyOf(buffer.array(), buffer.position());
    }

    /** @return Whether a load has used the whole state. */
    public boolean isFinished() {
        return !buffer.hasRemaining();
    }

    public int sync(int value) {
        if (loading) {
            return buffer.getInt();
        }
        reserve(Integer.BYTES).putInt(value);
        return value;
    }

    public long sync(long value) {
        if (loading) {
            return buffer.getLong();
        }
        reserve(Long.BYTES).putLong(value);
        return value;
    }

    public double sync(double value) {
        return Double.longBitsToDouble(sync(Double.doubleToRawLongBits(value)));
    }

    public boolean sync(boolean value) {
        if (loading) {
            return buffer.get() != 0;
        }
        reserve(1).put((byte) (value ? 1 : 0));
        return value;
    }

    /** @param values All the constants of the enum, in order. */
    public <E extends Enum<E>> E sync(E value, E[] values) {
        return values[sync(value.ordinal())];
    }

    public void sync(byte[] values) {
        if (loading) {
            buffer.get(values);
        } else {
            reserve(values.length).put(values);
        }
    }

    public void sync(int[] values) {
        for (int i = 0; i < values.length; i++) {
            values[i] = sync(values[i]);
        }
    }

    public void sync(boolean[] values) {
        for (int i = 0; i < values.length; i++) {
            values[i] = sync(values[i]);
        }
    }

    private ByteBuffer reserve(int bytes) {
        if (buffer.remaining() < bytes) {
            int capacity = Math.max(buffer.capacity() * 2, buffer.position() + bytes);
            buffer = ByteBuffer.wrap(Arrays.copyOf(buffer.array(), capacity)).position(buffer.position());
        }
        return buffer;
    }
}
