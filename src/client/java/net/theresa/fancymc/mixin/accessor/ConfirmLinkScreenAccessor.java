package net.theresa.fancymc.mixin.accessor;

import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.net.URI;

/** 只读访问原版 ConfirmLinkScreen 目标链接与不信任警示标志。 */
@Mixin(ConfirmLinkScreen.class)
public interface ConfirmLinkScreenAccessor {
	@Accessor("url")
	URI fancymc$getUrl();

	@Accessor("showWarning")
	boolean fancymc$getShowWarning();
}
