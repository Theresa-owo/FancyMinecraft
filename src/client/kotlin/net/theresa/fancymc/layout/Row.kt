package net.theresa.fancymc.layout

import net.theresa.fancymc.core.Rect
import net.theresa.fancymc.core.UiNode

/**
 * 水平行布局容器，支持三种桌面排版模式：
 * - [Alignment.STRETCH]：按权重分配全部可用宽度（适合等分多栏）；
 * - [Alignment.START] / [Alignment.END]：按子节点自然内容宽度紧致排列并左对齐/右对齐（适合标准桌面表单按钮栏）。
 */
class Row(
	var gap: Float = 6f,
	padX: Float = 0f,
	padY: Float = 0f,
	var align: Alignment = Alignment.STRETCH,
) : ContainerNode() {
	enum class Alignment {
		STRETCH,
		START,
		END,
	}

	private data class Spec(val weight: Float, val fixedWidth: Float?)

	private val specs = mutableListOf<Spec>()

	init {
		paddingX = padX
		paddingY = padY
	}

	fun addWeighted(node: UiNode, weight: Float = 1f): Row = apply {
		addChild(node)
		specs.add(Spec(weight.coerceAtLeast(0.01f), null))
	}

	fun addFixed(node: UiNode, width: Float): Row = apply {
		addChild(node)
		specs.add(Spec(0f, width.coerceAtLeast(0f)))
	}

	override fun measureHeight(availableWidth: Float): Float {
		val innerW = (availableWidth - paddingX * 2f).coerceAtLeast(0f)
		val widths = computeItemWidths(innerW)
		var maxH = 0f
		for (i in items.indices) {
			val child = items[i]
			if (!child.visible) continue
			maxH = maxOf(maxH, child.measureHeight(widths[i]))
		}
		return maxH + paddingY * 2f
	}

	override fun layout(bounds: Rect) {
		super.layout(bounds)
		val innerW = (bounds.width - paddingX * 2f).coerceAtLeast(0f)
		val innerH = (bounds.height - paddingY * 2f).coerceAtLeast(0f)
		val widths = computeItemWidths(innerW)

		var visibleCount = 0
		var usedW = 0f
		for (i in items.indices) {
			if (!items[i].visible) continue
			visibleCount++
			usedW += widths[i]
		}
		if (visibleCount > 1) usedW += gap * (visibleCount - 1)

		var x = when (align) {
			Alignment.END -> bounds.x + paddingX + (innerW - usedW).coerceAtLeast(0f)
			else -> bounds.x + paddingX
		}
		for (i in items.indices) {
			val child = items[i]
			if (!child.visible) continue
			val w = widths[i]
			val ch = child.measureHeight(w).coerceAtLeast(0f)
			val h = if (align == Alignment.STRETCH) maxOf(ch, innerH) else ch
			val cy = bounds.y + paddingY + (innerH - h).coerceAtLeast(0f) * 0.5f
			child.layout(Rect(x, cy, w, h))
			x += w + gap
		}
	}

	private fun computeItemWidths(innerW: Float): FloatArray {
		val out = FloatArray(items.size)
		var visibleCount = 0
		for (i in items.indices) {
			if (items[i].visible) visibleCount++
		}
		if (visibleCount == 0) return out
		val gapsTotal = gap * (visibleCount - 1).coerceAtLeast(0)
		val availForItems = (innerW - gapsTotal).coerceAtLeast(0f)

		if (align != Alignment.STRETCH) {
			var totalNatural = 0f
			for (i in items.indices) {
				if (!items[i].visible) continue
				val s = specs.getOrNull(i)
				val w = s?.fixedWidth ?: items[i].measureNaturalWidth() ?: (availForItems / visibleCount.toFloat())
				out[i] = w.coerceAtLeast(24f)
				totalNatural += out[i]
			}
			// 若总自然宽度超出可用空间则等比微缩防越界
			if (totalNatural > availForItems && totalNatural > 1f) {
				val ratio = availForItems / totalNatural
				for (i in items.indices) {
					if (items[i].visible) out[i] *= ratio
				}
			}
			return out
		}

		var fixedSum = 0f
		var weightSum = 0f
		for (i in items.indices) {
			if (!items[i].visible) continue
			val s = specs.getOrNull(i)
			if (s?.fixedWidth != null) fixedSum += s.fixedWidth else weightSum += (s?.weight ?: 1f)
		}
		val flexAvail = (availForItems - fixedSum).coerceAtLeast(0f)
		for (i in items.indices) {
			if (!items[i].visible) continue
			val s = specs.getOrNull(i)
			out[i] = if (s?.fixedWidth != null) {
				s.fixedWidth
			} else if (weightSum > 0f) {
				flexAvail * ((s?.weight ?: 1f) / weightSum)
			} else {
				0f
			}
		}
		return out
	}
}
