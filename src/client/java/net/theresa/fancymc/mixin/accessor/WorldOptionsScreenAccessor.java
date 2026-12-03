package net.theresa.fancymc.mixin.accessor;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.WorldOptionsScreen;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 只读访问 MC 26.3 原版 WorldOptionsScreen 上级界面与世界对象。 */
@Mixin(WorldOptionsScreen.class)
public interface WorldOptionsScreenAccessor {
	@Accessor("lastScreen")
	Screen fancymc$getLastScreen();

	@Accessor("level")
	Level fancymc$getLevel();
}
