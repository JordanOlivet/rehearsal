package dev.lakio.rehearsal.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import org.spongepowered.asm.mixin.Mixin;
//? if <1.21.2 {
import dev.lakio.rehearsal.core.HeldModifiers;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//?}

/**
 * Where the game and the mods ask the keyboard whether a key is down
 * ({@code Screen.hasShiftDown()} ends here): the modifiers of a test's click
 * or key press count as down while that input is played ({@link
 * dev.lakio.rehearsal.core.HeldModifiers}), and nothing changes otherwise.
 * Empty on the Minecraft versions the screen commands do not cover yet
 * (GuiDriver).
 */
@Mixin(InputConstants.class)
public abstract class InputConstantsMixin {

    //? if <1.21.2 {
    @Inject(method = "isKeyDown", at = @At("HEAD"), cancellable = true)
    private static void rehearsal$heldModifiers(long window, int key, CallbackInfoReturnable<Boolean> cir) {
        if (HeldModifiers.holds(key)) {
            cir.setReturnValue(true);
        }
    }
    //?}
}
