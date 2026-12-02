package net.theresa.fancymc.hub.personalization

import net.theresa.fancymc.components.FancyAlertDialog
import net.theresa.fancymc.components.FancyButton
import net.theresa.fancymc.components.ToastManager
import net.theresa.fancymc.config.FancyConfig
import net.theresa.fancymc.dsl.UiBuilder
import net.theresa.fancymc.feature.FeatureHost
import net.theresa.fancymc.i18n.I18n

/**
 * 个性化分段 7：配置（本地文件路径、即时保存与恢复默认）。
 */
object ConfigSection : PersonalizationSection {
	override val id: String = "config"
	override val order: Int = 70
	override val titleKey: String = "fancyminecraft.personalization.config.header"
	override val keywordKeys: List<String> = listOf("fancyminecraft.personalization.config.keywords")

	override fun build(root: UiBuilder, host: FeatureHost) {
		root.section(
			header = I18n.tr("fancyminecraft.personalization.config.header"),
		) {
			navRow(
				title = I18n.tr("fancyminecraft.personalization.config.path"),
				value = "config/fancyminecraft/settings.json",
			)

			buttonRow {
				button(I18n.tr("fancyminecraft.personalization.config.btn_reset"), variant = FancyButton.Variant.DESTRUCTIVE) {
					FancyAlertDialog(
						title = I18n.tr("fancyminecraft.personalization.config.reset_title"),
						message = I18n.tr("fancyminecraft.personalization.config.reset_msg"),
						confirmText = I18n.tr("fancyminecraft.common.confirm"),
						cancelText = I18n.tr("fancyminecraft.common.cancel"),
						destructive = true,
						onConfirm = {
							FancyConfig.resetAll()
							host.requestRebuild()
							host.notify(
								I18n.tr("fancyminecraft.personalization.config.reset_done_title"),
								I18n.tr("fancyminecraft.personalization.config.reset_done_msg"),
								ToastManager.ToastType.WARNING,
							)
						},
					).show(host.interactionContext())
				}
				button(I18n.tr("fancyminecraft.personalization.config.btn_save"), variant = FancyButton.Variant.FILLED) {
					host.saveConfig()
					host.notify(
						I18n.tr("fancyminecraft.personalization.config.saved_title"),
						I18n.tr("fancyminecraft.personalization.config.saved_msg"),
						ToastManager.ToastType.SUCCESS,
					)
				}
			}
		}
	}
}
