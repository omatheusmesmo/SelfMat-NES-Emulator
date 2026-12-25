package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import dev.omatheusmesmo.selfmat.nes.emulator.core.apu.Channel;
import dev.omatheusmesmo.selfmat.nes.emulator.netplay.Handshake;
import dev.omatheusmesmo.selfmat.nes.emulator.netplay.Invitation;
import dev.omatheusmesmo.selfmat.nes.emulator.ui.sdl.Window;
import dev.omatheusmesmo.selfmat.nes.emulator.ui.sound.SoundProfile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Optional;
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
        return app.session().isShared() ? shared() : alone();
    }

    /** The menu of the library, where there is no game to go back to. */
    Menu library() {
        return new Menu("SELFMAT NES", "Library")
                .add("Open a game", window::chooseGame)
                .add("Add a folder", window::chooseFolder)
                .add("Folders", () -> String.valueOf(settings.folders().size()), () -> app.openMenu(folders()))
                .add("Look for new games", app::lookForNewGames)
                .add("Back", app::closeMenu);
    }

    private Menu folders() {
        Menu menu = new Menu("LIBRARY", "Folders");
        for (Path folder : settings.folders()) {
            menu.add(nameOf(folder), () -> folderState(folder), () -> app.openMenu(folder(folder)));
        }
        return menu.add("Add a folder", window::chooseFolder).add("Back", app::closeMenu);
    }

    private Menu folder(Path folder) {
        return new Menu(folder.toString(), nameOf(folder))
                .add("Remove from the library", () -> {
                    app.removeFolder(folder);
                    app.closeMenu();
                    app.closeMenu();
                    app.openMenu(folders());
                })
                .add("Back", app::closeMenu);
    }

    private String folderState(Path folder) {
        return Files.isDirectory(folder) ? App.games(app.library().count(folder)) : "Not found";
    }

    /** The root of a drive has no name of its own. */
    static String nameOf(Path folder) {
        return folder.getFileName() == null ? folder.toString() : folder.getFileName().toString();
    }

    private Menu shared() {
        return new Menu(null)
                .add("Resume", app::closeMenu)
                .add("Save state", () -> app.openMenu(saveStates()))
                .add("Controls", () -> app.openMenu(controls()))
                .add("Sound", this::volume, () -> app.openMenu(sound()))
                .add("Screen", this::filterName, () -> app.openMenu(screen()))
                .add("Play alone", app::stopSharing)
                .add("Back to library", app::leaveGame);
    }

    private Menu alone() {
        Menu menu = new Menu(null).add("Resume", app::closeMenu);
        if (app.session().canChangeDisk()) {
            addChoice(menu, "Disk", app.session()::diskSide, app.session()::changeDisk);
        }
        return menu
                .add("Save state", () -> app.openMenu(saveStates()))
                .add("Load state", () -> app.openMenu(loadStates()))
                .add("Cheats", this::cheatsState, () -> app.openMenu(cheats()))
                .add("Controls", () -> app.openMenu(controls()))
                .add("Sound", this::volume, () -> app.openMenu(sound()))
                .add("Screen", this::filterName, () -> app.openMenu(screen()))
                .add("Console", () -> app.session().region().name(), app::changeRegion)
                .add("Play online", () -> app.openMenu(online()))
                .add("Debugger", app::openDebugger)
                .add("Restart game", app::restart)
                .add("Back to library", app::leaveGame);
    }

    private Menu online() {
        return new Menu("PLAY ONLINE")
                .add("Wait for a player", app::invite)
                .add("Join a player", () -> app.openMenu(join()))
                .add("Back", app::closeMenu);
    }

    private Menu join() {
        app.askText(text -> {
            Optional<Invitation.Destination> destination = Invitation.Destination.parse(text);
            destination.ifPresentOrElse(app::join, () -> app.announce("This is not a valid address"));
            return destination.isPresent();
        });
        return new Menu("WRITE THE ADDRESS OF THE PLAYER WHO WAITS")
                .add("Address", () -> app.typed().isEmpty() ? "192.168.0.10" : app.typed() + "_", () -> { });
    }

    /** Shown while there is an invitation. Leaving this menu cancels it. */
    Menu waiting(boolean hosting) {
        Menu menu = new Menu(hosting ? "WAITING FOR A PLAYER" : "LOOKING FOR THE PLAYER");
        menu.add("Cancel", app::closeMenu);
        if (hosting) {
            for (String address : Invitation.addresses()) {
                menu.add(address, () -> "port " + Handshake.DEFAULT_PORT, () -> { });
            }
        }
        return menu;
    }

    private String filterName() {
        return window.canvas().supportsFilters() ? settings.filter().label() : "";
    }

    private String volume() {
        return settings.muted() ? "Muted" : settings.volume() + "%";
    }

    private Menu sound() {
        Menu menu = new Menu("SOUND").add("Volume", this::volume, app::toggleMute, app::changeVolume);
        addChoice(menu, "Tone", () -> settings.sound().tone().label(), steps -> {
            SoundProfile now = settings.sound();
            app.changeSound(new SoundProfile(move(now.tone(), steps), now.stereo(), now.echo()));
        });
        addChoice(menu, "Stereo", () -> settings.sound().stereo().label(), steps -> {
            SoundProfile now = settings.sound();
            app.changeSound(new SoundProfile(now.tone(), move(now.stereo(), steps), now.echo()));
        });
        addChoice(menu, "Echo", () -> settings.sound().echo().label(), steps -> {
            SoundProfile now = settings.sound();
            app.changeSound(new SoundProfile(now.tone(), now.stereo(), move(now.echo(), steps)));
        });
        return menu.add("Channels", () -> app.openMenu(channels())).add("Back", app::closeMenu);
    }

    private Menu channels() {
        Menu menu = new Menu("CHANNELS");
        GameSession session = app.session();
        for (Channel channel : Channel.values()) {
            addChoice(menu, channel.label(), () -> session.isMuted(channel) ? "Off" : "On", steps -> session.toggle(channel));
        }
        return menu.add("Back", app::closeMenu);
    }

    /** @return The value some places further in its list, which starts again after the last one. */
    private static <E extends Enum<E>> E move(E value, int steps) {
        E[] values = value.getDeclaringClass().getEnumConstants();
        return values[Math.floorMod(value.ordinal() + steps, values.length)];
    }

    private Menu screen() {
        Menu menu = new Menu("SCREEN");
        if (window.canvas().supportsFilters()) {
            addChoice(menu, "Filter", this::filterName, steps -> settings.setFilter(settings.filter().move(steps)));
        }
        addChoice(menu, "Shape", () -> settings.aspectRatio().label(),
                steps -> settings.setAspectRatio(settings.aspectRatio().move(steps)));
        addChoice(menu, "Margin", () -> settings.margin().label(), steps -> settings.setMargin(move(settings.margin(), steps)));
        addChoice(menu, "Hide edges", () -> settings.hidesEdges() ? "On" : "Off",
                steps -> settings.setHidesEdges(!settings.hidesEdges()));
        addChoice(menu, "Whole pixels only", () -> settings.wholePixels() ? "On" : "Off",
                steps -> settings.setWholePixels(!settings.wholePixels()));
        return menu.add("Fullscreen", window::toggleFullscreen).add("Back", app::closeMenu);
    }

    /** Adds an option that goes through some values in both directions, and forward when it is confirmed. */
    private static void addChoice(Menu menu, String label, Supplier<String> state, IntConsumer move) {
        menu.add(label, state, () -> move.accept(1), move);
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

    private String cheatsState() {
        int inUse = app.session().cheats().inUse().size();
        return inUse == 0 ? "" : inUse + " on";
    }

    private Menu cheats() {
        Menu menu = new Menu("CHEATS");
        CheatList cheats = app.session().cheats();
        for (int i = 0; i < cheats.entries().size(); i++) {
            int index = i;
            menu.add(cheats.entries().get(i).name(), () -> cheats.entries().get(index).on() ? "On" : "Off",
                    () -> changeCheats(() -> cheats.toggle(index)));
        }
        menu.add("Add a code", () -> app.openMenu(newCheat()));
        if (!cheats.entries().isEmpty()) {
            menu.add("Remove a code", () -> app.openMenu(removeCheat()));
        }
        return menu.add("Back", app::closeMenu);
    }

    private Menu newCheat() {
        app.askText(text -> {
            Optional<CheatList.Entry> cheat = CheatList.parse(text, true);
            if (cheat.isEmpty()) {
                app.announce("This is not a valid code");
                return false;
            }
            changeCheats(() -> app.session().cheats().add(cheat.get()));
            showCheats();
            return true;
        });
        return new Menu("WRITE OR PASTE A CODE, AND A NAME IF YOU LIKE")
                .add("Code", () -> app.typed().isEmpty() ? "SXIOPO or 0075:09" : app.typed() + "_", () -> { });
    }

    private Menu removeCheat() {
        Menu menu = new Menu("REMOVE A CODE");
        CheatList cheats = app.session().cheats();
        for (int i = 0; i < cheats.entries().size(); i++) {
            int index = i;
            menu.add(cheats.entries().get(i).name(), () -> {
                changeCheats(() -> cheats.remove(index));
                showCheats();
            });
        }
        return menu.add("Back", app::closeMenu);
    }

    /** Replaces the list of cheats, below the menu on screen, with an updated one. */
    private void showCheats() {
        app.closeMenu();
        app.closeMenu();
        app.openMenu(cheats());
    }

    private void changeCheats(CheatChange change) {
        try {
            change.apply();
        } catch (IOException e) {
            app.announce("The cheats could not be saved");
        }
        app.session().applyCheats();
    }

    private interface CheatChange {
        void apply() throws IOException;
    }

    private Menu controls() {
        Menu menu = new Menu("CONTROLS");
        if (!app.session().isShared()) {
            addChoice(menu, "Second port", () -> app.session().hasZapper() ? "Light gun" : "Controller", steps -> app.changeSecondPort());
            addChoice(menu, "Fast forward", () -> settings.fastForward().label(),
                    steps -> settings.setFastForward(move(settings.fastForward(), steps)));
        }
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
        for (Control control : Control.values()) {
            Supplier<String> state = () -> app.isCapturing(player, device, control)
                    ? device.prompt() : describe(player, device, control);
            menu.add(control.label(), state, () -> app.capture(player, device, control));
        }
        return menu
                .add("Use the defaults", () -> {
                    bindings.reset(player, device);
                    settings.setControls(player, device, bindings.format(player, device));
                })
                .add("Back", app::closeMenu);
    }

    private String describe(int player, Bindings.Device device, Control control) {
        return bindings.codeOf(player, device, control)
                .map(code -> device == Bindings.Device.KEYBOARD ? Window.keyName(code) : PadCode.nameOf(code))
                .orElse("Not set");
    }
}
