package net.theresa.fancymc.mixin;

import com.mojang.blaze3d.framegraph.FrameGraphBuilder;
import net.minecraft.client.renderer.PostChain;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

/**
 * 动态降采样 RenderTarget 尺寸支持 Mixin：
 * 在 [PostChain.addToFrame] 创建 `InternalTarget` 的 `RenderTargetDescriptor` 时，
 * 将 `gaussian_blur.json` 中的降采样比例哨兵（`2×2` -> `1/2` 屏，`4×4` -> `1/4` 屏）动态换算为实际分辨率，
 * 使真实 13-tap 高斯模糊仅需原版 `1/16` 像素填充开销即可呈现宽广柔滑的奶油毛玻璃效果。
 */
@Mixin(PostChain.class)
public abstract class PostChainMixin {
	@Unique
	private int fancymc$frameWidth = 0;

	@Unique
	private int fancymc$frameHeight = 0;

	@Inject(method = "addToFrame", at = @At("HEAD"))
	private void fancymc$captureFrameSize(
			FrameGraphBuilder frameGraph,
			int width,
			int height,
			PostChain.TargetBundle targetBundle,
			CallbackInfo ci
	) {
		this.fancymc$frameWidth = width;
		this.fancymc$frameHeight = height;
	}

	@ModifyArgs(
			method = "addToFrame",
			at = @At(
					value = "INVOKE",
					target = "Lcom/mojang/blaze3d/resource/RenderTargetDescriptor;<init>(IILcom/mojang/blaze3d/resource/RenderTargetDescriptor$TextureProperties;Lcom/mojang/blaze3d/resource/RenderTargetDescriptor$TextureProperties;)V"
			)
	)
	private void fancymc$scaleSentinelTargetDimensions(Args args) {
		int w = args.get(0);
		int h = args.get(1);
		if (this.fancymc$frameWidth <= 8 || this.fancymc$frameHeight <= 8) {
			return;
		}
		if (w == 2 && h == 2) {
			args.set(0, Math.max(1, this.fancymc$frameWidth / 2));
			args.set(1, Math.max(1, this.fancymc$frameHeight / 2));
		} else if (w == 4 && h == 4) {
			args.set(0, Math.max(1, this.fancymc$frameWidth / 4));
			args.set(1, Math.max(1, this.fancymc$frameHeight / 4));
		}
	}
}
