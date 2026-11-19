package dev.lakio.rehearsal.mixin;

import net.minecraft.client.gui.screens.BackupConfirmScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** What the backup question does once answered, so a test run answers it itself. */
@Mixin(BackupConfirmScreen.class)
public interface BackupConfirmScreenAccessor {
    @Accessor("onProceed")
    BackupConfirmScreen.Listener rehearsal$onProceed();
}
