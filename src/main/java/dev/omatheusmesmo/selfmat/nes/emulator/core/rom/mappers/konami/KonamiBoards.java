package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.konami;

import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.MapperFamily;
import com.google.auto.service.AutoService;

import java.util.Map;

/** Boards with the VRC chips of Konami. */
@AutoService(MapperFamily.class)
public final class KonamiBoards implements MapperFamily {

    @Override
    public Map<Integer, Board> boards() {
        return Map.ofEntries(
                Map.entry(21, Vrc4Mapper::new),
                Map.entry(22, Vrc4Mapper::new),
                Map.entry(23, Vrc4Mapper::new),
                Map.entry(24, Vrc6Mapper::new),
                Map.entry(25, Vrc4Mapper::new),
                Map.entry(26, Vrc6Mapper::new),
                Map.entry(73, Vrc3Mapper::new),
                Map.entry(75, Vrc1Mapper::new),
                Map.entry(85, Vrc7Mapper::new));
    }
}
