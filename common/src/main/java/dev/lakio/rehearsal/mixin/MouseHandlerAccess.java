package dev.lakio.rehearsal.mixin;

import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
//? if <1.21.2 {
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;
//?}

/**
 * The mouse as the game reads it: where the cursor is, and the handlers the
 * window's callbacks end in, so a test's click or wheel turn goes through the
 * game's whole input path (the loader's events and the mods listening to
 * them included). Empty on the Minecraft versions the screen commands do not
 * cover yet (GuiDriver).
 */
@Mixin(MouseHandler.class)
public interface MouseHandlerAccess {

    //? if <1.21.2 {
    @Accessor("xpos")
    void rehearsal$setXpos(double x);

    @Accessor("ypos")
    void rehearsal$setYpos(double y);

    @Accessor("accumulatedDX")
    void rehearsal$setAccumulatedDX(double dx);

    @Accessor("accumulatedDY")
    void rehearsal$setAccumulatedDY(double dy);

    @Invoker("onPress")
    void rehearsal$onPress(long window, int button, int action, int mods);

    @Invoker("onScroll")
    void rehearsal$onScroll(long window, double x, double y);
    //?}
}
