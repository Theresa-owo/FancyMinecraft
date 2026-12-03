package net.theresa.fancymc.mixin.accessor;

import net.minecraft.client.gui.screens.BackupConfirmScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 只读访问原版 BackupConfirmScreen 提示说明、缓存清理复选与取消/继续回调。 */
@Mixin(BackupConfirmScreen.class)
public interface BackupConfirmScreenAccessor {
	@Accessor("onCancel")
	Runnable fancymc$getOnCancel();

	@Accessor("onProceed")
	BackupConfirmScreen.Listener fancymc$getOnProceed();

	@Accessor("description")
	Component fancymc$getDescription();

	@Accessor("promptForCacheErase")
	boolean fancymc$getPromptForCacheErase();

	@Accessor("confirmation")
	Component fancymc$getConfirmation();
}
