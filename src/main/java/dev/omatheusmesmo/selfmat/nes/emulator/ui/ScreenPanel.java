package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.Ppu;

import javax.swing.JPanel;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;

/**
 * Shows the PPU picture, scaled to the largest size that keeps its proportions.
 */
final class ScreenPanel extends JPanel {

    private static final int INITIAL_SCALE = 3;

    private final BufferedImage image =
            new BufferedImage(Ppu.SCREEN_WIDTH, Ppu.SCREEN_HEIGHT, BufferedImage.TYPE_INT_RGB);

    ScreenPanel() {
        setBackground(Color.BLACK);
        setPreferredSize(new Dimension(Ppu.SCREEN_WIDTH * INITIAL_SCALE, Ppu.SCREEN_HEIGHT * INITIAL_SCALE));
    }

    /**
     * Copies a finished frame and schedules a repaint. Safe to call from the emulation thread.
     */
    void showFrame(int[] pixels) {
        synchronized (image) {
            image.setRGB(0, 0, Ppu.SCREEN_WIDTH, Ppu.SCREEN_HEIGHT, pixels, 0, Ppu.SCREEN_WIDTH);
        }
        repaint();
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        double scale = Math.min((double) getWidth() / Ppu.SCREEN_WIDTH, (double) getHeight() / Ppu.SCREEN_HEIGHT);
        int width = (int) (Ppu.SCREEN_WIDTH * scale);
        int height = (int) (Ppu.SCREEN_HEIGHT * scale);

        ((Graphics2D) graphics).setRenderingHint(
                RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        synchronized (image) {
            graphics.drawImage(image, (getWidth() - width) / 2, (getHeight() - height) / 2, width, height, null);
        }
    }
}
