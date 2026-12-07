package dev.lakio.rehearsal;

import dev.lakio.rehearsal.core.ServerPace;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

import java.util.LinkedHashMap;
import java.util.Map;

/** The reply of the {@code state} command, which {@code wait until} reads too. Client thread only. */
final class GameState {

    private GameState() {
    }

    static Map<String, Object> read(Minecraft mc, long ticks, Extensions extensions) {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("tick", ticks);
        fields.put("fps", mc.getFps());
        LocalPlayer p = mc.player;
        fields.put("inWorld", p != null);
        if (p != null) {
            fields.put("dimension", p.level().dimension().location().toString());
            fields.put("x", Math.round(p.getX() * 100) / 100.0);
            fields.put("y", Math.round(p.getY() * 100) / 100.0);
            fields.put("z", Math.round(p.getZ() * 100) / 100.0);
            fields.put("yaw", Math.round(p.getYRot() * 10) / 10.0);
            fields.put("pitch", Math.round(p.getXRot() * 10) / 10.0);
            fields.put("chunksBuilt", McCompat.allSectionsBuilt(mc));
        }
        ServerPace server = McCompat.serverPace(mc);
        if (server != null) {
            fields.put("server", server.fields());
        }
        // The title: class names are obfuscated in a production Fabric game.
        fields.put("screen", mc.screen == null ? "none" : mc.screen.getTitle().getString());
        fields.putAll(extensions.state());
        return fields;
    }
}
