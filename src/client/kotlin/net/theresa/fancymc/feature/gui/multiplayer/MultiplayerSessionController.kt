package net.theresa.fancymc.feature.gui.multiplayer

import it.unimi.dsi.fastutil.booleans.BooleanConsumer
import net.minecraft.SharedConstants
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.ConfirmScreen
import net.minecraft.client.gui.screens.ConnectScreen
import net.minecraft.client.gui.screens.DirectJoinServerScreen
import net.minecraft.client.gui.screens.ManageServerScreen
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.multiplayer.ServerData
import net.minecraft.client.multiplayer.ServerList
import net.minecraft.client.multiplayer.ServerStatusPinger
import net.minecraft.client.multiplayer.resolver.ServerAddress
import net.minecraft.client.server.LanServer
import net.minecraft.client.server.LanServerDetection
import net.minecraft.network.chat.CommonComponents
import net.minecraft.network.chat.Component
import net.minecraft.server.network.EventLoopGroupHolder
import org.slf4j.LoggerFactory
import java.net.UnknownHostException
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.ThreadFactory
import java.util.concurrent.atomic.AtomicInteger

/**
 * 多人联机会话控制器。
 *
 * 集中托管 [ServerList] 持久化、[ServerStatusPinger] 异步状态探测、[LanServerDetection] 局域网广播发现
 * 以及增删改连标准原版交互流程，确保视图层简洁并在 [dispose] 时 100% 清理网络与线程资源。
 */
internal class MultiplayerSessionController(
	private val minecraft: Minecraft,
	private val onPingUpdated: () -> Unit,
	private val onLanUpdated: () -> Unit,
) {
	private val pinger = ServerStatusPinger()
	private val pingGeneration = AtomicInteger(0)

	@Volatile
	private var disposed: Boolean = false

	private var serverList: ServerList? = null
	private var lanServerList: LanServerDetection.LanServerList? = null
	private var lanServerDetector: LanServerDetection.LanServerDetector? = null

	var lanServers: List<LanServer> = emptyList()
		private set

	val savedCount: Int
		get() = serverList?.size() ?: 0

	/** 首次进入或从子页面返回时激活数据层与局域网广播监听。 */
	fun ensureLoadedAndStartLan() {
		disposed = false
		if (serverList == null) {
			serverList = ServerList(minecraft).also { it.load() }
		}
		startLanDiscovery()
	}

	/** 对当前列表中所有处于 [ServerData.State.INITIAL] 的服务器发起异步状态探测。 */
	fun scheduleInitialPings() {
		schedulePingsForInitialServers()
	}

	private var lastServerStateFingerprint: Long = Long.MIN_VALUE

	/** 每游戏刻推进局域网结果消费与 pinger 网络轮询，并感知超时/失败后的状态变化同步刷新行副标题。 */
	fun tick() {
		val dirtyLan = lanServerList?.takeDirtyServers()
		if (dirtyLan != null) {
			lanServers = dirtyLan.toList()
			onLanUpdated()
		}
		pinger.tick()
		val fp = computeServerStateFingerprint()
		if (fp != lastServerStateFingerprint) {
			lastServerStateFingerprint = fp
			onPingUpdated()
		}
	}

	private fun computeServerStateFingerprint(): Long {
		val list = serverList ?: return 0L
		var hash = 17L
		for (i in 0 until list.size()) {
			val s = list.get(i)
			hash = hash * 31L + s.state().ordinal
			hash = hash * 31L + s.ping
			hash = hash * 31L + s.motd.string.hashCode()
			hash = hash * 31L + s.status.string.hashCode()
			hash = hash * 31L + s.version.string.hashCode()
		}
		return hash
	}

	/** 离开屏幕时彻底释放全部探测连接、复原未完成 Ping 状态并中断局域网监听线程，严防资源与线程泄漏。 */
	fun dispose() {
		disposed = true
		pingGeneration.incrementAndGet()
		stopLanDiscovery()
		pinger.removeAll()
		serverList?.let { list ->
			for (i in 0 until list.size()) {
				val server = list.get(i)
				if (server.state() == ServerData.State.PINGING) {
					server.setState(ServerData.State.INITIAL)
				}
			}
		}
	}

	/** 强制重新载入服务器列表、重置全部服务器状态并重启局域网扫描（调用方重建行后再触发 [scheduleInitialPings]）。 */
	fun resetAndReload() {
		disposed = false
		pingGeneration.incrementAndGet()
		pinger.removeAll()
		val list = ServerList(minecraft).also { it.load() }
		serverList = list
		for (i in 0 until list.size()) {
			list.get(i).setState(ServerData.State.INITIAL)
		}
		lanServers = emptyList()
		startLanDiscovery()
	}

	fun savedServerAt(index: Int): ServerData? {
		val list = serverList ?: return null
		return if (index in 0 until list.size()) list.get(index) else null
	}

	fun lanServerByAddress(address: String): LanServer? =
		lanServers.firstOrNull { it.address == address }

	/** 构建用于过滤的已保存服务器快照列表。 */
	fun buildSavedFilterItems(hideAddress: Boolean): List<ServerFilterItem> {
		val list = serverList ?: return emptyList()
		return (0 until list.size()).map { idx ->
			val data = list.get(idx)
			ServerFilterItem(
				index = idx,
				name = data.name,
				ip = if (hideAddress) "" else data.ip,
				motd = ServerListHelper.sanitizeSingleLineMotd(data.motd.string),
			)
		}
	}

	/** 构建用于过滤的局域网世界快照列表。 */
	fun buildLanFilterItems(hideAddress: Boolean): List<ServerFilterItem> =
		lanServers.mapIndexed { idx, lan ->
			ServerFilterItem(
				index = idx,
				name = lan.motd,
				ip = if (hideAddress) "" else lan.address,
			)
		}

	/** 上移或下移指定索引的已保存服务器并落盘，返回移动后的新索引（无法移动返回 `null`）。 */
	fun moveSavedServer(index: Int, delta: Int): Int? {
		val list = serverList ?: return null
		val target = if (delta < 0) {
			ServerListHelper.moveUpTargetIndex(index, list.size())
		} else {
			ServerListHelper.moveDownTargetIndex(index, list.size())
		} ?: return null
		list.swap(index, target)
		list.save()
		return target
	}

	/** 连接至指定多人服务器。 */
	fun connect(parent: Screen, server: ServerData) {
		ConnectScreen.startConnecting(
			parent,
			minecraft,
			ServerAddress.parseString(server.ip),
			server,
			false,
			null,
		)
	}

	/** 连接至指定局域网世界。 */
	fun connectLan(parent: Screen, lan: LanServer) {
		connect(parent, ServerData(lan.motd, lan.address, ServerData.Type.LAN))
	}

	/** 打开添加服务器流程（经由原版 `ManageServerScreen` 统一走路由接管）。 */
	fun openAddServer(host: Screen, onAdded: (Int) -> Unit) {
		val draft = ServerData("", "", ServerData.Type.OTHER)
		minecraft.gui.setScreen(
			ManageServerScreen(
				host,
				Component.translatable("manageServer.add.title"),
				BooleanConsumer { confirmed ->
					if (confirmed) {
						val list = serverList
						if (list != null) {
							val unhidden = list.unhide(draft.ip)
							if (unhidden != null) {
								unhidden.copyNameIconFrom(draft)
								unhidden.setResourcePackStatus(draft.getResourcePackStatus())
								unhidden.setState(ServerData.State.INITIAL)
							} else {
								list.add(draft, false)
							}
							list.save()
							onAdded((list.size() - 1).coerceAtLeast(0))
						}
					}
					minecraft.gui.setScreen(host)
				},
				draft,
			),
		)
	}

	/** 打开编辑服务器流程。 */
	fun openEditServer(host: Screen, target: ServerData) {
		val draft = ServerData(target.name, target.ip, ServerData.Type.OTHER).apply {
			copyFrom(target)
		}
		minecraft.gui.setScreen(
			ManageServerScreen(
				host,
				Component.translatable("manageServer.edit.title"),
				BooleanConsumer { confirmed ->
					if (confirmed) {
						target.name = draft.name
						target.ip = draft.ip
						target.setResourcePackStatus(draft.getResourcePackStatus())
						target.setState(ServerData.State.INITIAL)
						serverList?.save()
					}
					minecraft.gui.setScreen(host)
				},
				draft,
			),
		)
	}

	/** 打开直接连接流程。 */
	fun openDirectJoin(host: Screen) {
		val draft = ServerData(
			Component.translatable("selectServer.defaultName").string,
			"",
			ServerData.Type.OTHER,
		)
		minecraft.gui.setScreen(
			DirectJoinServerScreen(
				host,
				BooleanConsumer { confirmed ->
					if (confirmed) {
						val list = serverList
						val existing = list?.get(draft.ip)
						if (existing != null) {
							connect(host, existing)
						} else {
							list?.add(draft, true)
							list?.save()
							connect(host, draft)
						}
					} else {
						minecraft.gui.setScreen(host)
					}
				},
				draft,
			),
		)
	}

	/** 打开删除二次确认弹窗（走原版 `ConfirmScreen` 统一路由）。 */
	fun openDeleteConfirm(host: Screen, target: ServerData, onDeleted: (Int) -> Unit) {
		val displayName = target.name.ifBlank { target.ip }
		minecraft.gui.setScreen(
			ConfirmScreen(
				BooleanConsumer { confirmed ->
					if (confirmed) {
						val list = serverList
						if (list != null) {
							val oldIdx = indexOfServer(list, target)
							list.remove(target)
							list.save()
							onDeleted(ServerListHelper.selectionAfterDeletion(oldIdx, list.size()))
						}
					}
					minecraft.gui.setScreen(host)
				},
				Component.translatable("selectServer.deleteQuestion"),
				Component.translatable("selectServer.deleteWarning", displayName),
				Component.translatable("selectServer.deleteButton"),
				CommonComponents.GUI_CANCEL,
			),
		)
	}

	private fun startLanDiscovery() {
		val existing = lanServerDetector
		if (existing != null && existing.isAlive && !existing.isInterrupted && lanServerList != null) {
			return
		}
		stopLanDiscovery()
		val list = LanServerDetection.LanServerList()
		lanServerList = list
		lanServerDetector = try {
			LanServerDetection.LanServerDetector(list).also { it.start() }
		} catch (e: Exception) {
			LOGGER.warn("无法启动局域网世界探测线程", e)
			null
		}
	}

	private fun stopLanDiscovery() {
		lanServerDetector?.interrupt()
		lanServerDetector = null
	}

	private fun schedulePingsForInitialServers() {
		val list = serverList ?: return
		val gen = pingGeneration.get()
		val useNativeTransport = minecraft.options.useNativeTransport()
		for (i in 0 until list.size()) {
			val server = list.get(i)
			if (server.state() != ServerData.State.INITIAL) continue
			server.setState(ServerData.State.PINGING)
			server.motd = CommonComponents.EMPTY
			server.status = CommonComponents.EMPTY
			PING_EXECUTOR.submit { pingSingleServer(server, gen, useNativeTransport) }
		}
		onPingUpdated()
	}

	private fun pingSingleServer(server: ServerData, generation: Int, useNativeTransport: Boolean) {
		if (disposed || generation != pingGeneration.get()) return
		try {
			pinger.pingServer(
				server,
				Runnable {
					if (!disposed && generation == pingGeneration.get()) {
						minecraft.execute { serverList?.save() }
					}
				},
				Runnable {
					if (disposed || generation != pingGeneration.get()) return@Runnable
					val compatible = server.protocol == SharedConstants.getCurrentVersion().protocolVersion()
					server.setState(if (compatible) ServerData.State.SUCCESSFUL else ServerData.State.INCOMPATIBLE)
					notifyPingResultOnMainThread(generation)
				},
				EventLoopGroupHolder.remote(useNativeTransport),
			)
		} catch (_: UnknownHostException) {
			if (disposed || generation != pingGeneration.get()) return
			server.setState(ServerData.State.UNREACHABLE)
			server.motd = Component.translatable("multiplayer.status.cannot_resolve")
			notifyPingResultOnMainThread(generation)
		} catch (_: Exception) {
			if (disposed || generation != pingGeneration.get()) return
			server.setState(ServerData.State.UNREACHABLE)
			server.motd = Component.translatable("multiplayer.status.cannot_connect")
			notifyPingResultOnMainThread(generation)
		}
	}

	private fun notifyPingResultOnMainThread(generation: Int) {
		minecraft.execute {
			if (!disposed && generation == pingGeneration.get()) {
				onPingUpdated()
			}
		}
	}

	private fun indexOfServer(list: ServerList, target: ServerData): Int {
		for (i in 0 until list.size()) {
			if (list.get(i) === target) return i
		}
		return -1
	}

	private companion object {
		val LOGGER = LoggerFactory.getLogger("FancyMinecraft/Multiplayer")
		val PING_THREAD_INDEX = AtomicInteger(1)
		val PING_EXECUTOR: ScheduledThreadPoolExecutor = ScheduledThreadPoolExecutor(
			5,
			ThreadFactory { runnable ->
				Thread(runnable, "FancyMC-ServerPinger-#${PING_THREAD_INDEX.getAndIncrement()}").apply {
					isDaemon = true
				}
			},
		)
	}
}
