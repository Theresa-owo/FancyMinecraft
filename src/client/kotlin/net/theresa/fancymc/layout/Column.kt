package net.theresa.fancymc.layout

import net.theresa.fancymc.core.Rect
import net.theresa.fancymc.core.UiNode

/**
 * 垂直线性布局容器，依据子项实时高度自上而下紧凑排布。
 */
class Column(
	var gap: Float = 8f,
	padX: Float = 0f,
	padY: Float = 0f,
) : ContainerNode() {
	init {
		paddingX = padX
		paddingY = padY
	}

	fun add(node: UiNode): Column = apply { addChild(node) }

	override fun measureHeight(availableWidth: Float): Float {
		val innerW = (availableWidth - paddingX * 2f).coerceAtLeast(0f)
		var total = paddingY * 2f
		var visibleCount = 0
		for (child in items) {
			if (!child.visible) continue
			if (visibleCount > 0) total += gap
			total += child.measureHeight(innerW)
			visibleCount++
		}
		return total
	}

	override fun layout(bounds: Rect) {
		super.layout(bounds)
		val innerW = (bounds.width - paddingX * 2f).coerceAtLeast(0f)
		var y = bounds.y + paddingY
		for (child in items) {
			if (!child.visible) continue
			val h = child.measureHeight(innerW)
			child.layout(Rect(bounds.x + paddingX, y, innerW, h))
			y += h + gap
		}
	}
}
