package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.discrete;

import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.Mapper;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.MapperFamily;
import com.google.auto.service.AutoService;

import java.util.Map;

/** Boards made of standard logic chips. */
@AutoService(MapperFamily.class)
public final class DiscreteBoards implements MapperFamily {

    @Override
    public Map<Integer, Board> boards() {
        return Map.ofEntries(
                Map.entry(2, UxRomMapper::new),
                Map.entry(3, CnRomMapper::new),
                Map.entry(7, AxRomMapper::new),
                Map.entry(11, ColorDreamsMapper::new),
                Map.entry(34, DiscreteBoards::bnRom),
                Map.entry(66, GxRomMapper::new),
                Map.entry(71, CamericaMapper::new));
    }

    /** The other board with this number has CHR ROM and different registers. */
    private static Mapper bnRom(int mapperNumber, int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring) {
        if (chrDataSizeBytes > 0) {
            throw new UnsupportedOperationException("The NINA-001 board of mapper 34 is not supported");
        }
        return new BnRomMapper(mapperNumber, prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring);
    }
}
