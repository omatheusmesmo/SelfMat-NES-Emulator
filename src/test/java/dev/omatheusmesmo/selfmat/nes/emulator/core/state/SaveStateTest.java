package dev.omatheusmesmo.selfmat.nes.emulator.core.state;

import dev.omatheusmesmo.selfmat.nes.emulator.core.Nes;
import dev.omatheusmesmo.selfmat.nes.emulator.core.disk.DiskImage;
import dev.omatheusmesmo.selfmat.nes.emulator.core.disk.RamAdapter;
import dev.omatheusmesmo.selfmat.nes.emulator.core.input.Button;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.InesImage;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.MapperManager;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.RomLoader;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SaveStateTest {

    private static final String OWN_PACKAGE = "dev.omatheusmesmo.selfmat";
    private static final int CHR_RAM = 0;
    private static final int CHR_ROM = 4;

    /** Outputs that the next frame replaces, inputs from outside, contents of the ROM, and tables that consoles share. */
    private static final Set<String> NOT_STATE = Set.of(
            "Ppu.frameBuffer", "SampleBuffer.samples", "SampleBuffer.count",
            "SampleBuffer.differences", "SampleBuffer.differenceSum", "SampleBuffer.differenceInput",
            "SampleBuffer.differenceOutput", "Apu.mutedChannels", "Controller.pressed",
            "Controller.turbo", "Controller.turboDown", "Mapper.prgRomData", "Mapper.submapper", "Unrom512Mapper.choosesNametable",
            "Zapper.aim", "Namco163Audio.scale", "DiskDrive.original",
            "NoiseChannel.periods", "DmcChannel.periods");

    @TempDir
    Path directory;

    @Test
    @DisplayName("with every mapper, each field of the console is saved and loaded")
    void coversEveryField() throws IOException {
        for (int mapper = 0; mapper < 256; mapper++) {
            if (MapperManager.isSupported(mapper)) {
                int number = mapper;
                checkEveryField("mapper " + mapper, () -> console(number, CHR_RAM), CHR_RAM);
                checkEveryField("mapper " + mapper, () -> console(number, CHR_ROM), CHR_ROM);
            }
        }
    }

    @Test
    @DisplayName("with the Disk System, each field of the console is saved and loaded")
    void coversDiskSystem() throws IOException {
        Files.write(directory.resolve("disksys.rom"), new byte[RamAdapter.BIOS_BYTES]);
        byte[] disk = Arrays.copyOf("\u0001*NINTENDO-HVC*".getBytes(StandardCharsets.ISO_8859_1), DiskImage.SIDE_BYTES);
        Path game = Files.write(directory.resolve("game.fds"), disk);

        checkEveryField("Disk System", () -> new Nes(new RomLoader().loadRom(game.toString())), CHR_RAM);
    }

    @Test
    @DisplayName("a game continues from its saved point exactly as it did the first time")
    void continuesIdentically() throws Exception {
        Nes nes = nestest();
        run(nes, 20);
        byte[] state = nes.saveState();
        nes.controller1().setPressed(Button.START.mask());
        run(nes, 60);
        int[] picture = nes.ppu().frameBuffer().clone();
        byte[] later = nes.saveState();

        Nes other = nestest();
        run(other, 7);
        other.loadState(state);
        other.controller1().setPressed(Button.START.mask());
        run(other, 60);

        assertArrayEquals(picture, other.ppu().frameBuffer());
        assertArrayEquals(later, other.saveState());
    }

    @Test
    @DisplayName("a state that does not fit is refused and the running game is not disturbed")
    void refusesForeignState() throws Exception {
        Nes nes = nestest();
        run(nes, 20);
        byte[] state = nes.saveState();
        byte[] foreign = console(5, CHR_ROM).saveState();

        assertThrows(IllegalArgumentException.class, () -> nes.loadState(foreign));
        assertThrows(IllegalArgumentException.class, () -> nes.loadState(new byte[0]));
        assertThrows(IllegalArgumentException.class, () -> nes.loadState(Arrays.copyOf(state, state.length - 1)));

        assertArrayEquals(state, nes.saveState());
    }

    /**
     * Fills every field with noise, so a field that was forgotten shows up even if no game would have changed it.
     */
    private static void checkEveryField(String name, ConsoleSource source, int chrUnits) throws IOException {
        Nes original = source.create();
        Set<String> filled = new TreeSet<>();
        Random random = new Random(name.hashCode());
        visit(original, seen(), (owner, field) -> {
            fill(owner, field, random);
            filled.add(nameOf(field));
        }, chrUnits);
        Nes copy = source.create();

        copy.loadState(original.saveState());

        assertTrue(filled.size() > 100, "Only found " + filled);
        assertEquals(describe(original, chrUnits), describe(copy, chrUnits), name);
    }

    private static String describe(Nes nes, int chrUnits) throws IOException {
        StringBuilder text = new StringBuilder();
        visit(nes, seen(), (owner, field) -> {
            Object value = field.get(owner);
            text.append(nameOf(field)).append('=').append(value.getClass().isArray()
                    ? Arrays.deepHashCode(new Object[] {value}) : value).append('\n');
        }, chrUnits);
        return text.toString();
    }

    /**
     * Shows every mutable field of the console and its parts to the visitor.
     */
    private static void visit(Object owner, Set<Object> seen, FieldVisitor visitor, int chrUnits) throws IOException {
        if (!seen.add(owner)) {
            return;
        }
        for (Class<?> type = owner.getClass(); type != null && type.getName().startsWith(OWN_PACKAGE); type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                boolean isRom = chrUnits == CHR_ROM && nameOf(field).equals("Mapper.chrData");
                if (Modifier.isStatic(field.getModifiers()) || NOT_STATE.contains(nameOf(field)) || isRom) {
                    continue;
                }
                try {
                    field.setAccessible(true);
                    Object value = field.get(owner);
                    if (value == null) {
                        continue;
                    }
                    boolean isValue = field.getType().isPrimitive() || value instanceof Enum;
                    if (value instanceof Object[] parts && parts.length > 0 && parts[0] != null
                            && parts[0].getClass().getName().startsWith(OWN_PACKAGE) && !(parts[0] instanceof Enum)) {
                        for (Object part : parts) {
                            visit(part, seen, visitor, chrUnits);
                        }
                    } else if (value.getClass().isArray() || isValue && !Modifier.isFinal(field.getModifiers())) {
                        visitor.visit(owner, field);
                    } else if (!isValue && value.getClass().getName().startsWith(OWN_PACKAGE) && !value.getClass().isRecord()
                            && !value.getClass().isSynthetic()) {
                        visit(value, seen, visitor, chrUnits);
                    }
                } catch (IllegalAccessException e) {
                    throw new IllegalStateException(e);
                }
            }
        }
    }

    private static void fill(Object owner, Field field, Random random) throws IllegalAccessException {
        Object value = field.get(owner);
        if (value.getClass().isArray()) {
            fillArray(value, random);
        } else {
            field.set(owner, noise(field.getType(), random));
        }
    }

    private static void fillArray(Object array, Random random) {
        Class<?> type = array.getClass().getComponentType();
        for (int i = 0; i < Array.getLength(array); i++) {
            if (type.isArray()) {
                fillArray(Array.get(array, i), random);
            } else {
                Array.set(array, i, noise(type, random));
            }
        }
    }

    private static Object noise(Class<?> type, Random random) {
        if (type.isEnum()) {
            Object[] constants = type.getEnumConstants();
            return constants[random.nextInt(constants.length)];
        }
        return switch (type.getName()) {
            case "int" -> random.nextInt();
            case "long" -> random.nextLong();
            case "double" -> random.nextDouble();
            case "boolean" -> random.nextBoolean();
            case "byte" -> (byte) random.nextInt();
            default -> throw new IllegalArgumentException("No noise for " + type);
        };
    }

    private static String nameOf(Field field) {
        return field.getDeclaringClass().getSimpleName() + "." + field.getName();
    }

    private static Set<Object> seen() {
        return Collections.newSetFromMap(new IdentityHashMap<>());
    }

    private Nes console(int mapper, int chrUnits) throws IOException {
        return new Nes(InesImage.load(directory, 8, chrUnits, (mapper & 0x0F) << 4, mapper & 0xF0));
    }

    private static Nes nestest() throws Exception {
        String rom = Paths.get(SaveStateTest.class.getResource("/nestest/nestest.nes").toURI()).toString();
        return new Nes(new RomLoader().loadRom(rom));
    }

    private static void run(Nes nes, int frames) {
        for (int i = 0; i < frames; i++) {
            nes.runFrame();
        }
    }

    private interface ConsoleSource {
        Nes create() throws IOException;
    }

    private interface FieldVisitor {
        void visit(Object owner, Field field) throws IllegalAccessException;
    }
}
