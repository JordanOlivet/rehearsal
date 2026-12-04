package dev.lakio.rehearsal.core;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A value of a {@code state} reply by its dotted path ({@code mod.panel.open}), for
 * {@code wait until}: whether it holds a value a test wrote as text, and its text for a
 * message. A key may hold dots itself (an extension's control name): the longest key
 * that exists wins.
 */
public final class StatePath {

    /** The text of a path that leads nowhere. */
    public static final String ABSENT = "absent";

    private static final Object MISSING = new Object();

    private StatePath() {
    }

    /**
     * Whether the value at {@code path} is {@code expected}: numbers by value, so
     * {@code 1.2E7} and {@code 12000000.0} are one (the outbox writes Java's form, a
     * reader prints its own); null and a NaN or an infinity as {@code null}, as the
     * outbox writes them; anything else by its text.
     *
     * @throws IllegalArgumentException when the path leads to a map, which a test reads by its keys
     */
    public static boolean holds(Map<String, ?> state, String path, String expected) {
        Object value = find(state, path);
        if (value == MISSING) {
            return expected.equals(ABSENT);
        }
        if (value instanceof Map<?, ?>) {
            throw new IllegalArgumentException(path + " holds a map: wait for one of its keys");
        }
        if (value instanceof Number n && Double.isFinite(n.doubleValue())) {
            return text(value).equals(expected) || n.doubleValue() == parsed(expected);
        }
        return text(value).equals(expected);
    }

    /** The value at {@code path} as the outbox writes it, a string without its quotes. */
    public static String text(Map<String, ?> state, String path) {
        Object value = find(state, path);
        if (value == MISSING) {
            return ABSENT;
        }
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> keys = new LinkedHashMap<>();
            map.forEach((k, v) -> keys.put(String.valueOf(k), v));
            return JsonLine.of(keys);
        }
        return text(value);
    }

    private static String text(Object value) {
        if (value instanceof Number n && !(value instanceof Integer || value instanceof Long)) {
            double d = n.doubleValue();
            return Double.isFinite(d) ? Double.toString(d) : "null";
        }
        return String.valueOf(value);
    }

    /** NaN, which equals no number, for a text that is none. */
    private static double parsed(String text) {
        try {
            return Double.parseDouble(text);
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }

    private static Object find(Map<String, ?> state, String path) {
        return descend(state, path.split("[.]", -1), 0);
    }

    private static Object descend(Object value, String[] parts, int from) {
        if (from == parts.length) {
            return value;
        }
        if (value instanceof Map<?, ?> map) {
            for (int to = parts.length; to > from; to--) {
                String key = String.join(".", Arrays.asList(parts).subList(from, to));
                if (map.containsKey(key)) {
                    Object found = descend(map.get(key), parts, to);
                    if (found != MISSING) {
                        return found;
                    }
                }
            }
        }
        return MISSING;
    }
}
