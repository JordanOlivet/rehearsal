package dev.lakio.rehearsal.core;

/**
 * Keeps the commands a run sends under the server's chat spam guard.
 *
 * <p>Vanilla counts every chat line and command a player sends: each adds 20 to a counter
 * the server takes 1 from per tick, and a player who is neither an operator nor the single
 * player owner is kicked ("Kicked for spamming") once it reaches 200 (1.20.1 to 26.x alike).
 * A scenario sends dozens of commands in one tick, so on a server it has to be paced.
 *
 * <p>The pacer mirrors that counter on the client's ticks with a margin: a burst of
 * {@code budget / COST} commands, then one every {@code interval} ticks. The client cannot
 * tell reliably whether the server exempts its player (the permission API changed in
 * 1.21.11, and a permission mod can grant commands without operator status), so the caller
 * paces on every remote server. A server running slower than 20 ticks a second drains the
 * real counter slower than this one: the margin under 200 and an interval above 20 cover a
 * server down to about {@code 20 * 20 / interval} ticks a second.
 */
public final class ChatPacer {

    /** What the server adds per command, and the level it kicks at. */
    public static final int COST = 20;
    public static final int KICK_AT = 200;

    private final int budget;
    private final int interval;
    /** The mirrored counter, in hundredths of a point (the drain is 20/interval per tick). */
    private long level;
    private long lastTick;

    /** The defaults: a burst of six commands, then one every 24 ticks. */
    public ChatPacer() {
        this(120, 24);
    }

    public ChatPacer(int budget, int interval) {
        if (budget < COST || budget >= KICK_AT || interval < COST) {
            throw new IllegalArgumentException("budget must be in [" + COST + ", " + KICK_AT + "), interval >= " + COST);
        }
        this.budget = budget;
        this.interval = interval;
    }

    /** True when a command may be sent at this tick. */
    public boolean ready(long tick) {
        drain(tick);
        return level + COST * 100L <= budget * 100L;
    }

    /** A command was sent at this tick (also one sent without asking {@link #ready}). */
    public void sent(long tick) {
        drain(tick);
        level += COST * 100L;
    }

    /** The mirrored counter, for the log. */
    public int level(long tick) {
        drain(tick);
        return (int) (level / 100);
    }

    private void drain(long tick) {
        if (tick > lastTick) {
            // One command's worth (COST) per interval ticks.
            level = Math.max(0, level - (tick - lastTick) * COST * 100L / interval);
            lastTick = tick;
        }
    }
}
