package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.irem;

import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.MapperFamily;
import com.google.auto.service.AutoService;

import java.util.Map;

/** Boards with the chips of Irem. */
@AutoService(MapperFamily.class)
public final class IremBoards implements MapperFamily {

    @Override
    public Map<Integer, Board> boards() {
        return Map.of(
                32, G101Mapper::new,
                65, H3001Mapper::new);
    }
}
