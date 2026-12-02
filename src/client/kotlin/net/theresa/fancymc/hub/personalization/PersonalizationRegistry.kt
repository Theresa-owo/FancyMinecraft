package net.theresa.fancymc.hub.personalization

import net.theresa.fancymc.components.FancyActionSheet
import net.theresa.fancymc.components.ToastManager
import net.theresa.fancymc.config.FancyConfig
import net.theresa.fancymc.dsl.UiBuilder
import net.theresa.fancymc.feature.FeatureHost
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.theme.ThemeManager

/**
 * 「个性化」配置分段注册与装配中心。
 */
object PersonalizationRegistry {
	private val defaultSections: List<PersonalizationSection> = listOf(
		ThemeSection,
		MaterialSection,
		AccentSection,
		MotionSection,
		LanguageSection,
		PerformanceSection,
		ConfigSection,
	)

	/** 返回按顺序排布的全部个性化配置分段。 */
	fun all(): List<PersonalizationSection> = defaultSections.sortedBy { it.order }

	/** 将全部分段依次构建到目标 [UiBuilder] 中。 */
	fun buildAll(root: UiBuilder, host: FeatureHost) {
		for (section in all()) {
			section.build(root, host)
		}
	}

	/** 弹出供顶栏主题按钮复用的快捷主题切换面板。 */
	fun showThemeActionSheet(host: FeatureHost) {
		FancyActionSheet(
			title = I18n.tr("fancyminecraft.theme.sheet.title"),
			message = I18n.tr("fancyminecraft.theme.sheet.message"),
			actions = ThemeManager.presets.map { preset ->
				FancyActionSheet.SheetAction(preset.localizedName()) {
					ThemeManager.setTheme(preset)
					FancyConfig.syncFromRuntimeAndSave()
					host.requestRebuild()
					host.notify(
						I18n.tr("fancyminecraft.theme.toast.title"),
						I18n.tr("fancyminecraft.theme.toast.switched", preset.localizedName()),
						ToastManager.ToastType.ACCENT,
					)
				}
			},
			cancelText = I18n.tr("fancyminecraft.common.cancel"),
		).show(host.interactionContext())
	}
}
