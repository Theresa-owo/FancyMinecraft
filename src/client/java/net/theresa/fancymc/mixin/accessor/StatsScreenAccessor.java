package net.theresa.fancymc.mixin.accessor;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.achievement.StatsScreen;
import net.minecraft.stats.StatsCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 只读访问原版 StatsScreen 上级界面与统计计数器。 */
@Mixin(StatsScreen.class)
public interface StatsScreenAccessor {
	@Accessor("lastScreen")
	Screen fancymc$getLastScreen();

	@Accessor("stats")
	StatsCounter fancymc$getStats();
}
