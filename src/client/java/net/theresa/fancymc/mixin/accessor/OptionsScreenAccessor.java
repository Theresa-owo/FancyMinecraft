package net.theresa.fancymc.mixin.accessor;

import net.minecraft.client.Options;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 只读访问原版 OptionsScreen 上级界面与 Options 引用。 */
@Mixin(OptionsScreen.class)
public interface OptionsScreenAccessor {
	@Accessor("lastScreen")
	Screen fancymc$getLastScreen();

	@Accessor("options")
	Options fancymc$getOptions();
}
