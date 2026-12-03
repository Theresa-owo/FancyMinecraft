package net.theresa.fancymc.feature.gui.system

import com.mojang.blaze3d.Blaze3D
import net.minecraft.client.gui.screens.ConfirmLinkScreen
import net.minecraft.client.gui.screens.DisconnectedScreen
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.TitleScreen
import net.minecraft.network.DisconnectionDetails
import net.minecraft.network.chat.CommonComponents
import net.minecraft.network.chat.Component
import net.theresa.fancymc.components.FancyButton
import net.theresa.fancymc.components.ToastManager
import net.theresa.fancymc.dsl.UiBuilder
import net.theresa.fancymc.feature.gui.shared.FancyDialogScreen
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.mixin.accessor.DisconnectedScreenAccessor
import net.theresa.fancymc.render.UiIcon
import net.theresa.fancymc.theme.ThemeManager
import java.net.URI
import java.nio.file.Path

/**
 * 原版 [DisconnectedScreen] 玻璃态断开连接详情对话框。
 *
 * - 凹陷微玻璃详情盒完整呈现 `DisconnectionDetails.reason()`（支持长文本自动折行与滚动）；
 * - 若附带服务器错误报告链接或本地报告文件，收纳于微玻璃诊断分组中，经由安全确认或系统文件管理器打开；
 * - 底部提供「复制原因」与安全返回主按钮（遵循联机权限策略并兜底回退 [TitleScreen]）。
 */
class FancyDisconnectedScreen(
	title: Component,
	private val returnTarget: Screen?,
	private val details: DisconnectionDetails,
	private val buttonText: Component,
) : FancyDialogScreen(title) {

	override val dialogMaxWidth: Float = 432f
	override val dialogIcon: UiIcon = UiIcon.ALERT
	override val dialogIconTint: Int get() = ThemeManager.current.danger

	private val footerButtons = ArrayList<FancyButton>(2)

	override fun shouldCloseOnEsc(): Boolean = false

	override fun getNarrationMessage(): Component =
		CommonComponents.joinForNarration(title, details.reason())

	override fun buildDialogBody(root: UiBuilder) {
		val reasonText = details.reason().string.ifBlank { title.string }
		root.add(
			SystemDetailWell(
				text = reasonText,
				label = I18n.tr("fancyminecraft.gui.system.disconnect.reason_label"),
			),
		)

		val bugReportUri: URI? = details.bugReportLink().orElse(null)
		val reportPath: Path? = details.report().orElse(null)
		if (bugReportUri != null || reportPath != null) {
			root.section(header = I18n.tr("fancyminecraft.gui.system.disconnect.diagnostics_header")) {
				if (bugReportUri != null) {
					navRow(
						title = Component.translatable("gui.report_to_server").string,
						value = bugReportUri.host.orEmpty(),
						icon = UiIcon.EXTERNAL_LINK,
					) {
						ConfirmLinkScreen.confirmLinkNow(this@FancyDisconnectedScreen, bugReportUri, false)
					}
				}
				if (reportPath != null) {
					navRow(
						title = Component.translatable("gui.open_report_dir").string,
						value = reportPath.fileName?.toString().orEmpty(),
						icon = UiIcon.FOLDER,
					) {
						openReportDirectory(reportPath)
					}
				}
			}
		}
	}

	override fun buildDialogActions(actions: MutableList<FancyButton>) {
		footerButtons.clear()

		val copyReasonBtn = FancyButton(
			text = I18n.tr("fancyminecraft.gui.system.disconnect.copy_reason"),
			variant = FancyButton.Variant.TINTED,
			leadingIcon = UiIcon.COPY,
		) {
			SystemDialogSupport.copyToClipboardWithToast(
				minecraft = minecraft,
				text = details.reason().string.ifBlank { title.string },
				successMessageKey = "fancyminecraft.gui.system.toast.reason_copied",
			)
		}

		val allowsMultiplayer = runCatching { minecraft.allowsMultiplayer() }.getOrDefault(true)
		val primaryLabel = if (allowsMultiplayer) {
			buttonText.string.ifBlank { Component.translatable("gui.toTitle").string }
		} else {
			Component.translatable("gui.toTitle").string
		}
		val returnBtn = FancyButton(
			text = primaryLabel,
			variant = FancyButton.Variant.FILLED,
		) {
			navigateBack(allowsMultiplayer)
		}

		actions.add(copyReasonBtn)
		actions.add(returnBtn)
		footerButtons.add(copyReasonBtn)
		footerButtons.add(returnBtn)
	}

	override fun onLayoutContent() {
		super.onLayoutContent()
		SystemDialogSupport.fitFooterButtons(dialogRect, footerButtons)
	}

	private fun openReportDirectory(reportPath: Path) {
		val targetDir = reportPath.parent ?: reportPath
		val opened = runCatching { Blaze3D.openPath(targetDir) }.isSuccess
		if (opened) {
			ToastManager.global.push(
				I18n.tr("fancyminecraft.gui.system.toast.opened_dir_title"),
				I18n.tr("fancyminecraft.gui.system.toast.report_dir_opened"),
				ToastManager.ToastType.INFO,
			)
		} else {
			ToastManager.global.push(
				I18n.tr("fancyminecraft.gui.system.toast.action_failed_title"),
				I18n.tr("fancyminecraft.gui.system.toast.open_dir_failed"),
				ToastManager.ToastType.WARNING,
			)
		}
	}

	private fun navigateBack(allowsMultiplayer: Boolean) {
		val nextScreen = if (allowsMultiplayer && returnTarget != null) {
			returnTarget
		} else {
			TitleScreen()
		}
		minecraft.gui.setScreen(nextScreen)
	}

	companion object {
		fun fromVanilla(original: DisconnectedScreen): FancyDisconnectedScreen {
			val accessor = (original as Any) as DisconnectedScreenAccessor
			val parent = accessor.`fancymc$getParent`()
			val details = accessor.`fancymc$getDetails`() ?: DisconnectionDetails(original.title)
			val btnText = accessor.`fancymc$getButtonText`() ?: Component.translatable("gui.toMenu")
			return FancyDisconnectedScreen(
				title = original.title,
				returnTarget = parent,
				details = details,
				buttonText = btnText,
			)
		}
	}
}
