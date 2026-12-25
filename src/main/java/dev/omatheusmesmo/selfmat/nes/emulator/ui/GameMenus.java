package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import dev.omatheusmesmo.selfmat.nes.emulator.core.input.Button;
import dev.omatheusmesmo.selfmat.nes.emulator.ui.sdl.Window;

import java.io.IOException;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

/**
 * The contents of the menus of a paused game.
 */
final class GameMenus {

    private static final DateTimeFormatter SAVED_AT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final App app;
    private final Window window;
    private final Settings settings;
    private final Bindings bindings;

    GameMenus(App app, Window window, Settings settings, Bindings bindings) {
        this.app = app;
        this.window = window;
        this.settings = settings;
        this.bindings = bindings;
    }

    Menu main() {
        return new Menu(null)
                .add("Resume", app::closeMenu)
                .add("Save state", () -> app.openMenu(saveStates()))
                .add("Load state", () -> app.openMenu(loadStates()))
                .add("Controls", () -> app.openMenu(controls()))
                .add("CRT screen", this::crtState, () -> settings.setCrt(!settings.crt()))
                .add("Fullscreen", window::toggleFullscreen)
                .add("Restart game", app::restart)
                .add("Back to library", app::leaveGame);
    }

    private String crtState() {
        if (!window.canvas().supportsCrt()) {
            return "Unavailable";
        }
        return settings.crt() ? "On" : "Off";
    }

    private Menu saveStates() {
        Menu menu = new Menu("SAVE STATE");
        for (int slot = StateSlots.LAST_SESSION + 1; slot <= StateSlots.LAST_SLOT; slot++) {
            addSlot(menu, slot, app::saveState);
        }
        return menu.add("Back", app::closeMenu);
    }

    private Menu loadStates() {
        Menu menu = new Menu("LOAD STATE");
        for (int slot = StateSlots.LAST_SESSION; slot <= StateSlots.LAST_SLOT; slot++) {
            if (app.session().states().savedAt(slot).isPresent()) {
                addSlot(menu, slot, app::loadState);
            }
        }
        return menu.add(menu.options().isEmpty() ? "Nothing saved yet" : "Back", app::closeMenu);
    }

    private void addSlot(Menu menu, int slot, IntConsumer action) {
        StateSlots states = app.session().states();
        String state = "Empty";
        int[] picture = null;
        if (states.savedAt(slot).isPresent()) {
            try {
                picture = states.load(slot).picture();
                state = SAVED_AT.format(states.savedAt(slot).get());
            } catch (IOException e) {
                state = e.getMessage();
            }
        }
        menu.add(slot == StateSlots.LAST_SESSION ? "Last session" : "Slot " + slot, state, picture, () -> action.accept(slot));
    }

    private Menu controls() {
        Menu menu = new Menu("CONTROLS");
        for (int player = 0; player < Bindings.PLAYERS; player++) {
            for (Bindings.Device device : Bindings.Device.values()) {
                int chosenPlayer = player;
                String title = "Player " + (player + 1) + " " + device.label();
                menu.add(title, () -> app.openMenu(buttons(title, chosenPlayer, device)));
            }
        }
        return menu.add("Back", app::closeMenu);
    }

    private Menu buttons(String title, int player, Bindings.Device device) {
        Menu menu = new Menu(title.toUpperCase(Locale.ROOT));
        for (Button button : Button.values()) {
            Supplier<String> state = () -> app.isCapturing(player, device, button)
                    ? device.prompt() : describe(player, device, button);
            menu.add(labelOf(button), state, () -> app.capture(player, device, button));
        }
        return menu
                .add("Use the defaults", () -> {
                    bindings.reset(player, device);
                    settings.setControls(player, device, bindings.format(player, device));
                })
                .add("Back", app::closeMenu);
    }

    private String describe(int player, Bindings.Device device, Button button) {
        return bindings.codeOf(player, device, button)
                .map(code -> device == Bindings.Device.KEYBOARD ? Window.keyName(code) : PadCode.nameOf(code))
                .orElse("Not set");
    }

    private static String labelOf(Button button) {
        return switch (button) {
            case A, B -> button.name();
            default -> button.name().charAt(0) + button.name().substring(1).toLowerCase(Locale.ROOT);
        };
    }
}
