package net.theresa.fancymc.mixin;

import com.mojang.blaze3d.platform.FramerateLimitTracker;
import net.minecraft.client.Minecraft;
import net.theresa.fancymc.config.FancyConfig;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 原生满帧无上限解锁 Mixin：
 * 解除 Minecraft 主菜单与未进入世界时硬编码的 `OUT_OF_LEVEL_MENU` 60 FPS 限制，
 * 使高刷显示器与物理弹簧动效享受到与游戏内一致的满帧体验（保留窗口最小化 10 FPS 省电策略）。
 */
@Mixin(FramerateLimitTracker.class)
public abstract class FramerateLimitTrackerMixin {
	@Shadow
	@Final
	private Minecraft minecraft;

	@Inject(method = "getThrottleReason", at = @At("RETURN"), cancellable = true)
	private void fancymc$uncapMenuThrottleReason(CallbackInfoReturnable<FramerateLimitTracker.FramerateThrottleReason> cir) {
		if (!FancyConfig.INSTANCE.getUncapMenuFps()) {
			return;
		}
		if (cir.getReturnValue() == FramerateLimitTracker.FramerateThrottleReason.OUT_OF_LEVEL_MENU) {
			cir.setReturnValue(FramerateLimitTracker.FramerateThrottleReason.NONE);
		}
	}

	@Inject(method = "getFramerateLimit", at = @At("RETURN"), cancellable = true)
	private void fancymc$ensureUncappedInMenuAndDemo(CallbackInfoReturnable<Integer> cir) {
		if (!FancyConfig.INSTANCE.getUncapMenuFps()) {
			return;
		}
		if (this.minecraft.getWindow().isIconified()) {
			return;
		}
		if (this.minecraft.level == null && cir.getReturnValue() < 260) {
			cir.setReturnValue(260);
		}
	}
}
