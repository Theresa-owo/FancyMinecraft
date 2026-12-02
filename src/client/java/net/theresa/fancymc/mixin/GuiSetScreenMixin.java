package net.theresa.fancymc.mixin;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import net.theresa.fancymc.ui.GuiTakeoverRouter;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * 原版界面统一接管网关 Mixin。
 *
 * 拦截 Minecraft 26.3 所有界面切换的唯一必经入口 `Gui.setScreen(Screen)`，
 * 将目标屏幕交由 [GuiTakeoverRouter] 按启停开关与适配器注册表按需替换，未接管界面 100% 原样透传。
 */
@Mixin(Gui.class)
public abstract class GuiSetScreenMixin {
	@ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
	@Nullable
	private Screen fancymc$interceptVanillaScreen(@Nullable Screen screen) {
		return GuiTakeoverRouter.intercept(screen);
	}
}
