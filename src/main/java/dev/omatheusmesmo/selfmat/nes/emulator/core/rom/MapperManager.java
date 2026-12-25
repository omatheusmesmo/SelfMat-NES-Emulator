package dev.omatheusmesmo.selfmat.nes.emulator.core.rom;

import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.Mapper;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.MapperFamily;

import java.util.HashMap;
import java.util.Map;
import java.util.ServiceLoader;

/**
 * Finds the board of each iNES mapper number among all the {@link MapperFamily families}.
 */
public final class MapperManager {

    private static final Map<Integer, MapperFamily.Board> BOARDS = findBoards();

    private MapperManager() {
    }

    private static Map<Integer, MapperFamily.Board> findBoards() {
        Map<Integer, MapperFamily.Board> found = new HashMap<>();
        for (MapperFamily family : ServiceLoader.load(MapperFamily.class)) {
            family.boards().forEach((number, board) -> {
                if (found.put(number, board) != null) {
                    throw new IllegalStateException("Two boards use the mapper number " + number);
                }
            });
        }
        return Map.copyOf(found);
    }

    /**
     * @return Whether cartridges with this iNES mapper number can be loaded.
     */
    public static boolean isSupported(int mapperNumber) {
        return BOARDS.containsKey(mapperNumber);
    }

    /**
     * Creates the board of a cartridge, still without its ROM.
     *
     * @param mapperNumber        The iNES mapper number from the ROM header.
     * @param prgRomSizeBytes     Total size of PRG ROM in bytes.
     * @param chrDataSizeBytes    Total size of CHR ROM in bytes (0 for RAM).
     * @param isVerticalMirroring Initial mirroring type from the header.
     * @throws UnsupportedOperationException If no family has this mapper number.
     */
    public static Mapper createMapper(int mapperNumber, int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring) {
        MapperFamily.Board board = BOARDS.get(mapperNumber);
        if (board == null) {
            throw new UnsupportedOperationException("Mapper " + mapperNumber + " is not supported");
        }
        return board.create(mapperNumber, prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring);
    }
}
