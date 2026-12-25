package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.nintendo;

import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.MMC1Mapper;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.MMC3Mapper;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.MapperFamily;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.NRomMapper;
import com.google.auto.service.AutoService;

import java.util.Map;

/** Boards with the chips that Nintendo made. */
@AutoService(MapperFamily.class)
public final class NintendoBoards implements MapperFamily {

    @Override
    public Map<Integer, Board> boards() {
        return Map.ofEntries(
                Map.entry(0, NRomMapper::new),
                Map.entry(1, MMC1Mapper::new),
                Map.entry(4, MMC3Mapper::new),
                Map.entry(5, Mmc5Mapper::new),
                Map.entry(9, Mmc2Mapper::new),
                Map.entry(10, Mmc4Mapper::new),
                Map.entry(118, TxSRomMapper::new),
                Map.entry(119, TqRomMapper::new),
                Map.entry(206, DxRomMapper::new));
    }
}
