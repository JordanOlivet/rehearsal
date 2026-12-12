package dev.lakio.rehearsal;

import dev.lakio.rehearsal.core.ServerPace;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
//? if >=1.21.11 {
/*import net.minecraft.util.Util;
*///?} else {
import net.minecraft.Util;
//?}
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

/**
 * Game calls whose shape differs between Minecraft versions: the callers stay
 * free of version comments. Plain renames are Stonecutter replacements
 * (stonecutter.gradle).
 */
final class McCompat {
    private McCompat() {
    }

    /** Whether the level renderer has built every section it means to draw. */
    static boolean allSectionsBuilt(Minecraft mc) {
        //? if >=1.20.2 {
        return mc.levelRenderer.hasRenderedAllSections();
        //?} else {
        /*return mc.levelRenderer.hasRenderedAllChunks();
        *///?}
    }

    /**
     * The pace of the single player game's own server, null on a remote one. Read off its thread as
     * the debug screen reads it: a stale value only delays a wait by a tick.
     */
    static ServerPace serverPace(Minecraft mc) {
        IntegratedServer server = mc.getSingleplayerServer();
        if (server == null) {
            return null;
        }
        // Util's clock, which the server's schedule uses.
        //? if >=1.20.3 {
        return new ServerPace(Util.getNanos() - server.getNextTickTime(), server.getCurrentSmoothedTickTime(),
                server.tickRateManager().nanosecondsPerTick());
        //?} else {
        /*// Before the tick rate command: a schedule in milliseconds and 20 ticks a second.
        return new ServerPace((Util.getMillis() - server.getNextTickTime()) * 1_000_000L, server.getAverageTickTime(),
                50_000_000L);
        *///?}
    }

    /** How far from the eye a click reaches an entity's box: 3 blocks in survival, more in creative. */
    static double entityReach(Minecraft mc) {
        //? if >=1.20.5 {
        return mc.player.entityInteractionRange();
        //?} else {
        /*return mc.gameMode.hasFarPickRange() ? 6 : 3;
        *///?}
    }

    /** Opens a saved world; {@code onFail} runs when it does not open (1.20.1 shows its own error screen). */
    static void openWorld(Minecraft mc, String name, Runnable onFail) {
        //? if >=1.20.2 {
        mc.createWorldOpenFlows().openWorld(name, onFail);
        //?} else {
        /*mc.createWorldOpenFlows().loadLevel(mc.screen, name);
        *///?}
    }

    /** Creates a world on the default world preset and opens it. */
    static void createWorld(Minecraft mc, String name, LevelSettings settings, WorldOptions options) {
        //? if >=1.20.2 {
        mc.createWorldOpenFlows().createFreshLevel(name, settings, options,
                WorldPresets::createNormalWorldDimensions, mc.screen);
        //?} else {
        /*mc.createWorldOpenFlows().createFreshLevel(name, settings, options,
                WorldPresets::createNormalWorldDimensions);
        *///?}
    }

    /** Whether the HUD is hidden (F1): an option up to 26.1, the HUD's own state since 26.2. */
    static boolean guiHidden(Minecraft mc) {
        //? if >=26.2 {
        /*return mc.gui.hud.isHidden();
        *///?} else {
        return mc.options.hideGui;
        //?}
    }

    static void setGuiHidden(Minecraft mc, boolean hidden) {
        //? if >=26.2 {
        /*if (mc.gui.hud.isHidden() != hidden) {
            mc.gui.hud.toggle();
        }
        *///?} else {
        mc.options.hideGui = hidden;
        //?}
    }
}
