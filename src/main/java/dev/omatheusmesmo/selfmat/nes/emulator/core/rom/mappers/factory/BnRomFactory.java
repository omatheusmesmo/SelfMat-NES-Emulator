package dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.factory;

import com.google.auto.service.AutoService;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.Mapper;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.discrete.BnRomMapper;

@AutoService(MapperFactory.class)
public class BnRomFactory implements MapperFactory {

    private static final int SUPPORTED_MAPPER_NUMBER = 34;

    @Override
    public int getSupportedMapperNumber() {
        return SUPPORTED_MAPPER_NUMBER;
    }

    @Override
    public Mapper create(int prgRomSizeBytes, int chrDataSizeBytes, boolean isVerticalMirroring) {
        if (chrDataSizeBytes > 0) {
            throw new UnsupportedOperationException("The NINA-001 variant of mapper 34 is not supported.");
        }
        return new BnRomMapper(getSupportedMapperNumber(), prgRomSizeBytes, chrDataSizeBytes, isVerticalMirroring);
    }
}
