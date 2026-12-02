package net.theresa.fancymc.feature.font

import com.google.gson.Gson
import com.google.gson.JsonElement
import net.theresa.fancymc.config.ClarityMode
import net.theresa.fancymc.config.HintingMode
import net.theresa.fancymc.feature.FeatureConfigCodec
import net.theresa.fancymc.font.HdFontConfig
import net.theresa.fancymc.font.HdFontEngine

/**
 * 「字体（MC 原生字体接管）」子功能独立持久化配置模型。
 *
 * 存储于 `settings.json -> features.native_font` 命名空间下，
 * 自行负责数值范围裁剪与 [HdFontConfig] 运行时状态的双向同步。
 */
data class NativeFontSettings(
	var enabled: Boolean = true,
	var selectedPresetId: String = "",
	var primaryFontFile: String = "",
	var fallbackFontFile: String = "",
	var clarityMode: ClarityMode = ClarityMode.SUBPIXEL_4X_1X,
	var fontSizePt: Float = 9.0f,
	var supersample: Float = 2.0f,
	var gamma: Float = 1.0f,
	var sharpness: Float = 0.0f,
	var hintingMode: HintingMode = HintingMode.LIGHT,
	var baselineShift: Float = 0.15f,
	var overrideUniform: Boolean = true,
) {
	/** 校验并裁剪畸形或越界配置字段，防止损坏的 JSON 导致引擎异常。 */
	fun sanitize(): NativeFontSettings = apply {
		if ((selectedPresetId as Any?) == null) selectedPresetId = ""
		if ((primaryFontFile as Any?) == null) primaryFontFile = ""
		if ((fallbackFontFile as Any?) == null) fallbackFontFile = ""
		if ((clarityMode as Any?) == null) clarityMode = ClarityMode.SUBPIXEL_4X_1X
		if ((hintingMode as Any?) == null) hintingMode = HintingMode.LIGHT
		fontSizePt = fontSizePt.coerceIn(7.5f, 11.5f)
		supersample = supersample.coerceIn(1.0f, 3.0f)
		gamma = gamma.coerceIn(0.55f, 1.50f)
		sharpness = sharpness.coerceIn(0f, 0.50f)
		baselineShift = baselineShift.coerceIn(-1.5f, 1.5f)
	}

	/** 将当前设置同步写入字体引擎运行时状态，并按需触发图集重载。 */
	fun applyToRuntime(reloadEngine: Boolean = true) {
		sanitize()
		HdFontConfig.enabled = enabled
		HdFontConfig.selectedPresetId = selectedPresetId
		HdFontConfig.primaryFontFile = primaryFontFile
		HdFontConfig.fallbackFontFile = fallbackFontFile
		HdFontConfig.clarityMode = clarityMode
		HdFontConfig.fontSizePt = fontSizePt
		HdFontConfig.supersample = supersample
		HdFontConfig.gamma = gamma
		HdFontConfig.sharpness = sharpness
		HdFontConfig.hintingMode = hintingMode
		HdFontConfig.baselineShift = baselineShift
		HdFontConfig.overrideUniform = overrideUniform
		if (reloadEngine) {
			HdFontEngine.reloadFromConfig()
		}
	}

	companion object {
		/** 从当前字体引擎运行时状态抓取最新配置快照。 */
		fun snapshotFromRuntime(): NativeFontSettings = NativeFontSettings(
			enabled = HdFontConfig.enabled,
			selectedPresetId = HdFontConfig.selectedPresetId,
			primaryFontFile = HdFontConfig.primaryFontFile,
			fallbackFontFile = HdFontConfig.fallbackFontFile,
			clarityMode = HdFontConfig.clarityMode,
			fontSizePt = HdFontConfig.fontSizePt,
			supersample = HdFontConfig.supersample,
			gamma = HdFontConfig.gamma,
			sharpness = HdFontConfig.sharpness,
			hintingMode = HdFontConfig.hintingMode,
			baselineShift = HdFontConfig.baselineShift,
			overrideUniform = HdFontConfig.overrideUniform,
		).sanitize()
	}
}

/**
 * 字体模块配置编解码器实现。
 */
object NativeFontConfigCodec : FeatureConfigCodec {
	override fun encodeToJson(gson: Gson): JsonElement =
		gson.toJsonTree(NativeFontSettings.snapshotFromRuntime())

	override fun decodeAndApply(element: JsonElement?, gson: Gson) {
		val parsed = if (element == null || element.isJsonNull) {
			NativeFontSettings()
		} else {
			runCatching { gson.fromJson(element, NativeFontSettings::class.java) }.getOrNull() ?: NativeFontSettings()
		}
		parsed.applyToRuntime(reloadEngine = true)
	}

	override fun resetToDefaults() {
		NativeFontSettings().applyToRuntime(reloadEngine = true)
	}
}
