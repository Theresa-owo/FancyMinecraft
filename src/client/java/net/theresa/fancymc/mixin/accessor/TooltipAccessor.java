package net.theresa.fancymc.mixin.accessor;

import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 只读访问原版 Tooltip 的纯文本消息。 */
@Mixin(Tooltip.class)
public interface TooltipAccessor {
	@Accessor("message")
	Component fancymc$getMessage();
}
