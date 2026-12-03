package net.theresa.fancymc.mixin.accessor;

import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 只读访问原版 DeathScreen 死因、极限模式标志、分数与玩家对象。 */
@Mixin(DeathScreen.class)
public interface DeathScreenAccessor {
	@Accessor("causeOfDeath")
	Component fancymc$getCauseOfDeath();

	@Accessor("hardcore")
	boolean fancymc$isHardcore();

	@Accessor("deathScore")
	Component fancymc$getDeathScore();

	@Accessor("player")
	LocalPlayer fancymc$getPlayer();
}
