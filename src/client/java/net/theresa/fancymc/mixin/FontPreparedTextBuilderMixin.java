package net.theresa.fancymc.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.theresa.fancymc.font.HdFontConfig;
import net.theresa.fancymc.font.HdFontEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 4-Phase 水平亚像素精确排版 Mixin：
 * 拦截 `Font$PreparedTextBuilder.accept(int, Style, int)`，按照逻辑游标所在物理像素的 1/4 亚像素相位
 * 抽取对应预设偏置的高清字形并锁定至整物理像素栅格，彻底解决标题界面与按钮中字母竖画粗细忽大忽小问题。
 */
@Mixin(targets = "net.minecraft.client.gui.Font$PreparedTextBuilder")
public abstract class FontPreparedTextBuilderMixin {
	@Unique
	private static final Identifier FANCYMC_DEFAULT_FONT = Identifier.withDefaultNamespace("default");

	@Unique
	private static final Identifier FANCYMC_UNIFORM_FONT = Identifier.withDefaultNamespace("uniform");

	@Shadow
	private float x;

	@Shadow
	private float y;

	@Shadow
	public abstract boolean accept(int index, Style style, BakedGlyph glyph);

	@Inject(method = "accept(ILnet/minecraft/network/chat/Style;I)Z", at = @At("HEAD"), cancellable = true)
	private void fancymc$applySubpixelPhasePlacement(
			int index,
			Style style,
			int codePoint,
			CallbackInfoReturnable<Boolean> cir
	) {
		if (!HdFontEngine.INSTANCE.isSubpixelActive()) {
			return;
		}
		if (codePoint < 0x20 || (codePoint >= 0xE000 && codePoint <= 0xF8FF)) {
			return;
		}
		if (style.isObfuscated()) {
			return;
		}
		FontDescription fontDesc = style.getFont();
		if (fontDesc instanceof FontDescription.Resource res) {
			Identifier id = res.id();
			boolean supported = id.equals(FANCYMC_DEFAULT_FONT)
					|| (HdFontConfig.INSTANCE.getOverrideUniform() && id.equals(FANCYMC_UNIFORM_FONT));
			if (!supported) {
				return;
			}
		} else if (!fontDesc.equals(FontDescription.DEFAULT)) {
			return;
		}

		float origX = this.x;
		float origY = this.y;
		float gScale = Math.max(1, Minecraft.getInstance().getWindow().getGuiScale());
		float physX = origX * gScale;
		float snappedPhys = (float) Math.floor(physX + 0.125f);
		int phase = Math.clamp(Math.round((physX - snappedPhys) * 4.0f), 0, 3);

		BakedGlyph hdGlyph = HdFontEngine.INSTANCE.tryGetSubpixelGlyph(codePoint, phase);
		if (hdGlyph == null) {
			return;
		}

		this.x = snappedPhys / gScale;
		this.y = (float) Math.round(origY * gScale) / gScale;
		boolean result = this.accept(index, style, hdGlyph);
		this.x = origX + hdGlyph.info().getAdvance(style.isBold());
		this.y = origY;
		cir.setReturnValue(result);
	}
}
