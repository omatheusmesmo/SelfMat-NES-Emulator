package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

class PngTest {

    @Test
    @DisplayName("another decoder reads the same pixels back")
    void keepsPixels() throws IOException {
        int[] pixels = new Random(1).ints(256 * 240, 0, 0x1000000).toArray();

        BufferedImage image = ImageIO.read(new ByteArrayInputStream(Png.encode(pixels, 256)));

        assertEquals(240, image.getHeight());
        int[] decoded = image.getRGB(0, 0, 256, 240, null, 0, 256);
        for (int i = 0; i < decoded.length; i++) {
            decoded[i] &= 0xFFFFFF;
        }
        assertArrayEquals(pixels, decoded);
    }
}
