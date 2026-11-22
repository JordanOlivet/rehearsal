package dev.lakio.rehearsal.forge;

import dev.lakio.rehearsal.Rehearsal;
import dev.lakio.rehearsal.RehearsalClient;
import net.minecraft.client.Minecraft;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLEnvironment;

/**
 * Forge 47 entry point (Minecraft 1.20.1), client only: the client tick drives the
 * inbox. The constructor only registers a listener: file work while mods are being
 * built trips some packs' racy start.
 */
@Mod(Rehearsal.MOD_ID)
public final class RehearsalForge {

    public RehearsalForge() {
        if (!FMLEnvironment.dist.isClient()) {
            return;
        }
        MinecraftForge.EVENT_BUS.addListener((TickEvent.ClientTickEvent e) -> {
            if (e.phase == TickEvent.Phase.END) {
                RehearsalClient.tick(Minecraft.getInstance());
            }
        });
    }
}
