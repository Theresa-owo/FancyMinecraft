package net.theresa.fancymc.feature.gui.options

import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.options.AccessibilityOptionsScreen
import net.minecraft.client.gui.screens.options.ChatOptionsScreen
import net.minecraft.client.gui.screens.options.FontOptionsScreen
import net.minecraft.client.gui.screens.options.LanguageSelectScreen
import net.minecraft.client.gui.screens.options.MouseSettingsScreen
import net.minecraft.client.gui.screens.options.OnlineOptionsScreen
import net.minecraft.client.gui.screens.options.OptionsScreen
import net.minecraft.client.gui.screens.options.OptionsSubScreen
import net.minecraft.client.gui.screens.options.SkinCustomizationScreen
import net.minecraft.client.gui.screens.options.SoundOptionsScreen
import net.minecraft.client.gui.screens.options.VideoSettingsScreen
import net.minecraft.client.gui.screens.options.controls.ControlsScreen
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen
import net.theresa.fancymc.feature.gui.VanillaGuiConfig
import net.theresa.fancymc.feature.gui.shared.GuiTakeoverModule
import net.theresa.fancymc.mixin.accessor.LanguageSelectScreenAccessor
import net.theresa.fancymc.mixin.accessor.OptionsScreenAccessor
import net.theresa.fancymc.mixin.accessor.OptionsSubScreenAccessor
import net.theresa.fancymc.ui.ScreenAdapter

/**
 * 统一设置中心原版 GUI 接管模块。
 *
 * 受 [VanillaGuiConfig.enabled] 与 [VanillaGuiConfig.replaceOptionsScreens] 开关控制，
 * 一次性接管全部 12 个原版选项及其子设置屏幕，精准路由至 [FancyOptionsScreen] 对应分区，
 * 并通过只读 Mixin Accessor 完整保留原始 `lastScreen` 与 `options` 引用。
 */
object OptionsTakeoverModule : GuiTakeoverModule {
	override val moduleId: String = "options"

	private fun isEnabled(): Boolean =
		VanillaGuiConfig.enabled && VanillaGuiConfig.replaceOptionsScreens

	override fun createAdapters(): List<ScreenAdapter> = listOf(
		optionsRootAdapter(),
		subScreenAdapter<VideoSettingsScreen>("vanilla_options_video", OptionsTab.VIDEO),
		subScreenAdapter<SoundOptionsScreen>("vanilla_options_sound", OptionsTab.SOUND),
		subScreenAdapter<ControlsScreen>("vanilla_options_controls", OptionsTab.CONTROLS),
		subScreenAdapter<MouseSettingsScreen>("vanilla_options_mouse", OptionsTab.CONTROLS),
		subScreenAdapter<KeyBindsScreen>("vanilla_options_keybinds", OptionsTab.KEYBINDS),
		languageScreenAdapter(),
		subScreenAdapter<SkinCustomizationScreen>("vanilla_options_skin", OptionsTab.SKIN),
		subScreenAdapter<ChatOptionsScreen>("vanilla_options_chat", OptionsTab.CHAT),
		subScreenAdapter<AccessibilityOptionsScreen>("vanilla_options_accessibility", OptionsTab.ACCESSIBILITY),
		subScreenAdapter<FontOptionsScreen>("vanilla_options_font", OptionsTab.ACCESSIBILITY),
		subScreenAdapter<OnlineOptionsScreen>("vanilla_options_online", OptionsTab.ONLINE),
	)

	private fun optionsRootAdapter(): ScreenAdapter = object : ScreenAdapter {
		override val id: String = "vanilla_options_root"

		override fun matches(screen: Screen): Boolean =
			isEnabled() && screen is OptionsScreen

		override fun createReplacement(original: Screen): Screen {
			val acc = (original as Any) as OptionsScreenAccessor
			return FancyOptionsScreen(
				parentScreen = acc.`fancymc$getLastScreen`(),
				options = acc.`fancymc$getOptions`(),
				initialTab = OptionsTab.GENERAL,
			)
		}
	}

	private fun languageScreenAdapter(): ScreenAdapter = object : ScreenAdapter {
		override val id: String = "vanilla_options_language"

		override fun matches(screen: Screen): Boolean =
			isEnabled() && screen is LanguageSelectScreen

		override fun createReplacement(original: Screen): Screen {
			val subAcc = (original as Any) as OptionsSubScreenAccessor
			val langAcc = (original as Any) as LanguageSelectScreenAccessor
			return FancyOptionsScreen(
				parentScreen = subAcc.`fancymc$getLastScreen`(),
				options = subAcc.`fancymc$getOptions`(),
				initialTab = OptionsTab.LANGUAGE,
				customLanguageManager = langAcc.`fancymc$getLanguageManager`(),
			)
		}
	}

	private inline fun <reified S : OptionsSubScreen> subScreenAdapter(
		adapterId: String,
		tab: OptionsTab,
	): ScreenAdapter = object : ScreenAdapter {
		override val id: String = adapterId

		override fun matches(screen: Screen): Boolean =
			isEnabled() && screen is S

		override fun createReplacement(original: Screen): Screen {
			val acc = (original as Any) as OptionsSubScreenAccessor
			return FancyOptionsScreen(
				parentScreen = acc.`fancymc$getLastScreen`(),
				options = acc.`fancymc$getOptions`(),
				initialTab = tab,
			)
		}
	}
}
