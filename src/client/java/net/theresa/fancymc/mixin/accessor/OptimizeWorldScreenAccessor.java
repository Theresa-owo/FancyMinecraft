package net.theresa.fancymc.mixin.accessor;

import it.unimi.dsi.fastutil.booleans.BooleanConsumer;
import net.minecraft.client.gui.screens.worldselection.OptimizeWorldScreen;
import net.minecraft.util.worldupdate.WorldUpgrader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 只读访问原版 OptimizeWorldScreen 升级进度器与结束回调。 */
@Mixin(OptimizeWorldScreen.class)
public interface OptimizeWorldScreenAccessor {
	@Accessor("upgrader")
	WorldUpgrader fancymc$getUpgrader();

	@Accessor("callback")
	BooleanConsumer fancymc$getCallback();
}
