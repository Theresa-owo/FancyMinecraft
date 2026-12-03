package net.theresa.fancymc.layout

import net.theresa.fancymc.core.Rect
import net.theresa.fancymc.core.UiNode

/**
 * 响应式等宽多列网格布局容器（自动按每行最大高度对齐，配合紧凑卡片裁剪绝不拉伸空白）。
 */
class GridLayout(
	columns: Int = 2,
	var colGap: Float = 10f,
	var rowGap: Float = 10f,
	padX: Float = 0f,
	padY: Float = 0f,
	var minColumnWidth: Float = 0f,
) : ContainerNode() {
	var columns: Int = columns.coerceAtLeast(1)
		set(value) {
			field = value.coerceAtLeast(1)
		}

	init {
		paddingX = padX
		paddingY = padY
	}

	fun add(node: UiNode): GridLayout = apply { addChild(node) }

	private fun effectiveColumns(innerW: Float): Int {
		if (columns <= 1 || minColumnWidth <= 0f) return columns
		return ((innerW + colGap) / (minColumnWidth + colGap)).toInt().coerceIn(1, columns)
	}

	override fun measureHeight(availableWidth: Float): Float {
		val visibleItems = items.filter { it.visible }
		if (visibleItems.isEmpty()) return paddingY * 2f

		val innerW = (availableWidth - paddingX * 2f).coerceAtLeast(0f)
		val cols = effectiveColumns(innerW)
		val cellW = ((innerW - colGap * (cols - 1)) / cols).coerceAtLeast(0f)
		var total = paddingY * 2f
		var rowIdx = 0
		var idx = 0
		while (idx < visibleItems.size) {
			var rowMax = 0f
			for (c in 0 until cols) {
				if (idx >= visibleItems.size) break
				rowMax = maxOf(rowMax, visibleItems[idx].measureHeight(cellW))
				idx++
			}
			if (rowIdx > 0) total += rowGap
			total += rowMax
			rowIdx++
		}
		return total
	}

	override fun layout(bounds: Rect) {
		super.layout(bounds)
		val visibleItems = items.filter { it.visible }
		if (visibleItems.isEmpty()) return

		val innerW = (bounds.width - paddingX * 2f).coerceAtLeast(0f)
		val cols = effectiveColumns(innerW)
		val cellW = ((innerW - colGap * (cols - 1)) / cols).coerceAtLeast(0f)
		var y = bounds.y + paddingY
		var idx = 0
		while (idx < visibleItems.size) {
			val start = idx
			var rowMax = 0f
			for (c in 0 until cols) {
				if (idx >= visibleItems.size) break
				rowMax = maxOf(rowMax, visibleItems[idx].measureHeight(cellW))
				idx++
			}
			for (c in 0 until (idx - start)) {
				val cx = bounds.x + paddingX + c * (cellW + colGap)
				visibleItems[start + c].layout(Rect(cx, y, cellW, rowMax))
			}
			y += rowMax + rowGap
		}
	}
}
