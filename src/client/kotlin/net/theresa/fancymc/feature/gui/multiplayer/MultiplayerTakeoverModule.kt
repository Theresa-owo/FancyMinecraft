package net.theresa.fancymc.feature.gui.multiplayer

import net.minecraft.client.gui.screens.DirectJoinServerScreen
import net.minecraft.client.gui.screens.ManageServerScreen
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen
import net.minecraft.client.gui.screens.multiplayer.SafetyScreen
import net.minecraft.network.chat.Component
import net.theresa.fancymc.feature.gui.VanillaGuiConfig
import net.theresa.fancymc.feature.gui.shared.GuiTakeoverModule
import net.theresa.fancymc.mixin.accessor.DirectJoinServerScreenAccessor
import net.theresa.fancymc.mixin.accessor.JoinMultiplayerScreenAccessor
import net.theresa.fancymc.mixin.accessor.ManageServerScreenAccessor
import net.theresa.fancymc.mixin.accessor.SafetyScreenAccessor
import net.theresa.fancymc.mixin.accessor.WarningScreenAccessor
import net.theresa.fancymc.ui.ScreenAdapter

/**
 * 多人联机业务域原版 GUI 接管模块。
 *
 * 受 [VanillaGuiConfig.enabled] 与 [VanillaGuiConfig.replaceMultiplayerScreens] 联合开关控制，
 * 接管原版多人联机全流程界面：
 * - [JoinMultiplayerScreen] -> [FancyMultiplayerScreen]
 * - [ManageServerScreen] -> [FancyManageServerScreen]
 * - [DirectJoinServerScreen] -> [FancyDirectJoinServerScreen]
 * - [SafetyScreen] -> [FancySafetyWarningScreen]
 */
object MultiplayerTakeoverModule : GuiTakeoverModule {
	override val moduleId: String = "multiplayer"

	private fun isEnabled(): Boolean =
		VanillaGuiConfig.enabled && VanillaGuiConfig.replaceMultiplayerScreens

	override fun createAdapters(): List<ScreenAdapter> = listOf(
		JoinMultiplayerAdapter,
		ManageServerAdapter,
		DirectJoinServerAdapter,
		SafetyScreenAdapter,
	)

	private object JoinMultiplayerAdapter : ScreenAdapter {
		override val id: String = "multiplayer_join_screen"

		override fun matches(screen: Screen): Boolean =
			isEnabled() && screen is JoinMultiplayerScreen

		override fun createReplacement(original: Screen): Screen {
			val accessor = (original as Any) as JoinMultiplayerScreenAccessor
			return FancyMultiplayerScreen(accessor.`fancymc$getLastScreen`())
		}
	}

	private object ManageServerAdapter : ScreenAdapter {
		override val id: String = "multiplayer_manage_server_screen"

		override fun matches(screen: Screen): Boolean =
			isEnabled() && screen is ManageServerScreen

		override fun createReplacement(original: Screen): Screen {
			val accessor = (original as Any) as ManageServerScreenAccessor
			return FancyManageServerScreen(
				lastScreen = accessor.`fancymc$getLastScreen`(),
				dialogTitle = original.title,
				serverData = accessor.`fancymc$getServerData`(),
				callback = accessor.`fancymc$getCallback`(),
			)
		}
	}

	private object DirectJoinServerAdapter : ScreenAdapter {
		override val id: String = "multiplayer_direct_join_screen"

		override fun matches(screen: Screen): Boolean =
			isEnabled() && screen is DirectJoinServerScreen

		override fun createReplacement(original: Screen): Screen {
			val accessor = (original as Any) as DirectJoinServerScreenAccessor
			return FancyDirectJoinServerScreen(
				lastScreen = accessor.`fancymc$getLastScreen`(),
				serverData = accessor.`fancymc$getServerData`(),
				callback = accessor.`fancymc$getCallback`(),
			)
		}
	}

	private object SafetyScreenAdapter : ScreenAdapter {
		override val id: String = "multiplayer_safety_screen"

		override fun matches(screen: Screen): Boolean =
			isEnabled() && screen is SafetyScreen

		override fun createReplacement(original: Screen): Screen {
			val safetyAccessor = (original as Any) as SafetyScreenAccessor
			val warningAccessor = (original as Any) as WarningScreenAccessor
			return FancySafetyWarningScreen(
				previous = safetyAccessor.`fancymc$getPrevious`(),
				warningTitle = original.title,
				warningMessage = warningAccessor.`fancymc$getMessage`()
					?: Component.translatable("multiplayerWarning.message"),
				checkLabel = warningAccessor.`fancymc$getCheck`()
					?: Component.translatable("multiplayerWarning.check"),
			)
		}
	}
}
