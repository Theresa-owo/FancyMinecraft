package net.theresa.fancymc.feature.gui.multiplayer

/**
 * 多人服务器纯领域连接状态（脱离 Minecraft 运行期依赖，便于纯逻辑单元测试）。
 */
enum class ServerConnectionState {
	INITIAL,
	PINGING,
	SUCCESSFUL,
	INCOMPATIBLE,
	UNREACHABLE,
}

/**
 * 服务器延迟色阶与 3 格信号强度分级。
 *
 * @property activeBars 3 格信号柱中亮起的柱数（`0..3`）。
 */
enum class PingTier(val activeBars: Int) {
	/** 延迟优良（`< 150ms`），绿色 3 格满信号。 */
	GOOD(3),

	/** 延迟一般（`150..399ms`），琥珀黄 2 格信号。 */
	FAIR(2),

	/** 延迟偏高（`>= 400ms`），柔红 1 格信号。 */
	POOR(1),

	/** 正在探测连接状态，显示柔和扫描脉冲。 */
	PINGING(0),

	/** 服务端协议版本与当前客户端不兼容。 */
	INCOMPATIBLE(0),

	/** 服务器离线或无法到达。 */
	OFFLINE(0),
}

/**
 * 用于纯逻辑搜索过滤的服务器条目快照。
 */
data class ServerFilterItem(
	val index: Int,
	val name: String,
	val ip: String,
	val motd: String = "",
)

/**
 * 多人服务器列表纯逻辑辅助工具。
 *
 * 封装零 Minecraft 运行环境依赖的核心业务规则：
 * - 多词元搜索过滤（匹配名称、地址与 MOTD）；
 * - 延迟色阶与 3 格信号强度判定（绿 / 黄 / 红 / 检测中 / 版本不符 / 离线）；
 * - 服务器排序上移/下移目标索引与删除后焦点回落计算；
 * - MOTD 单行净化（清理遗留格式符与换行）。
 */
object ServerListHelper {
	const val GOOD_PING_MAX_MS: Long = 149L
	const val FAIR_PING_MAX_MS: Long = 399L

	private val LEGACY_FORMAT_REGEX = Regex("§.")
	private val WHITESPACE_REGEX = Regex("\\s+")

	/** 根据连接状态与往返延迟毫秒数判定信号分级。 */
	fun classifyPingTier(state: ServerConnectionState, pingMillis: Long): PingTier = when (state) {
		ServerConnectionState.INITIAL,
		ServerConnectionState.PINGING,
		-> PingTier.PINGING

		ServerConnectionState.UNREACHABLE -> PingTier.OFFLINE
		ServerConnectionState.INCOMPATIBLE -> PingTier.INCOMPATIBLE
		ServerConnectionState.SUCCESSFUL -> classifyPingMillis(pingMillis, online = true)
	}

	/** 仅根据延迟毫秒数与在线标记判定信号分级。 */
	fun classifyPingMillis(pingMillis: Long, online: Boolean = true): PingTier {
		if (!online || pingMillis < 0L) return PingTier.OFFLINE
		return when {
			pingMillis <= GOOD_PING_MAX_MS -> PingTier.GOOD
			pingMillis <= FAIR_PING_MAX_MS -> PingTier.FAIR
			else -> PingTier.POOR
		}
	}

	/** 格式化右侧延迟徽章展示文案。 */
	fun formatLatencyLabel(
		state: ServerConnectionState,
		pingMillis: Long,
		pingingText: String,
		incompatibleText: String,
		offlineText: String,
	): String = when (state) {
		ServerConnectionState.INITIAL,
		ServerConnectionState.PINGING,
		-> pingingText

		ServerConnectionState.INCOMPATIBLE -> incompatibleText
		ServerConnectionState.UNREACHABLE -> offlineText
		ServerConnectionState.SUCCESSFUL -> if (pingMillis >= 0L) "${pingMillis}ms" else offlineText
	}

	/**
	 * 对服务器条目执行大小写不敏感的多关键词 AND 搜索过滤。
	 */
	fun filterServers(items: List<ServerFilterItem>, rawQuery: String): List<ServerFilterItem> {
		val tokens = rawQuery.trim().lowercase().split(WHITESPACE_REGEX).filter { it.isNotEmpty() }
		if (tokens.isEmpty()) return items
		return items.filter { item ->
			val nameLower = item.name.lowercase()
			val ipLower = item.ip.lowercase()
			val motdLower = item.motd.lowercase()
			tokens.all { token ->
				nameLower.contains(token) || ipLower.contains(token) || motdLower.contains(token)
			}
		}
	}

	/** 判断给定索引的服务器是否可上移。 */
	fun canMoveUp(currentIndex: Int, totalCount: Int): Boolean =
		totalCount > 1 && currentIndex in 1 until totalCount

	/** 判断给定索引的服务器是否可下移。 */
	fun canMoveDown(currentIndex: Int, totalCount: Int): Boolean =
		totalCount > 1 && currentIndex in 0 until (totalCount - 1)

	/** 计算上移后的目标索引；若越界或已在顶部则返回 `null`。 */
	fun moveUpTargetIndex(currentIndex: Int, totalCount: Int): Int? =
		if (canMoveUp(currentIndex, totalCount)) currentIndex - 1 else null

	/** 计算下移后的目标索引；若越界或已在底部则返回 `null`。 */
	fun moveDownTargetIndex(currentIndex: Int, totalCount: Int): Int? =
		if (canMoveDown(currentIndex, totalCount)) currentIndex + 1 else null

	/** 计算删除某条目后应当保持选中的新索引；若列表已空则返回 `-1`。 */
	fun selectionAfterDeletion(deletedIndex: Int, newTotalCount: Int): Int {
		if (newTotalCount <= 0) return -1
		if (deletedIndex < 0) return 0
		return deletedIndex.coerceAtMost(newTotalCount - 1)
	}

	/** 将服务器 MOTD 清理为整洁的单行纯文本（去除旧格式码与多余空白）。 */
	fun sanitizeSingleLineMotd(raw: String?): String {
		if (raw.isNullOrBlank()) return ""
		return raw
			.replace(LEGACY_FORMAT_REGEX, "")
			.replace('\r', ' ')
			.replace('\n', ' ')
			.replace(WHITESPACE_REGEX, " ")
			.trim()
	}
}
