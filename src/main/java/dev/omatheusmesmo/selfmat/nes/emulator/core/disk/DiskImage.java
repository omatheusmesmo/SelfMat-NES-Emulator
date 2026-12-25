package dev.omatheusmesmo.selfmat.nes.emulator.core.disk;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The content of a file of the Famicom Disk System: the sides of its disks one after the other, without the gaps and
 * the checksums that the real disks have between the blocks.
 */
public final class DiskImage {

    public static final int SIDE_BYTES = 65500;
    /** How many bytes from the start of a file are needed to recognise it. */
    public static final int SIGNATURE_BYTES = 16;

    private static final byte[] FILE_HEADER = {'F', 'D', 'S', 0x1A};
    private static final byte[] DISK_HEADER = "\u0001*NINTENDO-HVC*".getBytes(StandardCharsets.ISO_8859_1);
    private static final int MAX_SIDES = 16;

    private static final int LEADING_GAP = 28300 / 8;
    private static final int GAP = 976 / 8;
    private static final int TRAILING_GAP = 1024;
    private static final int CHECKSUM_BYTES = 2;
    /** Ends a gap: a single bit, the last one of the byte to pass under the head. */
    static final int GAP_END = 0x80;

    private static final int DISK_BLOCK_BYTES = 56;
    private static final int COUNT_BLOCK_BYTES = 2;
    private static final int FILE_BLOCK_BYTES = 16;
    private static final int FILE_SIZE_OFFSET = 13;

    private final byte[] content;

    private DiskImage(byte[] content) {
        this.content = content;
    }

    /** @param start The first {@link #SIGNATURE_BYTES} of a file. */
    public static boolean matches(byte[] start) {
        return startsWith(start, FILE_HEADER) || startsWith(start, DISK_HEADER);
    }

    /**
     * @param start The first {@link #SIGNATURE_BYTES} of the file.
     * @param rest What comes after them.
     * @throws IOException If this is not the image of a disk.
     */
    public static DiskImage read(byte[] start, InputStream rest) throws IOException {
        boolean hasHeader = startsWith(start, FILE_HEADER);
        int kept = hasHeader ? 0 : start.length;
        byte[] data = rest.readNBytes(MAX_SIDES * SIDE_BYTES - kept);
        int length = kept + data.length;
        byte[] content = new byte[Math.max(1, Math.ceilDiv(length, SIDE_BYTES)) * SIDE_BYTES];
        System.arraycopy(start, 0, content, 0, kept);
        System.arraycopy(data, 0, content, kept, data.length);
        if (!startsWith(content, DISK_HEADER)) {
            throw new IOException("There is no disk in the file");
        }
        return new DiskImage(content);
    }

    public byte[] content() {
        return content;
    }

    public int sides() {
        return content.length / SIDE_BYTES;
    }

    /**
     * @return What passes under the head on each side, from the start to the end of the disk. All of them have the same
     * length.
     */
    byte[][] tracks() {
        List<List<byte[]>> sides = new ArrayList<>();
        int longest = 0;
        for (int side = 0; side < sides(); side++) {
            List<byte[]> blocks = blocks(Arrays.copyOfRange(content, side * SIDE_BYTES, (side + 1) * SIDE_BYTES));
            sides.add(blocks);
            int length = blocks.stream().mapToInt(block -> block.length + GAP + 1 + CHECKSUM_BYTES).sum();
            longest = Math.max(longest, length);
        }
        int trackBytes = Math.max(longest, SIDE_BYTES) + LEADING_GAP + TRAILING_GAP;
        return sides.stream().map(blocks -> track(blocks, trackBytes)).toArray(byte[][]::new);
    }

    private static byte[] track(List<byte[]> blocks, int length) {
        byte[] track = new byte[length];
        int position = LEADING_GAP;
        for (byte[] block : blocks) {
            track[position++] = (byte) GAP_END;
            System.arraycopy(block, 0, track, position, block.length);
            position += block.length;
            int checksum = checksum(0, GAP_END);
            for (byte value : block) {
                checksum = checksum(checksum, value & 0xFF);
            }
            track[position++] = (byte) checksum;
            track[position++] = (byte) (checksum >> 8);
            position += GAP;
        }
        return track;
    }

    /** Splits a side into its blocks. What does not look like one, as some unusual disks have, becomes the last. */
    private static List<byte[]> blocks(byte[] side) {
        List<byte[]> blocks = new ArrayList<>();
        int position = 0;
        int fileBytes = 0;
        while (position < side.length) {
            int type = blocks.size() < 2 ? blocks.size() + 1 : 3 + blocks.size() % 2;
            int length = switch (type) {
                case 1 -> DISK_BLOCK_BYTES;
                case 2 -> COUNT_BLOCK_BYTES;
                case 3 -> FILE_BLOCK_BYTES;
                default -> 1 + fileBytes;
            };
            if (side[position] != type || position + length > side.length) {
                break;
            }
            if (type == 3) {
                int size = position + FILE_SIZE_OFFSET;
                fileBytes = side[size] & 0xFF | (side[size + 1] & 0xFF) << 8;
            }
            blocks.add(Arrays.copyOfRange(side, position, position + length));
            position += length;
        }
        int end = side.length;
        while (end > position && side[end - 1] == 0) {
            end--;
        }
        if (end > position) {
            blocks.add(Arrays.copyOfRange(side, position, end));
        }
        return blocks;
    }

    /** Adds a byte to a CRC-16/KERMIT checksum. */
    static int checksum(int checksum, int value) {
        int next = checksum ^ value;
        for (int bit = 0; bit < 8; bit++) {
            next = (next & 1) != 0 ? next >> 1 ^ 0x8408 : next >> 1;
        }
        return next;
    }

    private static boolean startsWith(byte[] data, byte[] prefix) {
        return data.length >= prefix.length && Arrays.equals(data, 0, prefix.length, prefix, 0, prefix.length);
    }
}
