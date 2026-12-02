package net.theresa.fancymc.mixin;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.resource.CrossFrameResourcePool;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.theresa.fancymc.render.BackdropBlurManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 窗体与游戏内 HUD/通知局部真高斯模糊 / 云母材质调度 Mixin：
 * - 当存在活跃的 FancyMinecraft 屏幕模糊源时，拦截 `processBlurEffect()` 将主画面通过 4-Pass 真高斯核
 *   渲染至离屏纹理 `fancyminecraft:backdrop` 并取消原版全屏糊底；
 * - 当处于游戏世界画面且存在活跃毛玻璃 HUD 图层或全局通知时，在 `GuiRenderer.render()` 之前直接刷新离屏纹理
 *   （0 帧延迟，完全不修改 `mainRenderTarget`）。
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
		} else if (!BackdropBlurManager.isScreenBlurOverrideActive()) {
			BackdropBlurManager.invalidateBackdrop();
		}
	}

	@Inject(method = "processBlurEffect", at = @At("HEAD"), cancellable = true)
	private void fancymc$runWindowBackdropGaussianBlur(CallbackInfo ci) {
		if (!BackdropBlurManager.isScreenBlurOverrideActive()) {
			return;
		}
		if (BackdropBlurManager.screenDynamicBlurStrength() <= 0) {
			ci.cancel();
			return;
		}
		if (BackdropBlurManager.updateBackdrop(this.minecraft, this.mainRenderTarget, this.resourcePool)) {
			ci.cancel();
		}
	}
}
