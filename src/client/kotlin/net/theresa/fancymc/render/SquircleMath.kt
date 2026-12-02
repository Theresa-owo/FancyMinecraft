package net.theresa.fancymc.render

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * 连续曲率超椭圆（Continuous Squircle Corner, G2-like 60% Corner Smoothing）解析有符号距离场数学库。
 */
object SquircleMath {
	/** 连续圆角起弯系数：相比普通圆弧 `1.0r` 延伸至 `1.528r`，消除直线到弧线接点的视觉突变。 */
	const val CONTINUOUS_EXPANSION = 1.52866f

	/** 超椭圆曲率阶数指数。 */
	const val SQUIRCLE_EXPONENT = 4.2f

	fun roundedBoxSdf(x: Float, y: Float, halfW: Float, halfH: Float, radius: Float): Float {
		val r = radius.coerceIn(0f, min(halfW, halfH))
		val qx = abs(x) - (halfW - r)
		val qy = abs(y) - (halfH - r)
		return hypot(max(qx, 0f), max(qy, 0f)) + min(max(qx, qy), 0f) - r
	}

	fun squircleBoxSdf(x: Float, y: Float, halfW: Float, halfH: Float, radius: Float): Float {
		val maxR = min(halfW, halfH) / CONTINUOUS_EXPANSION
		val r = radius.coerceIn(0f, maxR)
		if (r <= 0.01f) {
			val qx = abs(x) - halfW
			val qy = abs(y) - halfH
			return hypot(max(qx, 0f), max(qy, 0f)) + min(max(qx, qy), 0f)
		}
		val span = r * CONTINUOUS_EXPANSION
		val qx = abs(x) - (halfW - span)
		val qy = abs(y) - (halfH - span)

		return if (qx > 0f && qy > 0f) {
			val nx = (qx / span).toDouble()
			val ny = (qy / span).toDouble()
			val norm = (nx.pow(SQUIRCLE_EXPONENT.toDouble()) + ny.pow(SQUIRCLE_EXPONENT.toDouble()))
				.pow(1.0 / SQUIRCLE_EXPONENT.toDouble())
				.toFloat()
			(norm - 1f) * span
		} else {
			min(max(qx, qy), 0f) + max(qx, 0f) + max(qy, 0f) - span
		}
	}

	fun sampleCornerOffset(span: Float, t: Float): Pair<Float, Float> {
		val angle = t.coerceIn(0f, 1f) * (Math.PI * 0.5)
		val cosA = kotlin.math.cos(angle)
		val sinA = kotlin.math.sin(angle)
		val expInv = 2.0 / SQUIRCLE_EXPONENT.toDouble()
		val x = span * cosA.pow(expInv).toFloat()
		val y = span * sinA.pow(expInv).toFloat()
		return x to y
	}
}
