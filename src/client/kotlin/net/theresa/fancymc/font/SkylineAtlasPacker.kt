package net.theresa.fancymc.font

/**
 * 高性能二维 Skyline Bottom-Left（天际线轮廓）图集装箱算法。
 */
class SkylineAtlasPacker(
	val atlasWidth: Int,
	val atlasHeight: Int,
) {
	data class Slot(val x: Int, val y: Int, val width: Int, val height: Int)

	private data class Node(var x: Int, var y: Int, var width: Int)

	private val nodes = ArrayList<Node>(128).apply {
		add(Node(0, 0, atlasWidth))
	}

	var usedArea: Long = 0L
		private set
	var allocatedCount: Int = 0
		private set

	val occupancyRatio: Float
		get() = usedArea.toFloat() / (atlasWidth.toLong() * atlasHeight.toLong()).coerceAtLeast(1L).toFloat()

	fun allocate(reqWidth: Int, reqHeight: Int): Slot? {
		if (reqWidth <= 0 || reqHeight <= 0 || reqWidth > atlasWidth || reqHeight > atlasHeight) {
			return null
		}

		var bestY = Int.MAX_VALUE
		var bestX = Int.MAX_VALUE
		var bestIdx = -1

		for (i in nodes.indices) {
			val y = fitAt(i, reqWidth, reqHeight)
			if (y >= 0) {
				val node = nodes[i]
				if (y < bestY || (y == bestY && node.x < bestX)) {
					bestY = y
					bestX = node.x
					bestIdx = i
				}
			}
		}

		if (bestIdx == -1) return null

		nodes.add(bestIdx, Node(bestX, bestY + reqHeight, reqWidth))
		var i = bestIdx + 1
		while (i < nodes.size) {
			val prev = nodes[i - 1]
			val cur = nodes[i]
			val overlap = prev.x + prev.width - cur.x
			if (overlap > 0) {
				cur.x += overlap
				cur.width -= overlap
				if (cur.width <= 0) {
					nodes.removeAt(i)
					continue
				}
			}
			break
		}
		mergeAdjacent()

		usedArea += reqWidth.toLong() * reqHeight.toLong()
		allocatedCount++
		return Slot(bestX, bestY, reqWidth, reqHeight)
	}

	private fun fitAt(startIdx: Int, reqW: Int, reqH: Int): Int {
		val x = nodes[startIdx].x
		if (x + reqW > atlasWidth) return -1
		var wLeft = reqW
		var idx = startIdx
		var maxY = nodes[startIdx].y
		while (wLeft > 0) {
			if (idx >= nodes.size) return -1
			val node = nodes[idx]
			if (node.y > maxY) maxY = node.y
			if (maxY + reqH > atlasHeight) return -1
			wLeft -= node.width
			idx++
		}
		return maxY
	}

	private fun mergeAdjacent() {
		var i = 0
		while (i < nodes.size - 1) {
			val cur = nodes[i]
			val next = nodes[i + 1]
			if (cur.y == next.y) {
				cur.width += next.width
				nodes.removeAt(i + 1)
			} else {
				i++
			}
		}
	}
}
