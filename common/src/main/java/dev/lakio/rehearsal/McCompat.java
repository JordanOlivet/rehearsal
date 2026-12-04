package dev.lakio.rehearsal;

import net.minecraft.client.Minecraft;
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
