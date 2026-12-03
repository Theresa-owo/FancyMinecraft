package net.theresa.fancymc.feature.gui.worlds

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * 单人世界列表与优化流程的无 MC 环境纯逻辑辅助工具。
 *
 * 将时间格式化、关键词搜索过滤、排序与进度数值格式化抽离为纯函数，
 * 便于单元测试独立验证，同时保持各界面文件结构简洁。
 */
object WorldListHelper {
	private val DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

	/** 供过滤与排序使用的轻量存档投影模型（解耦原版 [net.minecraft.world.level.storage.LevelSummary]）。 */
	data class WorldSearchItem(
		val levelId: String,
		val levelName: String,
		val lastPlayed: Long,
		val gameModeText: String = "",
		val infoText: String = "",
	)

	/**
	 * 按最后游玩时间降序排列；时间相同时按存档文件夹名升序保证顺序稳定。
	 */
	fun sortByLastPlayedDesc(items: List<WorldSearchItem>): List<WorldSearchItem> =
		items.sortedWith(compareByDescending<WorldSearchItem> { it.lastPlayed }.thenBy { it.levelId })

	/**
	 * 判断世界条目是否匹配实时搜索词。
	 *
	 * 支持多词空格拆分（AND 语义），不区分大小写，匹配世界名称、目录名、游戏模式与附加元数据。
	 */
	fun matchesQuery(item: WorldSearchItem, query: String): Boolean {
		val trimmed = query.trim().lowercase()
		if (trimmed.isEmpty()) return true
		val tokens = trimmed.split(Regex("\\s+")).filter { it.isNotEmpty() }
		if (tokens.isEmpty()) return true

		val nameLower = item.levelName.lowercase()
		val idLower = item.levelId.lowercase()
		val modeLower = item.gameModeText.lowercase()
		val infoLower = item.infoText.lowercase()
		return tokens.all { tok ->
			nameLower.contains(tok) ||
				idLower.contains(tok) ||
				modeLower.contains(tok) ||
				infoLower.contains(tok)
		}
	}

	/** 结合过滤与按最后游玩时间降序排序。 */
	fun filterAndSort(items: List<WorldSearchItem>, query: String): List<WorldSearchItem> =
		sortByLastPlayedDesc(items.filter { matchesQuery(it, query) })

	/**
	 * 将毫秒级时间戳格式化为易读本地日期时间；未游玩过或无效时间戳返回空字符串。
	 */
	fun formatLastPlayed(epochMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
		if (epochMillis <= 0L) return ""
		return runCatching {
			Instant.ofEpochMilli(epochMillis).atZone(zoneId).format(DATE_FORMATTER)
		}.getOrDefault("")
	}

	/**
	 * 组装单人世界列表行的副标题（文件夹名 · 最后游玩时间）。
	 */
	fun formatWorldSubtitle(
		levelId: String,
		lastPlayed: Long,
		zoneId: ZoneId = ZoneId.systemDefault(),
	): String {
		val timeStr = formatLastPlayed(lastPlayed, zoneId)
		return if (timeStr.isEmpty()) levelId else "$levelId · $timeStr"
	}

	/** 校验世界名称是否合法（去除首尾空白后非空）。 */
	fun validateWorldName(raw: String): Boolean = raw.isNotBlank()

	/** 将 `[0, 1]` 浮点进度安全转换为 `[0, 100]` 整数百分比。 */
	fun formatPercent(progress: Float): Int =
		(progress.coerceIn(0f, 1f) * 100f).toInt().coerceIn(0, 100)

	/** 格式化已处理区块计数文本（如 `128 / 512`）。 */
	fun formatChunkCounter(converted: Int, skipped: Int, total: Int): String {
		val processed = (converted.coerceAtLeast(0) + skipped.coerceAtLeast(0))
		val safeTotal = total.coerceAtLeast(0)
		return "$processed / $safeTotal"
	}
}
