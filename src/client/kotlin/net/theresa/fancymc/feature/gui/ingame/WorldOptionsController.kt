package net.theresa.fancymc.feature.gui.ingame

import net.minecraft.client.Minecraft
import net.minecraft.client.server.IntegratedServer
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.ComponentUtils
import net.minecraft.network.protocol.game.ServerboundChangeDifficultyPacket
import net.minecraft.network.protocol.game.ServerboundLockDifficultyPacket
import net.minecraft.server.MinecraftServer
import net.minecraft.server.permissions.Permissions
import net.minecraft.util.HttpUtil
import net.minecraft.world.Difficulty
import net.minecraft.world.level.GameType
import net.minecraft.world.level.Level
import net.theresa.fancymc.i18n.I18n

/**
 * MC 26.3 世界选项与局域网开放状态机与提交控制器。
 *
 * 严格镜像原版 `WorldOptionsScreen` 的权限判定、级联联动、端口可用性校验及数据包/集成服应用流程，
 * 将纯业务逻辑与毛玻璃 UI 视图解耦。
 */
internal class WorldOptionsController(
	private val level: Level,
) {
	private var initialized: Boolean = false

	var initialDifficulty: Difficulty = Difficulty.NORMAL
		private set
	var wantedDifficulty: Difficulty = Difficulty.NORMAL
	var initialDifficultyLocked: Boolean = false
		private set
	var wantedDifficultyLocked: Boolean = false

	var initialDefaultGameMode: GameType? = null
		private set
	var wantedDefaultGameMode: GameType? = null
	var initialPersonalGameMode: GameType? = null
		private set
	var wantedPersonalGameMode: GameType? = null
	var initialAllowCommands: Boolean? = null
		private set
	var wantedAllowCommands: Boolean? = null

	var initialMultiplayerScope: MinecraftServer.MultiplayerScope = MinecraftServer.MultiplayerScope.OFF
		private set
	var wantedMultiplayerScope: MinecraftServer.MultiplayerScope = MinecraftServer.MultiplayerScope.OFF
	var initialPort: Int = -1
		private set
	var port: Int = -1
		private set
	var portInputText: String = ""
		private set
	var portValid: Boolean = true
		private set
	var portErrorMessage: String? = null
		private set

	var initialGuestCommandAccess: Boolean = false
		private set
	var wantedGuestCommandAccess: Boolean = false
	var initialForceGameMode: Boolean = false
		private set
	var wantedForceGameMode: Boolean = false

	fun singleplayerServer(mc: Minecraft): IntegratedServer? = mc.singleplayerServer

	fun isSingleplayerOwner(mc: Minecraft, server: IntegratedServer?): Boolean {
		val player = mc.player ?: return false
		return server != null && server.isSingleplayerOwner(player.nameAndId())
	}

	fun hasGamemasterPermission(mc: Minecraft): Boolean {
		val player = mc.player ?: return false
		val wantedCmd = wantedAllowCommands
		return wantedCmd ?: player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)
	}

	fun canEditDifficulty(mc: Minecraft, server: IntegratedServer?): Boolean {
		val player = mc.player ?: return false
		val hasPerm = player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER) || isSingleplayerOwner(mc, server)
		return hasPerm && !level.levelData.isDifficultyLocked && !level.levelData.isHardcore
	}

	fun ensureInitialized(mc: Minecraft) {
		if (initialized) return
		initialized = true

		initialDifficulty = level.difficulty
		wantedDifficulty = initialDifficulty
		initialDifficultyLocked = level.levelData.isDifficultyLocked || level.levelData.isHardcore
		wantedDifficultyLocked = initialDifficultyLocked

		val server = singleplayerServer(mc) ?: return
		if (isSingleplayerOwner(mc, server)) {
			initialDefaultGameMode = server.worldData.gameType
			wantedDefaultGameMode = initialDefaultGameMode
			initialPersonalGameMode = server.personalGameMode
			wantedPersonalGameMode = initialPersonalGameMode
			initialAllowCommands = server.worldData.isAllowCommands
			wantedAllowCommands = initialAllowCommands
		}

		initialMultiplayerScope = server.multiplayerScope
		wantedMultiplayerScope = initialMultiplayerScope
		if (initialMultiplayerScope == MinecraftServer.MultiplayerScope.LAN) {
			initialPort = server.port
			port = initialPort
			portInputText = initialPort.toString()
		} else {
			port = HttpUtil.getAvailablePort()
			portInputText = ""
		}

		initialGuestCommandAccess = server.guestCommandAccess
		wantedGuestCommandAccess = initialGuestCommandAccess
		initialForceGameMode = server.forceGameMode()
		wantedForceGameMode = initialForceGameMode
		syncDerivedMultiplayerState(server)
		// 对齐未开局域网时的派生基线，防止刚打开界面即误报「有未保存更改」
		initialGuestCommandAccess = wantedGuestCommandAccess
		initialForceGameMode = wantedForceGameMode
	}

	fun onDifficultyUpdatedFromServer() {
		initialDifficulty = level.difficulty
		wantedDifficulty = initialDifficulty
		initialDifficultyLocked = level.levelData.isDifficultyLocked || level.levelData.isHardcore
		wantedDifficultyLocked = initialDifficultyLocked
	}

	fun onAllowCommandsToggled(server: IntegratedServer, allowed: Boolean) {
		wantedAllowCommands = allowed
		if (!allowed && initialDefaultGameMode != null) {
			wantedDefaultGameMode = initialDefaultGameMode
			wantedPersonalGameMode = initialDefaultGameMode
		}
		syncDerivedMultiplayerState(server)
	}

	fun onLanScopeToggled(server: IntegratedServer, enabledLan: Boolean) {
		wantedMultiplayerScope = if (enabledLan) {
			MinecraftServer.MultiplayerScope.LAN
		} else {
			MinecraftServer.MultiplayerScope.OFF
		}
		portInputText = if (enabledLan && initialMultiplayerScope == MinecraftServer.MultiplayerScope.LAN && initialPort in PORT_MIN..PORT_MAX) {
			initialPort.toString()
		} else {
			""
		}
		syncDerivedMultiplayerState(server)
	}

	fun onPortTextChanged(raw: String) {
		portInputText = raw
		validatePortText(raw)
	}

	fun onGuestCommandAccessToggled(server: IntegratedServer, allowed: Boolean) {
		wantedGuestCommandAccess = allowed
		syncDerivedMultiplayerState(server)
	}

	fun syncDerivedMultiplayerState(server: IntegratedServer) {
		val lanOn = wantedMultiplayerScope == MinecraftServer.MultiplayerScope.LAN
		val allowCmd = wantedAllowCommands == true
		if (!lanOn || !allowCmd) {
			wantedGuestCommandAccess = false
		}
		if (server.isHardcore || !lanOn) {
			wantedForceGameMode = true
		} else if (wantedGuestCommandAccess) {
			wantedForceGameMode = false
		} else {
			wantedForceGameMode = server.forceGameMode()
		}
		if (!lanOn) {
			portValid = true
			portErrorMessage = null
		} else {
			validatePortText(portInputText)
		}
	}

	private fun validatePortText(raw: String) {
		val trimmed = raw.trim()
		if (trimmed.isEmpty()) {
			port = if (initialMultiplayerScope == MinecraftServer.MultiplayerScope.LAN && initialPort in PORT_MIN..PORT_MAX) {
				initialPort
			} else {
				HttpUtil.getAvailablePort()
			}
			portValid = true
			portErrorMessage = null
			return
		}
		val parsed = trimmed.toIntOrNull()
		if (parsed == null || parsed !in PORT_MIN..PORT_MAX) {
			port = HttpUtil.getAvailablePort()
			portValid = false
			portErrorMessage = Component.translatable("lanServer.port.invalid", PORT_MIN, PORT_MAX).string
			return
		}
		if (parsed != initialPort && !HttpUtil.isPortAvailable(parsed)) {
			portValid = false
			portErrorMessage = Component.translatable("lanServer.port.unavailable", PORT_MIN, PORT_MAX).string
			return
		}
		port = parsed
		portValid = true
		portErrorMessage = null
	}

	fun lanPortChanged(): Boolean =
		wantedMultiplayerScope == MinecraftServer.MultiplayerScope.LAN &&
			initialMultiplayerScope == MinecraftServer.MultiplayerScope.LAN &&
			port != initialPort

	fun hasSettingsChanges(): Boolean =
		wantedDifficulty != initialDifficulty ||
			wantedDifficultyLocked != initialDifficultyLocked ||
			wantedDefaultGameMode != initialDefaultGameMode ||
			wantedPersonalGameMode != initialPersonalGameMode ||
			wantedAllowCommands != initialAllowCommands ||
			wantedMultiplayerScope != initialMultiplayerScope ||
			wantedGuestCommandAccess != initialGuestCommandAccess ||
			wantedForceGameMode != initialForceGameMode ||
			lanPortChanged()

	fun hasApplicableChanges(): Boolean {
		if (!hasSettingsChanges()) return false
		val portRequired = wantedMultiplayerScope == MinecraftServer.MultiplayerScope.LAN
		return !portRequired || portValid
	}

	fun needsLockConfirmation(): Boolean =
		wantedDifficultyLocked && !initialDifficultyLocked

	fun statusText(): String = when {
		portErrorMessage != null -> portErrorMessage!!
		hasApplicableChanges() -> I18n.tr("fancyminecraft.gui.ingame.world_options.unsaved")
		else -> I18n.tr("fancyminecraft.gui.ingame.world_options.no_changes")
	}

	fun applyChanges(mc: Minecraft) {
		val conn = mc.connection
		if (wantedDifficulty != initialDifficulty && conn != null) {
			conn.send(ServerboundChangeDifficultyPacket(wantedDifficulty))
		}
		if (wantedDifficultyLocked && !initialDifficultyLocked && conn != null) {
			conn.send(ServerboundLockDifficultyPacket(true))
		}

		val server = singleplayerServer(mc) ?: return
		if (wantedAllowCommands != null && wantedAllowCommands != initialAllowCommands) {
			server.setWorldAllowCommands(wantedAllowCommands!!)
		}
		if (wantedForceGameMode != initialForceGameMode) {
			server.setForceGameMode(wantedForceGameMode)
		}
		if (wantedDefaultGameMode != null && wantedDefaultGameMode != initialDefaultGameMode) {
			server.setWorldGameType(wantedDefaultGameMode!!)
		}
		if (wantedPersonalGameMode != null && wantedPersonalGameMode != initialPersonalGameMode) {
			server.setPersonalGameType(wantedPersonalGameMode!!)
		}
		if (wantedGuestCommandAccess != initialGuestCommandAccess) {
			server.setGuestCommandAccess(wantedGuestCommandAccess)
		}
		if (wantedMultiplayerScope != initialMultiplayerScope || lanPortChanged()) {
			applyMultiplayerScopeChange(mc, server)
		}
	}

	private fun applyMultiplayerScopeChange(mc: Minecraft, server: IntegratedServer) {
		if (server.unpublishServer()) {
			sendPublishMessage(mc, Component.translatable("menu.multiplayerOptions.publish.stopped"))
		}
		if (wantedMultiplayerScope != MinecraftServer.MultiplayerScope.OFF) {
			if (!server.publishServer(wantedMultiplayerScope, port)) {
				sendPublishMessage(mc, Component.translatable("commands.publish.failed"))
			} else {
				val msg = if (wantedMultiplayerScope == MinecraftServer.MultiplayerScope.LAN) {
					Component.translatable("menu.multiplayerOptions.publish.started.lan", ComponentUtils.copyOnClickText(port.toString()))
				} else {
					Component.translatable("menu.multiplayerOptions.publish.started.online")
				}
				sendPublishMessage(mc, msg)
			}
		}
		runCatching { mc.playerSocialManager.presenceHandler.tryUpdatePresence() }
	}

	private fun sendPublishMessage(mc: Minecraft, message: Component) {
		mc.gui.hud.chat.addClientSystemMessage(message)
		mc.narrator.saySystemQueued(message)
		mc.updateTitle()
	}

	companion object {
		const val PORT_MIN = 1024
		const val PORT_MAX = 65535
	}
}
