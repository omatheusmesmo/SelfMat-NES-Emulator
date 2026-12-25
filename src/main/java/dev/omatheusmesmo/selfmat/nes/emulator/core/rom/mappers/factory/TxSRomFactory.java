package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.factory;

import com.google.auto.service.AutoService;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.Mapper;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.nintendo.TxSRomMapper;

@AutoService(MapperFactory.class)
public class TxSRomFactory implements MapperFactory {

    private static final int SUPPORTED_MAPPER_NUMBER = 118;

    @Override
    public int getSupportedMapperNumber() {
        return SUPPORTED_MAPPER_NUMBER;
    }

    @Override
    public Mapper create(int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring) {
        return new TxSRomMapper(getSupportedMapperNumber(), prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring);
    }
}
