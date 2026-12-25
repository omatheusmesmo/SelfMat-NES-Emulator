package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.namco;

import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.MapperFamily;
import com.google.auto.service.AutoService;

import java.util.Map;

/** Boards with the chips of Namco. The simplest one, mapper 206, is with the ones of Nintendo. */
@AutoService(MapperFamily.class)
public final class NamcoBoards implements MapperFamily {

    @Override
    public Map<Integer, Board> boards() {
        return Map.of(
                19, Namco163Mapper::new,
                76, LargeWindowMapper::new,
                88, SplitPatternsMapper::new,
                95, PatternNametablesMapper::new,
                154, SplitPatternsMapper::new,
                210, Namco175Mapper::new);
    }
}
