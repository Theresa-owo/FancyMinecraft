package net.theresa.fancymc.animation

import kotlin.math.pow

/**
 * 标准无分配可比对缓动函数库（与物理弹簧并行作为渲染实验室参照基线）。
 */
fun interface Easing {
	operator fun invoke(t: Float): Float

	companion object {
		val LINEAR = Easing { t -> t.coerceIn(0f, 1f) }
		val CUBIC_OUT = Easing { t ->
			val x = 1f - t.coerceIn(0f, 1f)
			1f - x * x * x
		}
		val QUART_OUT = Easing { t ->
			val x = 1f - t.coerceIn(0f, 1f)
			1f - x * x * x * x
		}
		val SMOOTH_STEP = Easing { t ->
			val x = t.coerceIn(0f, 1f)
			x * x * (3f - 2f * x)
		}
		val BACK_OUT = Easing { t ->
			val x = t.coerceIn(0f, 1f)
			val c1 = 1.70158f
			val c3 = c1 + 1f
			1f + c3 * (x - 1f).pow(3) + c1 * (x - 1f).pow(2)
		}
	}
}
