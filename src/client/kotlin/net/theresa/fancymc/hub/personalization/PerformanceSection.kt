package net.theresa.fancymc.hub.personalization

import net.theresa.fancymc.config.FancyConfig
import net.theresa.fancymc.dsl.UiBuilder
import net.theresa.fancymc.feature.FeatureHost
import net.theresa.fancymc.i18n.I18n

/**
 * 个性化分段 6：性能（菜单帧率限制与快捷键入口说明）。
 */
object PerformanceSection : PersonalizationSection {
	override val id: String = "performance"
	override val order: Int = 60
	override val titleKey: String = "fancyminecraft.personalization.performance.header"
	override val keywordKeys: List<String> = listOf("fancyminecraft.personalization.performance.keywords")

	override fun build(root: UiBuilder, host: FeatureHost) {
		root.section(
			header = I18n.tr("fancyminecraft.personalization.performance.header"),
			footer = I18n.tr("fancyminecraft.personalization.performance.footer"),
		) {
			switch(
				label = I18n.tr("fancyminecraft.personalization.performance.uncap_fps"),
				description = I18n.tr("fancyminecraft.personalization.performance.uncap_fps_desc"),
				checked = FancyConfig.uncapMenuFps,
				onChanged = { on ->
					FancyConfig.uncapMenuFps = on
					host.saveConfig()
				},
			)

			navRow(
				title = I18n.tr("fancyminecraft.personalization.performance.hotkey"),
				value = I18n.tr("fancyminecraft.personalization.performance.hotkey_value"),
			)
		}
	}
}
