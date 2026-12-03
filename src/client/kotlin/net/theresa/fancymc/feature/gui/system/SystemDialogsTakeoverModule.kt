package net.theresa.fancymc.feature.gui.system

import net.minecraft.client.gui.screens.AlertScreen
import net.minecraft.client.gui.screens.BackupConfirmScreen
import net.minecraft.client.gui.screens.ConfirmLinkScreen
import net.minecraft.client.gui.screens.ConfirmScreen
import net.minecraft.client.gui.screens.DisconnectedScreen
import net.minecraft.client.gui.screens.ErrorScreen
import net.minecraft.client.gui.screens.GenericMessageScreen
import net.minecraft.client.gui.screens.OutOfMemoryScreen
import net.minecraft.client.gui.screens.Screen
import net.theresa.fancymc.feature.gui.VanillaGuiConfig
import net.theresa.fancymc.feature.gui.shared.GuiTakeoverModule
import net.theresa.fancymc.ui.ScreenAdapter

/**
 * 系统弹窗与过渡界面域接管插件模块。
 *
 * 稳健边界声明：
 * - 精确接管全部 8 类交互 / 展示型系统弹窗与纯消息过渡屏（`ConfirmLinkScreen`、`ConfirmScreen`、
 *   `BackupConfirmScreen`、`DisconnectedScreen`、`AlertScreen`、`ErrorScreen`、`OutOfMemoryScreen`、
 *   `GenericMessageScreen`），其中 `ConfirmLinkScreen` 严格位于 `ConfirmScreen` 之前匹配，
 *   并采用精确类比对避免误伤第三方 Mod 覆写了自定义控件的派生子类；
 * - 显式保留原版 `ConnectScreen`、`ProgressScreen`、`LevelLoadingScreen`，避免触碰 Netty 异步连接线程
 *   与服务端 `ProgressListener` 外部强引用状态机，确保零断连与零卡加载风险。
 */
object SystemDialogsTakeoverModule : GuiTakeoverModule {
	override val moduleId: String = "system"

	private fun isEnabled(): Boolean =
		VanillaGuiConfig.enabled && VanillaGuiConfig.replaceSystemDialogs

	override fun createAdapters(): List<ScreenAdapter> = listOf(
		ConfirmLinkScreenAdapter,
		ConfirmScreenAdapter,
		BackupConfirmScreenAdapter,
		DisconnectedScreenAdapter,
		AlertScreenAdapter,
		ErrorScreenAdapter,
		OutOfMemoryScreenAdapter,
		GenericMessageScreenAdapter,
	)

	/** 必须排在 [ConfirmScreenAdapter] 之前，因为 [ConfirmLinkScreen] 继承自 [ConfirmScreen]。 */
	private object ConfirmLinkScreenAdapter : ScreenAdapter {
		override val id: String = "vanilla_confirm_link_screen"

		override fun matches(screen: Screen): Boolean =
			isEnabled() && screen.javaClass == ConfirmLinkScreen::class.java

		override fun createReplacement(original: Screen): Screen =
			FancyConfirmLinkScreen.fromVanilla(original as ConfirmLinkScreen)
	}

	/** 仅精确匹配 [ConfirmScreen] 本体，避免误接管含自定义控件的特化子类。 */
	private object ConfirmScreenAdapter : ScreenAdapter {
		override val id: String = "vanilla_confirm_screen"

		override fun matches(screen: Screen): Boolean =
			isEnabled() && screen.javaClass == ConfirmScreen::class.java

		override fun createReplacement(original: Screen): Screen =
			FancyConfirmScreen.fromVanilla(original as ConfirmScreen)
	}

	private object BackupConfirmScreenAdapter : ScreenAdapter {
		override val id: String = "vanilla_backup_confirm_screen"

		override fun matches(screen: Screen): Boolean =
			isEnabled() && screen.javaClass == BackupConfirmScreen::class.java

		override fun createReplacement(original: Screen): Screen =
			FancyBackupConfirmScreen.fromVanilla(original as BackupConfirmScreen)
	}

	private object DisconnectedScreenAdapter : ScreenAdapter {
		override val id: String = "vanilla_disconnected_screen"

		override fun matches(screen: Screen): Boolean =
			isEnabled() && screen.javaClass == DisconnectedScreen::class.java

		override fun createReplacement(original: Screen): Screen =
			FancyDisconnectedScreen.fromVanilla(original as DisconnectedScreen)
	}

	private object AlertScreenAdapter : ScreenAdapter {
		override val id: String = "vanilla_alert_screen"

		override fun matches(screen: Screen): Boolean =
			isEnabled() && screen.javaClass == AlertScreen::class.java

		override fun createReplacement(original: Screen): Screen =
			FancyAlertScreen.fromVanilla(original as AlertScreen)
	}

	private object ErrorScreenAdapter : ScreenAdapter {
		override val id: String = "vanilla_error_screen"

		override fun matches(screen: Screen): Boolean =
			isEnabled() && screen.javaClass == ErrorScreen::class.java

		override fun createReplacement(original: Screen): Screen =
			FancyErrorScreen.fromVanilla(original as ErrorScreen)
	}

	private object OutOfMemoryScreenAdapter : ScreenAdapter {
		override val id: String = "vanilla_out_of_memory_screen"

		override fun matches(screen: Screen): Boolean =
			isEnabled() && screen.javaClass == OutOfMemoryScreen::class.java

		override fun createReplacement(original: Screen): Screen =
			FancyOutOfMemoryScreen()
	}

	private object GenericMessageScreenAdapter : ScreenAdapter {
		override val id: String = "vanilla_generic_message_screen"

		override fun matches(screen: Screen): Boolean =
			isEnabled() && screen.javaClass == GenericMessageScreen::class.java

		override fun createReplacement(original: Screen): Screen =
			FancyGenericMessageScreen.fromVanilla(original as GenericMessageScreen)
	}
}
