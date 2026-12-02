package net.theresa.fancymc.hub.personalization

import net.theresa.fancymc.config.FancyConfig
import net.theresa.fancymc.config.WindowMaterial
import net.theresa.fancymc.dsl.UiBuilder
import net.theresa.fancymc.feature.FeatureHost
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.theme.ThemeManager
import kotlin.math.roundToInt

/**
 * 个性化分段 2：材质（毛玻璃 / 云母 / 纯色、模糊强度与底色浓度）。
 */
object MaterialSection : PersonalizationSection {
	override val id: String = "material"
	override val order: Int = 20
	override val titleKey: String = "fancyminecraft.personalization.material.header"
	override val keywordKeys: List<String> = listOf("fancyminecraft.personalization.material.keywords")

	override fun build(root: UiBuilder, host: FeatureHost) {
		root.section(
			header = I18n.tr("fancyminecraft.personalization.material.header"),
			footer = I18n.tr("fancyminecraft.personalization.material.footer"),
		) {
			segmented(
				label = I18n.tr("fancyminecraft.personalization.material.surface"),
				options = listOf(
					I18n.tr("fancyminecraft.personalization.material.frosted"),
					I18n.tr("fancyminecraft.personalization.material.mica"),
					I18n.tr("fancyminecraft.personalization.material.solid"),
				),
				selectedIndex = FancyConfig.windowMaterial.ordinal,
				onChanged = { idx, _ ->
					FancyConfig.windowMaterial = WindowMaterial.entries[idx]
					host.saveConfig()
				},
			)

			slider(
				label = I18n.tr("fancyminecraft.personalization.material.blur_strength"),
				min = 10f,
				max = 100f,
				value = FancyConfig.blurStrength.toFloat(),
				step = 1f,
				format = { "${it.roundToInt()}%" },
				onChanged = { v ->
					FancyConfig.blurStrength = v.roundToInt()
					host.saveConfig()
				},
			)

			slider(
				label = I18n.tr("fancyminecraft.personalization.material.opacity"),
				min = 0.45f,
				max = 1.0f,
				value = ThemeManager.windowOpacity,
				step = 0.01f,
				format = { "${(it * 100f).roundToInt()}%" },
				onChanged = { v ->
					ThemeManager.setWindowOpacity(v)
					host.saveConfig()
				},
			)
		}
	}
}
