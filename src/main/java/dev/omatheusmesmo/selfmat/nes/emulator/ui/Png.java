package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;
import java.util.zip.Deflater;

/**
 * Writes pictures in the PNG format. The classes of the JDK that do it need AWT, which a native executable would
 * have to carry.
 */
final class Png {

    private static final byte[] SIGNATURE = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};
    private static final int CHUNK_OVERHEAD = 12;
    private static final byte BITS_PER_COLOR = 8;
    private static final byte TRUE_COLOR = 2;

    private Png() {
    }

    /** @param pixels The rows of the picture, from the top, as 0xRRGGBB. */
    static byte[] encode(int[] pixels, int width) {
        int height = pixels.length / width;
        ByteBuffer rows = ByteBuffer.allocate(height * (1 + width * 3));
        for (int i = 0; i < pixels.length; i++) {
            if (i % width == 0) {
                rows.put((byte) 0);
            }
            rows.put((byte) (pixels[i] >> 16)).put((byte) (pixels[i] >> 8)).put((byte) pixels[i]);
        }
        byte[] header = ByteBuffer.allocate(13).putInt(width).putInt(height).put(BITS_PER_COLOR).put(TRUE_COLOR).array();
        byte[] data = compress(rows.array());
        return ByteBuffer.allocate(SIGNATURE.length + 3 * CHUNK_OVERHEAD + header.length + data.length)
                .put(SIGNATURE).put(chunk("IHDR", header)).put(chunk("IDAT", data)).put(chunk("IEND", new byte[0])).array();
    }

    private static byte[] chunk(String type, byte[] data) {
        ByteBuffer chunk = ByteBuffer.allocate(CHUNK_OVERHEAD + data.length);
        chunk.putInt(data.length).put(type.getBytes(StandardCharsets.US_ASCII)).put(data);
        CRC32 checksum = new CRC32();
        checksum.update(chunk.array(), Integer.BYTES, Integer.BYTES + data.length);
        return chunk.putInt((int) checksum.getValue()).array();
    }

    private static byte[] compress(byte[] data) {
        try (Deflater deflater = new Deflater(Deflater.BEST_COMPRESSION)) {
            deflater.setInput(data);
            deflater.finish();
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] block = new byte[8192];
            while (!deflater.finished()) {
                output.write(block, 0, deflater.deflate(block));
            }
            return output.toByteArray();
        }
    }
}
