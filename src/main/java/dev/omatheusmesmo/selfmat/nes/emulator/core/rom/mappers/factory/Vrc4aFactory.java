package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.factory;

import com.google.auto.service.AutoService;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.konami.Vrc4Mapper;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.Mapper;

@AutoService(MapperFactory.class)
public class Vrc4aFactory implements MapperFactory {

    private static final int SUPPORTED_MAPPER_NUMBER = 21;

    @Override
    public int getSupportedMapperNumber() {
        return SUPPORTED_MAPPER_NUMBER;
    }

    @Override
    public Mapper create(int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring) {
        return new Vrc4Mapper(getSupportedMapperNumber(), prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring);
    }
}
