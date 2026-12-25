package dev.omatheusmesmo.selfmat.nes.emulator.core.cheat;

import dev.omatheusmesmo.selfmat.nes.emulator.core.Nes;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.InesImage;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CheatTest {

    @TempDir
    Path directory;

    @Test
    @DisplayName("decodes the published examples of Game Genie codes")
    void decodesGameGenie() {
        assertEquals(Optional.of(new Cheat(0xD1DD, Cheat.ANY_VALUE, 0x14)), Cheat.parse("GOSSIP"));
        assertEquals(Optional.of(new Cheat(0x94A7, 0x03, 0x02)), Cheat.parse("ZEXPYGLA"));
        assertEquals(Optional.of(new Cheat(0x91D9, Cheat.ANY_VALUE, 0xAD)), Cheat.parse("SXIOPO"));
    }

    @Test
    @DisplayName("reads raw codes, and refuses codes that are not valid or would break the input and the picture")
    void parsesRawCodes() {
        assertEquals(Optional.of(new Cheat(0x0075, Cheat.ANY_VALUE, 0x09)), Cheat.parse("0075:09"));
        assertEquals(Optional.of(new Cheat(0x94A7, 0x03, 0x02)), Cheat.parse("94A7?03:02"));
        assertEquals(Optional.of(new Cheat(0x0075, Cheat.ANY_VALUE, 0x09)), Cheat.parse("0875:09"));
        for (String wrong : List.of("", "SXIOP", "SXIOPOA", "BCDFHJ", "0075", "0075:9", "2002:00", "4016:01", "10075:09")) {
            assertEquals(Optional.empty(), Cheat.parse(wrong), wrong);
        }
    }

    @Test
    @DisplayName("the CPU sees the new values in every mirror, only where the old ones match, until the cheats are off")
    void changesWhatTheCpuReads() throws IOException {
        Nes nes = new Nes(InesImage.load(directory, 2, 1, 0, 0));
        nes.bus().write(0x0075, (byte) 1);

        nes.setCheats(List.of(new Cheat(0x0075, Cheat.ANY_VALUE, 9), new Cheat(0xA000, 1, 0x55), new Cheat(0xC000, 1, 0x66),
                new Cheat(0xA000, 7, 0x77)));

        assertEquals(9, nes.bus().read(0x0075));
        assertEquals(9, nes.bus().read(0x1875));
        assertEquals(0x55, nes.bus().read(0xA000));
        assertEquals(2, nes.bus().read(0xC000));
        assertEquals(1, nes.bus().read(0xA001));

        nes.setCheats(List.of());
        assertEquals(1, nes.bus().read(0x0075));
    }
}
