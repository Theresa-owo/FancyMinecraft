package net.theresa.fancymc.feature.gui.system

import it.unimi.dsi.fastutil.booleans.BooleanConsumer
import net.minecraft.client.gui.screens.ConfirmLinkScreen
import net.minecraft.client.gui.screens.ConfirmScreen
import net.minecraft.client.input.KeyEvent
import net.minecraft.network.chat.CommonComponents
import net.minecraft.network.chat.Component
import net.theresa.fancymc.components.FancyButton
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.dsl.UiBuilder
import net.theresa.fancymc.feature.gui.shared.FancyDialogScreen
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.mixin.accessor.ConfirmLinkScreenAccessor
import net.theresa.fancymc.mixin.accessor.ConfirmScreenAccessor
import net.theresa.fancymc.render.UiIcon
import net.theresa.fancymc.theme.ThemeManager
import java.net.URI

/**
 * 原版 [ConfirmScreen] 玻璃态确认对话框。
 *
 * 完整支持：
 * - 原版 `yesButtonComponent` / `noButtonComponent` 自定义按钮文案；
 * - 原版 `delayTicker` 防误触倒计时锁定与自动解锁；
 * - 解锁后按 `Esc` 精确触发 `callback.accept(false)`。
 */
class FancyConfirmScreen(
	title: Component,
	private val message: Component,
	private val yesButtonComponent: Component,
	private val noButtonComponent: Component,
	private val callback: BooleanConsumer,
	initialDelayTicker: Int = 0,
) : FancyDialogScreen(title) {

	override val dialogMaxWidth: Float = 388f
	override val dialogIcon: UiIcon = UiIcon.ALERT
	override val dialogIconTint: Int get() = ThemeManager.current.warning

	private var delayTicker: Int = initialDelayTicker.coerceAtLeast(0)
	private var responded: Boolean = false
	private var delayBanner: SystemNoticeBanner? = null
	private val footerButtons = ArrayList<FancyButton>(2)

	override fun shouldCloseOnEsc(): Boolean = false

	override fun getNarrationMessage(): Component =
		CommonComponents.joinForNarration(super.getNarrationMessage(), message)

	override fun dialogMessage(): String? = message.string.takeIf { it.isNotBlank() }

	override fun onInitContent() {
		responded = false
		super.onInitContent()
	}

	override fun buildDialogBody(root: UiBuilder) {
		delayBanner = if (delayTicker > 0) {
			root.add(
				SystemNoticeBanner(
					text = SystemDialogSupport.formatUnlockCountdown(delayTicker),
					icon = UiIcon.LOCK,
					tone = SystemNoticeBanner.Tone.ACCENT,
				),
			)
		} else {
			null
		}
	}

	override fun buildDialogActions(actions: MutableList<FancyButton>) {
		footerButtons.clear()
		val unlocked = delayTicker <= 0

		val noBtn = FancyButton(
			text = noButtonComponent.string.ifBlank { CommonComponents.GUI_NO.string },
			variant = FancyButton.Variant.PLAIN,
		) {
			respond(false)
		}.apply {
			enabled = unlocked
		}

		val yesBtn = FancyButton(
			text = yesButtonComponent.string.ifBlank { CommonComponents.GUI_YES.string },
			variant = FancyButton.Variant.FILLED,
		) {
			respond(true)
		}.apply {
			enabled = unlocked
		}

		actions.add(noBtn)
		actions.add(yesBtn)
		footerButtons.add(noBtn)
		footerButtons.add(yesBtn)
	}

	override fun onLayoutContent() {
		super.onLayoutContent()
		SystemDialogSupport.fitFooterButtons(dialogRect, footerButtons)
	}

	override fun tick() {
		super.tick()
		if (delayTicker > 0) {
			delayTicker--
			if (delayTicker == 0) {
				for (btn in footerButtons) btn.enabled = true
				delayBanner?.visible = false
				requestRebuild()
			} else {
				delayBanner?.text = SystemDialogSupport.formatUnlockCountdown(delayTicker)
			}
		}
	}

	override fun onContentKeyPressed(ctx: UiContext, event: KeyEvent): Boolean {
		if (super.onContentKeyPressed(ctx, event)) return true
		if (delayTicker <= 0 && event.isEscape) {
			respond(false)
			return true
		}
		return false
	}

	private fun respond(accepted: Boolean) {
		if (responded) return
		responded = true
		callback.accept(accepted)
	}

	companion object {
		fun fromVanilla(original: ConfirmScreen): FancyConfirmScreen {
			val accessor = (original as Any) as ConfirmScreenAccessor
			val msg = accessor.`fancymc$getMessage`() ?: CommonComponents.EMPTY
			val yesText = accessor.`fancymc$getYesButtonComponent`() ?: CommonComponents.GUI_YES
			val noText = accessor.`fancymc$getNoButtonComponent`() ?: CommonComponents.GUI_NO
			val cb = accessor.`fancymc$getCallback`()
			val delay = accessor.`fancymc$getDelayTicker`()
			return FancyConfirmScreen(
				title = original.title,
				message = msg,
				yesButtonComponent = yesText,
				noButtonComponent = noText,
				callback = cb,
				initialDelayTicker = delay,
			)
		}
	}
}

/**
 * 原版 [ConfirmLinkScreen] 外部链接安全确认对话框。
 *
 * - 使用 [UiIcon.EXTERNAL_LINK] 语义图标徽章；
 * - 凹陷微玻璃详情盒高亮展示完整目标 [URI]（支持超长无空格 URL 自动折行）；
 * - 非受信链接醒目展示柔和警告横幅；
 * - 提供「取消」「复制链接（写入剪贴板并弹全局成功 Toast）」「打开链接」三按钮。
 */
class FancyConfirmLinkScreen(
	title: Component,
	private val message: Component,
	private val url: URI,
	private val showWarning: Boolean,
	private val yesButtonComponent: Component,
	private val noButtonComponent: Component,
	private val callback: BooleanConsumer,
	initialDelayTicker: Int = 0,
) : FancyDialogScreen(title) {

	override val dialogMaxWidth: Float = 432f
	override val dialogIcon: UiIcon = UiIcon.EXTERNAL_LINK
	override val dialogIconTint: Int
		get() = if (showWarning) ThemeManager.current.warning else ThemeManager.current.accent

	private var delayTicker: Int = initialDelayTicker.coerceAtLeast(0)
	private var responded: Boolean = false
	private var delayBanner: SystemNoticeBanner? = null
	private val footerButtons = ArrayList<FancyButton>(3)

	override fun shouldCloseOnEsc(): Boolean = false

	override fun getNarrationMessage(): Component =
		CommonComponents.joinForNarration(super.getNarrationMessage(), message)

	override fun dialogMessage(): String? {
		val msgStr = message.string.trim()
		val urlStr = url.toString().trim()
		// 原版默认构造会将正文设为纯 URL 字符串；此时仅由下方高亮链接盒呈现，避免视觉重复
		if (msgStr.isEmpty() || msgStr == urlStr) return null
		return msgStr
	}

	override fun onInitContent() {
		responded = false
		super.onInitContent()
	}

	override fun buildDialogBody(root: UiBuilder) {
		root.add(
			SystemDetailWell(
				text = url.toString(),
				label = I18n.tr("fancyminecraft.gui.system.link.target_label"),
				highlightAccent = true,
			),
		)

		if (showWarning) {
			root.add(
				SystemNoticeBanner(
					text = Component.translatable("chat.link.warning").string,
					icon = UiIcon.ALERT,
					tone = SystemNoticeBanner.Tone.WARNING,
				),
			)
		}

		delayBanner = if (delayTicker > 0) {
			root.add(
				SystemNoticeBanner(
					text = SystemDialogSupport.formatUnlockCountdown(delayTicker),
					icon = UiIcon.LOCK,
					tone = SystemNoticeBanner.Tone.ACCENT,
				),
			)
		} else {
			null
		}
	}

	override fun buildDialogActions(actions: MutableList<FancyButton>) {
		footerButtons.clear()
		val unlocked = delayTicker <= 0

		val cancelBtn = FancyButton(
			text = noButtonComponent.string.ifBlank { CommonComponents.GUI_CANCEL.string },
			variant = FancyButton.Variant.PLAIN,
		) {
			respond(false)
		}.apply {
			enabled = unlocked
		}

		val copyBtn = FancyButton(
			text = CommonComponents.GUI_COPY_TO_CLIPBOARD.string,
			variant = FancyButton.Variant.TINTED,
			leadingIcon = UiIcon.COPY,
		) {
			copyLinkAndDismiss()
		}.apply {
			enabled = unlocked
		}

		val openBtn = FancyButton(
			text = yesButtonComponent.string.ifBlank { CommonComponents.GUI_OPEN_IN_BROWSER.string },
			variant = FancyButton.Variant.FILLED,
			leadingIcon = UiIcon.EXTERNAL_LINK,
		) {
			respond(true)
		}.apply {
			enabled = unlocked
		}

		actions.add(cancelBtn)
		actions.add(copyBtn)
		actions.add(openBtn)
		footerButtons.add(cancelBtn)
		footerButtons.add(copyBtn)
		footerButtons.add(openBtn)
	}

	override fun onLayoutContent() {
		super.onLayoutContent()
		SystemDialogSupport.fitFooterButtons(dialogRect, footerButtons)
	}

	override fun tick() {
		super.tick()
		if (delayTicker > 0) {
			delayTicker--
			if (delayTicker == 0) {
				for (btn in footerButtons) btn.enabled = true
				delayBanner?.visible = false
				requestRebuild()
			} else {
				delayBanner?.text = SystemDialogSupport.formatUnlockCountdown(delayTicker)
			}
		}
	}

	override fun onContentKeyPressed(ctx: UiContext, event: KeyEvent): Boolean {
		if (super.onContentKeyPressed(ctx, event)) return true
		if (delayTicker <= 0 && event.isEscape) {
			respond(false)
			return true
		}
		return false
	}

	private fun copyLinkAndDismiss() {
		SystemDialogSupport.copyToClipboardWithToast(
			minecraft = minecraft,
			text = url.toString(),
			successMessageKey = "fancyminecraft.gui.system.toast.link_copied",
		)
		respond(false)
	}

	private fun respond(accepted: Boolean) {
		if (responded) return
		responded = true
		callback.accept(accepted)
	}

	companion object {
		fun fromVanilla(original: ConfirmLinkScreen): FancyConfirmLinkScreen {
			val confirmAccessor = (original as Any) as ConfirmScreenAccessor
			val linkAccessor = (original as Any) as ConfirmLinkScreenAccessor
			val msg = confirmAccessor.`fancymc$getMessage`() ?: CommonComponents.EMPTY
			val yesText = confirmAccessor.`fancymc$getYesButtonComponent`() ?: CommonComponents.GUI_OPEN_IN_BROWSER
			val noText = confirmAccessor.`fancymc$getNoButtonComponent`() ?: CommonComponents.GUI_CANCEL
			val cb = confirmAccessor.`fancymc$getCallback`()
			val delay = confirmAccessor.`fancymc$getDelayTicker`()
			val targetUrl = linkAccessor.`fancymc$getUrl`()
			val warning = linkAccessor.`fancymc$getShowWarning`()
			return FancyConfirmLinkScreen(
				title = original.title,
				message = msg,
				url = targetUrl,
				showWarning = warning,
				yesButtonComponent = yesText,
				noButtonComponent = noText,
				callback = cb,
				initialDelayTicker = delay,
			)
		}
	}
}
