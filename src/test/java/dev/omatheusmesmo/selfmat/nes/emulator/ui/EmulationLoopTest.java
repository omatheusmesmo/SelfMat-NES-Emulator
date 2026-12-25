package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import dev.omatheusmesmo.selfmat.nes.emulator.core.Nes;
import dev.omatheusmesmo.selfmat.nes.emulator.core.debug.Breakpoint;
import dev.omatheusmesmo.selfmat.nes.emulator.core.debug.Disassembler;
import dev.omatheusmesmo.selfmat.nes.emulator.core.rom.RomLoader;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.nio.file.Paths;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
        EmulationLoop loop = new EmulationLoop(nes, new Rewind(0), frame -> frames.countDown(), failure -> { });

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
    @DisplayName("fast forward runs more frames, and rewind goes back through them until the start")
    void changesSpeed() throws InterruptedException {
        for (int i = 0; i < 200; i++) {
            nes.runFrame();
        }
        long start = nes.ppu().frameCount();
        List<Long> played = new CopyOnWriteArrayList<>();
        CountDownLatch forward = new CountDownLatch(120);
        CountDownLatch backToStart = new CountDownLatch(1);
        EmulationLoop loop = new EmulationLoop(nes, new Rewind(1 << 22), frame -> {
            played.add(frame.ppu().frameCount());
            forward.countDown();
            if (forward.getCount() == 0 && frame.ppu().frameCount() == start + 2) {
                backToStart.countDown();
            }
        }, failure -> { });
        loop.setSpeed(Speed.FAST);

        long began = System.nanoTime();
        loop.start();
        assertTrue(forward.await(5, TimeUnit.SECONDS));
        long elapsedMillis = (System.nanoTime() - began) / 1_000_000;
        loop.setSpeed(Speed.REWIND);
        assertTrue(backToStart.await(5, TimeUnit.SECONDS));
        loop.stop();

        assertTrue(elapsedMillis < 1800, "120 frames took " + elapsedMillis + " ms, and 2000 is the normal speed");
        List<Long> backwards = played.subList(played.lastIndexOf(Collections.max(played)), played.size());
        assertEquals(backwards.stream().distinct().sorted(Comparator.reverseOrder()).toList(), backwards);
    }

    @Test
    @DisplayName("a paused game moves one frame each time it is asked to")
    void advancesOneFrame() throws InterruptedException {
        Semaphore frames = new Semaphore(0);
        EmulationLoop loop = new EmulationLoop(nes, new Rewind(0), frame -> frames.release(), failure -> { });
        loop.setPaused(true);
        loop.start();

        for (int frame = 1; frame <= 3; frame++) {
            loop.advanceFrame();
            assertTrue(frames.tryAcquire(5, TimeUnit.SECONDS));
            assertFalse(frames.tryAcquire(60, TimeUnit.MILLISECONDS));
            assertEquals(frame, loop.<Long>withConsole(console -> console.ppu().frameCount()));
        }
        loop.stop();
    }

    @Test
    @DisplayName("a breakpoint pauses the game in the middle of a frame until it goes on")
    void pausesAtBreakpoint() throws InterruptedException {
        CountDownLatch pictures = new CountDownLatch(1);
        EmulationLoop loop = new EmulationLoop(nes, new Rewind(0), frame -> pictures.countDown(), failure -> { });
        int start = nes.cpu().registers().programCounter();
        int second = new Disassembler(nes.bus()::peek).around(start, 0, 2).get(1).address();
        loop.debugger().toggle(new Breakpoint(Breakpoint.Kind.EXECUTE, second));

        loop.start();
        assertTrue(pictures.await(5, TimeUnit.SECONDS));

        assertTrue(loop.isAtBreakpoint());
        assertEquals(second, loop.<Integer>withConsole(console -> console.cpu().registers().programCounter()));
        loop.setPaused(false);
        assertFalse(loop.isAtBreakpoint());
        while (loop.<Long>withConsole(console -> console.ppu().frameCount()) < 2) {
            Thread.onSpinWait();
        }
        loop.stop();
    }

    @Test
    @DisplayName("an emulation error is reported instead of dying silently")
    void reportsFailures() throws Exception {
        CompletableFuture<RuntimeException> reported = new CompletableFuture<>();
        EmulationLoop loop = new EmulationLoop(nes, new Rewind(0), frame -> {
            throw new IllegalStateException("Unknown opcode");
        }, reported::complete);

        loop.start();

        assertEquals("Unknown opcode", reported.get(5, TimeUnit.SECONDS).getMessage());
        loop.stop();
    }
}
