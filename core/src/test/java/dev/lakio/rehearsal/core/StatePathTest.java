package dev.lakio.rehearsal.core;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StatePathTest {

    private static Map<String, Object> state() {
        Map<String, Object> panel = new LinkedHashMap<>();
        panel.put("open", true);
        panel.put("filter.tag.c:ores", false);
        Map<String, Object> mod = new HashMap<>();
        mod.put("count", 3);
        mod.put("big", 5_000_000_000L);
        mod.put("ratio", 0.5);
        mod.put("narrow", 1.1f);
        mod.put("energy", 1.2e7);
        mod.put("tiny", 5e-4);
        mod.put("nan", Double.NaN);
        mod.put("nothing", null);
        mod.put("voice", "a line with spaces");
        mod.put("list", List.of("a", "b"));
        mod.put("panel", panel);
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("inWorld", true);
        state.put("mod", mod);
        return state;
    }

    @Test
    void wordsAndBooleansMatchAsText() {
        Map<String, Object> state = state();
        assertTrue(StatePath.holds(state, "inWorld", "true"));
        assertFalse(StatePath.holds(state, "inWorld", "True"));
        assertTrue(StatePath.holds(state, "mod.voice", "a line with spaces"));
        assertFalse(StatePath.holds(state, "mod.voice", "a line"));
        assertTrue(StatePath.holds(state, "mod.list", "[a, b]"));
    }

    @Test
    void numbersMatchByValueWhateverTheirWriting() {
        Map<String, Object> state = state();
        assertTrue(StatePath.holds(state, "mod.count", "3"));
        assertTrue(StatePath.holds(state, "mod.count", "3.0"));
        assertFalse(StatePath.holds(state, "mod.count", "4"));
        assertFalse(StatePath.holds(state, "mod.count", "three"));
        assertTrue(StatePath.holds(state, "mod.big", "5000000000"));
        assertTrue(StatePath.holds(state, "mod.ratio", "0.5"));
        // As Java writes it and as a reader of the outbox line (Python's str()) prints it.
        assertTrue(StatePath.holds(state, "mod.energy", "1.2E7"));
        assertTrue(StatePath.holds(state, "mod.energy", "12000000.0"));
        assertTrue(StatePath.holds(state, "mod.tiny", "0.0005"));
        assertTrue(StatePath.holds(state, "mod.tiny", "5.0E-4"));
        // A float goes out as a double, digits included.
        assertTrue(StatePath.holds(state, "mod.narrow", Double.toString(1.1f)));
    }

    @Test
    void nullAndNonFiniteNumbersAreJsonNull() {
        assertTrue(StatePath.holds(state(), "mod.nothing", "null"));
        assertTrue(StatePath.holds(state(), "mod.nan", "null"));
        assertFalse(StatePath.holds(state(), "mod.nan", "NaN"));
        assertEquals("null", StatePath.text(state(), "mod.nan"));
    }

    @Test
    void aKeyMayHoldDots() {
        assertTrue(StatePath.holds(state(), "mod.panel.filter.tag.c:ores", "false"));
        assertTrue(StatePath.holds(state(), "mod.panel.open", "true"));
    }

    @Test
    void aPathThatLeadsNowhereIsAbsent() {
        assertTrue(StatePath.holds(state(), "mod.missing", StatePath.ABSENT));
        assertTrue(StatePath.holds(state(), "mod.count.deeper", StatePath.ABSENT));
        assertFalse(StatePath.holds(state(), "nothing", "null"));
        assertEquals(StatePath.ABSENT, StatePath.text(state(), "nothing"));
    }

    @Test
    void aMapIsNoValueToWaitFor() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> StatePath.holds(state(), "mod.panel", "{}"));
        assertTrue(e.getMessage().contains("mod.panel"), e.getMessage());
        assertEquals("{\"open\":true,\"filter.tag.c:ores\":false}", StatePath.text(state(), "mod.panel"));
    }
}
