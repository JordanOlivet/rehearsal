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

    //? if >=26.1 {
    /*// Since 26.1 the window keeps its own focus (WindowMixin starts it unfocused): opcode 181 is PUTFIELD; the
    // window is handed back once the game holds it.
    @Inject(method = "<init>",
            at = @At(value = "FIELD", target = "Lnet/minecraft/client/Minecraft;window:Lcom/mojang/blaze3d/platform/Window;",
                    opcode = 181, shift = At.Shift.AFTER))
    private void rehearsal$window(CallbackInfo ci) {
        if (RehearsalWindow.LAUNCH != RehearsalWindow.Mode.NORMAL) {
            Minecraft self = (Minecraft) (Object) this;
            RehearsalWindow.afterCreate(self.getWindow().getWindow());
        }
    }
    *///?}
    //? if >=26.3 {
    /*// NeoForge 26.3 shows the game's window once it holds it (its early window's hand-off, which
    // just shows it when the early window is off): the launch mode goes back on after it.
    @Inject(method = "<init>",
            at = @At(value = "INVOKE", target = "Lnet/neoforged/neoforge/client/loading/earlydisplay/EarlyWindowHandoff;completeWindowHandoff(Lcom/mojang/blaze3d/platform/Window;)V",
                    shift = At.Shift.AFTER),
            require = 0)
    private void rehearsal$afterNeoForgeHandoff(CallbackInfo ci) {
        if (RehearsalWindow.LAUNCH != RehearsalWindow.Mode.NORMAL) {
            Minecraft self = (Minecraft) (Object) this;
            RehearsalWindow.afterHandoff(self.getWindow().getWindow());
        }
    }
    *///?}
    //? if >=1.20.2 && <26.1 {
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
    //?}
    //? if <1.20.2 {
    /*// Forge 47's Mixin (0.8.5) takes an @Inject into a constructor at RETURN only: the call's
    // argument is changed instead, which it accepts there. Not a @Redirect: in the Fabric jar its
    // `at` is written as a list, which Mixin reads and the MixinExtras 0.5.4 of some packs fails
    // on (a ClassCastException while the game class is transformed).
    @org.spongepowered.asm.mixin.injection.ModifyArg(method = "<init>",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;setWindowActive(Z)V"))
    private boolean rehearsal$window(boolean active) {
        if (RehearsalWindow.LAUNCH != RehearsalWindow.Mode.NORMAL) {
            Minecraft self = (Minecraft) (Object) this;
            RehearsalWindow.afterCreate(self.getWindow().getWindow());
            return false;
        }
        return active;
    }
    *///?}

    /** Who stopped the game: a run that ends without its quit command says so. */
    @Inject(method = "stop", at = @At("HEAD"), require = 0)
    private void rehearsal$stop(CallbackInfo ci) {
        if (dev.lakio.rehearsal.Rehearsal.ENABLED) {
            StringBuilder trace = new StringBuilder();
            StackTraceElement[] stack = Thread.currentThread().getStackTrace();
            for (int i = 2; i < Math.min(stack.length, 10); i++) {
                trace.append(System.lineSeparator()).append("\tat ").append(stack[i]);
            }
            dev.lakio.rehearsal.Rehearsal.LOG.info("Rehearsal: the game was asked to stop{}", trace);
        }
    }

    @Inject(method = "runTick", at = @At("TAIL"))
    private void rehearsal$frame(boolean renderLevel, CallbackInfo ci) {
        RehearsalClient.frame();
    }
}
