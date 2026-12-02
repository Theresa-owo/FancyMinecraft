package net.theresa.fancymc.hub.personalization

import net.theresa.fancymc.components.ToastManager
import net.theresa.fancymc.config.FancyConfig
import net.theresa.fancymc.config.LanguageMode
import net.theresa.fancymc.dsl.UiBuilder
import net.theresa.fancymc.feature.FeatureHost
import net.theresa.fancymc.i18n.I18n

/**
 * 个性化分段 5：语言（跟随游戏 / 简体中文 / English 即时热切换）。
 */
object LanguageSection : PersonalizationSection {
	override val id: String = "language"
	override val order: Int = 50
	override val titleKey: String = "fancyminecraft.personalization.language.header"
	override val keywordKeys: List<String> = listOf("fancyminecraft.personalization.language.keywords")

	override fun build(root: UiBuilder, host: FeatureHost) {
		val langModes = LanguageMode.entries
		val langLabels = listOf(
			I18n.tr("fancyminecraft.personalization.language.follow_mc"),
			I18n.tr("fancyminecraft.personalization.language.zh_cn"),
			I18n.tr("fancyminecraft.personalization.language.en_us"),
		)

		root.section(
			header = I18n.tr("fancyminecraft.personalization.language.header"),
			footer = I18n.tr("fancyminecraft.personalization.language.footer"),
		) {
			segmented(
				label = I18n.tr("fancyminecraft.personalization.language.label"),
				options = langLabels,
				selectedIndex = FancyConfig.languageMode.ordinal,
				onChanged = { idx, _ ->
					FancyConfig.languageMode = langModes[idx]
					host.saveConfig()
					host.requestRebuild()
					val currentDisplay = I18n.tr(
						if (I18n.isChinese()) "fancyminecraft.personalization.language.zh_cn"
						else "fancyminecraft.personalization.language.en_us",
					)
					host.notify(
						I18n.tr("fancyminecraft.personalization.language.toast_title"),
						I18n.tr("fancyminecraft.personalization.language.toast_msg", currentDisplay),
						ToastManager.ToastType.SUCCESS,
					)
				},
			)

			navRow(
				title = I18n.tr("fancyminecraft.personalization.language.effective"),
				value = I18n.tr(
					if (I18n.isChinese()) "fancyminecraft.personalization.language.effective_zh"
					else "fancyminecraft.personalization.language.effective_en",
				),
			)
		}
	}
}
