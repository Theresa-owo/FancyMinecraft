package net.theresa.fancymc.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.theresa.fancymc.demo.FancyDemoScreen;
import net.theresa.fancymc.i18n.I18n;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 标题界面 Mixin：在主菜单左上角注入动态多语言一键进入 FancyMinecraft 设置工作台按钮。
 */
@Mixin(TitleScreen.class)
public abstract class TitleScreenMixin extends Screen {
	protected TitleScreenMixin(Component title) {
		super(title);
	}

	@Inject(method = "init", at = @At("TAIL"))
	private void fancymc$addDemoLauncherButton(CallbackInfo ci) {
		this.addRenderableWidget(
				Button.builder(
						Component.literal(I18n.INSTANCE.tr("title.launcher_btn")),
						button -> Minecraft.getInstance().gui.setScreen(new FancyDemoScreen(this))
				).bounds(8, 8, 146, 20).build()
		);
	}
}
