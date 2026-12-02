package net.theresa.fancymc.mixin;

import net.minecraft.client.Options;
import net.theresa.fancymc.render.BackdropBlurManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 动态高斯模糊参数 Mixin：
 * 当处于 FancyMinecraft 管理界面或游戏内毛玻璃 HUD/通知激活状态时，
 * 将模糊强度 (`0..100`) 通过全局 Uniform 传递至自研 4-Pass 真高斯着色器。
 */
@Mixin(Options.class)
public abstract class OptionsBlurMixin {
	@Inject(method = "getMenuBackgroundBlurriness", at = @At("HEAD"), cancellable = true)
	private void fancymc$overrideBackdropBlurStrength(CallbackInfoReturnable<Integer> cir) {
		if (BackdropBlurManager.shouldOverrideBlurUniform()) {
			cir.setReturnValue(BackdropBlurManager.effectiveBlurStrength());
		}
	}
}
