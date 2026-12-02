package net.theresa.fancymc.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.theresa.fancymc.hub.FancyManagerScreen;
import net.theresa.fancymc.i18n.I18n;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 标题界面 Mixin：在主菜单左上角注入多语言一键进入 FancyMinecraft 管理界面按钮。
 */
@Mixin(TitleScreen.class)
public abstract class TitleScreenMixin extends Screen {
	protected TitleScreenMixin(Component title) {
		super(title);
	}

	@Inject(method = "init", at = @At("TAIL"))
	private void fancymc$addManagerLauncherButton(CallbackInfo ci) {
		this.addRenderableWidget(
				Button.builder(
						Component.literal(I18n.INSTANCE.tr("fancyminecraft.title.launcher_btn")),
						button -> Minecraft.getInstance().gui.setScreen(new FancyManagerScreen(this))
				).bounds(8, 8, 128, 20).build()
		);
	}
}
