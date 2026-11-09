package dev.lakio.rehearsal.fabric;

import dev.lakio.rehearsal.RehearsalClient;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

/** Fabric client entry point: the client tick drives the inbox (nothing runs unless a test turns it on). */
public final class RehearsalFabric implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(RehearsalClient::tick);
    }
}
