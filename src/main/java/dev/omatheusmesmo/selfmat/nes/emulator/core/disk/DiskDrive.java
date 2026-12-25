package dev.omatheusmesmo.selfmat.nes.emulator.core.disk;

import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

/**
 * The drive and the part of the RAM adapter that talks to it. The head goes over the whole side in one pass, and the
 * only thing that a game can do is to wait until what it wants comes by.
 */
public final class DiskDrive {

    private static final int RUN = 0x01;
    private static final int MOTOR_OFF = 0x02;
    private static final int READING = 0x04;
    private static final int CHECKSUM_TURN = 0x10;
    private static final int ALWAYS_ON = 0x20;
    private static final int TRANSFER = 0x40;
    private static final int INTERRUPT = 0x80;
    private static final int STOPPED = MOTOR_OFF | READING;

    /** A byte takes 149.33 CPU cycles, so the time is counted in thirds of a cycle. */
    private static final int THIRDS_PER_BYTE = 448;
    private static final int THIRDS_PER_CYCLE = 3;
    private static final int CYCLES_TO_START = 50_000;
    /** Time without a disk between two sides, for the games to notice. */
    private static final int CYCLES_TO_SWAP = 1_800_000;

    private final byte[] disk;
    private final byte[] original;
    private final int trackBytes;
    private final int sides;

    private int side;
    private int swapCycles;
    private int control = STOPPED;
    private int startCycles;
    private int thirds;
    private int position;
    private boolean ready;
    private boolean atEnd;
    private boolean inBlock;
    private int checksum;
    private int readData;
    private int writeData;
    private boolean byteReady;
    private boolean irq;

    DiskDrive(DiskImage image) {
        byte[][] tracks = image.tracks();
        sides = tracks.length;
        trackBytes = tracks[0].length;
        disk = new byte[sides * trackBytes];
        for (int i = 0; i < sides; i++) {
            System.arraycopy(tracks[i], 0, disk, i * trackBytes, trackBytes);
        }
        original = disk.clone();
    }

    public int sides() {
        return sides;
    }

    /** @return The side in the drive, or the one that is about to be. */
    public int side() {
        return side;
    }

    /** Takes the disk out and puts it back with this side a moment later. */
    public void insert(int side) {
        this.side = side;
        swapCycles = CYCLES_TO_SWAP;
        rewind();
    }

    /** @return The content of all the sides, which changes when the game saves. */
    byte[] disk() {
        return disk;
    }

    boolean isInserted() {
        return swapCycles == 0;
    }

    boolean isReady() {
        return ready;
    }

    boolean isMotorOn() {
        return (control & MOTOR_OFF) == 0;
    }

    boolean isAtEnd() {
        return atEnd;
    }

    boolean isByteReady() {
        return byteReady;
    }

    /** @return Whether what was read so far does not match its checksum, which only means something after a block. */
    boolean hasWrongChecksum() {
        return checksum != 0;
    }

    boolean irqPending() {
        return irq;
    }

    void acknowledge() {
        byteReady = false;
        irq = false;
    }

    int read() {
        acknowledge();
        return readData;
    }

    void write(int value) {
        acknowledge();
        writeData = value;
    }

    void stop() {
        control(STOPPED);
    }

    void control(int value) {
        boolean wasTicking = isTickingAlone();
        control = value;
        irq = false;
        if (!isRunning()) {
            rewind();
        } else if (!ready && !atEnd && startCycles == 0) {
            startCycles = CYCLES_TO_START;
        }
        if ((value & TRANSFER) == 0) {
            checksum = 0;
            inBlock = false;
            byteReady = false;
        }
        if (!ready && !wasTicking && isTickingAlone()) {
            thirds = 0;
        }
    }

    private boolean isRunning() {
        return isInserted() && (control & (RUN | MOTOR_OFF)) == RUN;
    }

    /** When writing, the clock of the adapter asks for bytes even if no disk moves. */
    private boolean isTickingAlone() {
        return (control & (TRANSFER | ALWAYS_ON | READING)) == (TRANSFER | ALWAYS_ON);
    }

    private void rewind() {
        ready = false;
        atEnd = false;
        inBlock = false;
        position = 0;
        startCycles = 0;
    }

    void clock() {
        if (swapCycles > 0) {
            swapCycles--;
            if (swapCycles == 0 && isRunning()) {
                startCycles = CYCLES_TO_START;
            }
        }
        if (startCycles > 0) {
            startCycles--;
            if (startCycles == 0) {
                rewind();
                ready = true;
            }
        }
        thirds += THIRDS_PER_CYCLE;
        if (thirds >= THIRDS_PER_BYTE) {
            thirds -= THIRDS_PER_BYTE;
            if (ready) {
                advance();
            } else if (isTickingAlone() || atEnd && isTransferring()) {
                finishByte();
            }
        }
    }

    private boolean isTransferring() {
        return (control & TRANSFER) != 0 && (inBlock || (control & READING) == 0);
    }

    /** Moves the head by one byte. */
    private void advance() {
        if (position == trackBytes) {
            ready = false;
            atEnd = true;
            startCycles = CYCLES_TO_START;
            return;
        }
        int index = side * trackBytes + position;
        position++;
        if ((control & READING) != 0) {
            readFrom(index);
        } else {
            writeTo(index);
        }
    }

    private void readFrom(int index) {
        if ((control & TRANSFER) == 0) {
            return;
        }
        int value = disk[index] & 0xFF;
        if (inBlock) {
            checksum = DiskImage.checksum(checksum, value);
            readData = value;
            finishByte();
        } else if (value != 0) {
            inBlock = true;
            checksum = DiskImage.checksum(0, DiskImage.GAP_END);
        }
    }

    private void writeTo(int index) {
        if ((control & TRANSFER) == 0) {
            disk[index] = 0;
            return;
        }
        if ((control & CHECKSUM_TURN) != 0) {
            disk[index] = (byte) checksum;
            checksum >>= 8;
        } else {
            disk[index] = (byte) writeData;
            checksum = DiskImage.checksum(checksum, writeData);
        }
        finishByte();
    }

    private void finishByte() {
        byteReady = true;
        irq = (control & INTERRUPT) != 0;
    }

    void sync(StateStream state) {
        syncDisk(state);
        side = state.sync(side);
        swapCycles = state.sync(swapCycles);
        control = state.sync(control);
        startCycles = state.sync(startCycles);
        thirds = state.sync(thirds);
        position = state.sync(position);
        ready = state.sync(ready);
        atEnd = state.sync(atEnd);
        inBlock = state.sync(inBlock);
        checksum = state.sync(checksum);
        readData = state.sync(readData);
        writeData = state.sync(writeData);
        byteReady = state.sync(byteReady);
        irq = state.sync(irq);
    }

    /** Only keeps what the game has changed, so that the state is almost all zeros and takes no space when compressed. */
    private void syncDisk(StateStream state) {
        byte[] changes = new byte[disk.length];
        for (int i = 0; i < changes.length; i++) {
            changes[i] = (byte) (disk[i] ^ original[i]);
        }
        state.sync(changes);
        for (int i = 0; i < changes.length; i++) {
            disk[i] = (byte) (changes[i] ^ original[i]);
        }
    }
}
