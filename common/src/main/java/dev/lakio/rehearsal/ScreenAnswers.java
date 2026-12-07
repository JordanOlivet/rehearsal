package dev.lakio.rehearsal;

import net.minecraft.client.Minecraft;

/**
 * Answers the questions a test run meets on its way into a world, which would
 * hold it on their screen otherwise. Client thread only.
 */
final class ScreenAnswers {

    /** The last question answered (backup, then join), so each is answered once. */
    private Object answered;

    void tick(Minecraft mc) {
        // A game dir with no options.txt (a fresh dev run) opens on the accessibility questions
        // and never reaches the title screen a world command waits for: continue, as its button.
        if (mc.screen instanceof net.minecraft.client.gui.screens.AccessibilityOnboardingScreen onboarding
                && onboarding != answered) {
            answered = onboarding;
            Rehearsal.LOG.info("Rehearsal: the game asks its first launch's accessibility questions; continuing");
            onboarding.onClose();
        }
        // A test world made by an older version asks for a backup before its upgrade (26.1 asks it
        // of every 1.21.x world): a test run plays copies, so it goes on without one.
        if (mc.screen instanceof net.minecraft.client.gui.screens.BackupConfirmScreen backup
                && backup != answered) {
            answered = backup;
            Rehearsal.LOG.info("Rehearsal: the world asks for a backup before its upgrade; going on without one");
            ((dev.lakio.rehearsal.mixin.BackupConfirmScreenAccessor) backup).rehearsal$onProceed().proceed(false, false);
        }
        // 26.1 then asks whether to join the upgraded world now: yes.
        if (mc.screen instanceof net.minecraft.client.gui.screens.ConfirmScreen confirm && confirm != answered
                && confirm.getTitle().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents key
                && key.getKey().equals("upgradeWorld.done")) {
            answered = confirm;
            Rehearsal.LOG.info("Rehearsal: the world's upgrade is done; joining it");
            ((dev.lakio.rehearsal.mixin.ConfirmScreenAccessor) confirm).rehearsal$callback().accept(true);
        }
    }
}
