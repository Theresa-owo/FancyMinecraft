package net.theresa.fancymc.feature.gui.ingame

import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.multiplayer.RestrictionsScreen
import net.minecraft.client.gui.screens.options.HasDifficultyReaction
import net.minecraft.client.gui.screens.options.HasGamemasterPermissionReaction
import net.minecraft.client.gui.screens.options.InWorldGameRulesScreen
import net.minecraft.network.chat.CommonComponents
import net.minecraft.network.chat.Component
import net.minecraft.server.MinecraftServer
import net.minecraft.server.permissions.Permissions
import net.minecraft.world.Difficulty
import net.minecraft.world.level.GameType
import net.minecraft.world.level.Level
import net.theresa.fancymc.components.FancyAlertDialog
import net.theresa.fancymc.components.FancyButton
import net.theresa.fancymc.components.FancyTextField
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiNode
import net.theresa.fancymc.dsl.TextNode
import net.theresa.fancymc.dsl.UiBuilder
import net.theresa.fancymc.feature.gui.shared.FancyWindowScreen
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.render.UiIcon
import net.theresa.fancymc.theme.ThemeManager
import net.theresa.fancymc.theme.UiTokens

/**
 * MC 26.3 世界选项与局域网开放屏幕。
 *
 * 状态管理与提交协议由 [WorldOptionsController] 独立托管，本类专注构建清晰的分组表单与实时状态联动，
 * 并实现 [HasGamemasterPermissionReaction] / [HasDifficultyReaction] 响应服务端权限与难度变更。
 */
class FancyWorldOptionsScreen(
	lastScreen: Screen?,
	private val level: Level,
) : FancyWindowScreen(Component.translatable("options.worldOptions.title"), lastScreen),
	HasGamemasterPermissionReaction,
	HasDifficultyReaction {

	override val maxWindowWidth: Float = 540f
	override val maxWindowHeight: Float = 400f

	private val controller = WorldOptionsController(level)
	private var portErrorNode: TextNode? = null
	private var applyButton: FancyButton? = null
	private var footerStatusNode: InlineStatusLabel? = null

	override fun headerSubtitle(): String? {
		val server = controller.singleplayerServer(minecraft) ?: return minecraft.currentServer?.name
		val worldName = runCatching { server.worldData.levelName }.getOrDefault("")
		return if (server.isPublished) {
			I18n.tr("fancyminecraft.gui.ingame.pause.lan_active", worldName, server.port)
		} else {
			worldName.ifBlank { null }
		}
	}

	override fun onInitContent() {
		controller.ensureInitialized(minecraft)
		super.onInitContent()
	}

	private fun refreshLiveStatusNodes() {
		applyButton?.enabled = controller.hasApplicableChanges()
		val err = controller.portErrorMessage
		portErrorNode?.let { node ->
			node.text = err ?: I18n.tr("fancyminecraft.gui.ingame.world_options.port_hint", controller.port)
			node.customColor = if (err != null) ThemeManager.current.danger else null
			node.muted = err == null
		}
		footerStatusNode?.let { node ->
			val nextStatus = controller.statusText()
			val changed = node.text != nextStatus
			node.text = nextStatus
			node.danger = err != null
			if (changed) {
				onLayoutContent()
			}
		}
	}

	override fun buildBody(root: UiBuilder) {
		val server = controller.singleplayerServer(minecraft)
		val isOwner = controller.isSingleplayerOwner(minecraft, server)
		val isHardcore = server?.isHardcore == true || level.levelData.isHardcore
		val canDiff = controller.canEditDifficulty(minecraft, server)
		val hasGmPerm = controller.hasGamemasterPermission(minecraft)

		// 1. 常规世界设置
		root.section(header = Component.translatable("options.worldOptions.general.title").string) {
			segmented(
				options = Difficulty.entries.map { it.displayName.string },
				selectedIndex = Difficulty.entries.indexOf(controller.wantedDifficulty).coerceAtLeast(0),
				label = Component.translatable("options.difficulty").string,
			) { idx, _ ->
				controller.wantedDifficulty = Difficulty.entries[idx]
				refreshLiveStatusNodes()
			}.apply {
				enabled = canDiff
				if (!canDiff) {
					tooltip = when {
						level.levelData.isDifficultyLocked -> Component.translatable("options.worldOptions.difficulty.disabled.locked.tooltip").string
						level.levelData.isHardcore -> Component.translatable("options.worldOptions.difficulty.disabled.hardcore.tooltip").string
						else -> Component.translatable("options.worldOptions.difficulty.disabled.operator.tooltip").string
					}
				}
			}

			switch(
				label = Component.translatable("difficulty.lock.title").string,
				checked = controller.wantedDifficultyLocked,
				description = I18n.tr("fancyminecraft.gui.ingame.world_options.lock_difficulty_desc"),
			) { locked ->
				controller.wantedDifficultyLocked = locked
				refreshLiveStatusNodes()
			}.apply {
				enabled = canDiff && !controller.initialDifficultyLocked
			}

			if (isOwner && server != null) {
				val modes = GameType.entries
				val modeLabels = modes.map { it.shortDisplayName.string }
				val modeEditable = !isHardcore && hasGmPerm

				controller.wantedDefaultGameMode?.let { curDefault ->
					segmented(
						options = modeLabels,
						selectedIndex = modes.indexOf(curDefault).coerceAtLeast(0),
						label = Component.translatable("options.worldOptions.game_mode").string,
					) { idx, _ ->
						controller.wantedDefaultGameMode = modes[idx]
						refreshLiveStatusNodes()
					}.apply {
						enabled = modeEditable
						tooltip = modeTooltip(isHardcore, hasGmPerm, "options.worldOptions.game_mode.tooltip")
					}
				}

				controller.wantedPersonalGameMode?.let { curPersonal ->
					segmented(
						options = modeLabels,
						selectedIndex = modes.indexOf(curPersonal).coerceAtLeast(0),
						label = Component.translatable("options.worldOptions.personal_game_mode").string,
					) { idx, _ ->
						controller.wantedPersonalGameMode = modes[idx]
						refreshLiveStatusNodes()
					}.apply {
						enabled = modeEditable
						tooltip = modeTooltip(isHardcore, hasGmPerm, "options.worldOptions.personal_game_mode.tooltip")
					}
				}

				val allowCmdEditable = !server.isDemo && (
					!server.isHardcore ||
						minecraft.player?.permissions()?.hasPermission(Permissions.COMMANDS_OWNER) == true
					)
				switch(
					label = Component.translatable("selectWorld.allowCommands").string,
					checked = controller.wantedAllowCommands == true,
					description = Component.translatable("options.worldOptions.allow_commands.tooltip").string,
				) { allowed ->
					controller.onAllowCommandsToggled(server, allowed)
					requestRebuild()
				}.apply {
					enabled = allowCmdEditable
					if (!allowCmdEditable) {
						tooltip = Component.translatable(
							if (server.isDemo) "options.worldOptions.allow_commands.disabled.demo.tooltip"
							else "options.worldOptions.allow_commands.disabled.tooltip",
						).string
					}
				}
			}
		}

		// 2. 游戏规则与聊天限制快捷跳转
		root.section(header = I18n.tr("fancyminecraft.gui.ingame.world_options.section.advanced")) {
			val player = minecraft.player
			val rulesEnabled = !isHardcore && hasGmPerm && player != null
			navRow(
				title = Component.translatable("editGamerule.inGame.button").string,
				value = if (rulesEnabled) "" else I18n.tr("fancyminecraft.gui.ingame.world_options.unavailable"),
				icon = UiIcon.SLIDERS,
				onClick = if (rulesEnabled) {
					{
						minecraft.gui.setScreen(
							InWorldGameRulesScreen(
								player.connection,
								{ minecraft.gui.setScreen(this@FancyWorldOptionsScreen) },
								this@FancyWorldOptionsScreen,
							),
						)
					}
				} else {
					null
				},
			)
			navRow(
				title = Component.translatable("restrictions_screen.button").string,
				icon = UiIcon.SHIELD,
				onClick = if (player != null) {
					{ minecraft.gui.setScreen(RestrictionsScreen(this@FancyWorldOptionsScreen, player.chatAbilities())) }
				} else {
					null
				},
			)
		}

		// 3. 本地单人局域网开放区
		if (server != null) {
			val lanOn = controller.wantedMultiplayerScope == MinecraftServer.MultiplayerScope.LAN
			root.section(
				header = Component.translatable("options.worldOptions.multiplayer.title").string,
				footer = controller.wantedMultiplayerScope.tooltip.string,
			) {
				switch(
					label = Component.translatable("menu.multiplayerOptions.lan").string,
					checked = lanOn,
					description = MinecraftServer.MultiplayerScope.LAN.tooltip.string,
				) { enabledLan ->
					controller.onLanScopeToggled(server, enabledLan)
					requestRebuild()
				}

				control(
					FancyTextField(
						value = if (lanOn) controller.portInputText else "",
						placeholder = if (lanOn) controller.port.toString() else Component.translatable("lanServer.port").string,
						label = Component.translatable("lanServer.port").string,
						maxLength = 5,
						showClearButton = lanOn,
						onChanged = { input ->
							controller.onPortTextChanged(input)
							refreshLiveStatusNodes()
						},
					).apply { enabled = lanOn },
				)

				portErrorNode = text(
					text = controller.portErrorMessage ?: I18n.tr("fancyminecraft.gui.ingame.world_options.port_hint", controller.port),
					style = TextStyle.CAPTION,
					muted = controller.portErrorMessage == null,
					color = if (controller.portErrorMessage != null) ThemeManager.current.danger else null,
				)

				val guestCmdEditable = lanOn && controller.wantedAllowCommands == true
				switch(
					label = Component.translatable("options.worldOptions.guest.command_access").string,
					checked = controller.wantedGuestCommandAccess,
					description = Component.translatable("options.worldOptions.guest.command_access.tooltip").string,
				) { allowed ->
					controller.onGuestCommandAccessToggled(server, allowed)
					requestRebuild()
				}.apply {
					enabled = guestCmdEditable
					if (!guestCmdEditable) {
						tooltip = Component.translatable(
							if (!lanOn) "options.worldOptions.guest.command_access.disabled.scope.tooltip"
							else "options.worldOptions.guest.command_access.disabled.commands.tooltip",
						).string
					}
				}

				val forceModeEditable = lanOn && !controller.wantedGuestCommandAccess && !server.isHardcore
				switch(
					label = Component.translatable("options.worldOptions.guest.force_game_mode").string,
					checked = controller.wantedForceGameMode,
					description = Component.translatable(
						if (controller.wantedForceGameMode) "options.worldOptions.guest.force_game_mode.on.tooltip"
						else "options.worldOptions.guest.force_game_mode.off.tooltip",
					).string,
				) { forced ->
					controller.wantedForceGameMode = forced
					refreshLiveStatusNodes()
				}.apply {
					enabled = forceModeEditable
				}
			}
		}
	}

	private fun modeTooltip(hardcore: Boolean, hasPerm: Boolean, normalKey: String): String = when {
		hardcore -> Component.translatable("options.worldOptions.game_mode.disabled.tooltip").string
		!hasPerm -> Component.translatable("options.worldOptions.game_mode.disabled.operator.tooltip").string
		else -> Component.translatable(normalKey).string
	}

	override fun buildFooter(left: MutableList<UiNode>, right: MutableList<UiNode>) {
		val status = InlineStatusLabel(
			text = controller.statusText(),
			danger = controller.portErrorMessage != null,
		)
		footerStatusNode = status
		left += status

		right += FancyButton(CommonComponents.GUI_CANCEL.string, FancyButton.Variant.PLAIN) { onClose() }
		val apply = FancyButton(
			text = Component.translatable("menu.multiplayerOptions.applyChanges").string,
			variant = FancyButton.Variant.FILLED,
		) {
			onApplyClicked()
		}.apply {
			enabled = controller.hasApplicableChanges()
		}
		applyButton = apply
		right += apply
	}

	private fun onApplyClicked() {
		if (!controller.hasApplicableChanges()) return
		if (controller.needsLockConfirmation()) {
			FancyAlertDialog(
				title = Component.translatable("difficulty.lock.title").string,
				message = Component.translatable("difficulty.lock.question", controller.wantedDifficulty.displayName).string,
				confirmText = CommonComponents.GUI_YES.string,
				cancelText = CommonComponents.GUI_NO.string,
				destructive = true,
				onConfirm = {
					controller.applyChanges(minecraft)
					finishCloseImmediately()
				},
			).show(createInteractionContext(), owner = "world_options_lock_confirm")
			return
		}
		controller.applyChanges(minecraft)
		finishCloseImmediately()
	}

	override fun onDifficultyChanged() {
		controller.onDifficultyUpdatedFromServer()
		requestRebuild()
	}

	override fun onGamemasterPermissionChanged(hasPermission: Boolean) {
		if (!hasPermission && !minecraft.hasSingleplayerServer()) {
			minecraft.gui.setScreen(parentScreen)
			val next = minecraft.gui.screen()
			if (next is HasGamemasterPermissionReaction) {
				next.onGamemasterPermissionChanged(false)
			}
			return
		}
		requestRebuild()
	}

	/** 底栏左侧自适配自然宽度的状态文本节点（避免被固定窄宽截断端口错误提示）。 */
	private class InlineStatusLabel(
		var text: String,
		var danger: Boolean = false,
	) : UiNode() {
		init {
			preferredHeight = UiTokens.CONTROL_H
		}

		override fun measureHeight(availableWidth: Float): Float = UiTokens.CONTROL_H

		override fun measureNaturalWidth(): Float =
			(FancyButton.estimateCaptionWidth(text) + 8f).coerceIn(84f, 240f)

		override fun onRender(ctx: UiContext) {
			if (text.isEmpty()) return
			val r = ctx.renderer
			val t = ctx.theme
			val lineH = r.styledLineHeight(TextStyle.CAPTION)
			val fg = if (danger) t.danger else t.textSecondary
			r.drawStyledText(ctx.ellipsize(text, bounds.width), bounds.x, bounds.y + (bounds.height - lineH) * 0.5f, TextStyle.CAPTION, fg)
		}
	}
}
