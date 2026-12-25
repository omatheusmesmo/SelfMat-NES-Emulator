package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.taito;

import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.MapperFamily;
import com.google.auto.service.AutoService;

import java.util.Map;

/** Boards with the chips of Taito. */
@AutoService(MapperFamily.class)
public final class TaitoBoards implements MapperFamily {

    @Override
    public Map<Integer, Board> boards() {
        return Map.of(
                33, Tc0190Mapper::new,
                48, Tc0690Mapper::new,
                80, X1005Mapper::new,
                82, X1017Mapper::new,
                207, X1005Mapper::new);
    }
}
