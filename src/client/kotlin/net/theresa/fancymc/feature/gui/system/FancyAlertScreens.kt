package net.theresa.fancymc.feature.gui.system

import net.minecraft.client.gui.screens.AlertScreen
import net.minecraft.client.gui.screens.ErrorScreen
import net.minecraft.client.gui.screens.TitleScreen
import net.minecraft.network.chat.CommonComponents
import net.minecraft.network.chat.Component
import net.theresa.fancymc.components.FancyButton
import net.theresa.fancymc.dsl.UiBuilder
import net.theresa.fancymc.feature.gui.shared.FancyDialogScreen
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.mixin.accessor.AlertScreenAccessor
import net.theresa.fancymc.mixin.accessor.ErrorScreenAccessor
import net.theresa.fancymc.render.UiIcon
import net.theresa.fancymc.theme.ThemeManager

/**
 * 原版 [AlertScreen] 玻璃态提示弹窗。
 *
 * 完整复用原版 `messageText`、`okButton`、`callback` 与 `shouldCloseOnEsc` 语义。
 */
class FancyAlertScreen(
	title: Component,
	private val messageText: Component,
	private val okButtonText: Component,
	private val callback: Runnable,
	private val allowEscClose: Boolean,
) : FancyDialogScreen(title) {

	override val dialogMaxWidth: Float = 388f
	override val dialogIcon: UiIcon = UiIcon.INFO
	override val dialogIconTint: Int get() = ThemeManager.current.accent

	private var callbackDispatched: Boolean = false
	private val footerButtons = ArrayList<FancyButton>(1)

	override fun shouldCloseOnEsc(): Boolean = allowEscClose

	override fun getNarrationMessage(): Component =
		CommonComponents.joinForNarration(super.getNarrationMessage(), messageText)

	override fun dialogMessage(): String? = messageText.string.takeIf { it.isNotBlank() }

	override fun onInitContent() {
		callbackDispatched = false
		super.onInitContent()
	}

	override fun buildDialogActions(actions: MutableList<FancyButton>) {
		footerButtons.clear()
		val okBtn = FancyButton(
			text = okButtonText.string.ifBlank { CommonComponents.GUI_BACK.string },
			variant = FancyButton.Variant.FILLED,
		) {
			dispatchCallback()
		}
		actions.add(okBtn)
		footerButtons.add(okBtn)
	}

	override fun onLayoutContent() {
		super.onLayoutContent()
		SystemDialogSupport.fitFooterButtons(dialogRect, footerButtons)
	}

	override fun onClose() {
		if (!allowEscClose) return
		dispatchCallback()
	}

	private fun dispatchCallback() {
		if (callbackDispatched) return
		callbackDispatched = true
		callback.run()
	}

	companion object {
		fun fromVanilla(original: AlertScreen): FancyAlertScreen {
			val accessor = (original as Any) as AlertScreenAccessor
			return FancyAlertScreen(
				title = original.title,
				messageText = accessor.`fancymc$getMessageText`() ?: CommonComponents.EMPTY,
				okButtonText = accessor.`fancymc$getOkButton`() ?: CommonComponents.GUI_BACK,
				callback = accessor.`fancymc$getCallback`(),
				allowEscClose = accessor.`fancymc$getShouldCloseOnEsc`(),
			)
		}
	}
}

/**
 * 原版 [ErrorScreen] 玻璃态错误提示对话框。
 *
 * 采用危红柔和语义图标与凹陷微玻璃错误详情槽（零刺眼大红块），并提供一键复制与安全返回。
 */
class FancyErrorScreen(
	title: Component,
	private val messageText: Component,
) : FancyDialogScreen(title) {

	override val dialogMaxWidth: Float = 408f
	override val dialogIcon: UiIcon = UiIcon.ALERT
	override val dialogIconTint: Int get() = ThemeManager.current.danger

	private val footerButtons = ArrayList<FancyButton>(2)

	override fun shouldCloseOnEsc(): Boolean = false

	override fun getNarrationMessage(): Component =
		CommonComponents.joinForNarration(super.getNarrationMessage(), messageText)

	override fun buildDialogBody(root: UiBuilder) {
		val content = messageText.string.trim()
		if (content.isNotEmpty()) {
			root.add(
				SystemDetailWell(
					text = content,
					label = I18n.tr("fancyminecraft.gui.system.error.details_label"),
				),
			)
		}
	}

	override fun buildDialogActions(actions: MutableList<FancyButton>) {
		footerButtons.clear()

		val details = messageText.string.trim()
		if (details.isNotEmpty()) {
			val copyBtn = FancyButton(
				text = I18n.tr("fancyminecraft.gui.system.error.copy_details"),
				variant = FancyButton.Variant.PLAIN,
				leadingIcon = UiIcon.COPY,
			) {
				SystemDialogSupport.copyToClipboardWithToast(
					minecraft = minecraft,
					text = "${title.string}\n$details",
					successMessageKey = "fancyminecraft.gui.system.toast.error_copied",
				)
			}
			actions.add(copyBtn)
			footerButtons.add(copyBtn)
		}

		val backBtn = FancyButton(
			text = CommonComponents.GUI_BACK.string,
			variant = FancyButton.Variant.FILLED,
		) {
			minecraft.gui.setScreen(null)
		}
		actions.add(backBtn)
		footerButtons.add(backBtn)
	}

	override fun onLayoutContent() {
		super.onLayoutContent()
		SystemDialogSupport.fitFooterButtons(dialogRect, footerButtons)
	}

	companion object {
		fun fromVanilla(original: ErrorScreen): FancyErrorScreen {
			val accessor = (original as Any) as ErrorScreenAccessor
			return FancyErrorScreen(
				title = original.title,
				messageText = accessor.`fancymc$getMessageText`() ?: CommonComponents.EMPTY,
			)
		}
	}
}

/**
 * 原版 [net.minecraft.client.gui.screens.OutOfMemoryScreen] 内存不足应急恢复对话框。
 *
 * 零额外纹理与重资源分配，清晰说明内存不足原因并提供「退出游戏」与「返回标题屏幕」两项安全出口。
 */
class FancyOutOfMemoryScreen : FancyDialogScreen(Component.translatable("outOfMemory.title")) {

	override val dialogMaxWidth: Float = 420f
	override val dialogIcon: UiIcon = UiIcon.ALERT
	override val dialogIconTint: Int get() = ThemeManager.current.danger

	private val footerButtons = ArrayList<FancyButton>(2)

	override fun shouldCloseOnEsc(): Boolean = false

	override fun dialogMessage(): String = Component.translatable("outOfMemory.message").string

	override fun buildDialogBody(root: UiBuilder) {
		root.add(
			SystemNoticeBanner(
				text = I18n.tr("fancyminecraft.gui.system.oom.hint"),
				icon = UiIcon.INFO,
				tone = SystemNoticeBanner.Tone.WARNING,
			),
		)
	}

	override fun buildDialogActions(actions: MutableList<FancyButton>) {
		footerButtons.clear()

		val quitBtn = FancyButton(
			text = Component.translatable("menu.quit").string,
			variant = FancyButton.Variant.DESTRUCTIVE,
			leadingIcon = UiIcon.POWER,
		) {
			minecraft.stop()
		}

		val toTitleBtn = FancyButton(
			text = CommonComponents.GUI_TO_TITLE.string,
			variant = FancyButton.Variant.FILLED,
		) {
			minecraft.gui.setScreen(TitleScreen())
		}

		actions.add(quitBtn)
		actions.add(toTitleBtn)
		footerButtons.add(quitBtn)
		footerButtons.add(toTitleBtn)
	}

	override fun onLayoutContent() {
		super.onLayoutContent()
		SystemDialogSupport.fitFooterButtons(dialogRect, footerButtons)
	}
}
