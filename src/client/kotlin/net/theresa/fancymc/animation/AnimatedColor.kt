package net.theresa.fancymc.animation

import net.theresa.fancymc.render.ColorUtil
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt

/**
 * ARGB 4 通道平滑阻尼色彩动画，用于浅色/深色/午夜及自定义强调色实时热切换。
 */
class AnimatedColor(
	initialArgb: Int,
	private val speed: Float = 12f,
) {
	private var a = ColorUtil.alpha(initialArgb).toFloat()
	private var r = ColorUtil.red(initialArgb).toFloat()
	private var g = ColorUtil.green(initialArgb).toFloat()
	private var b = ColorUtil.blue(initialArgb).toFloat()

	private var targetArgb: Int = initialArgb
	var current: Int = initialArgb
		private set

	fun setTarget(newArgb: Int) {
		targetArgb = newArgb
	}

	fun snap(newArgb: Int) {
		targetArgb = newArgb
		current = newArgb
		a = ColorUtil.alpha(newArgb).toFloat()
		r = ColorUtil.red(newArgb).toFloat()
		g = ColorUtil.green(newArgb).toFloat()
		b = ColorUtil.blue(newArgb).toFloat()
	}

	fun update(deltaSeconds: Float, reducedMotion: Boolean = false): Int {
		if (reducedMotion || current == targetArgb) {
			if (current != targetArgb) snap(targetArgb)
			return current
		}
		val ta = ColorUtil.alpha(targetArgb).toFloat()
		val tr = ColorUtil.red(targetArgb).toFloat()
		val tg = ColorUtil.green(targetArgb).toFloat()
		val tb = ColorUtil.blue(targetArgb).toFloat()

		val k = 1f - exp(-speed * deltaSeconds.coerceIn(0f, 0.05f))
		a += (ta - a) * k
		r += (tr - r) * k
		g += (tg - g) * k
		b += (tb - b) * k

		if (abs(ta - a) < 0.35f && abs(tr - r) < 0.35f && abs(tg - g) < 0.35f && abs(tb - b) < 0.35f) {
			snap(targetArgb)
		} else {
			current = ColorUtil.argb(a.roundToInt(), r.roundToInt(), g.roundToInt(), b.roundToInt())
		}
		return current
	}
}
