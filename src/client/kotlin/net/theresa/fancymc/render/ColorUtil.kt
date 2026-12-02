package net.theresa.fancymc.render

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 32 位 ARGB 色彩分解、插值与 HSB 转换纯数学工具库。
 */
object ColorUtil {
	fun argb(a: Int, r: Int, g: Int, b: Int): Int =
		((a.coerceIn(0, 255) shl 24)
			or (r.coerceIn(0, 255) shl 16)
			or (g.coerceIn(0, 255) shl 8)
			or b.coerceIn(0, 255))

	fun rgb(r: Int, g: Int, b: Int): Int = argb(255, r, g, b)

	fun alpha(argb: Int): Int = (argb ushr 24) and 0xFF
	fun red(argb: Int): Int = (argb ushr 16) and 0xFF
	fun green(argb: Int): Int = (argb ushr 8) and 0xFF
	fun blue(argb: Int): Int = argb and 0xFF

	fun withAlpha(argb: Int, alpha: Int): Int =
		(argb and 0x00FFFFFF) or (alpha.coerceIn(0, 255) shl 24)

	fun multiplyAlpha(argb: Int, factor: Float): Int =
		withAlpha(argb, (alpha(argb) * factor.coerceIn(0f, 1f)).roundToInt())

	fun lerp(from: Int, to: Int, t: Float): Int {
		val f = t.coerceIn(0f, 1f)
		val a = (alpha(from) + (alpha(to) - alpha(from)) * f).roundToInt()
		val r = (red(from) + (red(to) - red(from)) * f).roundToInt()
		val g = (green(from) + (green(to) - green(from)) * f).roundToInt()
		val b = (blue(from) + (blue(to) - blue(from)) * f).roundToInt()
		return argb(a, r, g, b)
	}

	fun mix(from: Int, to: Int, t: Float): Int = lerp(from, to, t)

	fun luminance(argb: Int): Float =
		(0.299f * red(argb) + 0.587f * green(argb) + 0.114f * blue(argb)) / 255f

	fun bestForeground(bgArgb: Int): Int =
		if (luminance(bgArgb) > 0.56f) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()

	fun hsbToArgb(hue: Float, saturation: Float, brightness: Float, alpha: Float = 1f): Int {
		val s = saturation.coerceIn(0f, 1f)
		val v = brightness.coerceIn(0f, 1f)
		val a = (alpha.coerceIn(0f, 1f) * 255f).roundToInt()
		if (s <= 1e-4f) {
			val gray = (v * 255f).roundToInt()
			return argb(a, gray, gray, gray)
		}
		val h = ((hue % 1f) + 1f) % 1f * 6f
		val i = h.toInt()
		val f = h - i
		val p = v * (1f - s)
		val q = v * (1f - s * f)
		val t = v * (1f - s * (1f - f))
		val (rf, gf, bf) = when (i % 6) {
			0 -> Triple(v, t, p)
			1 -> Triple(q, v, p)
			2 -> Triple(p, v, t)
			3 -> Triple(p, q, v)
			4 -> Triple(t, p, v)
			else -> Triple(v, p, q)
		}
		return argb(a, (rf * 255f).roundToInt(), (gf * 255f).roundToInt(), (bf * 255f).roundToInt())
	}

	fun argbToHsb(argb: Int): FloatArray {
		val r = red(argb) / 255f
		val g = green(argb) / 255f
		val b = blue(argb) / 255f
		val a = alpha(argb) / 255f
		val maxC = maxOf(r, g, b)
		val minC = minOf(r, g, b)
		val delta = maxC - minC
		val s = if (maxC <= 1e-5f) 0f else delta / maxC
		var h = if (delta <= 1e-5f) {
			0f
		} else when (maxC) {
			r -> (g - b) / delta
			g -> 2f + (b - r) / delta
			else -> 4f + (r - g) / delta
		}
		h /= 6f
		if (h < 0f) h += 1f
		return floatArrayOf(h, s, maxC, a)
	}

	fun toHex(argb: Int, includeAlpha: Boolean = false): String = if (includeAlpha) {
		"#%08X".format(argb)
	} else {
		"#%06X".format(argb and 0x00FFFFFF)
	}

	fun parseHex(hex: String, fallback: Int): Int {
		val cleaned = hex.trim().removePrefix("#")
		return runCatching {
			when (cleaned.length) {
				6 -> (0xFF000000L or cleaned.toLong(16)).toInt()
				8 -> cleaned.toLong(16).toInt()
				else -> fallback
			}
		}.getOrDefault(fallback)
	}

	/**
	 * 以 4 档可辨识对比色对 2D 数值比较提供安全绝对差校验辅助。
	 */
	fun maxChannelDiff(c1: Int, c2: Int): Int =
		maxOf(
			abs(alpha(c1) - alpha(c2)),
			abs(red(c1) - red(c2)),
			abs(green(c1) - green(c2)),
			abs(blue(c1) - blue(c2)),
		)
}
