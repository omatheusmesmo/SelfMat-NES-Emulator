package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.jaleco;

import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.MapperFamily;
import com.google.auto.service.AutoService;

import java.util.Map;

/** Boards with the chips of Jaleco. */
@AutoService(MapperFamily.class)
public final class JalecoBoards implements MapperFamily {

    @Override
    public Map<Integer, Board> boards() {
        return Map.of(
                18, Ss88006Mapper::new);
    }
}
