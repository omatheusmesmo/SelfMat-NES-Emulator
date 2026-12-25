package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import dev.omatheusmesmo.selfmat.nes.emulator.core.Nes;
import dev.omatheusmesmo.selfmat.nes.emulator.core.cpu.CPU;
import dev.omatheusmesmo.selfmat.nes.emulator.core.debug.Breakpoint;
import dev.omatheusmesmo.selfmat.nes.emulator.core.debug.Debugger;
import dev.omatheusmesmo.selfmat.nes.emulator.core.debug.Disassembler;
import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.Ppu;
import dev.omatheusmesmo.selfmat.nes.emulator.ui.sdl.Canvas;
import dev.omatheusmesmo.selfmat.nes.emulator.ui.sdl.Font;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.function.IntConsumer;

/**
 * The view of the stopped console: its program, its registers and its memory around a small picture. The arrows choose
 * an instruction, and the letters move the game or set breakpoints.
 */
final class DebuggerScreen {

    static final float MARGIN = 40;
    static final float TOP = 84;
    static final float PICTURE_WIDTH = 420;

    private static final int DOWN_KEY = 0x51;
    private static final int UP_KEY = 0x52;
    private static final int PAGE_UP_KEY = 0x4B;
    private static final int PAGE_DOWN_KEY = 0x4E;
    private static final int ENTER_KEY = 0x28;
    private static final int B_KEY = 0x05;
    private static final int F_KEY = 0x09;
    private static final int G_KEY = 0x0A;
    private static final int N_KEY = 0x11;
    private static final int R_KEY = 0x15;
    private static final int S_KEY = 0x16;
    private static final int U_KEY = 0x18;
    private static final int W_KEY = 0x1A;
    private static final int X_KEY = 0x1B;

    private static final float ROW = 22;
    private static final float COLUMN_GAP = 40;
    private static final float CELL = 9.5f;
    private static final float SIDE_WIDTH = 236;
    private static final int LINES_BEFORE = 8;
    private static final int BYTES_PER_ROW = 8;
    private static final int PAGE = 0x40;
    private static final int LAST_ADDRESS = 0xFFFF;
    private static final int PALETTE_ENTRIES = 32;
    private static final int BREAKPOINTS_SHOWN = 6;
    private static final String FLAGS = "CZIDB-VN";
    private static final int HIDDEN_FLAGS = 0b0011_0000;

    private final App app;
    private final Canvas canvas;
    private List<Disassembler.Line> lines = List.of();
    private int cursor;
    private int memoryAddress;
    private String question = "";
    private float alpha;

    DebuggerScreen(App app, Canvas canvas) {
        this.app = app;
        this.canvas = canvas;
    }

    /** Starts at the instruction where the game is. */
    void open() {
        app.session().inspect(this::follow);
    }

    private void follow(Debugger debugger) {
        int programCounter = debugger.nes().cpu().registers().programCounter();
        lines = new Disassembler(debugger.nes().bus()::peek).around(programCounter, LINES_BEFORE, rows());
        cursor = 0;
        while (lines.get(cursor).address() != programCounter) {
            cursor++;
        }
    }

    private int rows() {
        return Math.max(LINES_BEFORE + 1, (int) ((canvas.height() - 2 * TOP) / ROW));
    }

    /** @return Whether the key means something here. */
    boolean key(int scancode) {
        switch (scancode) {
            case S_KEY -> move(Debugger::step);
            case N_KEY -> move(Debugger::stepOver);
            case U_KEY -> move(Debugger::stepOut);
            case F_KEY -> move(Debugger::runFrame);
            case ENTER_KEY -> app.execute(Command.MENU);
            case UP_KEY -> cursor = Math.max(0, cursor - 1);
            case DOWN_KEY -> cursor = Math.min(lines.size() - 1, cursor + 1);
            case PAGE_UP_KEY -> memoryAddress = memoryAddress - PAGE & LAST_ADDRESS;
            case PAGE_DOWN_KEY -> memoryAddress = memoryAddress + PAGE & LAST_ADDRESS;
            case B_KEY -> toggle(Breakpoint.Kind.EXECUTE, lines.get(cursor).address());
            case R_KEY -> ask("Stop when this address is read: ", address -> toggle(Breakpoint.Kind.READ, address));
            case W_KEY -> ask("Stop when this address is written: ", address -> toggle(Breakpoint.Kind.WRITE, address));
            case G_KEY -> ask("Show the memory at: ", address -> memoryAddress = address & -BYTES_PER_ROW);
            case X_KEY -> app.session().inspect(debugger -> debugger.breakpoints().clear());
            default -> {
                return false;
            }
        }
        return true;
    }

    private interface Move {
        void apply(Debugger debugger);
    }

    private void move(Move move) {
        app.session().debug(debugger -> {
            move.apply(debugger);
            follow(debugger);
        });
    }

    private void toggle(Breakpoint.Kind kind, int address) {
        app.session().inspect(debugger -> debugger.toggle(new Breakpoint(kind, address)));
    }

    private void ask(String text, IntConsumer answer) {
        question = text;
        app.askText(typed -> {
            OptionalInt address = parseAddress(typed);
            address.ifPresentOrElse(answer, () -> app.announce("Write an address from 0 to FFFF"));
            return address.isPresent();
        });
    }

    static OptionalInt parseAddress(String text) {
        String digits = text.strip().replaceFirst("^(\\$|0x)", "");
        return digits.matches("[0-9a-fA-F]{1,4}") ? OptionalInt.of(Integer.parseInt(digits, 16)) : OptionalInt.empty();
    }

    void draw(GameSession session, float share) {
        alpha = share;
        session.inspect(debugger -> {
            Nes nes = debugger.nes();
            float programX = MARGIN + PICTURE_WIDTH + COLUMN_GAP;
            float sideX = canvas.width() - MARGIN - SIDE_WIDTH;
            canvas.text(Font.LABEL, "DEBUGGER", MARGIN, 32, Theme.MINT, alpha);
            canvas.text(Font.LABEL, reason(debugger), MARGIN + 110, 32, Theme.SOFT, alpha);
            drawMemory(nes);
            drawProgram(debugger, programX, sideX - COLUMN_GAP - programX);
            float y = drawProcessor(nes.cpu().registers(), sideX, TOP);
            y = drawPicture(nes.ppu(), sideX, y + ROW);
            y = drawPalette(nes.ppu(), sideX, y + ROW);
            drawBreakpoints(debugger, sideX, y + ROW);
        });
        drawFooter();
    }

    private static String reason(Debugger debugger) {
        return debugger.reached().map(breakpoint -> switch (breakpoint.kind()) {
            case EXECUTE -> "Stopped at " + address(breakpoint.address());
            case READ -> "About to read " + address(breakpoint.address());
            case WRITE -> "About to write " + address(breakpoint.address());
        }).orElse("");
    }

    private static String address(int address) {
        return "$" + Disassembler.hex(address, 4);
    }

    /** Writes each letter in a cell of the same width, so that columns are straight in any font. */
    private void code(String text, float x, float y, int color) {
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) != ' ') {
                String letter = text.substring(i, i + 1);
                canvas.text(Font.LABEL, letter, x + i * CELL + (CELL - canvas.textWidth(Font.LABEL, letter)) / 2, y, color, alpha);
            }
        }
    }

    private void drawProgram(Debugger debugger, float x, float width) {
        int programCounter = debugger.nes().cpu().registers().programCounter();
        for (int i = 0; i < lines.size(); i++) {
            Disassembler.Line line = lines.get(i);
            float y = TOP + i * ROW;
            boolean next = line.address() == programCounter;
            if (next) {
                canvas.rounded(x, y - 2, width, ROW, 6, Theme.CORAL, alpha);
            } else if (i == cursor) {
                canvas.rounded(x, y - 2, width, ROW, 6, Theme.LINE, alpha);
            }
            if (i == cursor) {
                canvas.rounded(x - 10, y + 1, 4, ROW - 6, 2, Theme.CREAM, alpha);
            }
            if (debugger.breakpoints().contains(new Breakpoint(Breakpoint.Kind.EXECUTE, line.address()))) {
                canvas.rounded(x + 7, y + 4, 10, 10, 5, next ? Theme.GROUND : Theme.CORAL, alpha);
            }
            code(Disassembler.hex(line.address(), 4), x + 24, y, next ? Theme.GROUND : Theme.DIM);
            code(line.bytes(), x + 24 + 6 * CELL, y, next ? Theme.GROUND : Theme.DIM);
            code(line.text() + (next ? target(debugger) : ""), x + 24 + 16 * CELL, y, next ? Theme.GROUND : Theme.TEXT);
        }
    }

    /** What the next instruction finds in memory, when the address is not the one written in it. */
    private static String target(Debugger debugger) {
        OptionalInt target = debugger.target();
        if (target.isEmpty()) {
            return "";
        }
        int value = debugger.nes().bus().peek(target.getAsInt());
        return value < 0 ? "" : "  = " + Disassembler.hex(value, 2);
    }

    private float drawProcessor(CPU.Registers registers, float x, float y) {
        heading("CPU", x, y);
        code("A  " + Disassembler.hex(registers.accumulator(), 2) + "   PC " + Disassembler.hex(registers.programCounter(), 4),
                x, y + ROW, Theme.TEXT);
        code("X  " + Disassembler.hex(registers.x(), 2) + "   SP " + Disassembler.hex(registers.stackPointer(), 2),
                x, y + 2 * ROW, Theme.TEXT);
        code("Y  " + Disassembler.hex(registers.y(), 2), x, y + 3 * ROW, Theme.TEXT);
        for (int bit = 7, column = 0; bit >= 0; bit--) {
            if ((HIDDEN_FLAGS >> bit & 1) == 0) {
                boolean set = (registers.status() >> bit & 1) != 0;
                code(FLAGS.substring(bit, bit + 1), x + (8 + column * 2) * CELL, y + 3 * ROW, set ? Theme.CREAM : Theme.LINE);
                column++;
            }
        }
        return y + 4 * ROW;
    }

    private float drawPicture(Ppu ppu, float x, float y) {
        Ppu.Registers registers = ppu.registers();
        heading("PPU", x, y);
        code("Line " + ppu.scanline() + "  dot " + ppu.dot(), x, y + ROW, Theme.TEXT);
        code("Ctrl " + Disassembler.hex(registers.control(), 2) + "  mask " + Disassembler.hex(registers.mask(), 2), x, y + 2 * ROW, Theme.TEXT);
        code("Stat " + Disassembler.hex(registers.status(), 2) + "  vram " + Disassembler.hex(registers.vramAddress() & 0x3FFF, 4),
                x, y + 3 * ROW, Theme.TEXT);
        return y + 4 * ROW;
    }

    private float drawPalette(Ppu ppu, float x, float y) {
        heading("PALETTES", x, y);
        float size = 13;
        for (int entry = 0; entry < PALETTE_ENTRIES; entry++) {
            int column = entry % 16;
            canvas.rectangle(x + column * size + column / 4 * 6f, y + ROW + entry / 16 * (size + 3), size - 1, size, ppu.paletteColor(entry), alpha);
        }
        return y + ROW + 2 * (size + 3);
    }

    private void drawBreakpoints(Debugger debugger, float x, float y) {
        heading("BREAKPOINTS", x, y);
        List<Breakpoint> breakpoints = new ArrayList<>(debugger.breakpoints());
        if (breakpoints.isEmpty()) {
            canvas.text(Font.LABEL, "None", x, y + ROW, Theme.DIM, alpha);
        }
        int shown = Math.min(breakpoints.size(), BREAKPOINTS_SHOWN);
        for (int i = 0; i < shown; i++) {
            Breakpoint breakpoint = breakpoints.get(breakpoints.size() - shown + i);
            String kind = switch (breakpoint.kind()) {
                case EXECUTE -> "run";
                case READ -> "read";
                case WRITE -> "write";
            };
            code(address(breakpoint.address()) + "  " + kind, x, y + (i + 1) * ROW, Theme.TEXT);
        }
    }

    private void drawMemory(Nes nes) {
        float y = canvas.height() - TOP - 11 * ROW;
        heading("MEMORY", MARGIN, y);
        for (int row = 0; (row + 2) * ROW < 11 * ROW; row++) {
            int start = memoryAddress + row * BYTES_PER_ROW & LAST_ADDRESS;
            float rowY = y + (row + 1) * ROW;
            code(Disassembler.hex(start, 4), MARGIN, rowY, Theme.DIM);
            for (int i = 0; i < BYTES_PER_ROW; i++) {
                int value = nes.bus().peek(start + i & LAST_ADDRESS);
                float x = MARGIN + (6 + 3 * i) * CELL;
                code(value < 0 ? "--" : Disassembler.hex(value, 2), x, rowY, value > 0 ? Theme.TEXT : Theme.DIM);
                boolean printable = value > ' ' && value <= '~';
                code(printable ? String.valueOf((char) value) : ".", MARGIN + (31 + i) * CELL, rowY, printable ? Theme.CREAM : Theme.LINE);
            }
        }
    }

    private void heading(String text, float x, float y) {
        canvas.text(Font.LABEL, text, x, y, Theme.VIOLET, alpha);
    }

    private void drawFooter() {
        float y = canvas.height() - 44;
        if (app.isAskingText()) {
            canvas.text(Font.BODY, question + app.typed() + "_", MARGIN, y, Theme.CREAM, alpha);
            return;
        }
        String[] hints = {"S", "step", "N", "over", "U", "out", "F", "frame", "Enter", "go on", "B", "break here", "R / W",
                "break on read / write", "X", "clear", "G", "memory at",
                "PgUp / PgDn", "scroll it"};
        float x = MARGIN;
        for (int i = 0; i < hints.length; i += 2) {
            x = canvas.text(Font.LABEL, hints[i], x, y, Theme.TEXT, alpha) + 7;
            x = canvas.text(Font.LABEL, hints[i + 1], x, y, Theme.DIM, alpha) + 22;
        }
    }
}
