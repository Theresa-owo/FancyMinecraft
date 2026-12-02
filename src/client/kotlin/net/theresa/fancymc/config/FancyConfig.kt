package net.theresa.fancymc.config

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import net.theresa.fancymc.demo.DemoState
import net.theresa.fancymc.font.HdFontConfig
import net.theresa.fancymc.font.HdFontEngine
import net.theresa.fancymc.theme.ThemeManager
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.exists

/**
 * 界面语言模式（支持跟随 Minecraft 客户端语言或实时手动强制切换）。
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

	/** 云母材质（Mica：宽域柔和环境采色 + 温润低频光泽）。 */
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
 * FancyMinecraft 全局持久化配置中心。
 *
 * 精简移除冗余排版密度与多余实验开关，专注现代桌面外观、窗体毛玻璃/云母材质、
 * 原生满帧、多语言、4-Phase 高清字体与 HUD 小组件核心配置。
 */
object FancyConfig {
	data class Data(
		var themeId: String = "fancy_dark",
		var accentOverride: Int = 0,
		var windowMaterial: WindowMaterial = WindowMaterial.FROSTED,
		var blurStrength: Int = 68,
		var windowOpacity: Float = 0.72f,
		var reducedMotion: Boolean = false,
		var rubberBandScroll: Boolean = true,
		var uncapMenuFps: Boolean = true,
		var languageMode: LanguageMode = LanguageMode.FOLLOW_MC,
		var fontEnabled: Boolean = true,
		var fontPresetId: String = "",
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
		var hudEnabled: Boolean = true,
		var hudShowCoords: Boolean = true,
		var hudX: Float = 14f,
		var hudY: Float = 14f,
		var hudRadius: Float = 10f,
		var hudOpacity: Float = 0.85f,
		var hudScale: Float = 1.0f,
		var hudTitle: String = "FancyHUD",
		var hudAccent: Int = 0xFF2563EB.toInt(),
	)

	private val gson: Gson = GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create()

	@Volatile
	var data: Data = Data()
		private set

	private var configPath: Path? = null

	var themeId: String
		get() = data.themeId
		set(value) { data.themeId = value }

	var accentOverride: Int
		get() = data.accentOverride
		set(value) { data.accentOverride = value }

	var windowMaterial: WindowMaterial
		get() = data.windowMaterial
		set(value) { data.windowMaterial = value }

	/** 兼容快捷判断：只要不是 SOLID 即启用窗体局部高斯模糊。 */
	val blurEnabled: Boolean
		get() = data.windowMaterial != WindowMaterial.SOLID

	var blurStrength: Int
		get() = data.blurStrength
		set(value) { data.blurStrength = value.coerceIn(0, 100) }

	var windowOpacity: Float
		get() = data.windowOpacity
		set(value) { data.windowOpacity = value.coerceIn(0.45f, 1.0f) }

	var reducedMotion: Boolean
		get() = data.reducedMotion
		set(value) { data.reducedMotion = value }

	var rubberBandScroll: Boolean
		get() = data.rubberBandScroll
		set(value) { data.rubberBandScroll = value }

	var uncapMenuFps: Boolean
		get() = data.uncapMenuFps
		set(value) { data.uncapMenuFps = value }

	var languageMode: LanguageMode
		get() = data.languageMode
		set(value) { data.languageMode = value }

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

	@Synchronized
	fun syncFromRuntimeAndSave() {
		data.themeId = ThemeManager.target.id
		data.accentOverride = ThemeManager.accentOverride
		data.windowOpacity = ThemeManager.windowOpacity
		data.reducedMotion = DemoState.reducedMotion
		data.fontEnabled = HdFontConfig.enabled
		data.fontPresetId = HdFontConfig.selectedPresetId
		data.primaryFontFile = HdFontConfig.primaryFontFile
		data.fallbackFontFile = HdFontConfig.fallbackFontFile
		data.clarityMode = HdFontConfig.clarityMode
		data.fontSizePt = HdFontConfig.fontSizePt
		data.supersample = HdFontConfig.supersample
		data.gamma = HdFontConfig.gamma
		data.sharpness = HdFontConfig.sharpness
		data.hintingMode = HdFontConfig.hintingMode
		data.baselineShift = HdFontConfig.baselineShift
		data.overrideUniform = HdFontConfig.overrideUniform
		data.hudEnabled = DemoState.hudEnabled
		data.hudShowCoords = DemoState.hudShowCoords
		data.hudX = DemoState.hudX
		data.hudY = DemoState.hudY
		data.hudRadius = DemoState.hudRadius
		data.hudOpacity = DemoState.hudOpacity
		data.hudScale = DemoState.hudScale
		data.hudTitle = DemoState.hudTitle
		data.hudAccent = DemoState.hudAccent
		save()
	}

	@Synchronized
	fun applyToRuntime() {
		val d = data
		ThemeManager.presets.firstOrNull { it.id == d.themeId }?.let { ThemeManager.setTheme(it) }
		ThemeManager.setAccentOverride(d.accentOverride)
		ThemeManager.setWindowOpacity(d.windowOpacity)

		DemoState.reducedMotion = d.reducedMotion
		DemoState.hudEnabled = d.hudEnabled
		DemoState.hudShowCoords = d.hudShowCoords
		DemoState.hudX = d.hudX
		DemoState.hudY = d.hudY
		DemoState.hudRadius = d.hudRadius
		DemoState.hudOpacity = d.hudOpacity
		DemoState.hudScale = d.hudScale
		DemoState.hudTitle = d.hudTitle
		DemoState.hudAccent = d.hudAccent

		HdFontConfig.enabled = d.fontEnabled
		HdFontConfig.selectedPresetId = d.fontPresetId
		HdFontConfig.primaryFontFile = d.primaryFontFile
		HdFontConfig.fallbackFontFile = d.fallbackFontFile
		HdFontConfig.clarityMode = d.clarityMode
		HdFontConfig.fontSizePt = d.fontSizePt
		HdFontConfig.supersample = d.supersample
		HdFontConfig.gamma = d.gamma
		HdFontConfig.sharpness = d.sharpness
		HdFontConfig.hintingMode = d.hintingMode
		HdFontConfig.baselineShift = d.baselineShift
		HdFontConfig.overrideUniform = d.overrideUniform
		HdFontEngine.reloadFromConfig()
	}

	@Synchronized
	fun resetAll() {
		data = Data()
		applyToRuntime()
		save()
	}

	fun toJson(source: Data = data): String = gson.toJson(source)

	fun fromJson(json: String): Data = sanitize(gson.fromJson(json, Data::class.java) ?: Data())

	private fun sanitize(raw: Data): Data = raw.apply {
		// 平滑迁移历史存档主题标识至标准 fancy_* 主题
		if ((themeId as Any?) == null) themeId = "fancy_dark"
		val lowerId = themeId.lowercase()
		themeId = when {
			lowerId.endsWith("light") -> "fancy_light"
			lowerId.endsWith("midnight") || lowerId.endsWith("elevated") -> "fancy_midnight"
			else -> "fancy_dark"
		}
		// 防御 Gson Unsafe 反序列化畸形 JSON 时注入空枚举引用（通过 Any? 规避编译器冗余非空警告）
		if ((windowMaterial as Any?) == null) windowMaterial = WindowMaterial.FROSTED
		if ((languageMode as Any?) == null) languageMode = LanguageMode.FOLLOW_MC
		if ((clarityMode as Any?) == null) clarityMode = ClarityMode.SUBPIXEL_4X_1X
		if ((hintingMode as Any?) == null) hintingMode = HintingMode.LIGHT
		blurStrength = blurStrength.coerceIn(0, 100)
		windowOpacity = windowOpacity.coerceIn(0.45f, 1.0f)
		fontSizePt = fontSizePt.coerceIn(7.5f, 11.5f)
		supersample = supersample.coerceIn(1.0f, 3.0f)
		gamma = gamma.coerceIn(0.55f, 1.50f)
		sharpness = sharpness.coerceIn(0f, 0.50f)
		baselineShift = baselineShift.coerceIn(-1.5f, 1.5f)
		hudX = hudX.coerceIn(0f, 480f)
		hudY = hudY.coerceIn(0f, 260f)
		hudRadius = hudRadius.coerceIn(0f, 14f)
		hudOpacity = hudOpacity.coerceIn(0.25f, 1.0f)
		hudScale = hudScale.coerceIn(0.70f, 1.40f)
		if (hudTitle.isBlank()) hudTitle = "FancyHUD"
	}
}
