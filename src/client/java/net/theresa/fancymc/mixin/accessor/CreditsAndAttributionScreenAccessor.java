package net.theresa.fancymc.mixin.accessor;

import net.minecraft.client.gui.screens.CreditsAndAttributionScreen;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 只读访问原版 CreditsAndAttributionScreen 上级界面。 */
@Mixin(CreditsAndAttributionScreen.class)
public interface CreditsAndAttributionScreenAccessor {
	@Accessor("lastScreen")
	Screen fancymc$getLastScreen();
}
