package net.theresa.fancymc.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.theresa.fancymc.feature.gui.VanillaGuiFeature;
import net.theresa.fancymc.hub.FancyManagerScreen;
import net.theresa.fancymc.i18n.I18n;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 原版标题界面回退入口 Mixin：
 * 当玩家关闭了「标题屏幕接管」或界面总开关时，在原版标题界面左上角保留 FancyMinecraft 入口按钮，
 * 保证随时能够重新打开管理系统并恢复接管。
 */
@Mixin(TitleScreen.class)
public abstract class TitleScreenMixin extends Screen {
	protected TitleScreenMixin(Component title) {
		super(title);
	}

	@Inject(method = "init", at = @At("TAIL"))
	private void fancymc$addFallbackManagerButton(CallbackInfo ci) {
		if (VanillaGuiFeature.shouldReplaceTitleScreen()) {
			return;
		}
		this.addRenderableWidget(
				Button.builder(
						Component.literal(I18n.INSTANCE.tr("fancyminecraft.title.launcher_btn")),
						button -> Minecraft.getInstance().gui.setScreen(new FancyManagerScreen(this))
				).bounds(8, 8, 128, 20).build()
		);
	}
}
