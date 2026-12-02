package net.theresa.fancymc.font

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * 高清字体抗锯齿 Alpha 感知校准、2D 3×3 Unsharp Mask 锐化与 Mipmap 下采样处理器。
 *
 * 默认 (`gamma = 1.0, sharpness = 0.0`) 时保持 FreeType 原生线性覆盖率并交由片元着色器 `hd_text.fsh`
 * 根据浅/深背景执行动态双极感知补偿；当用户调整可选滑块时，提供无边界振铃的 2D 锐化与 Gamma LUT 微调。
 */
class GlyphAlphaProcessor(
	gamma: Float = 1.0f,
	sharpness: Float = 0.0f,
) {
	private val lut = ByteArray(256)
	var gamma: Float = gamma
		private set
	var sharpness: Float = sharpness
		private set

	init {
		rebuildLut(gamma, sharpness)
	}

	fun rebuildLut(newGamma: Float, newSharpness: Float) {
		gamma = newGamma.coerceIn(0.55f, 1.50f)
		sharpness = newSharpness.coerceIn(0f, 0.50f)

		lut[0] = 0
		lut[255] = 255.toByte()
		for (i in 1..254) {
			val linear = i / 255.0
			var v = linear.pow(gamma.toDouble())
			if (sharpness > 0.001f) {
				val smooth = v * v * (3.0 - 2.0 * v)
				v += (smooth - v) * (sharpness.toDouble() * 0.65)
			}
			lut[i] = (v.coerceIn(0.0, 1.0) * 255.0).roundToInt().toByte()
		}
	}

	fun mapAlpha(rawUnsignedByte: Int): Byte = lut[rawUnsignedByte and 0xFF]

	/**
	 * 将源灰度位图施加可选 2D 3×3 Unsharp Mask 锐化 + Gamma 校准，并写入四周严格清零护边的目标缓冲。
	 */
	fun processToPaddedBuffer(
		src: ByteArray,
		srcWidth: Int,
		srcHeight: Int,
		srcPitch: Int,
		dst: ByteArray,
		pad: Int = 1,
		dstWidth: Int = srcWidth + pad * 2,
		dstHeight: Int = srcHeight + pad * 2,
	) {
		dst.fill(0, 0, minOf(dst.size, dstWidth * dstHeight))
		if (srcWidth <= 0 || srcHeight <= 0) return

		val absPitch = abs(srcPitch)
		val sharpenGain = (sharpness * 1.45f).coerceIn(0f, 0.72f)
		val apply2dSharpen = sharpenGain > 0.01f

		fun readSrc(col: Int, row: Int): Int {
			if (col < 0 || col >= srcWidth || row < 0 || row >= srcHeight) return 0
			val srcRow = if (srcPitch >= 0) row else (srcHeight - 1 - row)
			return src[srcRow * absPitch + col].toInt() and 0xFF
		}

		for (y in 0 until srcHeight) {
			val dstRowOffset = (y + pad) * dstWidth + pad
			for (x in 0 until srcWidth) {
				val center = readSrc(x, y)
				if (center == 0 && !apply2dSharpen) {
					dst[dstRowOffset + x] = 0
					continue
				}
				val sample = if (apply2dSharpen) {
					val blur = (
						readSrc(x - 1, y - 1) + 2 * readSrc(x, y - 1) + readSrc(x + 1, y - 1) +
							2 * readSrc(x - 1, y) + 4 * center + 2 * readSrc(x + 1, y) +
							readSrc(x - 1, y + 1) + 2 * readSrc(x, y + 1) + readSrc(x + 1, y + 1)
						) ushr 4
					val enhanced = center + ((center - blur) * sharpenGain).roundToInt()
					enhanced.coerceIn(0, 255)
				} else {
					center
				}
				dst[dstRowOffset + x] = lut[sample]
			}
		}
	}

	/**
	 * 对带护边缓冲执行 2×2 区域平均下采样，生成下一个 Mipmap 级别。
	 */
	fun downsampleMipmap2x(
		src: ByteArray,
		srcW: Int,
		srcH: Int,
		dst: ByteArray,
	): Pair<Int, Int> {
		val dstW = (srcW / 2).coerceAtLeast(1)
		val dstH = (srcH / 2).coerceAtLeast(1)
		dst.fill(0, 0, minOf(dst.size, dstW * dstH))

		for (y in 0 until dstH) {
			val sy = y * 2
			val sy1 = minOf(sy + 1, srcH - 1)
			val r0 = sy * srcW
			val r1 = sy1 * srcW
			val outRow = y * dstW
			for (x in 0 until dstW) {
				val sx = x * 2
				val sx1 = minOf(sx + 1, srcW - 1)
				val avg = ((src[r0 + sx].toInt() and 0xFF) +
					(src[r0 + sx1].toInt() and 0xFF) +
					(src[r1 + sx].toInt() and 0xFF) +
					(src[r1 + sx1].toInt() and 0xFF) + 2) ushr 2
				if (avg > 0) {
					dst[outRow + x] = minOf(255, (avg * 1.05f).roundToInt()).toByte()
				}
			}
		}
		return dstW to dstH
	}

	/**
	 * 对 FreeType 2× 超采样位图执行精确 2× 区域下采样。
	 */
	fun downsampleSupersampled2x(
		src: ByteArray,
		srcWidth: Int,
		srcHeight: Int,
		srcPitch: Int,
	): Triple<ByteArray, Int, Int> {
		val outW = ((srcWidth + 1) / 2).coerceAtLeast(1)
		val outH = ((srcHeight + 1) / 2).coerceAtLeast(1)
		val out = ByteArray(outW * outH)
		val absPitch = abs(srcPitch)

		fun sample(col: Int, row: Int): Int {
			if (col < 0 || col >= srcWidth || row < 0 || row >= srcHeight) return 0
			val r = if (srcPitch >= 0) row * absPitch else (srcHeight - 1 - row) * absPitch
			return src[r + col].toInt() and 0xFF
		}

		for (y in 0 until outH) {
			val sy = y * 2
			val outRow = y * outW
			for (x in 0 until outW) {
				val sx = x * 2
				val sum = sample(sx, sy) + sample(sx + 1, sy) + sample(sx, sy + 1) + sample(sx + 1, sy + 1)
				out[outRow + x] = ((sum + 2) ushr 2).coerceIn(0, 255).toByte()
			}
		}
		return Triple(out, outW, outH)
	}
}
