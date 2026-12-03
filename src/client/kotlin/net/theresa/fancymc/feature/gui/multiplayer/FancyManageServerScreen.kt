package net.theresa.fancymc.feature.gui.multiplayer

import com.mojang.blaze3d.platform.InputConstants
import it.unimi.dsi.fastutil.booleans.BooleanConsumer
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.multiplayer.ServerData
import net.minecraft.client.multiplayer.resolver.ServerAddress
import net.minecraft.network.chat.CommonComponents
import net.minecraft.network.chat.Component
import net.theresa.fancymc.components.FancyButton
import net.theresa.fancymc.components.FancySegmentedControl
import net.theresa.fancymc.components.FancyTextField
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.dsl.UiBuilder
import net.theresa.fancymc.feature.gui.shared.FancyDialogScreen
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.render.UiIcon

/**
 * 接管原版 `ManageServerScreen`（添加/编辑服务器信息）的毛玻璃表单对话框。
 *
 * 完整支持：
 * - 服务器名称与服务器地址输入（实时校验 [ServerAddress.isValidAddress] 控制完成按钮状态）；
 * - 服务器资源包策略三段切换（询问 / 启用 / 禁用，映射 [ServerData.ServerPackStatus]）；
 * - `Tab` 在输入框间快速切焦、`Enter` 快捷提交、`Esc` 或取消触发 `callback.accept(false)`。
 */
class FancyManageServerScreen(
	lastScreen: Screen?,
	dialogTitle: Component,
	private val serverData: ServerData,
	private val callback: BooleanConsumer,
) : FancyDialogScreen(dialogTitle, lastScreen) {

	override val dialogMaxWidth: Float = 392f
	override val dialogIcon: UiIcon = UiIcon.GLOBE

	private var serverName: String = serverData.name
	private var serverIp: String = serverData.ip
	private var packStatus: ServerData.ServerPackStatus = serverData.getResourcePackStatus()
	private var callbackInvoked: Boolean = false

	private var nameField: FancyTextField? = null
	private var ipField: FancyTextField? = null
	private var doneButton: FancyButton? = null

	override fun onInitContent() {
		super.onInitContent()
		val initialFocus = nameField ?: ipField
		if (initialFocus != null) {
			focusedNode = initialFocus
			initialFocus.onFocusChanged(true)
		}
	}

	override fun buildDialogBody(root: UiBuilder) {
		root.section(header = I18n.tr("fancyminecraft.gui.multiplayer.section_server_info")) {
			nameField = control(
				FancyTextField(
					value = serverName,
					placeholder = Component.translatable("selectServer.defaultName").string,
					label = Component.translatable("manageServer.enterName").string,
					maxLength = 128,
					onChanged = { value -> serverName = value },
					onSubmit = {
						if (isAddressValid()) {
							confirmAndSubmit()
						}
					},
				),
			)

			ipField = control(
				FancyTextField(
					value = serverIp,
					placeholder = I18n.tr("fancyminecraft.gui.multiplayer.address_placeholder"),
					label = Component.translatable("manageServer.enterIp").string,
					maxLength = 128,
					onChanged = { value ->
						serverIp = value
						updateDoneButtonState()
					},
					onSubmit = {
						if (isAddressValid()) {
							confirmAndSubmit()
						}
					},
				),
			)

			val initialIndex = PACK_STATUS_ORDER.indexOf(packStatus).coerceAtLeast(0)
			control(
				FancySegmentedControl(
					options = PACK_STATUS_ORDER.map { it.getName().string },
					selectedIndex = initialIndex,
					label = Component.translatable("manageServer.resourcePack").string,
					onChanged = { idx, _ ->
						packStatus = PACK_STATUS_ORDER.getOrElse(idx) { ServerData.ServerPackStatus.PROMPT }
					},
				),
			)
		}
	}

	override fun buildDialogActions(actions: MutableList<FancyButton>) {
		actions.add(
			FancyButton(
				text = CommonComponents.GUI_CANCEL.string,
				variant = FancyButton.Variant.PLAIN,
			) {
				cancelAndClose()
			},
		)
		val done = FancyButton(
			text = CommonComponents.GUI_DONE.string,
			variant = FancyButton.Variant.FILLED,
			leadingIcon = UiIcon.CHECK,
		) {
			confirmAndSubmit()
		}.apply {
			enabled = isAddressValid()
		}
		doneButton = done
		actions.add(done)
	}

	override fun onContentKeyPressed(ctx: UiContext, event: KeyEvent): Boolean {
		if (event.isEscape) {
			cancelAndClose()
			return true
		}
		if (event.key() == InputConstants.KEY_TAB || event.keycode() == InputConstants.KEYCODE_TAB) {
			val target = if (ctx.focusedNode === nameField) ipField else nameField
			if (target != null) {
				ctx.requestFocus(target)
				return true
			}
		}
		if (super.onContentKeyPressed(ctx, event)) return true
		if (event.isConfirmation && isAddressValid()) {
			confirmAndSubmit()
			return true
		}
		return false
	}

	override fun onClose() {
		cancelAndClose()
	}

	private fun isAddressValid(): Boolean = ServerAddress.isValidAddress(serverIp)

	private fun updateDoneButtonState() {
		doneButton?.enabled = isAddressValid()
	}

	private fun confirmAndSubmit() {
		if (callbackInvoked || !isAddressValid()) return
		callbackInvoked = true
		val resolvedName = serverName.ifEmpty { Component.translatable("selectServer.defaultName").string }
		serverData.name = resolvedName
		serverData.ip = serverIp
		serverData.setResourcePackStatus(packStatus)
		callback.accept(true)
	}

	private fun cancelAndClose() {
		if (callbackInvoked) return
		callbackInvoked = true
		callback.accept(false)
		if (minecraft.gui.screen() === this) {
			minecraft.gui.setScreen(parentScreen)
		}
	}

	private companion object {
		val PACK_STATUS_ORDER: List<ServerData.ServerPackStatus> = listOf(
			ServerData.ServerPackStatus.PROMPT,
			ServerData.ServerPackStatus.ENABLED,
			ServerData.ServerPackStatus.DISABLED,
		)
	}
}
