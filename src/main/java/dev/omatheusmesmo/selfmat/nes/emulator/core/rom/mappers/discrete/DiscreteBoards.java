package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.discrete;

import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.MirroringMode;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.Mapper;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.MapperFamily;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.discrete.LatchBoard.Place;
import com.google.auto.service.AutoService;

import java.util.HashMap;
import java.util.Map;

/** Boards made of standard logic chips. */
@AutoService(MapperFamily.class)
public final class DiscreteBoards implements MapperFamily {

    private static final int LAST_BANK = -1;
    private static final MirroringMode[] TAM_S1_MIRRORING = {
            MirroringMode.SINGLE_SCREEN_LOWER, MirroringMode.HORIZONTAL, MirroringMode.VERTICAL, MirroringMode.SINGLE_SCREEN_UPPER
    };

    @Override
    public Map<Integer, Board> boards() {
        Map<Integer, Board> boards = new HashMap<>(chipBoards());
        boards.putAll(latchBoards());
        return boards;
    }

    private static Map<Integer, Board> chipBoards() {
        return Map.ofEntries(
                Map.entry(2, UxRomMapper::new),
                Map.entry(3, CnRomMapper::new),
                Map.entry(7, AxRomMapper::new),
                Map.entry(11, ColorDreamsMapper::new),
                Map.entry(28, Action53Mapper::new),
                Map.entry(30, Unrom512Mapper::new),
                Map.entry(34, DiscreteBoards::mapper34),
                Map.entry(66, GxRomMapper::new),
                Map.entry(71, CamericaMapper::new),
                Map.entry(72, JalecoSwitchMapper::new),
                Map.entry(78, HolyDiverMapper::new),
                Map.entry(92, JalecoSwitchMapper::new),
                Map.entry(185, ProtectedCnRomMapper::new),
                Map.entry(232, QuattroMapper::new));
    }

    private static Map<Integer, Board> latchBoards() {
        return Map.ofEntries(
                Map.entry(38, LatchBoard.of(Place.RAM, (board, value) -> {
                    board.prg32k(value & 0b11);
                    board.chr8k(value >> 2 & 0b11);
                })),
                Map.entry(70, LatchBoard.of(Place.ROM, (board, value) -> {
                    board.lowerPrg(value >> 4);
                    board.chr8k(value & 0x0F);
                })),
                Map.entry(79, LatchBoard.of(Place.EXPANSION, (board, value) -> {
                    board.prg32k(value >> 3 & 1);
                    board.chr8k(value & 0b111);
                })),
                Map.entry(86, LatchBoard.of(Place.LOWER_RAM, (board, value) -> {
                    board.prg32k(value >> 4 & 0b11);
                    board.chr8k(value >> 4 & 0b100 | value & 0b11);
                })),
                Map.entry(87, LatchBoard.of(Place.RAM, (board, value) -> board.chr8k(value << 1 & 0b10 | value >> 1 & 1))),
                Map.entry(89, LatchBoard.of(Place.ROM, (board, value) -> {
                    board.lowerPrg(value >> 4 & 0b111);
                    board.chr8k(value >> 4 & 0b1000 | value & 0b111);
                    board.singleScreen((value & 0x08) != 0);
                })),
                Map.entry(93, LatchBoard.of(Place.ROM, (board, value) -> board.lowerPrg(value >> 4 & 0b111))),
                Map.entry(94, LatchBoard.of(Place.ROM, (board, value) -> board.lowerPrg(value >> 2 & 0b111))),
                Map.entry(97, LatchBoard.of(Place.ROM, (board, value) -> {
                    board.lowerPrg(LAST_BANK);
                    board.upperPrg(value & 0x0F);
                    board.mirroring(TAM_S1_MIRRORING[value >> 6]);
                })),
                Map.entry(101, LatchBoard.of(Place.RAM, (board, value) -> board.chr8k(value & 0b11))),
                Map.entry(113, LatchBoard.of(Place.EXPANSION, (board, value) -> {
                    board.prg32k(value >> 3 & 0b111);
                    board.chr8k(value >> 3 & 0b1000 | value & 0b111);
                    board.mirroring((value & 0x80) != 0 ? MirroringMode.VERTICAL : MirroringMode.HORIZONTAL);
                })),
                Map.entry(140, LatchBoard.of(Place.RAM, (board, value) -> {
                    board.prg32k(value >> 4 & 0b11);
                    board.chr8k(value & 0x0F);
                })),
                Map.entry(146, LatchBoard.of(Place.EXPANSION, (board, value) -> {
                    board.prg32k(value >> 3 & 1);
                    board.chr8k(value & 0b111);
                })),
                Map.entry(152, LatchBoard.of(Place.ROM, (board, value) -> {
                    board.lowerPrg(value >> 4 & 0b111);
                    board.chr8k(value & 0x0F);
                    board.singleScreen((value & 0x80) != 0);
                })),
                Map.entry(180, LatchBoard.of(Place.ROM, (board, value) -> {
                    board.lowerPrg(0);
                    board.upperPrg(value & 0b111);
                })),
                Map.entry(184, LatchBoard.of(Place.RAM, (board, value) -> {
                    board.lowerChr(value & 0b111);
                    board.upperChr(0b100 | value >> 4 & 0b11);
                })));
    }

    /** Two different boards share this number. Only one of them has pattern ROM. */
    private static Mapper mapper34(int mapperNumber, int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring) {
        return chrDataSizeBytes > 0
                ? new Nina001Mapper(mapperNumber, prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring)
                : new BnRomMapper(mapperNumber, prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring);
    }
}
