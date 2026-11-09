package dev.lakio.rehearsal.mixin;

import com.mojang.blaze3d.platform.Window;
import dev.lakio.rehearsal.RehearsalWindow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A test client's window is created without the focus ({@link RehearsalWindow}):
 * the hints are set just before vanilla creates it, or before NeoForge does
 * when its early loading window is off. With NeoForge's early window on, the
 * window exists before any mod runs and these never apply. Both optional.
 */
@Mixin(Window.class)
public abstract class WindowMixin {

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
}
