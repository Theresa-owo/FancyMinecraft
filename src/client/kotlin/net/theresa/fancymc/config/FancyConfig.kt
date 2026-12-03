package net.theresa.fancymc.config

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import net.theresa.fancymc.feature.FeatureRegistry
import net.theresa.fancymc.theme.ThemeManager
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.exists

/**
 * 界面语言模式（支持跟随 Minecraft 客户端语言或实时手动切换）。
 */
enum class LanguageMode {
	FOLLOW_MC,
	ZH_CN,
	EN_US,
}

/**
 * 窗体玻璃材质模式（窗外世界始终 100% 锐利清晰，仅对窗体与浮窗施加材质）。
 */
enum class WindowMaterial {
	/** 局部真高斯毛玻璃（侧栏通透、主窗体轻磨砂）。 */
	FROSTED,

	/** 云母材质（宽域柔和环境采色与温润光泽）。 */
	MICA,

	/** 纯净扁平不透明底板（零离屏模糊开销）。 */
	SOLID,
}

/**
 * 自研高清字体引擎渲染清晰度模式。
 */
enum class ClarityMode {
	SUBPIXEL_4X_1X,
	MIPMAP_TRILINEAR,
}

/**
 * FreeType 网格微调模式。
 */
enum class HintingMode {
	LIGHT,
	NORMAL,
	NONE,
}

/**
 * FancyMinecraft 模块化持久化配置中心（Schema v2）。
 *
 * 配置文件 `config/fancyminecraft/settings.json` 严格划分为两层：
 * 1. `system`：管理系统壳与个性化底座参数（主题、材质、模糊、强调色、动效、语言、满帧）；
 * 2. `features.<featureId>`：各游戏子功能的命名空间配置段，由各子功能自己的 [net.theresa.fancymc.feature.FeatureConfigCodec] 编解码，
 *    新增或删除游戏功能时零侵入核心配置类。
 *
 * 读取旧版无 `schemaVersion` 的扁平配置文件时，自动平滑迁移系统与字体字段并忽略已废弃字段。
 */
object FancyConfig {
	const val CURRENT_SCHEMA_VERSION: Int = 2
	private const val LEGACY_NATIVE_FONT_FEATURE_ID: String = "native_font"

	data class SystemData(
		var themeId: String = "fancy_dark",
		var accentOverride: Int = 0,
		var windowMaterial: WindowMaterial = WindowMaterial.FROSTED,
		var blurStrength: Int = 68,
		var windowOpacity: Float = 0.72f,
		var reducedMotion: Boolean = false,
		var rubberBandScroll: Boolean = true,
		var uncapMenuFps: Boolean = true,
		var languageMode: LanguageMode = LanguageMode.FOLLOW_MC,
	)

	data class Data(
		var schemaVersion: Int = CURRENT_SCHEMA_VERSION,
		var system: SystemData = SystemData(),
		var features: MutableMap<String, JsonElement> = LinkedHashMap(),
	)

	private val gson: Gson = GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create()

	@Volatile
	var data: Data = Data()
		private set

	private var configPath: Path? = null

	var themeId: String
		get() = data.system.themeId
		set(value) { data.system.themeId = value }

	var accentOverride: Int
		get() = data.system.accentOverride
		set(value) { data.system.accentOverride = value }

	var windowMaterial: WindowMaterial
		get() = data.system.windowMaterial
		set(value) { data.system.windowMaterial = value }

	/** 只要不是 SOLID 即启用窗体局部高斯模糊。 */
	val blurEnabled: Boolean
		get() = data.system.windowMaterial != WindowMaterial.SOLID

	var blurStrength: Int
		get() = data.system.blurStrength
		set(value) { data.system.blurStrength = value.coerceIn(0, 100) }

	var windowOpacity: Float
		get() = data.system.windowOpacity
		set(value) { data.system.windowOpacity = value.coerceIn(0.45f, 1.0f) }

	var reducedMotion: Boolean
		get() = data.system.reducedMotion
		set(value) { data.system.reducedMotion = value }

	var rubberBandScroll: Boolean
		get() = data.system.rubberBandScroll
		set(value) { data.system.rubberBandScroll = value }

	var uncapMenuFps: Boolean
		get() = data.system.uncapMenuFps
		set(value) { data.system.uncapMenuFps = value }

	var languageMode: LanguageMode
		get() = data.system.languageMode
		set(value) { data.system.languageMode = value }

	fun resolveConfigFile(gameDir: Path): Path =
		gameDir.resolve("config").resolve("fancyminecraft").resolve("settings.json")

	fun getConfigFilePathString(): String =
		configPath?.toAbsolutePath()?.toString() ?: "config/fancyminecraft/settings.json"

	@Synchronized
	fun load(gameDir: Path?) {
		if (gameDir == null) return
		val file = resolveConfigFile(gameDir)
		configPath = file
		if (!file.exists()) {
			data = Data()
			save()
			return
		}
		data = runCatching {
			val raw = Files.readString(file)
			fromJson(raw)
		}.getOrElse { Data() }
	}

	@Synchronized
	fun save() {
		val file = configPath ?: return
		runCatching {
			Files.createDirectories(file.parent)
			Files.writeString(file, toJson(data))
		}
	}

	/** 从主题管理器与全部已注册子功能采集最新运行时状态并持久化。 */
	@Synchronized
	fun syncFromRuntimeAndSave() {
		data.schemaVersion = CURRENT_SCHEMA_VERSION
		data.system.themeId = ThemeManager.target.id
		data.system.accentOverride = ThemeManager.accentOverride
		data.system.windowOpacity = ThemeManager.windowOpacity

		for (feature in FeatureRegistry.all()) {
			val codec = feature.configCodec() ?: continue
			data.features[feature.meta.id] = codec.encodeToJson(gson)
		}
		save()
	}

	/** 将当前配置应用到主题系统与全部已注册子功能。 */
	@Synchronized
	fun applyToRuntime() {
		val sys = sanitizeSystem(data.system)
		data.system = sys
		ThemeManager.presets.firstOrNull { it.id == sys.themeId }?.let { ThemeManager.setTheme(it) }
		ThemeManager.setAccentOverride(sys.accentOverride)
		ThemeManager.setWindowOpacity(sys.windowOpacity)

		for (feature in FeatureRegistry.all()) {
			val codec = feature.configCodec() ?: continue
			codec.decodeAndApply(data.features[feature.meta.id], gson)
		}
	}

	/** 将系统设置与全部子功能恢复为出厂默认值并立即保存。 */
	@Synchronized
	fun resetAll() {
		data = Data()
		ThemeManager.presets.firstOrNull { it.id == data.system.themeId }?.let { ThemeManager.setTheme(it) }
		ThemeManager.setAccentOverride(data.system.accentOverride)
		ThemeManager.setWindowOpacity(data.system.windowOpacity)
		FeatureRegistry.resetAllToDefaults()
		syncFromRuntimeAndSave()
	}

	fun toJson(source: Data = data): String = gson.toJson(source)

	/**
	 * 反序列化配置 JSON，支持 Schema v2 与旧版 v1 扁平格式无缝自动迁移。
	 */
	fun fromJson(json: String): Data {
		val root = runCatching { JsonParser.parseString(json) }.getOrNull()
		if (root == null || !root.isJsonObject) return Data()
		val obj = root.asJsonObject

		val isV2 = obj.has("system") || (obj.has("schemaVersion") && runCatching { obj.get("schemaVersion").asInt }.getOrDefault(0) >= 2)
		val result = if (isV2) parseV2(obj) else migrateLegacyV1(obj)
		result.schemaVersion = CURRENT_SCHEMA_VERSION
		result.system = sanitizeSystem(result.system)
		return result
	}

	private fun parseV2(obj: JsonObject): Data {
		val sys = runCatching {
			obj.get("system")?.let { gson.fromJson(it, SystemData::class.java) }
		}.getOrNull() ?: SystemData()

		val featMap = LinkedHashMap<String, JsonElement>()
		val featsObj = obj.get("features")?.takeIf { it.isJsonObject }?.asJsonObject
		if (featsObj != null) {
			for ((k, v) in featsObj.entrySet()) {
				if (v != null && !v.isJsonNull) {
					featMap[k] = v
				}
			}
		}
		return Data(CURRENT_SCHEMA_VERSION, sys, featMap)
	}

	/**
	 * 兼容迁移历史 v1 扁平 `settings.json`：保留系统主题/材质/语言与原生字体配置，静默丢弃旧版演示字段。
	 */
	private fun migrateLegacyV1(obj: JsonObject): Data {
		val sys = runCatching { gson.fromJson(obj, SystemData::class.java) }.getOrNull() ?: SystemData()
		val featMap = LinkedHashMap<String, JsonElement>()

		val fontNode = JsonObject()
		fun copyField(srcKey: String, dstKey: String) {
			val el = obj.get(srcKey)
			if (el != null && !el.isJsonNull) {
				fontNode.add(dstKey, el)
			}
		}
		copyField("fontEnabled", "enabled")
		copyField("fontPresetId", "selectedPresetId")
		copyField("primaryFontFile", "primaryFontFile")
		copyField("fallbackFontFile", "fallbackFontFile")
		copyField("clarityMode", "clarityMode")
		copyField("fontSizePt", "fontSizePt")
		copyField("supersample", "supersample")
		copyField("gamma", "gamma")
		copyField("sharpness", "sharpness")
		copyField("hintingMode", "hintingMode")
		copyField("baselineShift", "baselineShift")
		copyField("overrideUniform", "overrideUniform")

		if (fontNode.size() > 0) {
			featMap[LEGACY_NATIVE_FONT_FEATURE_ID] = fontNode
		}
		return Data(CURRENT_SCHEMA_VERSION, sys, featMap)
	}

	private fun sanitizeSystem(raw: SystemData): SystemData = raw.apply {
		if ((themeId as Any?) == null) themeId = "fancy_dark"
		val lowerId = themeId.lowercase()
		themeId = when {
			lowerId.endsWith("light") -> "fancy_light"
			lowerId.endsWith("midnight") || lowerId.endsWith("elevated") -> "fancy_midnight"
			else -> "fancy_dark"
		}
		if ((windowMaterial as Any?) == null) windowMaterial = WindowMaterial.FROSTED
		if ((languageMode as Any?) == null) languageMode = LanguageMode.FOLLOW_MC
		blurStrength = blurStrength.coerceIn(0, 100)
		windowOpacity = windowOpacity.coerceIn(0.45f, 1.0f)
	}
}
