package net.theresa.fancymc.mixin.accessor;

import it.unimi.dsi.fastutil.booleans.BooleanConsumer;
import net.minecraft.client.gui.screens.ManageServerScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 只读访问原版 ManageServerScreen 编辑对象、回调与上级界面。 */
@Mixin(ManageServerScreen.class)
public interface ManageServerScreenAccessor {
	@Accessor("lastScreen")
	Screen fancymc$getLastScreen();

	@Accessor("serverData")
	ServerData fancymc$getServerData();

	@Accessor("callback")
	BooleanConsumer fancymc$getCallback();
}
