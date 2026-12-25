package dev.omatheusmesmo.selfmat.nes.emulator.core.input;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ControllerTest {

    private final Controller controller = new Controller();

    private void strobe() {
        controller.setStrobe(true);
        controller.setStrobe(false);
    }

    @Test
    @DisplayName("buttons are reported in hardware order, followed by ones")
    void reportsInOrder() {
        controller.setPressed(Button.B, true);
        controller.setPressed(Button.START, true);
        controller.setPressed(Button.RIGHT, true);
        strobe();

        StringBuilder reads = new StringBuilder();
        for (int i = 0; i < 10; i++) {
            reads.append(controller.read());
        }

        assertEquals("0101000111", reads.toString());
    }

    @Test
    @DisplayName("a high strobe keeps reporting the live state of A")
    void strobeHighReportsA() {
        controller.setStrobe(true);
        assertEquals(0, controller.read());

        controller.setPressed(Button.A, true);

        assertEquals(1, controller.read());
        assertEquals(1, controller.read());
    }

    @Test
    @DisplayName("changes after the strobe are only seen on the next one")
    void latchesOnStrobe() {
        strobe();
        controller.setPressed(Button.A, true);
        assertEquals(0, controller.read());

        strobe();
        assertEquals(1, controller.read());
    }

    @Test
    @DisplayName("a turbo button is down for two frames and up for the next two, and a held one stays down")
    void repeatsTurbo() {
        controller.setPressed(Button.B.mask());
        controller.setTurbo(Button.A.mask());

        StringBuilder reads = new StringBuilder();
        for (int frame = 0; frame < 8; frame++) {
            controller.startFrame(frame);
            strobe();
            reads.append(controller.read()).append(controller.read()).append(' ');
        }

        assertEquals("11 11 01 01 11 11 01 01 ", reads.toString());
    }
}
