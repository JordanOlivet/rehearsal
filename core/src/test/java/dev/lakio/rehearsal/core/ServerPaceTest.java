package dev.lakio.rehearsal.core;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ServerPaceTest {

    private static final long MS = 1_000_000L;
    private static final long TICK = 50 * MS;

    @Test
    void keepsUpWhenAheadOfItsScheduleWithLightTicks() {
        assertTrue(new ServerPace(-30 * MS, 12.0, TICK).keepsUp());
    }

    @Test
    void aWakeUpLateByATickAtMostIsNoDelay() {
        assertTrue(new ServerPace(40 * MS, 20.0, TICK).keepsUp());
        assertTrue(new ServerPace(TICK, 20.0, TICK).keepsUp());
    }

    @Test
    void notWhileCatchingUpWithLightTicks() {
        // A backlog runs its ticks back to back: each fits, the server is busy all the same.
        assertFalse(new ServerPace(TICK + 1, 30.0, TICK).keepsUp());
        assertFalse(new ServerPace(2000 * MS, 30.0, TICK).keepsUp());
    }

    @Test
    void notWhenItsTicksOutgrowTheirBudget() {
        assertFalse(new ServerPace(0, 50.1, TICK).keepsUp());
        assertTrue(new ServerPace(0, 50.0, TICK).keepsUp());
    }

    @Test
    void theBudgetFollowsTheTickRate() {
        assertTrue(new ServerPace(0, 80.0, 100 * MS).keepsUp());
        assertFalse(new ServerPace(0, 80.0, 50 * MS).keepsUp());
    }

    @Test
    void fieldsInMillisecondsWithNoDelayWhenAhead() {
        assertEquals(Map.of("mspt", 12.3, "behindMs", 0L, "keepsUp", true),
                new ServerPace(-30 * MS, 12.34, TICK).fields());
        assertEquals(Map.of("mspt", 31.0, "behindMs", 2001L, "keepsUp", false),
                new ServerPace(2001 * MS + 400_000, 30.96, TICK).fields());
    }
}
