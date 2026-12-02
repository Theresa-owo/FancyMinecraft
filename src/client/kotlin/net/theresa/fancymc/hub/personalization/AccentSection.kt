package net.theresa.fancymc.hub.personalization

import net.theresa.fancymc.components.FancyAccentColorPicker
import net.theresa.fancymc.dsl.UiBuilder
import net.theresa.fancymc.feature.FeatureHost
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.theme.ThemeManager

/**
 * 个性化分段 3：强调色（预设色板与自定义颜色）。
 */
object AccentSection : PersonalizationSection {
	private data class AccentDef(val key: String, val i18nKey: String, val color: Int?)

	private val ACCENT_DEFS = listOf(
		AccentDef("auto", "fancyminecraft.accent.auto", null),
		AccentDef("blue", "fancyminecraft.accent.blue", 0xFF2563EB.toInt()),
		AccentDef("purple", "fancyminecraft.accent.purple", 0xFF8B5CF6.toInt()),
		AccentDef("pink", "fancyminecraft.accent.pink", 0xFFEC4899.toInt()),
		AccentDef("red", "fancyminecraft.accent.red", 0xFFEF4444.toInt()),
		AccentDef("orange", "fancyminecraft.accent.orange", 0xFFF59E0B.toInt()),
		AccentDef("yellow", "fancyminecraft.accent.yellow", 0xFFEAB308.toInt()),
		AccentDef("green", "fancyminecraft.accent.green", 0xFF10B981.toInt()),
		AccentDef("graphite", "fancyminecraft.accent.graphite", 0xFF64748B.toInt()),
	)

	override val id: String = "accent"
	override val order: Int = 30
	override val titleKey: String = "fancyminecraft.personalization.accent.header"
	override val keywordKeys: List<String> = listOf("fancyminecraft.personalization.accent.keywords")

	override fun build(root: UiBuilder, host: FeatureHost) {
		val currentAccentKey = ACCENT_DEFS.firstOrNull { it.color == ThemeManager.accentOverride }?.key
			?: if (ThemeManager.accentOverride == 0) "auto" else "custom"

		root.section(
			header = I18n.tr("fancyminecraft.personalization.accent.header"),
			footer = I18n.tr("fancyminecraft.personalization.accent.footer"),
		) {
			val options = ACCENT_DEFS.map {
				FancyAccentColorPicker.AccentOption(it.key, it.color, I18n.tr(it.i18nKey))
			}
			accentPicker(
				label = I18n.tr("fancyminecraft.personalization.accent.palette"),
				options = options,
				selectedKey = currentAccentKey,
				onSelect = { picked ->
					ThemeManager.setAccentOverride(picked.color ?: 0)
					host.saveConfig()
				},
			)

			colorPicker(
				label = I18n.tr("fancyminecraft.personalization.accent.custom"),
				color = if (ThemeManager.accentOverride != 0) ThemeManager.accentOverride else ThemeManager.target.accent,
				onChanged = { argb ->
					ThemeManager.setAccentOverride(argb)
					host.saveConfig()
				},
			)
		}
	}
}
