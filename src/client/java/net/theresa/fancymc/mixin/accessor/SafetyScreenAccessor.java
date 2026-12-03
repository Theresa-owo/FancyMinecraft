package net.theresa.fancymc.mixin.accessor;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.SafetyScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 只读访问原版 SafetyScreen 上级界面。 */
@Mixin(SafetyScreen.class)
public interface SafetyScreenAccessor {
	@Accessor("previous")
	Screen fancymc$getPrevious();
}
