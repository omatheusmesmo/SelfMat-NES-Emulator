package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.factory;

import com.google.auto.service.AutoService;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.discrete.CamericaMapper;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.Mapper;

@AutoService(MapperFactory.class)
public class CamericaFactory implements MapperFactory {

    private static final int SUPPORTED_MAPPER_NUMBER = 71;

    @Override
    public int getSupportedMapperNumber() {
        return SUPPORTED_MAPPER_NUMBER;
    }

    @Override
    public Mapper create(int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring) {
        return new CamericaMapper(getSupportedMapperNumber(), prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring);
    }
}
