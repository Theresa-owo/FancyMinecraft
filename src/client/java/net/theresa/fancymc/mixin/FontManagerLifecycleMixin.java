package net.theresa.fancymc.mixin;

import net.minecraft.client.Options;
import net.minecraft.client.gui.font.FontManager;
import net.theresa.fancymc.font.HdFontEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

/**
 * 字体管理器生命周期同步 Mixin：资源包重载、字体选项更新与客户端关闭时安全失效回退引用并重建或释放 FreeType 与 GPU 图集资源。
 */
@Mixin(FontManager.class)
public abstract class FontManagerLifecycleMixin {
	@Inject(method = "reload", at = @At("HEAD"))
	private void fancymc$onFontReload(
			net.minecraft.server.packs.resources.PreparableReloadListener.SharedState sharedState,
			Executor prepareExecutor,
			net.minecraft.server.packs.resources.PreparableReloadListener.PreparationBarrier barrier,
			Executor applyExecutor,
			CallbackInfoReturnable<CompletableFuture<Void>> cir
	) {
		HdFontEngine.INSTANCE.onFontResourcesReloaded();
	}

	@Inject(method = "updateOptions", at = @At("HEAD"))
	private void fancymc$onUpdateFontOptions(Options options, CallbackInfo ci) {
		HdFontEngine.INSTANCE.onFontResourcesReloaded();
	}

	@Inject(method = "close", at = @At("HEAD"))
	private void fancymc$onFontManagerClose(CallbackInfo ci) {
		HdFontEngine.INSTANCE.shutdown();
	}
}
