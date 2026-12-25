package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers;

import java.util.Map;

/**
 * Boards of the same maker or kind. Implementations are found through the {@link java.util.ServiceLoader}.
 */
public interface MapperFamily {

    /** @return How to build each board, by its iNES mapper number. */
    Map<Integer, Board> boards();

    /** The constructor that all mappers have. */
    @FunctionalInterface
    interface Board {

        /**
         * @param prgRomSizeBytes     Total size of PRG ROM in bytes.
         * @param chrDataSizeBytes    Total size of CHR ROM in bytes (0 for RAM).
         * @param isVerticalMirroring Initial mirroring type from the header.
         */
        Mapper create(int mapperNumber, int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring);
    }
}
