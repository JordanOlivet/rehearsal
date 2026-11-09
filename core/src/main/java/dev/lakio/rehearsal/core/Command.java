package dev.lakio.rehearsal.core;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * One line of a command file ({@link Inbox}): what a test asks the client to
 * do, with no keystroke. One command per line, words split on spaces;
 * {@code #} starts a comment line.
 *
 * <pre>
 * command &lt;text&gt;                 a chat command, the leading '/' optional
 * tp &lt;x&gt; &lt;y&gt; &lt;z&gt; [&lt;yaw&gt; &lt;pitch&gt;]   teleports the player (a /tp, so operator rights)
 * look &lt;yaw&gt; &lt;pitch&gt;            turns the camera, client side
 * screenshot &lt;name&gt; [hud]       the last frame to shots/&lt;name&gt;.png, HUD hidden unless "hud"
 * state                          position, fps, and every extension's state
 * wait stable [timeout] [hold]   until the game's chunks and every extension are quiet for hold s (default 120, 2)
 * wait ticks &lt;n&gt; | wait seconds &lt;s&gt;
 * window minimize|background|restore   taskbar, behind the others (both unfocused), or in front, focused
 * record start &lt;name&gt; | record stop      records the camera to flights/&lt;name&gt;.flight
 * replay &lt;name&gt; [speed &lt;f&gt;] [every &lt;n&gt;]  flies that flight again, a screenshot every n ticks
 * measure &lt;name&gt; [frames]       frame times of the next frames (default 600) to measures/&lt;name&gt;.csv
 * shader &lt;pack&gt; | shader off    switches Iris's shader pack in place (a pack file name in shaderpacks/)
 * world &lt;name&gt; [create &lt;seed&gt;]  opens that single player world, or creates it with the seed when missing
 * reload                         reloads the resource packs, as F3+T
 * quit                           closes the game as its window's close button does
 * &lt;other words&gt;                 a verb of an extension (the mod under test), see the README
 * </pre>
 */
public sealed interface Command {

    /** Longest file name (screenshots, flights, measures): letters, digits, '.', '-', '_' and '#'. */
    int MAX_NAME_LENGTH = 64;
    /** Frames a measure takes when not given. */
    int DEFAULT_MEASURE_FRAMES = 600;

    record Chat(String text) implements Command {
    }

    /** {@code yaw} and {@code pitch} are NaN when not given: the player keeps them. */
    record Teleport(double x, double y, double z, float yaw, float pitch) implements Command {

        /** The server command, numbers in a locale-free form. */
        public String asCommand() {
            String pos = String.format(Locale.ROOT, "tp @s %.3f %.3f %.3f", x, y, z);
            return Float.isNaN(yaw) ? pos : pos + String.format(Locale.ROOT, " %.2f %.2f", yaw, pitch);
        }
    }

    record Look(float yaw, float pitch) implements Command {
    }

    record Screenshot(String name, boolean hud) implements Command {
    }

    record State() implements Command {
    }

    record WaitStable(double timeoutSeconds, double holdSeconds) implements Command {
    }

    record WaitTicks(int ticks) implements Command {
    }

    record WaitSeconds(double seconds) implements Command {
    }

    record Reload() implements Command {
    }

    record Quit() implements Command {
    }

    enum WindowMode { MINIMIZE, BACKGROUND, RESTORE }

    record Window(WindowMode mode) implements Command {
    }

    /** {@code name} null for {@code record stop}. */
    record Record(String name) implements Command {
    }

    /** {@code every} 0: no screenshot. */
    record Replay(String name, double speed, int every) implements Command {
    }

    record Measure(String name, int frames) implements Command {
    }

    /** {@code pack} null turns shaders off. */
    record Shader(String pack) implements Command {
    }

    /** {@code create} false: the world must exist. */
    record World(String name, boolean create, long seed) implements Command {
    }

    /** A verb Rehearsal does not know: offered to the extensions, words as written. */
    record Extension(List<String> words) implements Command {

        public Extension {
            words = List.copyOf(words);
        }
    }

    /** Whether the command needs a player in a world; the others run from any screen. */
    default boolean needsPlayer() {
        return this instanceof Chat || this instanceof Teleport || this instanceof Look
                || this instanceof WaitStable || this instanceof Record r && r.name() != null || this instanceof Replay;
    }

    /**
     * Parses one line.
     *
     * @return the command, or null for a blank or comment line
     * @throws IllegalArgumentException with a message for the test when the line is not a command
     */
    static Command parse(String line) {
        String trimmed = line.strip();
        if (trimmed.isEmpty() || trimmed.startsWith("#")) {
            return null;
        }
        String[] w = trimmed.split("\\s+");
        String verb = w[0].toLowerCase(Locale.ROOT);
        return switch (verb) {
            case "command" -> {
                String text = trimmed.substring(w[0].length()).strip();
                if (text.startsWith("/")) {
                    text = text.substring(1);
                }
                if (text.isEmpty()) {
                    throw new IllegalArgumentException("command needs the command text");
                }
                yield new Chat(text);
            }
            case "tp" -> {
                if (w.length != 4 && w.length != 6) {
                    throw new IllegalArgumentException("tp takes <x> <y> <z> [<yaw> <pitch>]");
                }
                yield new Teleport(number(w[1]), number(w[2]), number(w[3]),
                        w.length == 6 ? (float) number(w[4]) : Float.NaN,
                        w.length == 6 ? (float) number(w[5]) : Float.NaN);
            }
            case "look" -> {
                if (w.length != 3) {
                    throw new IllegalArgumentException("look takes <yaw> <pitch>");
                }
                yield new Look((float) number(w[1]), (float) number(w[2]));
            }
            case "screenshot" -> {
                if (w.length < 2 || w.length > 3 || w.length == 3 && !w[2].equalsIgnoreCase("hud")) {
                    throw new IllegalArgumentException("screenshot takes <name> [hud]");
                }
                yield new Screenshot(name(w[1], "screenshot"), w.length == 3);
            }
            case "state" -> {
                expectWords(w, 1, "state takes no argument");
                yield new State();
            }
            case "wait" -> parseWait(w);
            case "window" -> {
                String usage = "window takes minimize, background or restore";
                expectWords(w, 2, usage);
                try {
                    yield new Window(WindowMode.valueOf(w[1].toUpperCase(Locale.ROOT)));
                } catch (IllegalArgumentException e) {
                    throw new IllegalArgumentException(usage);
                }
            }
            case "record" -> {
                if (w.length == 2 && w[1].equalsIgnoreCase("stop")) {
                    yield new Record(null);
                }
                if (w.length != 3 || !w[1].equalsIgnoreCase("start")) {
                    throw new IllegalArgumentException("record takes start <name> or stop");
                }
                yield new Record(name(w[2], "flight"));
            }
            case "replay" -> parseReplay(w);
            case "measure" -> {
                if (w.length < 2 || w.length > 3) {
                    throw new IllegalArgumentException("measure takes <name> [frames]");
                }
                int frames = DEFAULT_MEASURE_FRAMES;
                if (w.length == 3) {
                    double n = positive(w[2]);
                    if (n != Math.rint(n) || n > 1_000_000) {
                        throw new IllegalArgumentException("measure takes a whole number of frames");
                    }
                    frames = (int) n;
                }
                yield new Measure(name(w[1], "measure"), frames);
            }
            case "shader" -> {
                if (w.length < 2) {
                    throw new IllegalArgumentException("shader takes <pack file name> or off");
                }
                // A pack's file name may hold spaces: the rest of the line.
                String pack = trimmed.substring(w[0].length()).strip();
                yield new Shader(pack.equalsIgnoreCase("off") ? null : pack);
            }
            case "world" -> {
                if (w.length == 2) {
                    yield new World(worldName(w[1]), false, 0);
                }
                if (w.length == 4 && w[2].equalsIgnoreCase("create")) {
                    try {
                        yield new World(worldName(w[1]), true, Long.parseLong(w[3]));
                    } catch (NumberFormatException e) {
                        throw new IllegalArgumentException("the seed is a whole number: '" + w[3] + "'");
                    }
                }
                throw new IllegalArgumentException("world takes <name> [create <seed>]");
            }
            case "reload" -> {
                expectWords(w, 1, "reload takes no argument");
                yield new Reload();
            }
            case "quit" -> {
                expectWords(w, 1, "quit takes no argument");
                yield new Quit();
            }
            default -> new Extension(Arrays.asList(w));
        };
    }

    private static Command parseReplay(String[] w) {
        if (w.length < 2 || w.length % 2 != 0) {
            throw new IllegalArgumentException("replay takes <name> [speed <f>] [every <ticks>]");
        }
        double speed = 1;
        int every = 0;
        for (int i = 2; i < w.length; i += 2) {
            switch (w[i].toLowerCase(Locale.ROOT)) {
                case "speed" -> speed = positive(w[i + 1]);
                case "every" -> {
                    double n = positive(w[i + 1]);
                    if (n != Math.rint(n) || n > 100_000) {
                        throw new IllegalArgumentException("every takes a whole number of ticks");
                    }
                    every = (int) n;
                }
                default -> throw new IllegalArgumentException("replay takes <name> [speed <f>] [every <ticks>]");
            }
        }
        return new Replay(name(w[1], "flight"), speed, every);
    }

    /** A file name: letters, digits, '.', '-' and '_', not starting with '.'. */
    static String name(String word, String what) {
        if (word.length() > MAX_NAME_LENGTH || !word.matches("[A-Za-z0-9._#-]+") || word.startsWith(".")) {
            throw new IllegalArgumentException(what + " name: letters, digits, '.', '-', '_' or '#', at most "
                    + MAX_NAME_LENGTH + ", not starting with '.'");
        }
        return word;
    }

    /** A save folder name: as a file name, spaces excluded (one word). */
    private static String worldName(String word) {
        return name(word, "world");
    }

    private static Command parseWait(String[] w) {
        String what = w.length > 1 ? w[1].toLowerCase(Locale.ROOT) : "";
        switch (what) {
            case "stable" -> {
                if (w.length > 4) {
                    throw new IllegalArgumentException("wait stable takes [timeout seconds] [hold seconds]");
                }
                double timeout = w.length > 2 ? positive(w[2]) : 120;
                double hold = w.length > 3 ? positive(w[3]) : 2;
                return new WaitStable(timeout, hold);
            }
            case "ticks" -> {
                expectWords(w, 3, "wait ticks takes <n>");
                double n = positive(w[2]);
                if (n != Math.rint(n) || n > Integer.MAX_VALUE) {
                    throw new IllegalArgumentException("wait ticks takes a whole number");
                }
                return new WaitTicks((int) n);
            }
            case "seconds" -> {
                expectWords(w, 3, "wait seconds takes <s>");
                return new WaitSeconds(positive(w[2]));
            }
            default -> throw new IllegalArgumentException("wait takes stable, ticks <n> or seconds <s>");
        }
    }

    private static void expectWords(String[] w, int count, String message) {
        if (w.length != count) {
            throw new IllegalArgumentException(message);
        }
    }

    private static double number(String word) {
        try {
            double d = Double.parseDouble(word);
            if (!Double.isFinite(d)) {
                throw new NumberFormatException();
            }
            return d;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("not a number: '" + word + "' (relative ~ and ^ are not accepted)");
        }
    }

    private static double positive(String word) {
        double d = number(word);
        if (d <= 0) {
            throw new IllegalArgumentException("expected a number above 0: '" + word + "'");
        }
        return d;
    }
}
