package net.theresa.fancymc.hub.personalization

import net.theresa.fancymc.components.ToastManager
import net.theresa.fancymc.dsl.UiBuilder
import net.theresa.fancymc.feature.FeatureHost
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.theme.ThemeManager

/**
 * 个性化分段 1：主题（浅色 / 深色 / 午夜）。
 */
object ThemeSection : PersonalizationSection {
	override val id: String = "theme"
	override val order: Int = 10
	override val titleKey: String = "fancyminecraft.personalization.theme.header"
	override val keywordKeys: List<String> = listOf("fancyminecraft.personalization.theme.keywords")

	override fun build(root: UiBuilder, host: FeatureHost) {
		root.section(
			header = I18n.tr("fancyminecraft.personalization.theme.header"),
			footer = I18n.tr("fancyminecraft.personalization.theme.footer"),
		) {
			appearancePicker(
				themes = ThemeManager.presets,
				selectedId = ThemeManager.target.id,
				onSelect = { chosen ->
					ThemeManager.setTheme(chosen)
					host.saveConfig()
					host.notify(
						I18n.tr("fancyminecraft.theme.toast.title"),
						I18n.tr("fancyminecraft.theme.toast.switched", chosen.localizedName()),
						ToastManager.ToastType.ACCENT,
					)
				},
			)
		}
	}
}
