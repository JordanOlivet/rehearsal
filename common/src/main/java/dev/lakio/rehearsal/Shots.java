package dev.lakio.rehearsal;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;

import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

/** Screenshots of the last frame, as the game's own screenshot reads it. Client thread only. */
final class Shots {
    private Shots() {
    }

    /**
     * The last frame of the main render target, written to {@code shots/<name>.png};
     * {@code done} gets the reply's fields, or an {@code error} field. Up to
     * 1.21.4 at once; since 1.21.5 the game reads the frame back from the GPU
     * and hands it over a frame or two later.
     */
    static void capture(Minecraft mc, Path shots, String name, Consumer<Map<String, Object>> done) {
        Path file = shots.resolve(name + ".png");
        try {
            //? if >=1.21.11 {
            /*Screenshot.takeScreenshot(mc.getMainRenderTarget(), image -> {
                try (image) {
                    done.accept(write(image, file));
                } catch (IOException | RuntimeException ex) {
                    done.accept(failed(name, ex));
                }
            });
            *///?} else {
            try (NativeImage image = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
                done.accept(write(image, file));
            }
            //?}
        } catch (Exception ex) { // IOException up to 1.21.4, the game's own exceptions since
            done.accept(failed(name, ex));
        }
    }

    private static Map<String, Object> write(NativeImage image, Path file) throws IOException {
        image.writeToFile(file);
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("path", file.toAbsolutePath().toString());
        fields.put("width", image.getWidth());
        fields.put("height", image.getHeight());
        return fields;
    }

    private static Map<String, Object> failed(String name, Exception ex) {
        Rehearsal.LOG.warn("Rehearsal: screenshot {} failed", name, ex);
        return Map.of("error", String.valueOf(ex.getMessage()));
    }
}
