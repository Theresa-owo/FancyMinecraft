package net.theresa.fancymc.mixin.accessor;

import net.minecraft.client.gui.screens.ErrorScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 只读访问原版 ErrorScreen 错误详情文本。 */
@Mixin(ErrorScreen.class)
public interface ErrorScreenAccessor {
	@Accessor("messageText")
	Component fancymc$getMessageText();
}
