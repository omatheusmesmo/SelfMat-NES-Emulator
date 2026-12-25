package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import dev.omatheusmesmo.selfmat.nes.emulator.core.Nes;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.RomLoader;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.nio.file.Paths;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Timeout(10)
class EmulationLoopTest {

    private Nes nes;

    @BeforeEach
    void loadConsole() throws Exception {
        String rom = Paths.get(getClass().getResource("/nestest/nestest.nes").toURI()).toString();
        nes = new Nes(new RomLoader().loadRom(rom));
    }

    @Test
    @DisplayName("frames are delivered no faster than the NTSC rate, and none after stop")
    void deliversFramesAtConsoleSpeed() throws InterruptedException {
        CountDownLatch frames = new CountDownLatch(13);
        EmulationLoop loop = new EmulationLoop(nes, frame -> frames.countDown(), failure -> { });

        long start = System.nanoTime();
        loop.start();
        assertTrue(frames.await(5, TimeUnit.SECONDS));
        long elapsedMillis = (System.nanoTime() - start) / 1_000_000;
        loop.stop();

        assertTrue(elapsedMillis >= 195, "13 frames took " + elapsedMillis + " ms");
        long framesAtStop = nes.ppu().frameCount();
        Thread.sleep(50);
        assertEquals(framesAtStop, nes.ppu().frameCount());
    }

    @Test
    @DisplayName("an emulation error is reported instead of dying silently")
    void reportsFailures() throws Exception {
        CompletableFuture<RuntimeException> reported = new CompletableFuture<>();
        EmulationLoop loop = new EmulationLoop(nes, frame -> {
            throw new IllegalStateException("Unknown opcode");
        }, reported::complete);

        loop.start();

        assertEquals("Unknown opcode", reported.get(5, TimeUnit.SECONDS).getMessage());
        loop.stop();
    }
}
