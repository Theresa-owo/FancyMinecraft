package net.theresa.fancymc.feature.gui.ingame

import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.network.chat.Component
import net.minecraft.stats.Stats
import net.minecraft.stats.StatsCounter
import net.minecraft.world.item.BlockItem
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items

/**
 * 玩家统计数据快照采集与变更指纹计算器。
 *
 * 将 [StatsCounter] 底层注册表遍历与本地化格式化逻辑独立封装，便于 [FancyStatsScreen] 保持轻巧专注。
 */
internal object StatsDataCollector {
	data class GeneralEntry(
		val label: String,
		val rawValue: Int,
		val formattedValue: String,
	)

	data class ItemEntry(
		val item: Item,
		val name: String,
		val total: Int,
		val summary: String,
	)

	data class MobEntry(
		val name: String,
		val killed: Int,
		val killedBy: Int,
		val subtitle: String,
	)

	data class Snapshot(
		val fingerprint: Long,
		val general: List<GeneralEntry>,
		val items: List<ItemEntry>,
		val mobs: List<MobEntry>,
	) {
		companion object {
			val EMPTY = Snapshot(Long.MIN_VALUE, emptyList(), emptyList(), emptyList())
		}
	}

	private val itemStatTypes = listOf(
		Stats.ITEM_CRAFTED,
		Stats.ITEM_USED,
		Stats.ITEM_BROKEN,
		Stats.ITEM_PICKED_UP,
		Stats.ITEM_DROPPED,
	)

	/** 计算当前统计数据轻量指纹，用于检测服务端异步统计回包到达（仅扫描已收录条目，杜绝污染注册表缓存）。 */
	fun computeFingerprint(stats: StatsCounter): Long {
		var hash = 17L
		for (stat in Stats.CUSTOM) {
			val v = stats.getValue(stat)
			if (v != 0) hash = hash * 31L + stat.hashCode() * 13L + v
		}
		for (entity in BuiltInRegistries.ENTITY_TYPE) {
			if (Stats.ENTITY_KILLED.contains(entity)) {
				val k = stats.getValue(Stats.ENTITY_KILLED.get(entity))
				if (k != 0) hash = hash * 31L + entity.hashCode() * 7L + k
			}
			if (Stats.ENTITY_KILLED_BY.contains(entity)) {
				val kb = stats.getValue(Stats.ENTITY_KILLED_BY.get(entity))
				if (kb != 0) hash = hash * 31L + entity.hashCode() * 11L + kb
			}
		}
		for (block in BuiltInRegistries.BLOCK) {
			if (Stats.BLOCK_MINED.contains(block)) {
				val m = stats.getValue(Stats.BLOCK_MINED.get(block))
				if (m != 0) hash = hash * 31L + block.hashCode() * 5L + m
			}
		}
		for (item in BuiltInRegistries.ITEM) {
			for (type in itemStatTypes) {
				if (type.contains(item)) {
					val v = stats.getValue(type.get(item))
					if (v != 0) hash = hash * 31L + type.hashCode() * 3L + item.hashCode() + v
				}
			}
		}
		return hash
	}

	/** 采集常规、物品、生物三类完整统计快照。 */
	fun collect(stats: StatsCounter): Snapshot {
		val fingerprint = computeFingerprint(stats)

		val generalList = ArrayList<GeneralEntry>()
		for (stat in Stats.CUSTOM) {
			val key = "stat." + stat.value.toString().replace(':', '.')
			val value = stats.getValue(stat)
			generalList += GeneralEntry(
				label = Component.translatable(key).string,
				rawValue = value,
				formattedValue = stat.format(value),
			)
		}

		val activeItems = LinkedHashSet<Item>()
		for (item in BuiltInRegistries.ITEM) {
			if (item === Items.AIR) continue
			if (itemStatTypes.any { type -> type.contains(item) && stats.getValue(type.get(item)) > 0 }) {
				activeItems.add(item)
			}
		}
		for (block in BuiltInRegistries.BLOCK) {
			if (Stats.BLOCK_MINED.contains(block) && stats.getValue(Stats.BLOCK_MINED.get(block)) > 0) {
				val item = block.asItem()
				if (item !== Items.AIR) activeItems.add(item)
			}
		}

		val itemList = ArrayList<ItemEntry>(activeItems.size)
		for (item in activeItems) {
			val mined = if (item is BlockItem) stats.getValue(Stats.BLOCK_MINED.get(item.block)) else 0
			val crafted = stats.getValue(Stats.ITEM_CRAFTED.get(item))
			val used = stats.getValue(Stats.ITEM_USED.get(item))
			val broken = stats.getValue(Stats.ITEM_BROKEN.get(item))
			val pickedUp = stats.getValue(Stats.ITEM_PICKED_UP.get(item))
			val dropped = stats.getValue(Stats.ITEM_DROPPED.get(item))
			val total = mined + crafted + used + broken + pickedUp + dropped
			if (total <= 0) continue

			val parts = ArrayList<String>(4)
			if (mined > 0) parts += "${Stats.BLOCK_MINED.displayName.string}: $mined"
			if (crafted > 0) parts += "${Stats.ITEM_CRAFTED.displayName.string}: $crafted"
			if (used > 0) parts += "${Stats.ITEM_USED.displayName.string}: $used"
			if (broken > 0) parts += "${Stats.ITEM_BROKEN.displayName.string}: $broken"
			if (pickedUp > 0) parts += "${Stats.ITEM_PICKED_UP.displayName.string}: $pickedUp"
			if (dropped > 0) parts += "${Stats.ITEM_DROPPED.displayName.string}: $dropped"

			itemList += ItemEntry(
				item = item,
				name = ItemStack(item).hoverName.string,
				total = total,
				summary = parts.joinToString(" · "),
			)
		}

		val mobList = ArrayList<MobEntry>()
		for (entity in BuiltInRegistries.ENTITY_TYPE) {
			val killed = stats.getValue(Stats.ENTITY_KILLED.get(entity))
			val killedBy = stats.getValue(Stats.ENTITY_KILLED_BY.get(entity))
			if (killed <= 0 && killedBy <= 0) continue
			val mobName = entity.description
			val killText = if (killed > 0) {
				Component.translatable("stat_type.minecraft.killed", killed, mobName).string
			} else {
				Component.translatable("stat_type.minecraft.killed.none", mobName).string
			}
			val deathText = if (killedBy > 0) {
				Component.translatable("stat_type.minecraft.killed_by", mobName, killedBy).string
			} else {
				Component.translatable("stat_type.minecraft.killed_by.none", mobName).string
			}
			mobList += MobEntry(
				name = mobName.string,
				killed = killed,
				killedBy = killedBy,
				subtitle = "$killText · $deathText",
			)
		}

		return Snapshot(fingerprint, generalList, itemList, mobList)
	}
}
