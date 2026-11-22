package dev.lakio.rehearsal.mixin;

import com.mojang.blaze3d.platform.Window;
import dev.lakio.rehearsal.RehearsalWindow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//? if >=26.3 {
/*import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
*///?}

/**
 * A test client's window is created without the focus ({@link RehearsalWindow}):
 * the hints are set just before vanilla creates it, or before NeoForge does
 * when its early loading window is off. With NeoForge's early window on, the
 * window exists before any mod runs and these never apply. Both optional.
 */
@Mixin(Window.class)
public abstract class WindowMixin {

    //? if >=26.1 {
    /*// Since 26.1 the window, not the game, keeps whether it has the focus; GLFW reports only
    // changes, so a window created without it would count as focused.
    @org.spongepowered.asm.mixin.Shadow
    private boolean focused;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void rehearsal$startUnfocused(CallbackInfo ci) {
        if (RehearsalWindow.LAUNCH != RehearsalWindow.Mode.NORMAL) {
            focused = false;
        }
    }
    *///?}

    //? if >=26.3 {
    /*// A run that stops by itself says why: SDL's quit (256), terminating (257) or close request
    // (528), with the window's state when it came.
    @Inject(method = "handleEvent", at = @At("HEAD"), require = 0)
    private void rehearsal$closeEvent(org.lwjgl.sdl.SDL_Event event, CallbackInfo ci) {
        int type = event.type();
        if (type == 256 || type == 257 || type == 528) {
            RehearsalWindow.closeEvent(((Window) (Object) this).handle(), type);
        }
    }
    *///?}
    //? if >=26.3 {
    /*// Since 26.3 the window is SDL3's, created by the graphics backend in Window.createWindow.
    @Inject(method = "createWindow", at = @At("HEAD"), require = 0)
    private void rehearsal$unfocusedSdl(CallbackInfoReturnable<Long> cir) {
        RehearsalWindow.beforeCreate();
    }
    *///?}

    @Inject(method = "<init>",
            at = @At(value = "INVOKE",
                    target = "Lorg/lwjgl/glfw/GLFW;glfwCreateWindow(IILjava/lang/CharSequence;JJ)J",
                    remap = false),
            require = 0)
    private void rehearsal$unfocused(CallbackInfo ci) {
        RehearsalWindow.beforeCreate();
    }

    @Inject(method = "<init>",
            at = @At(value = "INVOKE",
                    target = "Lnet/neoforged/fml/loading/ImmediateWindowHandler;setupMinecraftWindow("
                            + "Ljava/util/function/IntSupplier;Ljava/util/function/IntSupplier;"
                            + "Ljava/util/function/Supplier;Ljava/util/function/LongSupplier;)J",
                    remap = false),
            require = 0)
    private void rehearsal$unfocusedWithoutEarlyWindow(CallbackInfo ci) {
        RehearsalWindow.beforeCreate();
    }

    /** Forge 47 (Minecraft 1.20.1): the same hand-off, in Forge's own package. */
    @Inject(method = "<init>",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraftforge/fml/loading/ImmediateWindowHandler;setupMinecraftWindow("
                            + "Ljava/util/function/IntSupplier;Ljava/util/function/IntSupplier;"
                            + "Ljava/util/function/Supplier;Ljava/util/function/LongSupplier;)J",
                    remap = false),
            require = 0)
    private void rehearsal$unfocusedWithoutForgeEarlyWindow(CallbackInfo ci) {
        RehearsalWindow.beforeCreate();
    }
}
