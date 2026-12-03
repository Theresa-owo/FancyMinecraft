package net.theresa.fancymc.mixin.accessor;

import net.minecraft.client.gui.screens.multiplayer.WarningScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 只读访问原版 WarningScreen 提示正文与勾选框说明。 */
@Mixin(WarningScreen.class)
public interface WarningScreenAccessor {
	@Accessor("message")
	Component fancymc$getMessage();

	@Accessor("check")
	Component fancymc$getCheck();
}
