package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.tengen;

import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.MapperFamily;
import com.google.auto.service.AutoService;

import java.util.Map;

/** Boards with the chips of Tengen. */
@AutoService(MapperFamily.class)
public final class TengenBoards implements MapperFamily {

    @Override
    public Map<Integer, Board> boards() {
        return Map.of(
                64, Rambo1Mapper::new);
    }
}
