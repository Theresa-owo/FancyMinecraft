package net.theresa.fancymc.feature.gui

import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.TitleScreen
import net.theresa.fancymc.components.ToastManager
import net.theresa.fancymc.dsl.UiBuilder
import net.theresa.fancymc.feature.FancyFeature
import net.theresa.fancymc.feature.FeatureCategory
import net.theresa.fancymc.feature.FeatureConfigCodec
import net.theresa.fancymc.feature.FeatureHost
import net.theresa.fancymc.feature.FeatureMeta
import net.theresa.fancymc.feature.FeaturePage
import net.theresa.fancymc.feature.gui.ingame.IngameTakeoverModule
import net.theresa.fancymc.feature.gui.multiplayer.MultiplayerTakeoverModule
import net.theresa.fancymc.feature.gui.options.OptionsTakeoverModule
import net.theresa.fancymc.feature.gui.shared.GuiTakeoverModule
import net.theresa.fancymc.feature.gui.system.SystemDialogsTakeoverModule
import net.theresa.fancymc.feature.gui.worlds.WorldsTakeoverModule
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.render.UiIcon
import net.theresa.fancymc.theme.ThemeManager
import net.theresa.fancymc.ui.GuiTakeoverRouter
import net.theresa.fancymc.ui.ScreenAdapter

/**
 * FancyMinecraft 第 2 个正式插件化子功能：原版界面接管（多级子页面标杆示范）。
 *
 * 三级层级示例：
 * - 第 1 层（一级领域）：`画面` 无框图标阵 → `界面`；
 * - 第 2 层（功能根页）：`画面 / 界面` → 总开关 + 受支持界面子页入口列表；
 * - 第 3 层（专项子页）：`画面 / 界面 / 标题屏幕` → 标题屏幕专属参数开关。
 */
object VanillaGuiFeature : FancyFeature {
	const val ID: String = "vanilla_gui"
	const val PAGE_TITLE_SCREEN: String = "title_screen"

	override val meta: FeatureMeta = FeatureMeta(
		id = ID,
		titleKey = "fancyminecraft.feature.vanilla_gui.title",
		summaryKey = "fancyminecraft.feature.vanilla_gui.summary",
		icon = UiIcon.WIDGET,
		category = FeatureCategory.VISUAL,
		order = 20,
		supportsToggle = true,
		keywordKeys = listOf("fancyminecraft.feature.vanilla_gui.keywords"),
	)

	override var enabled: Boolean
		get() = VanillaGuiConfig.enabled
		set(value) {
			VanillaGuiConfig.enabled = value
		}

	/** 判断当前是否应当接管标题屏幕（供 Mixin 与路由适配器共用）。 */
	@JvmStatic
	fun shouldReplaceTitleScreen(): Boolean =
		VanillaGuiConfig.enabled && VanillaGuiConfig.replaceTitleScreen

	override fun setEnabled(enabled: Boolean, host: FeatureHost?) {
		if (VanillaGuiConfig.enabled == enabled) return
		VanillaGuiConfig.enabled = enabled
		host?.saveConfig()
		host?.notify(
			meta.localizedTitle(),
			I18n.tr(
				if (enabled) "fancyminecraft.feature.vanilla_gui.toast.enabled"
				else "fancyminecraft.feature.vanilla_gui.toast.disabled",
			),
			if (enabled) ToastManager.ToastType.SUCCESS else ToastManager.ToastType.WARNING,
		)
	}

	override fun configCodec(): FeatureConfigCodec = VanillaGuiConfig

	/** 全量原版 GUI 接管五大领域插件模块清单。 */
	val takeoverModules: List<GuiTakeoverModule> = listOf(
		WorldsTakeoverModule,
		OptionsTakeoverModule,
		MultiplayerTakeoverModule,
		IngameTakeoverModule,
		SystemDialogsTakeoverModule,
	)

	override fun onInitialize() {
		GuiTakeoverRouter.setGlobalEnabledSupplier { VanillaGuiConfig.enabled }
		GuiTakeoverRouter.setTitleScreenReplacedSupplier { shouldReplaceTitleScreen() }
		GuiTakeoverRouter.register(TitleScreenAdapter)
		for (module in takeoverModules) {
			for (adapter in module.createAdapters()) {
				GuiTakeoverRouter.register(adapter)
			}
		}
	}

	override fun subPages(): List<FeaturePage> = listOf(
		FeaturePage(
			id = PAGE_TITLE_SCREEN,
			titleKey = "fancyminecraft.feature.vanilla_gui.page.title",
			summaryKey = "fancyminecraft.feature.vanilla_gui.page.title_summary",
			icon = UiIcon.WIDGET,
			keywordKeys = listOf("fancyminecraft.feature.vanilla_gui.page.title_keywords"),
			buildContent = { root, host -> buildTitleScreenSettings(root, host) },
		),
	)

	override fun buildSettings(root: UiBuilder, host: FeatureHost) {
		// 1. 界面接管总控
		root.section(
			header = I18n.tr("fancyminecraft.feature.vanilla_gui.section.general"),
			footer = I18n.tr("fancyminecraft.feature.vanilla_gui.section.general_footer"),
		) {
			switch(
				label = I18n.tr("fancyminecraft.feature.vanilla_gui.enable"),
				description = I18n.tr("fancyminecraft.feature.vanilla_gui.enable_desc"),
				checked = enabled,
				onChanged = { on -> setEnabled(on, host) },
			)
		}

		// 2. 分域原版界面接管配置（标题屏幕专项子页 + 五大核心原版 GUI 域热开关）
		root.section(
			header = I18n.tr("fancyminecraft.feature.vanilla_gui.section.screens"),
			footer = I18n.tr("fancyminecraft.feature.vanilla_gui.section.screens_footer"),
		) {
			val statusText = I18n.tr(
				if (VanillaGuiConfig.replaceTitleScreen) "fancyminecraft.common.on" else "fancyminecraft.common.off",
			)
			navRow(
				title = I18n.tr("fancyminecraft.feature.vanilla_gui.page.title"),
				value = statusText,
				icon = UiIcon.WIDGET,
				iconBg = ThemeManager.current.accent,
			) {
				host.pushSubPage(PAGE_TITLE_SCREEN)
			}

			switch(
				label = I18n.tr("fancyminecraft.feature.vanilla_gui.replace_worlds"),
				description = I18n.tr("fancyminecraft.feature.vanilla_gui.replace_worlds_desc"),
				checked = VanillaGuiConfig.replaceWorldScreens,
				onChanged = { on ->
					VanillaGuiConfig.replaceWorldScreens = on
					host.saveConfig()
				},
			)

			switch(
				label = I18n.tr("fancyminecraft.feature.vanilla_gui.replace_options"),
				description = I18n.tr("fancyminecraft.feature.vanilla_gui.replace_options_desc"),
				checked = VanillaGuiConfig.replaceOptionsScreens,
				onChanged = { on ->
					VanillaGuiConfig.replaceOptionsScreens = on
					host.saveConfig()
				},
			)

			switch(
				label = I18n.tr("fancyminecraft.feature.vanilla_gui.replace_multiplayer"),
				description = I18n.tr("fancyminecraft.feature.vanilla_gui.replace_multiplayer_desc"),
				checked = VanillaGuiConfig.replaceMultiplayerScreens,
				onChanged = { on ->
					VanillaGuiConfig.replaceMultiplayerScreens = on
					host.saveConfig()
				},
			)

			switch(
				label = I18n.tr("fancyminecraft.feature.vanilla_gui.replace_ingame"),
				description = I18n.tr("fancyminecraft.feature.vanilla_gui.replace_ingame_desc"),
				checked = VanillaGuiConfig.replaceIngameScreens,
				onChanged = { on ->
					VanillaGuiConfig.replaceIngameScreens = on
					host.saveConfig()
				},
			)

			switch(
				label = I18n.tr("fancyminecraft.feature.vanilla_gui.replace_system"),
				description = I18n.tr("fancyminecraft.feature.vanilla_gui.replace_system_desc"),
				checked = VanillaGuiConfig.replaceSystemDialogs,
				onChanged = { on ->
					VanillaGuiConfig.replaceSystemDialogs = on
					host.saveConfig()
				},
			)
		}
	}

	private fun buildTitleScreenSettings(root: UiBuilder, host: FeatureHost) {
		root.section(
			header = I18n.tr("fancyminecraft.feature.vanilla_gui.section.title"),
			footer = I18n.tr("fancyminecraft.feature.vanilla_gui.section.title_footer"),
		) {
			switch(
				label = I18n.tr("fancyminecraft.feature.vanilla_gui.title_replace"),
				description = I18n.tr("fancyminecraft.feature.vanilla_gui.title_replace_desc"),
				checked = VanillaGuiConfig.replaceTitleScreen,
				onChanged = { on ->
					VanillaGuiConfig.replaceTitleScreen = on
					host.saveConfig()
				},
			)

			switch(
				label = I18n.tr("fancyminecraft.feature.vanilla_gui.title_vanilla_logo"),
				description = I18n.tr("fancyminecraft.feature.vanilla_gui.title_vanilla_logo_desc"),
				checked = VanillaGuiConfig.titleShowVanillaLogo,
				onChanged = { on ->
					VanillaGuiConfig.titleShowVanillaLogo = on
					host.saveConfig()
				},
			)

			switch(
				label = I18n.tr("fancyminecraft.feature.vanilla_gui.title_splash"),
				description = I18n.tr("fancyminecraft.feature.vanilla_gui.title_splash_desc"),
				checked = VanillaGuiConfig.titleShowSplash,
				onChanged = { on ->
					VanillaGuiConfig.titleShowSplash = on
					host.saveConfig()
				},
			)

			switch(
				label = I18n.tr("fancyminecraft.feature.vanilla_gui.title_realms"),
				description = I18n.tr("fancyminecraft.feature.vanilla_gui.title_realms_desc"),
				checked = VanillaGuiConfig.titleShowRealms,
				onChanged = { on ->
					VanillaGuiConfig.titleShowRealms = on
					host.saveConfig()
				},
			)

			switch(
				label = I18n.tr("fancyminecraft.feature.vanilla_gui.title_fps"),
				description = I18n.tr("fancyminecraft.feature.vanilla_gui.title_fps_desc"),
				checked = VanillaGuiConfig.titleShowFpsBadge,
				onChanged = { on ->
					VanillaGuiConfig.titleShowFpsBadge = on
					host.saveConfig()
				},
			)
		}
	}

	/** 第 1 期适配器：拦截原版 [TitleScreen] 并替换为 [FancyTitleScreen]。 */
	private object TitleScreenAdapter : ScreenAdapter {
		override val id: String = "vanilla_title_screen"

		override fun matches(screen: Screen): Boolean =
			screen is TitleScreen && shouldReplaceTitleScreen()

		override fun createReplacement(original: Screen): Screen = FancyTitleScreen()
	}
}
