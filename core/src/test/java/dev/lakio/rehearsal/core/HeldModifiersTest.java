package dev.lakio.rehearsal.core;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HeldModifiersTest {

    @AfterEach
    void release() {
        HeldModifiers.set(0);
    }

    @Test
    void nothingIsHeldByDefault() {
        for (int key = 340; key <= 346; key++) {
            assertFalse(HeldModifiers.holds(key));
        }
    }

    @Test
    void aModifierHoldsBothOfItsKeysAndNoOther() {
        HeldModifiers.set(HeldModifiers.bits(true, false, false));
        assertTrue(HeldModifiers.holds(340));
        assertTrue(HeldModifiers.holds(344));
        assertFalse(HeldModifiers.holds(341));
        assertFalse(HeldModifiers.holds(342));
        assertFalse(HeldModifiers.holds(69)); // E

        HeldModifiers.set(HeldModifiers.bits(false, true, true));
        assertFalse(HeldModifiers.holds(340));
        assertTrue(HeldModifiers.holds(341));
        assertTrue(HeldModifiers.holds(345));
        assertTrue(HeldModifiers.holds(342));
        assertTrue(HeldModifiers.holds(346));
    }

    @Test
    void bitsAreGlfws() {
        assertEquals(0, HeldModifiers.bits(false, false, false));
        assertEquals(1, HeldModifiers.bits(true, false, false));
        assertEquals(2, HeldModifiers.bits(false, true, false));
        assertEquals(4, HeldModifiers.bits(false, false, true));
        assertEquals(7, HeldModifiers.bits(true, true, true));
    }

    @Test
    void lettingGoReleasesEverything() {
        HeldModifiers.set(7);
        HeldModifiers.set(0);
        assertFalse(HeldModifiers.holds(340));
        assertFalse(HeldModifiers.holds(345));
    }
}
