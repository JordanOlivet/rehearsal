package dev.lakio.rehearsal.core;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * A JSON scenario, read at launch ({@code -Drehearsal.scenario=<file>}) and
 * turned into command lines ({@link Command}), so it runs exactly as a
 * command file dropped into the inbox:
 *
 * <pre>
 * { "world": "rehearsal", "createIfMissing": true, "seed": 1,
 *   "steps": [ {"type": "wait", "ticks": 100}, {"type": "command", "run": "time set noon"},
 *              {"type": "screenshot", "name": "noon"}, {"type": "measure", "name": "a", "frames": 600},
 *              {"type": "setShader", "pack": "x.zip"}, {"type": "line", "run": "wait stable"} ] }
 * </pre>
 *
 * The world opens first, then {@link #SETTLE_TICKS} ticks pass before the
 * steps; {@code "line"} takes any command line. The run ends with {@code quit}.
 */
public final class Scenario {

    /** Ticks between the world's arrival and the first step: mods finish their joining work. */
    public static final int SETTLE_TICKS = 100;

    private Scenario() {
    }

    /** The command lines of a scenario file. */
    public static List<String> read(Path file) throws IOException {
        return lines(readText(file));
    }

    /** The command lines of a scenario's JSON text. */
    public static List<String> lines(String json) throws IOException {
        JsonObject root;
        try {
            root = JsonParser.parseString(json).getAsJsonObject();
        } catch (RuntimeException e) {
            throw new IOException("not a JSON scenario: " + e.getMessage(), e);
        }
        List<String> lines = new ArrayList<>();
        if (root.has("world")) {
            String world = root.get("world").getAsString();
            boolean create = !root.has("createIfMissing") || root.get("createIfMissing").getAsBoolean();
            long seed = root.has("seed") ? root.get("seed").getAsLong() : 0L;
            lines.add(create ? "world " + world + " create " + seed : "world " + world);
            lines.add("wait ticks " + SETTLE_TICKS);
        }
        if (!root.has("steps") || !root.get("steps").isJsonArray()) {
            throw new IOException("a scenario needs a \"steps\" array");
        }
        int index = 0;
        for (JsonElement element : root.getAsJsonArray("steps")) {
            index++;
            JsonObject step = element.getAsJsonObject();
            String type = step.has("type") ? step.get("type").getAsString() : "";
            String line = switch (type) {
                case "wait" -> "wait ticks " + required(step, "ticks", index).getAsInt();
                case "command" -> "command " + required(step, "run", index).getAsString();
                case "screenshot" -> "screenshot " + required(step, "name", index).getAsString();
                case "measure" -> "measure " + required(step, "name", index).getAsString() + " "
                        + (step.has("frames") ? step.get("frames").getAsInt() : Command.DEFAULT_MEASURE_FRAMES);
                case "setShader" -> "shader " + (step.has("pack") && !step.get("pack").isJsonNull()
                        ? step.get("pack").getAsString() : "off");
                case "line" -> required(step, "run", index).getAsString();
                default -> throw new IOException("step " + index + ": unknown type '" + type + "'");
            };
            try {
                Command.parse(line);
            } catch (IllegalArgumentException e) {
                throw new IOException("step " + index + " (" + line + "): " + e.getMessage(), e);
            }
            lines.add(line);
        }
        lines.add("quit");
        return lines;
    }

    private static JsonElement required(JsonObject step, String key, int index) throws IOException {
        JsonElement e = step.get(key);
        if (e == null || e.isJsonNull()) {
            throw new IOException(String.format(Locale.ROOT, "step %d: \"%s\" missing", index, key));
        }
        return e;
    }

    /** A scenario file's text, tolerating a UTF-8 or UTF-16 BOM (a PowerShell '>' writes UTF-16). */
    static String readText(Path file) throws IOException {
        byte[] bytes = Files.readAllBytes(file);
        if (bytes.length >= 3 && (bytes[0] & 0xFF) == 0xEF && (bytes[1] & 0xFF) == 0xBB && (bytes[2] & 0xFF) == 0xBF) {
            return new String(bytes, 3, bytes.length - 3, StandardCharsets.UTF_8);
        }
        if (bytes.length >= 2 && (bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xFE) {
            return new String(bytes, 2, bytes.length - 2, StandardCharsets.UTF_16LE);
        }
        if (bytes.length >= 2 && (bytes[0] & 0xFF) == 0xFE && (bytes[1] & 0xFF) == 0xFF) {
            return new String(bytes, 2, bytes.length - 2, StandardCharsets.UTF_16BE);
        }
        return new String(bytes, StandardCharsets.UTF_8);
    }
}
