package dev.lakio.rehearsal.mixin;

import net.minecraft.client.KeyboardHandler;
import org.spongepowered.asm.mixin.Mixin;
//? if <1.21.2 {
import org.spongepowered.asm.mixin.gen.Invoker;
//?}

/**
 * The handler the window's character callback ends in, for {@code type}
 * (key presses go through the public {@code keyPress}). Empty on the
 * Minecraft versions the screen commands do not cover yet (GuiDriver).
 */
@Mixin(KeyboardHandler.class)
public interface KeyboardHandlerAccess {

    //? if <1.21.2 {
    @Invoker("charTyped")
    void rehearsal$charTyped(long window, int codePoint, int mods);
    //?}
}
