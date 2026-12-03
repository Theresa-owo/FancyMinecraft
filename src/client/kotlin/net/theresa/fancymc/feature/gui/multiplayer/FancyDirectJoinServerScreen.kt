package net.theresa.fancymc.feature.gui.multiplayer

import it.unimi.dsi.fastutil.booleans.BooleanConsumer
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.multiplayer.ServerData
import net.minecraft.client.multiplayer.resolver.ServerAddress
import net.minecraft.network.chat.CommonComponents
import net.minecraft.network.chat.Component
import net.theresa.fancymc.components.FancyButton
import net.theresa.fancymc.components.FancyTextField
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.dsl.UiBuilder
import net.theresa.fancymc.feature.gui.shared.FancyDialogScreen
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.render.UiIcon

/**
 * 接管原版 `DirectJoinServerScreen`（直接连接服务器）的毛玻璃对话框。
 *
 * 完整对齐原版行为：
 * - 初始自动载入 `minecraft.options.lastMpIp` 历史地址；
 * - 实时校验 [ServerAddress.isValidAddress] 控制连接主按钮启用态；
 * - 支持直接按 `Enter` 提交连接，自动持久化 `lastMpIp`、回写 `serverData.ip` 并触发 `callback.accept(true)`；
 * - 取消或按 `Esc` 触发 `callback.accept(false)`。
 */
class FancyDirectJoinServerScreen(
	lastScreen: Screen?,
	private val serverData: ServerData,
	private val callback: BooleanConsumer,
) : FancyDialogScreen(Component.translatable("selectServer.direct"), lastScreen) {

	override val dialogMaxWidth: Float = 368f
	override val dialogIcon: UiIcon = UiIcon.SIGNAL

	private var ipInitialized: Boolean = false
	private var serverIp: String = ""
	private var callbackInvoked: Boolean = false

	private var ipField: FancyTextField? = null
	private var joinButton: FancyButton? = null

	override fun onInitContent() {
		if (!ipInitialized) {
			serverIp = minecraft.options.lastMpIp
			ipInitialized = true
		}
		super.onInitContent()
		ipField?.let { field ->
			focusedNode = field
			field.onFocusChanged(true)
		}
	}

	override fun dialogMessage(): String =
		I18n.tr("fancyminecraft.gui.multiplayer.direct_hint")

	override fun buildDialogBody(root: UiBuilder) {
		root.section(header = I18n.tr("fancyminecraft.gui.multiplayer.section_direct_address")) {
			ipField = control(
				FancyTextField(
					value = serverIp,
					placeholder = I18n.tr("fancyminecraft.gui.multiplayer.address_placeholder"),
					label = Component.translatable("manageServer.enterIp").string,
					maxLength = 128,
					onChanged = { value ->
						serverIp = value
						updateJoinButtonState()
					},
					onSubmit = {
						if (isAddressValid()) {
							confirmAndConnect()
						}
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
		val join = FancyButton(
			text = Component.translatable("selectServer.select").string,
			variant = FancyButton.Variant.FILLED,
			leadingIcon = UiIcon.PLAY,
		) {
			confirmAndConnect()
		}.apply {
			enabled = isAddressValid()
		}
		joinButton = join
		actions.add(join)
	}

	override fun onContentKeyPressed(ctx: UiContext, event: KeyEvent): Boolean {
		if (event.isEscape) {
			cancelAndClose()
			return true
		}
		if (super.onContentKeyPressed(ctx, event)) return true
		if (event.isConfirmation && isAddressValid()) {
			confirmAndConnect()
			return true
		}
		return false
	}

	override fun onClose() {
		cancelAndClose()
	}

	override fun removed() {
		if (ipInitialized) {
			minecraft.options.lastMpIp = serverIp
			minecraft.options.save()
		}
		super.removed()
	}

	private fun isAddressValid(): Boolean = ServerAddress.isValidAddress(serverIp)

	private fun updateJoinButtonState() {
		joinButton?.enabled = isAddressValid()
	}

	private fun confirmAndConnect() {
		if (callbackInvoked || !isAddressValid()) return
		callbackInvoked = true
		minecraft.options.lastMpIp = serverIp
		minecraft.options.save()
		serverData.ip = serverIp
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
}
