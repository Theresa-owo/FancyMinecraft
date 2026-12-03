package net.theresa.fancymc.mixin.accessor;

import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 只读访问原版 DisconnectedScreen 上级界面、断连详情与返回按钮文本。 */
@Mixin(DisconnectedScreen.class)
public interface DisconnectedScreenAccessor {
	@Accessor("parent")
	Screen fancymc$getParent();

	@Accessor("details")
	DisconnectionDetails fancymc$getDetails();

	@Accessor("buttonText")
	Component fancymc$getButtonText();
}
