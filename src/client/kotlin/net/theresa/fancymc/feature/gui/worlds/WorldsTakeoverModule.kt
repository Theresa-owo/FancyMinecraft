package net.theresa.fancymc.feature.gui.worlds

import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen
import net.minecraft.client.gui.screens.worldselection.EditWorldScreen
import net.minecraft.client.gui.screens.worldselection.OptimizeWorldScreen
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen
import net.theresa.fancymc.feature.gui.VanillaGuiConfig
import net.theresa.fancymc.feature.gui.shared.GuiTakeoverModule
import net.theresa.fancymc.mixin.accessor.EditWorldScreenAccessor
import net.theresa.fancymc.mixin.accessor.OptimizeWorldScreenAccessor
import net.theresa.fancymc.mixin.accessor.SelectWorldScreenAccessor
import net.theresa.fancymc.ui.ScreenAdapter

/**
 * 单人世界域原版 GUI 接管模块。
 *
 * 受 [VanillaGuiConfig.enabled] 与 [VanillaGuiConfig.replaceWorldScreens] 双重热开关控制，
 * 接管单人世界全链路 4 个核心原版界面：
 * - [SelectWorldScreen] -> [FancySelectWorldScreen]
 * - [CreateWorldScreen] -> [FancyCreateWorldScreen]
 * - [EditWorldScreen] -> [FancyEditWorldScreen]
 * - [OptimizeWorldScreen] -> [FancyOptimizeWorldScreen]
 */
object WorldsTakeoverModule : GuiTakeoverModule {
	override val moduleId: String = "worlds"

	private fun isWorldTakeoverEnabled(): Boolean =
		VanillaGuiConfig.enabled && VanillaGuiConfig.replaceWorldScreens

	override fun createAdapters(): List<ScreenAdapter> = listOf(
		SelectWorldAdapter,
		CreateWorldAdapter,
		EditWorldAdapter,
		OptimizeWorldAdapter,
	)

	private object SelectWorldAdapter : ScreenAdapter {
		override val id: String = "worlds_select_world"

		override fun matches(screen: Screen): Boolean =
			screen is SelectWorldScreen && isWorldTakeoverEnabled()

		override fun createReplacement(original: Screen): Screen {
			val lastScreen = ((original as Any) as SelectWorldScreenAccessor).`fancymc$getLastScreen`()
			return FancySelectWorldScreen(lastScreen)
		}
	}

	private object CreateWorldAdapter : ScreenAdapter {
		override val id: String = "worlds_create_world"

		override fun matches(screen: Screen): Boolean =
			screen is CreateWorldScreen && isWorldTakeoverEnabled()

		override fun createReplacement(original: Screen): Screen =
			FancyCreateWorldScreen(original as CreateWorldScreen)
	}

	private object EditWorldAdapter : ScreenAdapter {
		override val id: String = "worlds_edit_world"

		override fun matches(screen: Screen): Boolean =
			screen is EditWorldScreen && isWorldTakeoverEnabled()

		override fun createReplacement(original: Screen): Screen {
			val accessor = (original as Any) as EditWorldScreenAccessor
			return FancyEditWorldScreen(
				levelAccess = accessor.`fancymc$getLevelAccess`(),
				callback = accessor.`fancymc$getCallback`(),
			)
		}
	}

	private object OptimizeWorldAdapter : ScreenAdapter {
		override val id: String = "worlds_optimize_world"

		override fun matches(screen: Screen): Boolean =
			screen is OptimizeWorldScreen && isWorldTakeoverEnabled()

		override fun createReplacement(original: Screen): Screen {
			val accessor = (original as Any) as OptimizeWorldScreenAccessor
			return FancyOptimizeWorldScreen(
				screenTitle = original.title,
				upgrader = accessor.`fancymc$getUpgrader`(),
				callback = accessor.`fancymc$getCallback`(),
			)
		}
	}
}
