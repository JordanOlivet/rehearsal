package dev.lakio.rehearsal;

import dev.lakio.rehearsal.core.FlightPath;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Records the camera of a flight, one sample per client tick, to
 * {@code <rehearsal dir>/flights/<name>.flight} ({@code record start|stop});
 * a test replays it before and after a fix. A change of dimension or leaving
 * the world ends the recording and saves it. Client thread only.
 */
final class FlightRecorder {

    private static String name;
    private static String dimension;
    private static List<FlightPath.Sample> samples;
    private static Path folder;

    private FlightRecorder() {
    }

    static boolean recording() {
        return samples != null;
    }

    /** @return the reply message; starts with "Recording" when it started */
    static String start(Minecraft mc, Path flights, String flightName) {
        if (mc.player == null) {
            return "Open a world first.";
        }
        if (recording()) {
            return "Already recording " + name + ": record stop first.";
        }
        name = flightName;
        folder = flights;
        dimension = mc.player.level().dimension().location().toString();
        samples = new ArrayList<>();
        Rehearsal.LOG.info("Flight recording {} started in {}", name, dimension);
        return "Recording the flight " + name + ".";
    }

    /** @return the reply message; starts with "Flight " when it was saved */
    static String stop(Minecraft mc) {
        if (!recording()) {
            return "No flight is being recorded.";
        }
        List<FlightPath.Sample> recorded = samples;
        // A stop in the middle of a tick comes before this tick's sample.
        LocalPlayer p = mc.player;
        if (p != null && p.level().dimension().location().toString().equals(dimension)) {
            FlightPath.Sample now = new FlightPath.Sample(p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot());
            if (recorded.isEmpty() || !recorded.get(recorded.size() - 1).equals(now)) {
                recorded.add(now);
            }
        }
        String n = name;
        samples = null;
        name = null;
        if (recorded.isEmpty()) {
            return "The flight " + n + " has no tick: nothing saved.";
        }
        Path file = folder.resolve(n + FlightPath.SUFFIX);
        try {
            new FlightPath(dimension, recorded).write(file);
        } catch (IOException e) {
            Rehearsal.LOG.error("Saving the flight {} failed", file, e);
            return "Could not save the flight: " + e.getMessage();
        }
        Rehearsal.LOG.info("Flight recording {} saved: {} ({} ticks)", n, file, recorded.size());
        return "Flight " + n + " saved: " + recorded.size() + " ticks in " + file;
    }

    /** End of every client tick. */
    static void tick(Minecraft mc) {
        if (!recording()) {
            return;
        }
        LocalPlayer p = mc.player;
        if (p == null || !p.level().dimension().location().toString().equals(dimension)) {
            stop(mc);
            return;
        }
        samples.add(new FlightPath.Sample(p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot()));
    }
}
