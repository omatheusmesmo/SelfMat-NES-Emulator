package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GameSessionTest {

    @Test
    @DisplayName("the light of a picture follows its vivid pixels, not the gray ones around them")
    void dominantColorIsVivid() {
        int[] picture = new int[256 * 240];
        Arrays.fill(picture, 0x808080);
        assertEquals(0x808080, GameSession.dominantColor(picture));

        Arrays.fill(picture, 0, picture.length / 4, 0x00FF00);
        int color = GameSession.dominantColor(picture);

        assertTrue(((color >> 8) & 0xFF) > 0xF0);
        assertTrue((color & 0xFF) < 0x20);
    }
}
