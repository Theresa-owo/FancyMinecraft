package net.theresa.fancymc.feature.gui.multiplayer

import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen
import net.minecraft.client.input.KeyEvent
import net.minecraft.network.chat.CommonComponents
import net.minecraft.network.chat.Component
import net.theresa.fancymc.components.FancyButton
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.dsl.UiBuilder
import net.theresa.fancymc.feature.gui.shared.FancyDialogScreen
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.render.UiIcon
import net.theresa.fancymc.theme.ThemeManager

/**
 * 接管原版 `SafetyScreen`（第三方多人游戏在线安全提示）的毛玻璃对话框。
 *
 * 展示原版在线安全正文，提供「不再显示此界面」开关（同步至 `options.skipMultiplayerWarning`），
 * 点击「继续」后持久化设置并平滑进入多人游戏界面。
 */
class FancySafetyWarningScreen(
	private val previous: Screen?,
	warningTitle: Component = Component.translatable("multiplayerWarning.header"),
	private val warningMessage: Component = Component.translatable("multiplayerWarning.message"),
	private val checkLabel: Component = Component.translatable("multiplayerWarning.check"),
) : FancyDialogScreen(warningTitle, previous) {

	override val dialogMaxWidth: Float = 408f
	override val dialogIcon: UiIcon = UiIcon.SHIELD
	override val dialogIconTint: Int
		get() = ThemeManager.current.warning

	private var stateInitialized: Boolean = false
	private var skipWarning: Boolean = false

	override fun onInitContent() {
		if (!stateInitialized) {
			skipWarning = minecraft.options.skipMultiplayerWarning
			stateInitialized = true
		}
		super.onInitContent()
	}

	override fun dialogMessage(): String = warningMessage.string

	override fun buildDialogBody(root: UiBuilder) {
		root.section(header = I18n.tr("fancyminecraft.gui.multiplayer.safety_preference")) {
			switch(
				label = checkLabel.string,
				checked = skipWarning,
				onChanged = { checked -> skipWarning = checked },
			)
		}
	}

	override fun buildDialogActions(actions: MutableList<FancyButton>) {
		actions.add(
			FancyButton(
				text = CommonComponents.GUI_BACK.string,
				variant = FancyButton.Variant.PLAIN,
			) {
				onClose()
			},
		)
		actions.add(
			FancyButton(
				text = CommonComponents.GUI_PROCEED.string,
				variant = FancyButton.Variant.FILLED,
				leadingIcon = UiIcon.PLAY,
			) {
				proceedToMultiplayer()
			},
		)
	}

	override fun onContentKeyPressed(ctx: UiContext, event: KeyEvent): Boolean {
		if (super.onContentKeyPressed(ctx, event)) return true
		if (event.isConfirmation) {
			proceedToMultiplayer()
			return true
		}
		return false
	}

	private fun proceedToMultiplayer() {
		if (skipWarning) {
			minecraft.options.skipMultiplayerWarning = true
			minecraft.options.save()
		}
		minecraft.gui.setScreen(JoinMultiplayerScreen(previous ?: net.minecraft.client.gui.screens.TitleScreen()))
	}
}
