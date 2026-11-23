package dev.lakio.rehearsal.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
//? if <1.21.2 {
import org.spongepowered.asm.mixin.gen.Accessor;
//?}

/**
 * A container screen's frame: where it stands on the screen and how large
 * it is, so a test can aim at a slot or at pixels of the frame. Empty on the
 * Minecraft versions the screen commands do not cover yet (GuiDriver).
 */
@Mixin(AbstractContainerScreen.class)
public interface ContainerScreenAccess {

    //? if <1.21.2 {
    @Accessor("leftPos")
    int rehearsal$leftPos();

    @Accessor("topPos")
    int rehearsal$topPos();

    @Accessor("imageWidth")
    int rehearsal$imageWidth();

    @Accessor("imageHeight")
    int rehearsal$imageHeight();
    //?}
}
