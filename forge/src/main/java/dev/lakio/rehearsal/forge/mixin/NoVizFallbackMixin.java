package dev.lakio.rehearsal.forge.mixin;

import dev.lakio.rehearsal.RehearsalWindow;
import java.util.function.IntSupplier;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import net.minecraftforge.client.loading.NoVizFallback;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Forge 47 with its early window off (test runs) creates the game's window in the
 * supplier this method returns, right after the window hints are set: the window
 * starts without the focus ({@link RehearsalWindow}). Forge's Mixin (0.8.5) takes an
 * injection into {@code Window}'s constructor at RETURN only, too late for the hints.
 * With the early window on, the window exists before any mod runs and this never
 * applies.
 */
@Mixin(value = NoVizFallback.class, remap = false)
public abstract class NoVizFallbackMixin {

    @Inject(method = "windowHandoff", at = @At("HEAD"), require = 0)
    private static void rehearsal$unfocused(IntSupplier width, IntSupplier height, Supplier<String> title,
            LongSupplier monitor, CallbackInfoReturnable<LongSupplier> cir) {
        RehearsalWindow.beforeCreate();
    }
}
