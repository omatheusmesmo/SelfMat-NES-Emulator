package dev.omatheusmesmo.selfmat.nes.emulator.core.rom;

import dev.omatheusmesmo.selfmat.nes.emulator.core.disk.DiskImage;
import dev.omatheusmesmo.selfmat.nes.emulator.core.disk.RamAdapter;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.Mapper;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * RomLoader is responsible for loading a NES ROM file (.nes) from the filesystem,
 * parsing its header, extracting PRG and CHR ROM data, and creating a Cartridge object.
 */
public class RomLoader {

    private static final String DISK_BIOS = "disksys.rom";
    /** What a cartridge like the RAM adapter would say of itself. */
    private static final NESFileHeader DISK_HEADER = new NESFileHeader(List.of(
            (byte) 'N', (byte) 'E', (byte) 'S', (byte) 0x1A, (byte) 0, (byte) 0, (byte) 0x42, (byte) 0x10,
            (byte) 0, (byte) 0, (byte) 0, (byte) 0, (byte) 0, (byte) 0, (byte) 0, (byte) 0));

    private final Path biosFolder;

    public RomLoader() {
        this(null);
    }

    /** @param biosFolder Where to look for the BIOS of the Disk System when it is not next to the game, or null. */
    public RomLoader(Path biosFolder) {
        this.biosFolder = biosFolder;
    }

    /**
     * Loads a NES ROM from the specified file path.
     *
     * @param filePath The path to the .nes or .fds file, or to a zip archive with one.
     * @return A fully loaded ICartridge object.
     * @throws IOException If there's an error reading the file.
     * @throws IllegalArgumentException If the NES file header is invalid or data is incomplete.
     */
    public ICartridge loadRom(String filePath) throws IOException {
        try (InputStream fis = RomFile.open(Path.of(filePath))) {
            // Read header (first 16 bytes)
            byte[] start = fis.readNBytes(DiskImage.SIGNATURE_BYTES);
            if (DiskImage.matches(start)) {
                return insertDisk(DiskImage.read(start, fis), Path.of(filePath));
            }
            if (start.length < DiskImage.SIGNATURE_BYTES) {
                throw new IOException("Unexpected end of file while reading header.");
            }
            List<Byte> header = new ArrayList<>();
            for (byte value : start) {
                header.add(value);
            }

            NESFileHeader NESFileHeader = new NESFileHeader(header);
            if (!NESFileHeader.isValid()) {
                throw new IllegalArgumentException("Invalid NES file header.");
            }

            // Read Trainer (if present, 512 bytes)
            byte[] trainerData = null;
            if (NESFileHeader.hasTrainer()) {
                trainerData = fis.readNBytes(512);
                if (trainerData.length != 512) {
                    throw new IOException("Unexpected end of file while reading trainer.");
                }
            }

            // Read PRG ROM (Program ROM)
            int prgRomSize = NESFileHeader.getPrgRomSize() * 1024; // Size in bytes
            byte[] prgRomData = fis.readNBytes(prgRomSize);
            if (prgRomData.length != prgRomSize) {
                throw new IOException("Unexpected end of file while reading PRG ROM.");
            }

            // Read CHR ROM (Character ROM or Pattern Tables)
            int chrRomSize = NESFileHeader.getChrRomSize() * 1024; // Size in bytes
            byte[] chrRomData = fis.readNBytes(chrRomSize);
            if (chrRomData.length != chrRomSize) {
                throw new IOException("Unexpected end of file while reading CHR ROM.");
            }

            // Create the appropriate Mapper instance
            Mapper mapper = MapperManager.createMapper(
                    NESFileHeader.getMapperNumber(), prgRomSize, chrRomSize, NESFileHeader.isVerticalMirroring()
            );

            mapper.configure(NESFileHeader.getSubmapper(), NESFileHeader.getPrgRamBytes(), NESFileHeader.getChrRamBytes());

            // Load ROM data into the mapper
            mapper.loadRomData(prgRomData, chrRomData);
            if (NESFileHeader.hasFourScreenVram()) {
                mapper.useFourScreenVram();
            }

            // Return the fully constructed Cartridge
            return new Cartridge(NESFileHeader, prgRomData, chrRomData, trainerData, mapper);
        }
    }

    /** Connects the Disk System with its BIOS, which nobody may distribute, so the player has to bring it. */
    private ICartridge insertDisk(DiskImage image, Path file) throws IOException {
        Path folder = file.toAbsolutePath().getParent();
        for (Path place : biosFolder == null ? List.of(folder) : List.of(folder, biosFolder)) {
            Path bios = place.resolve(DISK_BIOS);
            if (Files.isRegularFile(bios)) {
                if (Files.size(bios) != RamAdapter.BIOS_BYTES) {
                    throw new IOException(DISK_BIOS + " must have exactly 8 KB");
                }
                RamAdapter adapter = new RamAdapter(Files.readAllBytes(bios), image);
                return new Cartridge(DISK_HEADER, adapter.bios(), image.content(), null, adapter);
            }
        }
        throw new IOException("Disk games need the BIOS, " + DISK_BIOS + ", in their folder");
    }
}
