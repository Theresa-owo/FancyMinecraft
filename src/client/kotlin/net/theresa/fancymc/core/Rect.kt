package net.theresa.fancymc.core

/**
 * 不可变亚像素精度矩形，所有现代布局与命中测试的基础几何结构。
 */
data class Rect(
	val x: Float,
	val y: Float,
	val width: Float,
	val height: Float,
) {
	val right: Float get() = x + width
	val bottom: Float get() = y + height
	val centerX: Float get() = x + width * 0.5f
	val centerY: Float get() = y + height * 0.5f
	val isEmpty: Boolean get() = width <= 0f || height <= 0f

	fun contains(px: Float, py: Float): Boolean =
		!isEmpty && px >= x && px < right && py >= y && py < bottom

	fun contains(px: Double, py: Double): Boolean =
		contains(px.toFloat(), py.toFloat())

	fun inset(dx: Float, dy: Float = dx): Rect =
		Rect(x + dx, y + dy, (width - 2f * dx).coerceAtLeast(0f), (height - 2f * dy).coerceAtLeast(0f))

	fun expand(dx: Float, dy: Float = dx): Rect =
		Rect(x - dx, y - dy, (width + 2f * dx).coerceAtLeast(0f), (height + 2f * dy).coerceAtLeast(0f))

	fun offset(dx: Float, dy: Float): Rect =
		Rect(x + dx, y + dy, width, height)

	fun intersect(other: Rect): Rect {
		val x0 = maxOf(x, other.x)
		val y0 = maxOf(y, other.y)
		val x1 = minOf(right, other.right)
		val y1 = minOf(bottom, other.bottom)
		return Rect(x0, y0, (x1 - x0).coerceAtLeast(0f), (y1 - y0).coerceAtLeast(0f))
	}

	companion object {
		val EMPTY = Rect(0f, 0f, 0f, 0f)
	}
}
