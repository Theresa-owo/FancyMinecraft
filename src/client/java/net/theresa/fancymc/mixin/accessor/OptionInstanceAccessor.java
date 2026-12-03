package net.theresa.fancymc.mixin.accessor;

import net.minecraft.client.OptionInstance;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.function.Function;

/** 只读访问原版 OptionInstance 标题、格式化器与提示提供器。 */
@Mixin(OptionInstance.class)
public interface OptionInstanceAccessor<T> {
	@Accessor("caption")
	Component fancymc$getCaption();

	@Accessor("toString")
	Function<T, Component> fancymc$getToString();

	@Accessor("tooltip")
	OptionInstance.TooltipSupplier<T> fancymc$getTooltip();
}
