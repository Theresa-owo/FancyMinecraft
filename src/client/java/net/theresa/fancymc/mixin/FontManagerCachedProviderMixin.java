package net.theresa.fancymc.mixin;

import net.minecraft.client.gui.GlyphSource;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import net.theresa.fancymc.font.HdFontConfig;
import net.theresa.fancymc.font.HdFontEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 全局字体源接管 Mixin：
 * 拦截 `FontManager$CachedFontProvider.getGlyphSource` 与 `invalidate`，
 * 对 `minecraft:default` 与 `minecraft:uniform` 包装高清字形代理源，并在资源重载/选项变更时同步失效旧默认回退源。
 */
@Mixin(targets = "net.minecraft.client.gui.font.FontManager$CachedFontProvider")
public abstract class FontManagerCachedProviderMixin {
	@Shadow
	private boolean nonFishyOnly;

	@Unique
	private static final Identifier FANCYMC_DEFAULT_FONT = Identifier.withDefaultNamespace("default");

	@Unique
	private static final Identifier FANCYMC_UNIFORM_FONT = Identifier.withDefaultNamespace("uniform");

	@Inject(method = "invalidate", at = @At("HEAD"))
	private void fancymc$onProviderInvalidated(CallbackInfo ci) {
		HdFontEngine.INSTANCE.invalidateDefaultFallbackSource();
	}

	@Inject(method = "getGlyphSource", at = @At("RETURN"), cancellable = true)
	private void fancymc$wrapGlobalHdFont(FontDescription description, CallbackInfoReturnable<GlyphSource> cir) {
		if (!(description instanceof FontDescription.Resource resource)) {
			return;
		}
		Identifier id = resource.id();
		boolean isDefault = id.equals(FANCYMC_DEFAULT_FONT);
		boolean shouldWrap = isDefault
				|| (HdFontConfig.INSTANCE.getOverrideUniform() && id.equals(FANCYMC_UNIFORM_FONT));
		if (!shouldWrap) {
			return;
		}
		GlyphSource original = cir.getReturnValue();
		if (original != null) {
			boolean updateDefaultFallback = isDefault && !this.nonFishyOnly;
			cir.setReturnValue(HdFontEngine.INSTANCE.wrapGlobalSource(original, updateDefaultFallback));
		}
	}
}
