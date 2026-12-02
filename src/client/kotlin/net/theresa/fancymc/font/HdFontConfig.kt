package net.theresa.fancymc.font

import net.theresa.fancymc.config.ClarityMode
import net.theresa.fancymc.config.HintingMode

/**
 * 自研高清字体渲染引擎实时状态参数与性能遥测模型。
 */
object HdFontConfig {
	@Volatile
	var enabled: Boolean = true

	@Volatile
	var selectedPresetId: String = ""

	@Volatile
	var primaryFontFile: String = ""

	@Volatile
	var fallbackFontFile: String = ""

	@Volatile
	var clarityMode: ClarityMode = ClarityMode.SUBPIXEL_4X_1X

	@Volatile
	var fontSizePt: Float = 9.2f

	@Volatile
	var supersample: Float = 2.0f

	@Volatile
	var gamma: Float = 1.0f

	@Volatile
	var sharpness: Float = 0.0f

	@Volatile
	var hintingMode: HintingMode = HintingMode.LIGHT

	@Volatile
	var baselineShift: Float = 0.15f

	@Volatile
	var overrideUniform: Boolean = true

	data class Telemetry(
		val activeFontName: String,
		val activePrimaryName: String,
		val activeFallbackName: String,
		val loadedFaceCount: Int,
		val guiScale: Int,
		val rasterPixelSize: Int,
		val clarityMode: ClarityMode,
		val atlasPageCount: Int,
		val atlasPageSize: Int,
		val mipLevels: Int,
		val averageOccupancy: Float,
		val cachedGlyphCount: Int,
		val cacheHits: Long,
		val rasterizeCount: Long,
		val avgRasterizeMicros: Float,
		val missingFallbackCount: Int,
	) {
		val cacheHitRate: Float
			get() {
				val total = cacheHits + rasterizeCount
				return if (total <= 0L) 1f else cacheHits.toFloat() / total.toFloat()
			}
	}
}
