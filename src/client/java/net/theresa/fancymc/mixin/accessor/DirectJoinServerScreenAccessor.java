package net.theresa.fancymc.mixin.accessor;

import it.unimi.dsi.fastutil.booleans.BooleanConsumer;
import net.minecraft.client.gui.screens.DirectJoinServerScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 只读访问原版 DirectJoinServerScreen 目标服务器、回调与上级界面。 */
@Mixin(DirectJoinServerScreen.class)
public interface DirectJoinServerScreenAccessor {
	@Accessor("lastScreen")
	Screen fancymc$getLastScreen();

	@Accessor("serverData")
	ServerData fancymc$getServerData();

	@Accessor("callback")
	BooleanConsumer fancymc$getCallback();
}
