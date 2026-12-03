package net.theresa.fancymc.feature.gui.ingame

import net.minecraft.SharedConstants
import net.minecraft.client.gui.screens.ConfirmLinkScreen
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.WinScreen
import net.minecraft.network.chat.CommonComponents
import net.minecraft.network.chat.Component
import net.minecraft.util.CommonLinks
import net.theresa.fancymc.components.FancyButton
import net.theresa.fancymc.core.UiNode
import net.theresa.fancymc.dsl.UiBuilder
import net.theresa.fancymc.feature.gui.shared.FancyWindowScreen
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.render.UiIcon
import net.theresa.fancymc.theme.ThemeManager

/**
 * 致谢、归属与开源许可界面。
 *
 * 优雅呈现 Mojang Studios 版权与当前版本信息，保留原版演职员表（[WinScreen]）以及走 [ConfirmLinkScreen]
 * 外链确认的官方归属与第三方许可链接。
 */
class FancyCreditsScreen(
	lastScreen: Screen?,
) : FancyWindowScreen(Component.translatable("credits_and_attribution.screen.title"), lastScreen) {

	override val maxWindowWidth: Float = 448f
	override val maxWindowHeight: Float = 292f

	override fun headerSubtitle(): String {
		val version = runCatching { SharedConstants.getCurrentVersion().name() }.getOrDefault("26.3")
		return "Minecraft $version"
	}

	override fun buildBody(root: UiBuilder) {
		val t = ThemeManager.current

		root.section(
			header = I18n.tr("fancyminecraft.gui.ingame.credits.section.about"),
			footer = I18n.tr("fancyminecraft.gui.ingame.credits.section.about_footer"),
		) {
			text(
				text = I18n.tr("fancyminecraft.title_screen.copyright"),
				style = TextStyle.BODY_MEDIUM,
				muted = false,
			)
			text(
				text = I18n.tr("fancyminecraft.gui.ingame.credits.mojang_note"),
				style = TextStyle.CAPTION,
				muted = true,
			)
		}

		root.section(
			header = I18n.tr("fancyminecraft.gui.ingame.credits.section.links"),
		) {
			navRow(
				title = Component.translatable("credits_and_attribution.button.credits").string,
				value = I18n.tr("fancyminecraft.gui.ingame.credits.open_roll"),
				icon = UiIcon.SPARKLE,
				iconBg = t.accent,
			) {
				minecraft.gui.setScreen(
					WinScreen(false) {
						minecraft.gui.setScreen(this@FancyCreditsScreen)
					},
				)
			}

			navRow(
				title = Component.translatable("credits_and_attribution.button.attribution").string,
				icon = UiIcon.EXTERNAL_LINK,
				iconBg = t.accent,
			) {
				ConfirmLinkScreen.confirmLinkNow(this@FancyCreditsScreen, CommonLinks.ATTRIBUTION)
			}

			navRow(
				title = Component.translatable("credits_and_attribution.button.licenses").string,
				icon = UiIcon.SHIELD,
				iconBg = t.accent,
			) {
				ConfirmLinkScreen.confirmLinkNow(this@FancyCreditsScreen, CommonLinks.LICENSES)
			}
		}
	}

	override fun buildFooter(left: MutableList<UiNode>, right: MutableList<UiNode>) {
		right += FancyButton(
			text = CommonComponents.GUI_DONE.string,
			variant = FancyButton.Variant.FILLED,
		) {
			onClose()
		}
	}
}
