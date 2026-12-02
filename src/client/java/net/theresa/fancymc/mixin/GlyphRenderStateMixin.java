package net.theresa.fancymc.mixin;

import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GlyphRenderState;
import net.theresa.fancymc.font.HdFontEngine;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 为高清字形图集绑定专属采样器（1:1 亚像素绑定 NEAREST，Mipmap 模式绑定三线性 + 4x 各向异性），
 * 同时保留原版字体纹理的默认行为。
 */
@Mixin(GlyphRenderState.class)
public abstract class GlyphRenderStateMixin {
	@Shadow
	@Final
	private TextRenderable renderable;

	@Inject(method = "textureSetup", at = @At("HEAD"), cancellable = true)
	private void fancymc$useHdSamplerForHdGlyph(CallbackInfoReturnable<TextureSetup> cir) {
		GpuTextureView view = this.renderable.textureView();
		GpuSampler hdSampler = HdFontEngine.INSTANCE.getHdSampler(view);
		if (hdSampler != null) {
			cir.setReturnValue(TextureSetup.singleTextureWithLightmap(view, hdSampler));
		}
	}
}
