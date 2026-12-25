package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import dev.omatheusmesmo.selfmat.nes.emulator.core.Region;
import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.Ppu;
import dev.omatheusmesmo.selfmat.nes.emulator.ui.sdl.Canvas;
import dev.omatheusmesmo.selfmat.nes.emulator.ui.sdl.Font;
import dev.omatheusmesmo.selfmat.nes.emulator.ui.sdl.VideoFilter;

import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * Draws the application and animates the way between its screens. There is one picture on stage: in the library it
 * sits in a frame as the preview, and when the game starts it grows to fill the window.
 */
final class Stage {

    private static final float MARGIN = 64;
    private static final float COLUMN_GAP = 56;
    private static final float LIST_SHARE = 0.40f;
    private static final float LIST_TOP = 176;
    private static final float ROW_HEIGHT = 58;
    private static final float FOOTER_HEIGHT = 76;
    private static final float DETAILS_HEIGHT = 132;
    private static final float FRAME = 14;
    private static final float SCREEN_RADIUS = 14;
    /** Televisions hid about this many rows at the top and as many at the bottom. */
    private static final int HIDDEN_ROWS = 8;
    private static final float MENU_WIDTH = 460;
    private static final float RAIL_WIDTH = 5;
    private static final float MENU_SURROUNDINGS = 200;
    private static final float MENU_ROW_HEIGHT = 58;
    private static final float WORDMARK_PIXEL = 5;
    private static final String FROZEN = "Paused: P goes on, . moves one frame";

    private static final float GRID_STEP = 20;
    private static final float GRID_DOT = 2;
    private static final float BEAM_SECONDS = 7;
    private static final float BEAM_TRAIL = 150;

    private static final double INSTANT = 1e9;
    private static final double MOVE_SPEED = 16;
    private static final double SCREEN_SPEED = 9;
    private static final double LIGHT_SPEED = 3.5;

    private final Canvas canvas;
    private final DebuggerScreen debugger;
    private final int[] picture = new int[Ppu.SCREEN_WIDTH * Ppu.SCREEN_HEIGHT];
    private final float[] light = new float[3];

    private GameSession shownSession;
    private int[] shownPicture = picture;
    private String shownNotice = "";
    private float noticeShare;
    private double time;
    private float selectionRow;
    private float scroll;
    private Menu shownMenu;
    private float menuRow;
    private float menuScroll;
    private float gameShare;
    private float pauseShare;
    private float debugShare;
    private float pictureShare;

    private float pictureRatio;
    private AspectRatio aspectRatio = AspectRatio.TELEVISION;
    private boolean hidesEdges;
    private float gameMargin;
    private boolean wholePixels;
    private float listWidth;
    private float listBottom;
    private float menuTop;

    Stage(Canvas canvas, DebuggerScreen debugger) {
        this.canvas = canvas;
        this.debugger = debugger;
    }

    void draw(App app, double seconds) {
        time += seconds;
        canvas.begin(Theme.GROUND);
        aspectRatio = app.settings().aspectRatio();
        pictureRatio = aspectRatio.value();
        hidesEdges = app.settings().hidesEdges();
        boolean reachesBorder = hidesEdges || aspectRatio == AspectRatio.WINDOW;
        gameMargin = reachesBorder ? 0 : app.settings().margin().size();
        wholePixels = app.settings().wholePixels();
        layout(app.menu());
        updatePicture(app, seconds);
        animate(app, seconds);

        float libraryAlpha = Math.max(0, 1 - gameShare * 1.6f) * (1 - pauseShare);
        drawBackground(1 - gameShare);
        Box screen = screenBox();
        drawLight(screen);
        if (libraryAlpha > 0) {
            float slide = -48 * gameShare;
            drawHeader(app, slide, libraryAlpha);
            drawList(app, slide, libraryAlpha);
            drawDetails(app, libraryAlpha);
            drawFooter(libraryAlpha);
        }
        drawScreen(app, screen);
        if (debugShare > 0.01f && app.session() != null) {
            debugger.draw(app.session(), debugShare);
        }
        if (pauseShare > 0.01f && shownMenu != null) {
            drawPauseMenu(app);
        }
        drawNotice();
        canvas.end();
    }

    /** @return The pixel of the running game that is seen at the given point of the last frame. */
    Optional<Pixel> pixelAt(float x, float y, boolean curved) {
        Box box = screenBox();
        float across = (x - box.x) / box.w * 2 - 1;
        float down = (y - box.y) / box.h * 2 - 1;
        if (curved) {
            float flatAcross = across;
            across *= 1 + down * down * VideoFilter.CURVE_ACROSS;
            down *= 1 + flatAcross * flatAcross * VideoFilter.CURVE_DOWN;
        }
        if (Math.abs(across) >= 1 || Math.abs(down) >= 1) {
            return Optional.empty();
        }
        return Optional.of(new Pixel((int) ((across + 1) / 2 * Ppu.SCREEN_WIDTH), (int) ((down + 1) / 2 * Ppu.SCREEN_HEIGHT)));
    }

    /** @return The library row at the given point of the last frame, out of the given number of rows. */
    OptionalInt rowAt(float x, float y, int count) {
        if (x < MARGIN || x > MARGIN + listWidth || y < LIST_TOP || y > listBottom) {
            return OptionalInt.empty();
        }
        int row = (int) ((y - LIST_TOP) / ROW_HEIGHT + scroll);
        return row < count ? OptionalInt.of(row) : OptionalInt.empty();
    }

    /** @return The menu option at the given point of the last frame, out of the given number of options. */
    OptionalInt menuItemAt(float x, float y, int count) {
        int visible = Math.min(count, menuRows());
        boolean inside = x >= MARGIN && x <= MARGIN + MENU_WIDTH && y >= menuTop && y < menuTop + visible * MENU_ROW_HEIGHT;
        int row = (int) ((y - menuTop) / MENU_ROW_HEIGHT + menuScroll);
        return inside && row < count ? OptionalInt.of(row) : OptionalInt.empty();
    }

    private void layout(Menu menu) {
        listWidth = (canvas.width() - 2 * MARGIN) * LIST_SHARE;
        listBottom = canvas.height() - FOOTER_HEIGHT - 12;
        if (menu != null) {
            int visible = Math.min(menu.options().size(), menuRows());
            menuTop = canvas.height() / 2 - visible * MENU_ROW_HEIGHT / 2 + 30;
        }
    }

    private void updatePicture(App app, double seconds) {
        GameSession session = app.session();
        if (session != shownSession) {
            shownSession = session;
            pictureShare = 0;
        }
        boolean updated = session != null && session.takePicture(picture);
        int[] wanted = app.menu() == null || app.menu().picture() == null ? picture : app.menu().picture();
        if (updated && wanted == picture || wanted != shownPicture) {
            canvas.updatePicture(wanted);
            shownPicture = wanted;
        }
        if (updated || pictureShare > 0) {
            pictureShare = approach(pictureShare, 1, SCREEN_SPEED, seconds);
        }
        int color = session == null ? Theme.GROUND : GameSession.dominantColor(picture);
        for (int i = 0; i < light.length; i++) {
            light[i] = approach(light[i], (color >> (16 - 8 * i)) & 0xFF, LIGHT_SPEED, seconds);
        }
    }

    private void animate(App app, double seconds) {
        int selected = app.library().selectedIndex();
        selectionRow = approach(selectionRow, selected, MOVE_SPEED, seconds);
        scroll = approach(scroll, scrollTarget(selected, app.library().entries().size(), visibleRows()), MOVE_SPEED, seconds);
        animateMenu(app.menu(), seconds);
        gameShare = approach(gameShare, app.mode() == App.Mode.LIBRARY ? 0 : 1, SCREEN_SPEED, seconds);
        String notice = switch (app.speed()) {
            case REWIND -> "Rewinding";
            case FAST -> "Speed " + app.settings().fastForward().label();
            case NORMAL -> app.isNoticeVisible() ? app.notice() : app.isFrozen() ? FROZEN : "";
        };
        if (!notice.isEmpty()) {
            shownNotice = notice;
        }
        noticeShare = approach(noticeShare, notice.isEmpty() ? 0 : 1, SCREEN_SPEED, seconds);
        pauseShare = approach(pauseShare, app.menu() != null ? 1 : 0, SCREEN_SPEED, seconds);
        debugShare = approach(debugShare, app.mode() == App.Mode.DEBUGGING ? 1 : 0, SCREEN_SPEED, seconds);
    }

    /** The last menu stays while it fades out. */
    private void animateMenu(Menu menu, double seconds) {
        if (menu == null) {
            return;
        }
        float target = scrollTarget(menu.selected(), menu.options().size(), menuRows());
        double speed = menu == shownMenu ? MOVE_SPEED : INSTANT;
        shownMenu = menu;
        menuRow = approach(menuRow, menu.selected(), speed, seconds);
        menuScroll = approach(menuScroll, target, speed, seconds);
    }

    private int menuRows() {
        return Math.max(1, (int) ((canvas.height() - MENU_SURROUNDINGS) / MENU_ROW_HEIGHT));
    }

    /** Keeps the selection in the middle of the list, except near its ends. */
    private static float scrollTarget(int selected, int count, int visible) {
        return Math.clamp(selected - visible / 2, 0, Math.max(0, count - visible));
    }

    private int visibleRows() {
        return Math.max(1, (int) ((listBottom - LIST_TOP) / ROW_HEIGHT));
    }

    /**
     * A grid of dots swept by the beam that draws the picture of a television, one line at a time.
     */
    private void drawBackground(float alpha) {
        float beam = (float) (time % BEAM_SECONDS / BEAM_SECONDS) * (canvas.height() + BEAM_TRAIL);
        for (float y = GRID_STEP / 2; y < canvas.height(); y += GRID_STEP) {
            float behind = beam - y;
            float lit = behind >= 0 && behind < BEAM_TRAIL ? 1 - behind / BEAM_TRAIL : 0;
            int color = lit > 0 ? bandColor(y / canvas.height()) : Theme.LINE;
            float dotAlpha = alpha * (0.38f + 0.5f * lit * lit);
            for (float x = GRID_STEP / 2; x < canvas.width(); x += GRID_STEP) {
                canvas.rectangle(x, y, GRID_DOT, GRID_DOT, color, dotAlpha);
            }
        }
    }

    private static int bandColor(float height) {
        if (height < 0.34f) {
            return Theme.CREAM;
        }
        return height < 0.62f ? Theme.CORAL : Theme.VIOLET;
    }

    private void drawHeader(App app, float slide, float alpha) {
        Wordmark.draw(canvas, MARGIN + slide, 56, WORDMARK_PIXEL, alpha);
        int count = app.library().entries().size();
        canvas.text(Font.BODY, count == 0 ? "An NES, one dot at a time" : App.games(count), MARGIN + slide, 122, Theme.DIM, alpha);
    }

    private void drawList(App app, float slide, float alpha) {
        List<RomEntry> entries = app.library().entries();
        float x = MARGIN + slide;
        if (entries.isEmpty()) {
            drawEmptyLibrary(app.library().isLooking(), x, alpha);
            return;
        }
        float barY = LIST_TOP + (selectionRow - scroll) * ROW_HEIGHT;
        canvas.glow(x + listWidth / 2, barY + ROW_HEIGHT / 2, listWidth * 0.62f, ROW_HEIGHT * 1.5f, Theme.CORAL, 0.20f * alpha);
        canvas.rounded(x, barY + 2, listWidth, ROW_HEIGHT - 4, 14, Theme.CORAL, alpha);

        int first = Math.max(0, (int) Math.floor(scroll) - 1);
        int last = Math.min(entries.size() - 1, first + visibleRows() + 2);
        for (int i = first; i <= last; i++) {
            float y = LIST_TOP + (i - scroll) * ROW_HEIGHT;
            float rowAlpha = alpha * edgeFade(y, LIST_TOP, visibleRows(), ROW_HEIGHT);
            if (rowAlpha > 0) {
                drawRow(entries.get(i), x, y, 1 - Math.min(1, Math.abs(i - selectionRow)), rowAlpha);
            }
        }
    }

    private void drawRow(RomEntry rom, float x, float y, float chosen, float alpha) {
        String board = rom.board();
        float boardWidth = canvas.textWidth(Font.LABEL, board);
        float titleWidth = listWidth - boardWidth - 60;
        int title = mix(rom.isSupported() ? Theme.TEXT : Theme.DIM, Theme.GROUND, chosen);
        int details = mix(Theme.DIM, Theme.GROUND, chosen);
        canvas.text(Font.STRONG, canvas.fit(Font.STRONG, rom.title(), titleWidth), x + 22,
                y + (ROW_HEIGHT - canvas.lineHeight(Font.STRONG)) / 2, title, alpha);
        canvas.text(Font.LABEL, board, x + listWidth - boardWidth - 22,
                y + (ROW_HEIGHT - canvas.lineHeight(Font.LABEL)) / 2, details, alpha);
    }

    /** Rows dissolve as they leave the list instead of being cut. */
    private static float edgeFade(float y, float top, int visibleRows, float rowHeight) {
        float below = (top + visibleRows * rowHeight - y - rowHeight / 2) / (rowHeight / 2);
        float above = (y - top + rowHeight / 2) / (rowHeight / 2);
        return Math.clamp(Math.min(below, above), 0, 1);
    }

    private void drawEmptyLibrary(boolean looking, float x, float alpha) {
        if (looking) {
            canvas.text(Font.TITLE, "Looking for games", x, LIST_TOP + 40, Theme.TEXT, alpha);
            return;
        }
        canvas.text(Font.TITLE, "No games here yet", x, LIST_TOP + 40, Theme.TEXT, alpha);
        canvas.text(Font.BODY, "Press O to add the folder of your games,", x, LIST_TOP + 98, Theme.SOFT, alpha);
        canvas.text(Font.BODY, "or drop games and folders on this window.", x, LIST_TOP + 124, Theme.SOFT, alpha);
    }

    private void drawDetails(App app, float alpha) {
        Box preview = previewBox();
        float x = preview.x - FRAME;
        float y = preview.y + preview.h + FRAME + 26;
        app.library().selected().ifPresent(rom -> {
            float width = preview.w + 2 * FRAME;
            canvas.text(Font.TITLE, canvas.fit(Font.TITLE, rom.title(), width), x, y, Theme.TEXT, alpha);
            float chip = x;
            if (rom.isDisk()) {
                chip = drawChip(rom.board(), chip, y + 56, Theme.CREAM, alpha);
                drawChip(rom.diskSides() == 1 ? "1 side" : rom.diskSides() + " sides", chip, y + 56, Theme.SOFT, alpha);
                return;
            }
            chip = drawChip("Mapper " + rom.mapper(), chip, y + 56, Theme.CREAM, alpha);
            chip = drawChip("PRG " + rom.prgKilobytes() + " KB", chip, y + 56, Theme.SOFT, alpha);
            chip = drawChip(rom.chrKilobytes() == 0 ? "CHR RAM" : "CHR " + rom.chrKilobytes() + " KB", chip, y + 56, Theme.SOFT, alpha);
            if (rom.region() != Region.NTSC) {
                chip = drawChip(rom.region().name(), chip, y + 56, Theme.SOFT, alpha);
            }
            if (rom.battery()) {
                drawChip("Battery", chip, y + 56, Theme.SOFT, alpha);
            }
        });
    }

    private float drawChip(String label, float x, float y, int color, float alpha) {
        float width = canvas.textWidth(Font.LABEL, label) + 28;
        canvas.bordered(x, y, width, 32, 16, 1.5f, Theme.LINE, Theme.PANEL, alpha);
        canvas.text(Font.LABEL, label, x + 14, y + (32 - canvas.lineHeight(Font.LABEL)) / 2, color, alpha);
        return x + width + 10;
    }

    private void drawFooter(float alpha) {
        float y = canvas.height() - FOOTER_HEIGHT + 14;
        float x = MARGIN;
        x = drawHint("Up / Down", "choose", x, y, alpha);
        x = drawHint("Enter", "play", x, y, alpha);
        x = drawHint("O", "add folder", x, y, alpha);
        x = drawHint("Esc", "menu", x, y, alpha);
        x = drawHint("C", "filter", x, y, alpha);
        drawHint("F11", "fullscreen", x, y, alpha);
        String signature = "by omatheusmesmo";
        canvas.text(Font.LABEL, signature, canvas.width() - MARGIN - canvas.textWidth(Font.LABEL, signature),
                y + 7, Theme.DIM, alpha);
    }

    private float drawHint(String key, String action, float x, float y, float alpha) {
        float keyWidth = canvas.textWidth(Font.LABEL, key) + 20;
        canvas.bordered(x, y, keyWidth, 30, 7, 1.5f, Theme.LINE, Theme.PANEL, alpha);
        float textY = y + (30 - canvas.lineHeight(Font.LABEL)) / 2;
        canvas.text(Font.LABEL, key, x + 10, textY, Theme.TEXT, alpha);
        return canvas.text(Font.LABEL, action, x + keyWidth + 9, textY, Theme.DIM, alpha) + 24;
    }

    /** The place of the picture, on its way between the preview frame and the whole window. */
    private Box screenBox() {
        Box from = previewBox();
        Box to = gameBox();
        Box screen = between(from, to, gameShare);
        float height = DebuggerScreen.PICTURE_WIDTH / pictureRatio;
        return between(screen, new Box(DebuggerScreen.MARGIN, DebuggerScreen.TOP, DebuggerScreen.PICTURE_WIDTH, height), debugShare);
    }

    private static Box between(Box from, Box to, float share) {
        return new Box(mix(from.x, to.x, share), mix(from.y, to.y, share), mix(from.w, to.w, share), mix(from.h, to.h, share));
    }

    /** The light that the picture casts on the wall behind the screen. */
    private void drawLight(Box box) {
        float strongest = Math.max(light[0], Math.max(light[1], light[2]));
        float alpha = 0.55f * Math.min(1, strongest / 60);
        canvas.glow(box.x + box.w / 2, box.y + box.h / 2, box.w * 1.1f, box.h * 1.1f, lightColor(), alpha);
    }

    private void drawScreen(App app, Box box) {
        float share = gameShare;
        canvas.bordered(box.x - FRAME, box.y - FRAME, box.w + 2 * FRAME, box.h + 2 * FRAME, 26, 1.5f,
                Theme.LINE, Theme.PANEL, 1 - share);
        float radius = mix(SCREEN_RADIUS, gameMargin > 0 ? SCREEN_RADIUS : 0, share);
        canvas.rounded(box.x, box.y, box.w, box.h, radius, 0x08060C, 1);
        if (app.session() != null) {
            float dimming = 1 - 0.5f * pauseShare;
            canvas.picture(box.x, box.y, box.w, box.h, radius, app.settings().filter(), pictureShare * dimming);
        }
        if (app.library().entries().isEmpty()) {
            float pixel = box.h / 24;
            Wordmark.drawSymbol(canvas, box.x + box.w / 2 - 3.5f * pixel, box.y + box.h / 2 - 3.5f * pixel, pixel, 1 - share);
        } else if (app.mode() == App.Mode.LIBRARY) {
            drawScreenMessage(app, box, 1 - share);
        }
    }

    private void drawScreenMessage(App app, Box box, float alpha) {
        Optional<RomEntry> selected = app.library().selected();
        String title = null;
        String detail = "";
        if (selected.isPresent() && !selected.get().isSupported()) {
            title = "Not supported yet";
            detail = "Mapper " + selected.get().mapper() + " is missing from this emulator";
        } else if (app.failure() != null) {
            title = "This game stopped";
            detail = app.failure();
        }
        if (title != null) {
            String fitted = canvas.fit(Font.BODY, detail, box.w - 60);
            float middle = box.y + box.h / 2;
            canvas.text(Font.TITLE, title, box.x + (box.w - canvas.textWidth(Font.TITLE, title)) / 2, middle - 44, Theme.TEXT, alpha);
            canvas.text(Font.BODY, fitted, box.x + (box.w - canvas.textWidth(Font.BODY, fitted)) / 2, middle + 8, Theme.DIM, alpha);
        }
    }

    private void drawPauseMenu(App app) {
        float alpha = pauseShare;
        float slide = -36 * (1 - pauseShare);
        float x = MARGIN + slide;
        canvas.rectangle(0, 0, canvas.width(), canvas.height(), Theme.GROUND, 0.45f * alpha);
        canvas.glow(0, canvas.height() / 2, canvas.width() * 0.75f, canvas.height() * 0.95f, Theme.GROUND, alpha);
        if (shownMenu.picture() != null) {
            drawOptionPicture(app, alpha);
        }
        boolean main = shownMenu.heading() == null;
        String heading = canvas.fit(Font.LABEL, main ? "PAUSED" : shownMenu.heading(), canvas.width() - 2 * MARGIN);
        canvas.text(Font.LABEL, heading, x + 22, menuTop - 104, Theme.MINT, alpha);
        String title = shownMenu.title() != null ? shownMenu.title() : app.session() == null ? "" : app.session().rom().title();
        canvas.text(Font.TITLE, canvas.fit(Font.TITLE, title, canvas.width() - 2 * MARGIN), x + 22, menuTop - 80, Theme.TEXT, alpha);

        float barY = menuTop + (menuRow - menuScroll) * MENU_ROW_HEIGHT;
        canvas.glow(x + MENU_WIDTH / 2, barY + MENU_ROW_HEIGHT / 2, MENU_WIDTH * 0.65f, MENU_ROW_HEIGHT * 1.5f, Theme.CORAL, 0.22f * alpha);
        canvas.rounded(x, barY + 2, MENU_WIDTH, MENU_ROW_HEIGHT - 4, 14, Theme.CORAL, alpha);
        drawMenuRail(x + MENU_WIDTH + 14, alpha);
        for (int i = 0; i < shownMenu.options().size(); i++) {
            float y = menuTop + (i - menuScroll) * MENU_ROW_HEIGHT;
            float optionAlpha = alpha * edgeFade(y, menuTop, menuRows(), MENU_ROW_HEIGHT);
            if (optionAlpha > 0) {
                drawOption(shownMenu.options().get(i), x, y, 1 - Math.min(1, Math.abs(i - menuRow)), optionAlpha);
            }
        }
    }

    /** Shows which part of a menu that does not fit is on the screen. */
    private void drawMenuRail(float x, float alpha) {
        int count = shownMenu.options().size();
        if (count > menuRows()) {
            float height = menuRows() * MENU_ROW_HEIGHT;
            canvas.rounded(x, menuTop, RAIL_WIDTH, height, RAIL_WIDTH / 2, Theme.LINE, alpha);
            canvas.rounded(x, menuTop + height * menuScroll / count, RAIL_WIDTH, height * menuRows() / count,
                    RAIL_WIDTH / 2, Theme.SOFT, alpha);
        }
    }

    /** The picture of the selected option, which is the one on the canvas, in a frame beside the menu. */
    private void drawOptionPicture(App app, float alpha) {
        float left = MARGIN + MENU_WIDTH + COLUMN_GAP;
        float width = Math.min(canvas.width() - MARGIN - left, (canvas.height() - MENU_SURROUNDINGS) * pictureRatio);
        float height = width / pictureRatio;
        float y = (canvas.height() - height) / 2;
        canvas.bordered(left - FRAME, y - FRAME, width + 2 * FRAME, height + 2 * FRAME, 26, 1.5f, Theme.LINE, Theme.PANEL, alpha);
        canvas.picture(left, y, width, height, SCREEN_RADIUS, app.settings().filter(), alpha);
    }

    private void drawOption(Menu.Option option, float x, float y, float chosen, float alpha) {
        float labelSpace = Math.min(canvas.textWidth(Font.STRONG, option.label()), MENU_WIDTH * 0.7f);
        String state = canvas.fit(Font.LABEL, option.state().get(), MENU_WIDTH - labelSpace - 60);
        float stateWidth = canvas.textWidth(Font.LABEL, state);
        String label = canvas.fit(Font.STRONG, option.label(), MENU_WIDTH - stateWidth - 60);
        canvas.text(Font.STRONG, label, x + 22, y + (MENU_ROW_HEIGHT - canvas.lineHeight(Font.STRONG)) / 2,
                mix(Theme.TEXT, Theme.GROUND, chosen), alpha);
        canvas.text(Font.LABEL, state, x + MENU_WIDTH - 22 - stateWidth,
                y + (MENU_ROW_HEIGHT - canvas.lineHeight(Font.LABEL)) / 2, mix(Theme.DIM, Theme.GROUND, chosen), alpha);
    }

    private void drawNotice() {
        if (noticeShare > 0.01f) {
            float width = canvas.textWidth(Font.BODY, shownNotice) + 48;
            float x = canvas.width() - MARGIN - width;
            float y = canvas.height() - 104 + 20 * (1 - noticeShare);
            canvas.bordered(x, y, width, 48, 14, 1.5f, Theme.LINE, Theme.PANEL, noticeShare);
            canvas.text(Font.BODY, shownNotice, x + 24, y + (48 - canvas.lineHeight(Font.BODY)) / 2, Theme.TEXT, noticeShare);
        }
    }

    private Box previewBox() {
        float left = MARGIN + listWidth + COLUMN_GAP + FRAME;
        float available = canvas.width() - MARGIN - FRAME - left;
        float top = 56 + FRAME;
        float maxHeight = canvas.height() - FOOTER_HEIGHT - DETAILS_HEIGHT - top - FRAME;
        float width = Math.min(available, maxHeight * pictureRatio);
        return new Box(left + (available - width) / 2, top, width, width / pictureRatio);
    }

    /** The largest picture that fits. The hidden rows end up outside the window. */
    private Box gameBox() {
        float room = canvas.height() - 2 * gameMargin;
        if (hidesEdges) {
            room *= (float) Ppu.SCREEN_HEIGHT / (Ppu.SCREEN_HEIGHT - 2 * HIDDEN_ROWS);
        }
        float ratio = aspectRatio.fit(canvas.width(), room);
        float height = Math.min(room, (canvas.width() - 2 * gameMargin) / ratio);
        if (wholePixels) {
            height = canvas.wholeMultiple(height, Ppu.SCREEN_HEIGHT);
        }
        float width = height * ratio;
        return new Box((canvas.width() - width) / 2, (canvas.height() - height) / 2, width, height);
    }

    /** The average color of the picture, brightened so that dark games still cast some light. */
    private int lightColor() {
        float strongest = Math.max(light[0], Math.max(light[1], light[2]));
        float gain = strongest < 1 ? 1 : Math.min(2.4f, 200 / strongest);
        int color = 0;
        for (float component : light) {
            color = color << 8 | Math.min(255, Math.round(component * gain));
        }
        return color;
    }

    /** Moves a value towards its target by the same proportion in the same time, whatever the frame rate is. */
    private static float approach(float value, float target, double speed, double seconds) {
        float next = target + (value - target) * (float) Math.exp(-speed * seconds);
        return Math.abs(next - target) < 0.001f ? target : next;
    }

    private static float mix(float from, float to, float share) {
        return from + (to - from) * share;
    }

    private static int mix(int from, int to, float share) {
        int color = 0;
        for (int shift = 16; shift >= 0; shift -= 8) {
            color |= Math.round(mix((float) ((from >> shift) & 0xFF), (to >> shift) & 0xFF, share)) << shift;
        }
        return color;
    }

    private record Box(float x, float y, float w, float h) {
    }

    /** A place in the picture of the console. */
    record Pixel(int x, int y) {
    }
}
