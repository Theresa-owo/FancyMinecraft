package net.theresa.fancymc.animation

import kotlin.math.PI
import kotlin.math.abs

/**
 * 帧率无关的二阶连续阻尼物理弹簧（基于 `(response, dampingRatio)` 物理参数化模型）。
 *
 * 通过半隐式 Euler 高频子步积分（固定不超过 `1/240s` 步长）保证在 60Hz~500Hz+ 原生满帧环境下
 * 响应轨迹 100% 稳定一致且无零碎对象分配。
 */
class SpringFloat(
	initial: Float,
	val responseSeconds: Float = 0.28f,
	val dampingRatio: Float = 0.88f,
) {
	var current: Float = initial
		private set
	var target: Float = initial
		private set
	var velocity: Float = 0f
		private set

	val isSettled: Boolean
		get() = abs(target - current) < 1e-4f && abs(velocity) < 1e-3f

	fun setTarget(newTarget: Float) {
		target = newTarget
	}

	fun snap(value: Float) {
		current = value
		target = value
		velocity = 0f
	}

	fun addVelocity(deltaVelocity: Float) {
		velocity += deltaVelocity
	}

	fun update(deltaSeconds: Float, reducedMotion: Boolean = false): Float {
		if (reducedMotion || deltaSeconds <= 0f) {
			if (reducedMotion) {
				current = target
				velocity = 0f
			}
			return current
		}
		if (isSettled) {
			current = target
			velocity = 0f
			return current
		}

		val omega = (2.0 * PI / responseSeconds.coerceAtLeast(0.05f)).toFloat()
		val stiffness = omega * omega
		val damping = 2f * dampingRatio.coerceAtLeast(0.1f) * omega

		var remaining = deltaSeconds.coerceAtMost(0.05f)
		val maxSubStep = 1f / 240f
		while (remaining > 1e-6f) {
			val h = minOf(remaining, maxSubStep)
			val displacement = current - target
			val accel = -stiffness * displacement - damping * velocity
			velocity += accel * h
			current += velocity * h
			remaining -= h
		}

		if (abs(target - current) < 1e-4f && abs(velocity) < 1e-3f) {
			current = target
			velocity = 0f
		}
		return current
	}

	companion object {
		fun snappy(initial: Float = 0f): SpringFloat = SpringFloat(initial, responseSeconds = 0.24f, dampingRatio = 0.92f)
		fun interactive(initial: Float = 0f): SpringFloat = SpringFloat(initial, responseSeconds = 0.30f, dampingRatio = 0.84f)
		fun smooth(initial: Float = 0f): SpringFloat = SpringFloat(initial, responseSeconds = 0.38f, dampingRatio = 0.96f)
		fun bouncy(initial: Float = 0f): SpringFloat = SpringFloat(initial, responseSeconds = 0.36f, dampingRatio = 0.72f)
	}
}
