package dev.lakio.rehearsal.mixin;

import dev.lakio.rehearsal.RehearsalClient;
import dev.lakio.rehearsal.RehearsalWindow;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A test client starts out of the user's way: vanilla marks its window
 * active as soon as it has one, focused or not, and then takes the mouse
 * when a world opens; this marks it inactive instead (the focus callback
 * sets it again when the user clicks in) and sends the window to the
 * taskbar or behind the others. Every frame's end feeds the frame times of
 * {@code measure}.
 */
@Mixin(Minecraft.class)
public abstract class MinecraftMixin {

    @Inject(method = "<init>",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;setWindowActive(Z)V",
                    shift = At.Shift.AFTER))
    private void rehearsal$window(CallbackInfo ci) {
        if (RehearsalWindow.LAUNCH != RehearsalWindow.Mode.NORMAL) {
            Minecraft self = (Minecraft) (Object) this;
            self.setWindowActive(false);
            RehearsalWindow.afterCreate(self.getWindow().getWindow());
        }
    }

    @Inject(method = "runTick", at = @At("TAIL"))
    private void rehearsal$frame(boolean renderLevel, CallbackInfo ci) {
        RehearsalClient.frame();
    }
}
