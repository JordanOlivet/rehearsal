package dev.lakio.rehearsal;

import dev.lakio.rehearsal.core.Command;
import dev.lakio.rehearsal.core.ServerPace;
import dev.lakio.rehearsal.core.SettleWatch;
import net.minecraft.client.Minecraft;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The {@code wait stable} command over the ticks: the game quiet (its chunks
 * built, every extension quiet, and in single player its own server keeping
 * pace) for a whole hold. Client thread only.
 */
final class StableWait {

    /** The end of the wait: whether the game settled, and the reply's fields. */
    record Done(boolean settled, Map<String, Object> fields) {
    }

    private final SettleWatch watch;

    StableWait(Command.WaitStable command, long nowNanos) {
        watch = new SettleWatch(nowNanos, command.holdSeconds(), command.timeoutSeconds());
    }

    /** One tick of the wait; null while the game is not settled and the time is not out. */
    Done step(Minecraft mc, Extensions extensions) {
        if (mc.player == null) {
            return null;
        }
        long now = System.nanoTime();
        boolean chunks = McCompat.allSectionsBuilt(mc);
        // A server catching up after a teleport keeps a core busy once the chunks are built.
        ServerPace server = McCompat.serverPace(mc);
        boolean quiet = chunks && (server == null || server.keepsUp()) && extensions.quiet();
        SettleWatch.Outcome outcome = watch.check(quiet, now);
        if (outcome == SettleWatch.Outcome.WAITING) {
            return null;
        }
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("outcome", outcome == SettleWatch.Outcome.SETTLED ? "settled" : "timed out");
        fields.put("seconds", Math.round(watch.elapsedSeconds(now) * 10) / 10.0);
        fields.put("chunksBuilt", chunks);
        if (server != null) {
            fields.put("server", server.fields());
        }
        fields.putAll(extensions.state());
        return new Done(outcome == SettleWatch.Outcome.SETTLED, fields);
    }
}
