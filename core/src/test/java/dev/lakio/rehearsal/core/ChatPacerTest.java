package dev.lakio.rehearsal.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChatPacerTest {

    /**
     * Sends {@code commands} as fast as the pacer allows against vanilla's counter on a server
     * running at {@code serverTps}; returns the client tick of the last send, or -1 on a kick.
     */
    private static long run(ChatPacer pacer, int commands, double serverTps) {
        double server = 0;
        int sent = 0;
        for (long tick = 0; tick < 100_000; tick++) {
            // Several commands may go out in one tick, as a scenario's instant commands do.
            while (sent < commands && pacer.ready(tick)) {
                pacer.sent(tick);
                server += ChatPacer.COST;
                if (server >= ChatPacer.KICK_AT) {
                    return -1;
                }
                sent++;
            }
            if (sent == commands) {
                return tick;
            }
            server = Math.max(0, server - serverTps / 20);
        }
        throw new AssertionError("never done");
    }

    @Test
    void aBurstOfSixThenOnePerInterval() {
        ChatPacer pacer = new ChatPacer();
        for (int i = 0; i < 6; i++) {
            assertTrue(pacer.ready(0));
            pacer.sent(0);
        }
        assertFalse(pacer.ready(0));
        assertFalse(pacer.ready(23));
        assertTrue(pacer.ready(25));
    }

    @Test
    void neverKickedAtFullSpeed() {
        long last = run(new ChatPacer(), 200, 20);
        assertTrue(last > 0);
        // About one command per 24 ticks after the burst of six.
        assertTrue(last < 195 * 25, "took " + last);
    }

    @Test
    void neverKickedOnASlowServer() {
        assertTrue(run(new ChatPacer(), 200, 17) > 0);
    }

    @Test
    void theLargestBudgetStillStaysUnderTheKick() {
        // A burst of nine is the most vanilla takes (ten reach 200).
        assertTrue(run(new ChatPacer(180, 20), 200, 20) > 0);
    }

    @Test
    void aCommandSentWithoutAskingCounts() {
        ChatPacer pacer = new ChatPacer();
        for (int i = 0; i < 6; i++) {
            pacer.sent(0);
        }
        assertEquals(120, pacer.level(0));
        assertFalse(pacer.ready(0));
    }

    @Test
    void refusesABudgetAtTheKick() {
        assertThrows(IllegalArgumentException.class, () -> new ChatPacer(200, 24));
        assertThrows(IllegalArgumentException.class, () -> new ChatPacer(120, 10));
    }
}
