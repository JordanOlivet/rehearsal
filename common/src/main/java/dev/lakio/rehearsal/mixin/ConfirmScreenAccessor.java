package dev.lakio.rehearsal.mixin;

import it.unimi.dsi.fastutil.booleans.BooleanConsumer;
import net.minecraft.client.gui.screens.ConfirmScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** What a confirmation does once answered, so a test run answers the world upgrade's itself. */
@Mixin(ConfirmScreen.class)
public interface ConfirmScreenAccessor {
    @Accessor("callback")
    BooleanConsumer rehearsal$callback();
}
