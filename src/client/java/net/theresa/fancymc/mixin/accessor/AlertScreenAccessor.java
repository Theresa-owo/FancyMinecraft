package net.theresa.fancymc.mixin.accessor;

import net.minecraft.client.gui.screens.AlertScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 只读访问原版 AlertScreen 正文、按钮文本、回调与 Esc 开关。 */
@Mixin(AlertScreen.class)
public interface AlertScreenAccessor {
	@Accessor("messageText")
	Component fancymc$getMessageText();

	@Accessor("callback")
	Runnable fancymc$getCallback();

	@Accessor("okButton")
	Component fancymc$getOkButton();

	@Accessor("shouldCloseOnEsc")
	boolean fancymc$getShouldCloseOnEsc();
}
