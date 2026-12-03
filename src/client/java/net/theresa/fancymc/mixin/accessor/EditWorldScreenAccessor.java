package net.theresa.fancymc.mixin.accessor;

import it.unimi.dsi.fastutil.booleans.BooleanConsumer;
import net.minecraft.client.gui.screens.worldselection.EditWorldScreen;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 只读访问原版 EditWorldScreen 存档锁与回调。 */
@Mixin(EditWorldScreen.class)
public interface EditWorldScreenAccessor {
	@Accessor("levelAccess")
	LevelStorageSource.LevelStorageAccess fancymc$getLevelAccess();

	@Accessor("callback")
	BooleanConsumer fancymc$getCallback();
}
