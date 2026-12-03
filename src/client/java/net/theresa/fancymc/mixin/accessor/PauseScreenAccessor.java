package net.theresa.fancymc.mixin.accessor;

import net.minecraft.client.gui.screens.PauseScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 只读访问原版 PauseScreen 是否显示完整暂停菜单标志。 */
@Mixin(PauseScreen.class)
public interface PauseScreenAccessor {
	@Accessor("showPauseMenu")
	boolean fancymc$getShowPauseMenu();
}
