package dev.omatheusmesmo.selfmat.nes.emulator.ui;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.OptionalInt;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DebuggerScreenTest {

    @Test
    @DisplayName("addresses can be written in the usual ways, and nothing else is taken for one")
    void parsesAddresses() {
        assertEquals(OptionalInt.of(0x0200), DebuggerScreen.parseAddress("0200"));
        assertEquals(OptionalInt.of(0xC0DE), DebuggerScreen.parseAddress(" $c0de "));
        assertEquals(OptionalInt.of(0x7), DebuggerScreen.parseAddress("0x7"));
        assertEquals(OptionalInt.empty(), DebuggerScreen.parseAddress("12345"));
        assertEquals(OptionalInt.empty(), DebuggerScreen.parseAddress("start"));
        assertEquals(OptionalInt.empty(), DebuggerScreen.parseAddress(""));
    }
}
