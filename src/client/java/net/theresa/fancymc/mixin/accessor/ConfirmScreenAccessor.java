package net.theresa.fancymc.mixin.accessor;

import it.unimi.dsi.fastutil.booleans.BooleanConsumer;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 只读访问原版 ConfirmScreen 提示正文、按钮文案与确认回调。 */
@Mixin(ConfirmScreen.class)
public interface ConfirmScreenAccessor {
	@Accessor("message")
	Component fancymc$getMessage();

	@Accessor("yesButtonComponent")
	Component fancymc$getYesButtonComponent();

	@Accessor("noButtonComponent")
	Component fancymc$getNoButtonComponent();

	@Accessor("callback")
	BooleanConsumer fancymc$getCallback();

	@Accessor("delayTicker")
	int fancymc$getDelayTicker();
}
