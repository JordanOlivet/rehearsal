package dev.lakio.rehearsal.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The frame times of a {@code measure} command: one per rendered frame until the
 * count is reached, then a CSV and the reply's figures. Render thread only.
 */
public final class FrameMeasure {

    private final List<Double> frameMillis = new ArrayList<>();
    private int left;
    private long lastFrameNanos;

    public void start(int frames) {
        frameMillis.clear();
        lastFrameNanos = 0;
        left = frames;
    }

    public boolean running() {
        return left > 0;
    }

    /** End of a rendered frame: the time since the previous one. */
    public void onFrame(long nanos) {
        if (lastFrameNanos != 0) {
            frameMillis.add((nanos - lastFrameNanos) / 1e6);
            left--;
        }
        lastFrameNanos = nanos;
    }

    /** Writes the frame times to {@code file} and returns the reply's fields. */
    public Map<String, Object> finish(Path file) throws IOException {
        double[] sorted = frameMillis.stream().mapToDouble(Double::doubleValue).sorted().toArray();
        StringBuilder csv = new StringBuilder("frame_ms\n");
        for (double ms : frameMillis) {
            csv.append(String.format(Locale.ROOT, "%.4f%n", ms));
        }
        Files.writeString(file, csv.toString(), StandardCharsets.UTF_8);
        double mean = Arrays.stream(sorted).average().orElse(0);
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("path", file.toString());
        fields.put("frames", sorted.length);
        fields.put("meanMs", round2(mean));
        fields.put("fps", round2(mean > 0 ? 1000 / mean : 0));
        fields.put("medianMs", round2(percentile(sorted, 0.5)));
        fields.put("p99Ms", round2(percentile(sorted, 0.99)));
        return fields;
    }

    private static double percentile(double[] sorted, double p) {
        if (sorted.length == 0) {
            return 0;
        }
        return sorted[Math.min(sorted.length - 1, (int) Math.floor(p * (sorted.length - 1)))];
    }

    private static double round2(double v) {
        return Math.round(v * 100) / 100.0;
    }
}
