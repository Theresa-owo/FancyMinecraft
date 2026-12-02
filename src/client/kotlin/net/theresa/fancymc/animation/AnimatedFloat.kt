package net.theresa.fancymc.animation

import kotlin.math.abs
import kotlin.math.exp

/**
 * 指数平滑阻尼浮点动画（适用于悬停、焦点与滚动条淡入淡出）。
 */
class AnimatedFloat(
	initial: Float,
	private val speed: Float = 14f,
) {
	var current: Float = initial
		private set
	val value: Float get() = current
	var target: Float = initial
		private set

	fun setTarget(value: Float) {
		target = value
	}

	fun snap(value: Float) {
		current = value
		target = value
	}

	fun update(deltaSeconds: Float, reducedMotion: Boolean = false): Float {
		if (reducedMotion || abs(target - current) < 1e-4f) {
			current = target
			return current
		}
		val factor = 1f - exp(-speed * deltaSeconds.coerceIn(0f, 0.05f))
		current += (target - current) * factor
		if (abs(target - current) < 1e-4f) {
			current = target
		}
		return current
	}
}
