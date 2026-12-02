package net.theresa.fancymc.mixin;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.resource.CrossFrameResourcePool;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.theresa.fancymc.demo.FancyDemoScreen;
import net.theresa.fancymc.render.BackdropBlurManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 窗体与游戏内 HUD/通知局部真高斯模糊 / 云母材质调度 Mixin：
 * - 当位于 FancyMC 设置工作台界面时，拦截 `processBlurEffect()` 将主画面通过 4-Pass 1/4 降采样真高斯核
 *   渲染至离屏纹理 `fancyminecraft:backdrop` 并取消原版全屏糊底；
 * - 当处于游戏世界画面（无 Screen 覆盖）且开启了 HUD 小组件或存在全局通知时，在 `GuiRenderer.render()`
 *   之前直接将刚渲染完成的 3D 世界刷新至离屏 `backdrop`（0 帧延迟，完全不修改 `mainRenderTarget`）。
 */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
	@Shadow
	@Final
	private Minecraft minecraft;

	@Shadow
	@Final
	private RenderTarget mainRenderTarget;

	@Shadow
	@Final
	private CrossFrameResourcePool resourcePool;

	@Inject(
			method = "render",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/gui/render/GuiRenderer;render()V"
			)
	)
	private void fancymc$updateInGameHudBackdrop(CallbackInfo ci) {
		if (BackdropBlurManager.shouldUpdateInGameBackdrop(this.minecraft)) {
			BackdropBlurManager.updateBackdrop(this.minecraft, this.mainRenderTarget, this.resourcePool);
		} else if (!FancyDemoScreen.isBlurOverrideActive()) {
			BackdropBlurManager.invalidateBackdrop();
		}
	}

	@Inject(method = "processBlurEffect", at = @At("HEAD"), cancellable = true)
	private void fancymc$runWindowBackdropGaussianBlur(CallbackInfo ci) {
		if (!FancyDemoScreen.isBlurOverrideActive()) {
			return;
		}
		if (FancyDemoScreen.getDynamicBlurStrength() <= 0) {
			ci.cancel();
			return;
		}
		if (BackdropBlurManager.updateBackdrop(this.minecraft, this.mainRenderTarget, this.resourcePool)) {
			ci.cancel();
		}
	}
}
