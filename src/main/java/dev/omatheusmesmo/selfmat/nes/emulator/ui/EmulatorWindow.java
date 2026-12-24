package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import dev.omatheusmesmo.selfmat.nes.emulator.core.Nes;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.RomLoader;

import javax.swing.JCheckBoxMenuItem;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.io.File;
import java.io.IOException;

/**
 * The main window: shows the picture, feeds the keyboard to the first controller and offers a menu to open
 * a ROM, pause and reset. Must be created and used on the Swing event thread.
 */
public final class EmulatorWindow {

    private static final String TITLE = "SelfMat NES Emulator";

    private final JFrame frame = new JFrame(TITLE);
    private final ScreenPanel screen = new ScreenPanel();
    private final KeyboardInput keyboard = new KeyboardInput();
    private final JCheckBoxMenuItem pause = new JCheckBoxMenuItem("Pause");
    private final JFileChooser romChooser = new JFileChooser();

    private EmulationLoop loop;

    public EmulatorWindow() {
        romChooser.setFileFilter(new FileNameExtensionFilter("NES ROMs (*.nes)", "nes"));
        screen.setFocusable(true);
        screen.addKeyListener(keyboard);
        screen.addFocusListener(keyboard);
        frame.setJMenuBar(createMenuBar());
        frame.add(screen);
        frame.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        frame.pack();
        frame.setLocationRelativeTo(null);
    }

    public void show() {
        frame.setVisible(true);
        screen.requestFocusInWindow();
    }

    /**
     * Replaces the running game with the given ROM. The current game keeps running if the file cannot be loaded.
     */
    public void open(File rom) {
        Nes nes;
        try {
            nes = new Nes(new RomLoader().loadRom(rom.getPath()));
        } catch (IOException | RuntimeException e) {
            showError("Could not open " + rom.getName(), e);
            return;
        }
        if (loop != null) {
            loop.stop();
        }
        keyboard.connect(nes.controller1());
        pause.setSelected(false);
        frame.setTitle(rom.getName() + " - " + TITLE);
        loop = new EmulationLoop(nes, screen::showFrame,
                failure -> SwingUtilities.invokeLater(() -> showError("The emulation stopped", failure)));
        loop.start();
    }

    private JMenuBar createMenuBar() {
        JMenuItem open = new JMenuItem("Open ROM...");
        open.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_O, InputEvent.CTRL_DOWN_MASK));
        open.addActionListener(event -> chooseRom());

        JMenuItem exit = new JMenuItem("Exit");
        exit.addActionListener(event -> System.exit(0));

        pause.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_P, InputEvent.CTRL_DOWN_MASK));
        pause.addActionListener(event -> {
            if (loop != null) {
                loop.setPaused(pause.isSelected());
            }
        });

        JMenuItem reset = new JMenuItem("Reset");
        reset.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_R, InputEvent.CTRL_DOWN_MASK));
        reset.addActionListener(event -> {
            if (loop != null) {
                loop.requestReset();
            }
        });

        JMenu file = new JMenu("File");
        file.add(open);
        file.add(exit);
        JMenu emulation = new JMenu("Emulation");
        emulation.add(pause);
        emulation.add(reset);
        JMenuBar menuBar = new JMenuBar();
        menuBar.add(file);
        menuBar.add(emulation);
        return menuBar;
    }

    private void chooseRom() {
        if (romChooser.showOpenDialog(frame) == JFileChooser.APPROVE_OPTION) {
            open(romChooser.getSelectedFile());
        }
    }

    private void showError(String title, Exception error) {
        JOptionPane.showMessageDialog(frame, error.getMessage(), title, JOptionPane.ERROR_MESSAGE);
    }
}
