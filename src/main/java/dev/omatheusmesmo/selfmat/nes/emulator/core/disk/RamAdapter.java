package dev.omatheusmesmo.selfmat.nes.emulator.core.disk;

import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.mappers.Mapper;
import dev.omatheusmesmo.selfmat.nes.emulator.core.ppu.MirroringMode;
import dev.omatheusmesmo.selfmat.nes.emulator.core.state.StateStream;

/**
 * The cartridge that connects the Famicom Disk System: the memory that games are loaded into, the BIOS that loads
 * them, a timer, a sound channel and the wires to the {@link DiskDrive}.
 */
public final class RamAdapter extends Mapper {

    /** Reserved for the Disk System. Its games do not come in files with a mapper number, though. */
    public static final int MAPPER_NUMBER = 20;
    public static final int BIOS_BYTES = 0x2000;

    private static final int RAM_START = 0x6000;
    private static final int RAM_BYTES = 0x8000;
    private static final int BIOS_START = 0xE000;
    private static final int SOUND_START = 0x4040;
    private static final int SOUND_WRITE_END = 0x408A;
    private static final int SOUND_READ_END = 0x4097;
    private static final int HORIZONTAL = 0x08;

    private final DiskDrive drive;
    private final DiskAudio audio = new DiskAudio();
    private boolean diskEnabled;
    private boolean soundEnabled;
    private int timerReload;
    private int timer;
    private boolean timerOn;
    private boolean timerRepeats;
    private boolean timerIrq;
    private int connector;

    public RamAdapter(byte[] bios, DiskImage image) {
        super(MAPPER_NUMBER, BIOS_BYTES, 0, false);
        if (bios.length != BIOS_BYTES) {
            throw new IllegalArgumentException("The BIOS of the Disk System has 8 KB");
        }
        prgRamData = new byte[RAM_BYTES];
        drive = new DiskDrive(image);
        loadRomData(bios, new byte[0]);
    }

    public byte[] bios() {
        return prgRomData;
    }

    public DiskDrive drive() {
        return drive;
    }

    @Override
    public byte cpuRead(int address) {
        if (address >= BIOS_START) {
            return prgRomData[address - BIOS_START];
        }
        if (address >= RAM_START) {
            return prgRamData[address - RAM_START];
        }
        if (address >= SOUND_START && address <= SOUND_READ_END) {
            return (byte) audio.read(address);
        }
        return (byte) switch (address) {
            case 0x4030 -> readStatus();
            case 0x4031 -> drive.read();
            case 0x4032 -> readDriveStatus();
            case 0x4033 -> connector & 0x7F | (drive.isMotorOn() ? connector & 0x80 : 0);
            default -> address >> 8;
        };
    }

    private int readStatus() {
        int status = (timerIrq ? 0x01 : 0)
                | (drive.isByteReady() ? 0x82 : 0)
                | (drive.hasWrongChecksum() ? 0x10 : 0)
                | (drive.isAtEnd() ? 0x40 : 0);
        timerIrq = false;
        drive.acknowledge();
        return status;
    }

    private int readDriveStatus() {
        int missing = drive.isInserted() ? 0 : 0b101;
        return 0x40 | missing | (drive.isReady() ? 0 : 0b010);
    }

    @Override
    public void cpuWrite(int address, byte data) {
        int value = data & 0xFF;
        if (address >= RAM_START) {
            if (address < BIOS_START) {
                prgRamData[address - RAM_START] = data;
            }
        } else if (address >= SOUND_START && address <= SOUND_WRITE_END) {
            if (soundEnabled) {
                audio.write(address, value);
            }
        } else {
            writeRegister(address, value);
        }
    }

    private void writeRegister(int address, int value) {
        switch (address) {
            case 0x4020 -> timerReload = timerReload & 0xFF00 | value;
            case 0x4021 -> timerReload = timerReload & 0x00FF | value << 8;
            case 0x4023 -> {
                diskEnabled = (value & 1) != 0;
                soundEnabled = (value & 2) != 0;
                if (!diskEnabled) {
                    writeTimerControl(0);
                    drive.stop();
                }
            }
            default -> {
                if (diskEnabled) {
                    writeDiskRegister(address, value);
                }
            }
        }
    }

    private void writeDiskRegister(int address, int value) {
        switch (address) {
            case 0x4022 -> writeTimerControl(value);
            case 0x4024 -> drive.write(value);
            case 0x4025 -> {
                drive.control(value);
                setMirroringMode((value & HORIZONTAL) != 0 ? MirroringMode.HORIZONTAL : MirroringMode.VERTICAL);
            }
            case 0x4026 -> connector = value;
            default -> { }
        }
    }

    private void writeTimerControl(int value) {
        timerRepeats = (value & 1) != 0;
        timerOn = (value & 2) != 0;
        if (timerOn) {
            timer = timerReload;
        } else {
            timerIrq = false;
        }
    }

    @Override
    public byte ppuRead(int address) {
        return chrData[address & PPU_CHR_END];
    }

    @Override
    public void ppuWrite(int address, byte data) {
        chrData[address & PPU_CHR_END] = data;
    }

    @Override
    public void clock() {
        if (timerOn) {
            if (timer == 0) {
                timerIrq = true;
                timer = timerReload;
                timerOn = timerRepeats;
            } else {
                timer--;
            }
        }
        drive.clock();
        audio.clock();
    }

    @Override
    public double audioLevel() {
        return audio.level();
    }

    @Override
    public boolean irqPending() {
        return timerIrq || drive.irqPending();
    }

    /** @return The disks, because games are saved on them. */
    @Override
    public byte[] saveMemory() {
        return drive.disk();
    }

    @Override
    public void sync(StateStream state) {
        super.sync(state);
        drive.sync(state);
        audio.sync(state);
        diskEnabled = state.sync(diskEnabled);
        soundEnabled = state.sync(soundEnabled);
        timerReload = state.sync(timerReload);
        timer = state.sync(timer);
        timerOn = state.sync(timerOn);
        timerRepeats = state.sync(timerRepeats);
        timerIrq = state.sync(timerIrq);
        connector = state.sync(connector);
    }
}
