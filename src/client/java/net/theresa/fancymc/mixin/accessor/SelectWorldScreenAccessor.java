package net.theresa.fancymc.mixin.accessor;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 只读访问原版 SelectWorldScreen 上级界面。 */
@Mixin(SelectWorldScreen.class)
public interface SelectWorldScreenAccessor {
	@Accessor("lastScreen")
	Screen fancymc$getLastScreen();
}
