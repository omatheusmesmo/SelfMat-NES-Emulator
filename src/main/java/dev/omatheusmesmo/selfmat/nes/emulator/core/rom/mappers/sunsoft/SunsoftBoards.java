package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.sunsoft;

import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.MapperFamily;
import com.google.auto.service.AutoService;

import java.util.Map;

/** Boards with the chips of Sunsoft. */
@AutoService(MapperFamily.class)
public final class SunsoftBoards implements MapperFamily {

    @Override
    public Map<Integer, Board> boards() {
        return Map.ofEntries(
                Map.entry(67, Sunsoft3Mapper::new),
                Map.entry(68, Sunsoft4Mapper::new),
                Map.entry(69, Fme7Mapper::new));
    }
}
