package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MenuTest {

    @Test
    @DisplayName("the selection wraps around, and only the selected option reacts")
    void actsOnSelection() {
        List<String> done = new ArrayList<>();
        Menu menu = new Menu("TEST")
                .add("first", () -> done.add("first"))
                .add("volume", () -> "50%", () -> done.add("volume"), steps -> done.add("volume " + steps));

        menu.move(-1);
        menu.adjust(-1);
        menu.choose();
        menu.move(1);
        menu.adjust(1);
        menu.choose();

        assertEquals(List.of("volume -1", "volume", "first"), done);
    }
}
