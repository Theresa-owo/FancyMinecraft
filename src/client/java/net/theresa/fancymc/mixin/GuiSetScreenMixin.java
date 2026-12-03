package net.theresa.fancymc.mixin;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import net.theresa.fancymc.ui.GuiTakeoverRouter;
import org.jetbrains.annotations.Nullable;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * 原版界面统一接管网关 Mixin。
 *
 * 拦截 Minecraft 26.3 所有界面切换的唯一必经入口 `Gui.setScreen(Screen)`：
 * 1. 方法入口（HEAD）第一时间拦截外部传入的原版屏幕；
 * 2. 写入 `Gui.screen` 字段前再次拦截，覆盖 `setScreen(null)` 时原版内部自动兜底构造的 `TitleScreen` / `DeathScreen`。
 */
@Mixin(Gui.class)
public abstract class GuiSetScreenMixin {
	@ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
	@Nullable
	private Screen fancymc$interceptVanillaScreen(@Nullable Screen screen) {
		return GuiTakeoverRouter.intercept(screen);
	}

	@ModifyVariable(
		method = "setScreen",
		at = @At(
			value = "FIELD",
			target = "Lnet/minecraft/client/gui/Gui;screen:Lnet/minecraft/client/gui/screens/Screen;",
			opcode = Opcodes.PUTFIELD
		),
		argsOnly = true
	)
	@Nullable
	private Screen fancymc$interceptFallbackScreen(@Nullable Screen screen) {
		return GuiTakeoverRouter.intercept(screen);
	}
}
