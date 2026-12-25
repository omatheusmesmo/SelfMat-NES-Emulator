package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.factory;

import com.google.auto.service.AutoService;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.Mapper;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.nintendo.Mmc5Mapper;

@AutoService(MapperFactory.class)
public class Mmc5Factory implements MapperFactory {

    private static final int SUPPORTED_MAPPER_NUMBER = 5;

    @Override
    public int getSupportedMapperNumber() {
        return SUPPORTED_MAPPER_NUMBER;
    }

    @Override
    public Mapper create(int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring) {
        return new Mmc5Mapper(getSupportedMapperNumber(), prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring);
    }
}
