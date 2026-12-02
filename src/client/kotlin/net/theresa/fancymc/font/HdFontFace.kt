package net.theresa.fancymc.font

import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap
import net.minecraft.client.gui.font.providers.FreeTypeUtil
import net.theresa.fancymc.config.HintingMode
import net.theresa.fancymc.render.FontWeight
import org.lwjgl.system.MemoryStack
import org.lwjgl.system.MemoryUtil
import org.lwjgl.util.freetype.FT_Face
import org.lwjgl.util.freetype.FT_Vector
import org.lwjgl.util.freetype.FreeType
import java.nio.ByteBuffer
import java.nio.file.Files
import java.nio.file.Path
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 原生 FreeType 2.15 字体面（`FT_Face`）堆外内存封装，支持 4-Phase（0 / 0.25 / 0.50 / 0.75 px）水平亚像素精确光栅化。
 */
class HdFontFace private constructor(
	val sourcePath: Path,
	private var fontMemory: ByteBuffer?,
	private var face: FT_Face?,
) : AutoCloseable {

	data class RasterizedGlyph(
		val width: Int,
		val height: Int,
		val bearingLeftPx: Int,
		val bearingTopPx: Int,
		val advancePx: Float,
		val pitch: Int,
		val bitmapBytes: ByteArray?,
	)

	private val glyphIndexCache = Int2IntOpenHashMap(512).apply {
		defaultReturnValue(-1)
	}
	private var currentPixelSize: Int = -1
	val familyName: String = face?.family_nameString() ?: sourcePath.fileName.toString()

	fun hasGlyph(codePoint: Int): Boolean = resolveGlyphIndex(codePoint) != 0

	fun resolveGlyphIndex(codePoint: Int): Int {
		val cached = glyphIndexCache.get(codePoint)
		if (cached != -1) return cached
		val ftFace = face ?: return 0
		val idx = synchronized(FreeTypeUtil.LIBRARY_LOCK) {
			FreeType.FT_Get_Char_Index(ftFace, codePoint.toLong())
		}
		glyphIndexCache.put(codePoint, idx)
		return idx
	}

	/**
	 * 以指定物理像素高度、[HintingMode]、水平亚像素相位 (`subpixelPhase in 0..3`, 每档 1/4 px) 及矢量字重光栅化目标字形。
	 */
	fun rasterize(
		codePoint: Int,
		pixelSize: Int,
		hintingMode: HintingMode,
		subpixelPhase: Int = 0,
		measureOnly: Boolean = false,
		weight: FontWeight = FontWeight.REGULAR,
	): RasterizedGlyph? {
		val glyphIdx = resolveGlyphIndex(codePoint)
		if (glyphIdx == 0) return null
		val ftFace = face ?: return null
		val clampedPhase = subpixelPhase.coerceIn(0, 3)
		val isCjk = isCjkCodePoint(codePoint)
		// 屏幕小字号温润轮廓增实（Balanced Stem Darkening）：
		// 在消除灰度光栅化细弱空洞感的同时，保持多笔画汉字内白清朗通透，并拉开正文与标题字重阶梯
		val baseStemUnitsX = if (isCjk) {
			pixelSize * 0.62f + 4.5f
		} else {
			pixelSize * 0.50f + 3.5f
		}
		val weightExtraUnitsX = if (weight == FontWeight.REGULAR) {
			0f
		} else {
			val factor = if (isCjk) weight.emboldenFactor * 0.90f else weight.emboldenFactor * 0.62f
			pixelSize * factor * 64f
		}
		val totalUnitsX = baseStemUnitsX + weightExtraUnitsX
		val needEmbolden = totalUnitsX >= 4f
		val xStrength = if (needEmbolden) totalUnitsX.roundToInt().coerceAtLeast(5).toLong() else 0L
		val yStrength = if (needEmbolden) (totalUnitsX * (if (isCjk) 0.72f else 0.68f)).roundToInt().coerceAtLeast(4).toLong() else 0L
		val extraAdvance = when {
			!needEmbolden -> 0f
			isCjk -> (xStrength / 64.0f) * (if (weight == FontWeight.REGULAR) 0.22f else 0.38f)
			else -> (xStrength / 64.0f) * 0.45f
		}

		synchronized(FreeTypeUtil.LIBRARY_LOCK) {
			if (currentPixelSize != pixelSize) {
				val err = FreeType.FT_Set_Pixel_Sizes(ftFace, 0, pixelSize)
				if (err != 0) return null
				currentPixelSize = pixelSize
			}

			val useTransform = !measureOnly && clampedPhase != 0
			if (useTransform) {
				MemoryStack.stackPush().use { stack ->
					val delta = FT_Vector.malloc(stack)
					// 1 像素 = 64 个 FreeType 26.6 定点单位；1/4 像素对应 16 单位
					delta.set(clampedPhase * 16L, 0L)
					FreeType.FT_Set_Transform(ftFace, null, delta)
				}
			} else {
				FreeType.FT_Set_Transform(ftFace, null, null)
			}

			val directRender = !measureOnly && !needEmbolden
			val loadFlags = buildLoadFlags(hintingMode, render = directRender)
			val err = FreeType.FT_Load_Glyph(ftFace, glyphIdx, loadFlags)
			if (useTransform) {
				FreeType.FT_Set_Transform(ftFace, null, null)
			}
			if (err != 0) return null

			val slot = ftFace.glyph() ?: return null
			val advancePx = slot.advance().x() / 64.0f + extraAdvance
			if (measureOnly) {
				return RasterizedGlyph(0, 0, 0, 0, advancePx, 0, null)
			}

			if (needEmbolden) {
				if (slot.format() == FreeType.FT_GLYPH_FORMAT_OUTLINE) {
					FreeType.FT_Outline_EmboldenXY(slot.outline(), xStrength, yStrength)
				}
				val renderMode = if (hintingMode == HintingMode.LIGHT) {
					FreeType.FT_RENDER_MODE_LIGHT
				} else {
					FreeType.FT_RENDER_MODE_NORMAL
				}
				if (FreeType.FT_Render_Glyph(slot, renderMode) != 0) return null
			}

			val bitmap = slot.bitmap()
			val w = bitmap.width()
			val h = bitmap.rows()
			val bearingLeft = slot.bitmap_left()
			val bearingTop = slot.bitmap_top()
			if (w <= 0 || h <= 0) {
				return RasterizedGlyph(0, 0, bearingLeft, bearingTop, advancePx, 0, null)
			}

			val pitch = bitmap.pitch()
			val byteCount = abs(pitch) * h
			val buf = bitmap.buffer(byteCount) ?: return null
			val copy = ByteArray(byteCount)
			val oldPos = buf.position()
			buf.get(copy)
			buf.position(oldPos)

			return RasterizedGlyph(w, h, bearingLeft, bearingTop, advancePx, pitch, copy)
		}
	}

	private fun isCjkCodePoint(cp: Int): Boolean =
		cp in 0x2E80..0x9FFF || cp in 0x3400..0x4DBF || cp in 0xF900..0xFAFF || cp in 0xFF01..0xFF60

	private fun buildLoadFlags(mode: HintingMode, render: Boolean): Int {
		var flags = when (mode) {
			HintingMode.LIGHT -> FreeType.FT_LOAD_TARGET_LIGHT
			HintingMode.NORMAL -> FreeType.FT_LOAD_TARGET_NORMAL
			HintingMode.NONE -> FreeType.FT_LOAD_NO_HINTING
		}
		if (render) flags = flags or FreeType.FT_LOAD_RENDER
		return flags
	}

	override fun close() {
		synchronized(FreeTypeUtil.LIBRARY_LOCK) {
			face?.let {
				runCatching { FreeType.FT_Done_Face(it) }
				face = null
			}
			fontMemory?.let {
				MemoryUtil.memFree(it)
				fontMemory = null
			}
			glyphIndexCache.clear()
		}
	}

	companion object {
		fun load(path: Path): HdFontFace? {
			if (!Files.isRegularFile(path)) return null
			val bytes = runCatching { Files.readAllBytes(path) }.getOrNull() ?: return null
			if (bytes.isEmpty()) return null

			val directBuf = MemoryUtil.memAlloc(bytes.size)
			directBuf.put(bytes)
			directBuf.flip()

			synchronized(FreeTypeUtil.LIBRARY_LOCK) {
				val lib = runCatching { FreeTypeUtil.getLibrary() }.getOrNull() ?: run {
					MemoryUtil.memFree(directBuf)
					return null
				}
				MemoryStack.stackPush().use { stack ->
					val ptr = stack.mallocPointer(1)
					val err = FreeType.FT_New_Memory_Face(lib, directBuf, 0L, ptr)
					if (err != 0) {
						MemoryUtil.memFree(directBuf)
						return null
					}
					val face = FT_Face.create(ptr.get(0))
					return HdFontFace(path, directBuf, face)
				}
			}
		}
	}
}
