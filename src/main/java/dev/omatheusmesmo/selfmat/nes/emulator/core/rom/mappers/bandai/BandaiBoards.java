package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.bandai;

import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.MapperFamily;
import com.google.auto.service.AutoService;

import java.util.Map;

/** Boards with the chips of Bandai. */
@AutoService(MapperFamily.class)
public final class BandaiBoards implements MapperFamily {

    @Override
    public Map<Integer, Board> boards() {
        return Map.of(
                16, FcgMapper::new,
                153, FcgMapper::new,
                159, FcgMapper::new);
    }
}
