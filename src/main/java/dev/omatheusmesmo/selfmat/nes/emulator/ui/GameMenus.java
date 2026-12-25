package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import dev.omatheusmesmo.selfmat.nes.emulator.core.input.Button;
import dev.omatheusmesmo.selfmat.nes.emulator.ui.sdl.Window;

import java.util.Locale;
import java.util.function.Supplier;

/**
 * The contents of the menus of a paused game.
 */
final class GameMenus {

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
