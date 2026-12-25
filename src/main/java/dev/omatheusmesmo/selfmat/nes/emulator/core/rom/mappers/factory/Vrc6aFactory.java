package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.factory;

import com.google.auto.service.AutoService;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.konami.Vrc6Mapper;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.Mapper;

@AutoService(MapperFactory.class)
public class Vrc6aFactory implements MapperFactory {

    private static final int SUPPORTED_MAPPER_NUMBER = 24;

    @Override
    public int getSupportedMapperNumber() {
        return SUPPORTED_MAPPER_NUMBER;
    }

    @Override
    public Mapper create(int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring) {
        return new Vrc6Mapper(getSupportedMapperNumber(), prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring);
    }
}
