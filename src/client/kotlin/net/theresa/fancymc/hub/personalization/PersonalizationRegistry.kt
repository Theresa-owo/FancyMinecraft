package net.theresa.fancymc.hub.personalization

import net.theresa.fancymc.components.FancyActionSheet
import net.theresa.fancymc.components.FancyPopoverMenu
import net.theresa.fancymc.components.ToastManager
import net.theresa.fancymc.config.FancyConfig
import net.theresa.fancymc.core.Rect
import net.theresa.fancymc.dsl.UiBuilder
import net.theresa.fancymc.feature.FeatureHost
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.theme.ThemeManager
import net.theresa.fancymc.theme.UiTheme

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

	/** 弹出供顶栏 / 标题屏幕复用的精巧锚定主题切换气泡菜单。 */
	fun showThemePopover(
		host: FeatureHost,
		anchor: Rect,
		placement: FancyPopoverMenu.Placement = FancyPopoverMenu.Placement.BELOW_RIGHT,
		owner: Any = "theme_popover",
	) {
		val currentId = ThemeManager.target.id
		FancyPopoverMenu(
			entries = ThemeManager.presets.map { preset ->
				FancyPopoverMenu.MenuItem(
					label = preset.localizedName(),
					selected = preset.id == currentId,
					swatchArgb = themePreviewSwatch(preset),
					onClick = {
						if (preset.id != ThemeManager.target.id) {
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
				)
			},
			anchor = anchor,
			placement = placement,
			minWidth = 104f,
			maxWidth = 148f,
		).show(host.interactionContext(), owner)
	}

	private fun themePreviewSwatch(preset: UiTheme): Int = when (preset.id) {
		UiTheme.LIGHT.id -> 0xFFF4F6FA.toInt()
		UiTheme.DARK.id -> 0xFF2C2C30.toInt()
		UiTheme.MIDNIGHT.id -> 0xFF121215.toInt()
		else -> preset.windowBg
	}

	/** 兼容保留：以弹窗形式切换主题（常规场景请优先使用 [showThemePopover]）。 */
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
