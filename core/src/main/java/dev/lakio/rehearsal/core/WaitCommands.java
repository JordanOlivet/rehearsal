package dev.lakio.rehearsal.core;

import java.util.Locale;

import static dev.lakio.rehearsal.core.Words.expectWords;
import static dev.lakio.rehearsal.core.Words.positive;

/** The {@code wait} commands of a line ({@link Command}). */
final class WaitCommands {

    private WaitCommands() {
    }

    static Command parse(String[] w) {
        String what = w.length > 1 ? w[1].toLowerCase(Locale.ROOT) : "";
        switch (what) {
            case "stable" -> {
                if (w.length > 4) {
                    throw new IllegalArgumentException("wait stable takes [timeout seconds] [hold seconds]");
                }
                double timeout = w.length > 2 ? positive(w[2]) : 120;
                double hold = w.length > 3 ? positive(w[3]) : 2;
                return new Command.WaitStable(timeout, hold);
            }
            case "ticks" -> {
                expectWords(w, 3, "wait ticks takes <n>");
                double n = positive(w[2]);
                if (n != Math.rint(n) || n > Integer.MAX_VALUE) {
                    throw new IllegalArgumentException("wait ticks takes a whole number");
                }
                return new Command.WaitTicks((int) n);
            }
            case "seconds" -> {
                expectWords(w, 3, "wait seconds takes <s>");
                return new Command.WaitSeconds(positive(w[2]));
            }
            case "screen" -> {
                if (w.length > 3) {
                    throw new IllegalArgumentException("wait screen takes [timeout seconds]");
                }
                return new Command.WaitScreen(w.length > 2 ? positive(w[2]) : Command.DEFAULT_SCREEN_TIMEOUT);
            }
            default -> throw new IllegalArgumentException("wait takes stable, screen, ticks <n> or seconds <s>");
        }
    }
}
