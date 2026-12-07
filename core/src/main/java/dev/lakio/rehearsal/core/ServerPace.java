package dev.lakio.rehearsal.core;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A single player game's own server as a client tick sees it, for {@code wait stable}
 * and {@code state}: how far behind its tick schedule it runs, its smoothed tick time
 * and the time a tick may take at its tick rate.
 *
 * <p>The delay is how late the server is to start its next tick: its schedule counts the
 * tick in progress as done, so a server on time reads zero or less. It keeps pace when it
 * is at most one tick late, a margin for its wake-up, and its smoothed tick fits in a
 * tick. Both are needed: a server catching up runs its backlog back to back, each tick
 * within budget, and only the delay shows it; a server with heavy ticks may still be on
 * schedule for a while, and only the tick time shows it.
 */
public record ServerPace(long behindNanos, double smoothedTickMs, long tickNanos) {

    public boolean keepsUp() {
        return behindNanos <= tickNanos && smoothedTickMs * 1e6 <= tickNanos;
    }

    /** The {@code server} fields of a reply: the tick time and the delay in milliseconds, none when ahead. */
    public Map<String, Object> fields() {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("mspt", Math.round(smoothedTickMs * 10) / 10.0);
        fields.put("behindMs", Math.max(0, behindNanos) / 1_000_000L);
        fields.put("keepsUp", keepsUp());
        return fields;
    }
}
