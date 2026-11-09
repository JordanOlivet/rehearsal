package dev.lakio.rehearsal.neoforge;

import dev.lakio.rehearsal.Rehearsal;
import dev.lakio.rehearsal.RehearsalClient;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * NeoForge entry point, client only: the client tick drives the inbox. The
 * constructor only registers a listener: file work while mods are being
 * built trips some packs' racy start.
 */
@Mod(value = Rehearsal.MOD_ID, dist = Dist.CLIENT)
public final class RehearsalNeoForge {

    public RehearsalNeoForge() {
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> RehearsalClient.tick(Minecraft.getInstance()));
    }
}
