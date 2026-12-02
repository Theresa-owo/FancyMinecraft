package net.theresa.fancymc.font

import com.mojang.blaze3d.Blaze3D
import net.theresa.fancymc.i18n.I18n
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.extension
import kotlin.io.path.isRegularFile
import kotlin.io.path.name
import kotlin.io.path.nameWithoutExtension

data class FontPreset(
	val id: String,
	val nameKey: String?,
	val nameArg: String = "",
	val descriptionKey: String,
	val descriptionArg: String = "",
	val fontFiles: List<Path>,
	val isUserCustom: Boolean = false,
) {
	fun resolvedDisplayName(): String = when {
		nameKey == null -> nameArg
		nameArg.isEmpty() -> I18n.tr(nameKey)
		else -> I18n.tr(nameKey, nameArg)
	}

	fun resolvedDescription(): String = if (descriptionArg.isEmpty()) {
		I18n.tr(descriptionKey)
	} else {
		I18n.tr(descriptionKey, descriptionArg)
	}

	val displayName: String
		get() = resolvedDisplayName()

	val description: String
		get() = resolvedDescription()
}

data class FontFileEntry(
	val id: String,
	val nameKey: String?,
	val rawName: String,
	val path: Path,
	val isUserCustom: Boolean,
) {
	fun resolvedDisplayName(): String = when {
		nameKey == null -> rawName
		isUserCustom -> I18n.tr(nameKey, rawName)
		else -> I18n.tr(nameKey)
	}

	val displayName: String
		get() = resolvedDisplayName()
}

/**
 * 跨平台高清字体与用户自定义字体发现器。
 *
 * 自动发现 `<gameDir>/config/fancyminecraft/fonts/` 内的自定义字体以及系统安装的高清矢量字库，
 * 并拼接完整的 CJK 回退链，保证中英文混排零豆腐块；全部预设与字体名称均支持中英双语热切换。
 */
object FontDiscovery {
	private val SUPPORTED_EXT = setOf("ttf", "otf", "ttc")

	fun customFontsDirectory(gameDir: Path): Path =
		gameDir.resolve("config").resolve("fancyminecraft").resolve("fonts")

	fun ensureCustomFontsDirectory(gameDir: Path): Path {
		val dir = customFontsDirectory(gameDir)
		runCatching {
			if (!dir.exists()) Files.createDirectories(dir)
			val readme = dir.resolve("README.txt")
			if (!readme.exists()) {
				Files.writeString(readme, I18n.tr("fancyminecraft.feature.native_font.readme"))
			}
		}
		return dir
	}

	fun openCustomFontsFolder(gameDir: Path?): Boolean {
		if (gameDir == null) return false
		val dir = ensureCustomFontsDirectory(gameDir)
		return runCatching {
			Blaze3D.openPath(dir)
			true
		}.getOrDefault(false)
	}

	fun discoverPresets(gameDir: Path?): List<FontPreset> {
		val systemMap = scanSystemFonts()
		val cjkFallbacks = buildCjkFallbackChain(systemMap)
		val presets = mutableListOf<FontPreset>()

		if (gameDir != null) {
			val customFiles = scanFontDir(ensureCustomFontsDirectory(gameDir))
			for (file in customFiles) {
				val chain = buildChain(listOf(file), cjkFallbacks)
				presets += FontPreset(
					id = "custom:${file.name.lowercase()}",
					nameKey = "fancyminecraft.feature.native_font.preset.custom",
					nameArg = file.nameWithoutExtension,
					descriptionKey = "fancyminecraft.feature.native_font.preset.custom_desc",
					descriptionArg = file.name,
					fontFiles = chain,
					isUserCustom = true,
				)
			}
		}

		findFirst(
			systemMap,
			listOf(
				"sf-pro-text-regular.otf",
				"sf-pro-display-medium.otf",
				"sfpro.ttf",
			),
		)?.let { sf ->
			val pf = findFirst(systemMap, listOf("pingfangsc-regular.otf", "pingfang.ttc", "pingfang-sc-regular.ttf", "msyh.ttc"))
			val chain = buildChain(listOfNotNull(sf, pf), cjkFallbacks)
			presets += FontPreset(
				id = "sf_pingfang",
				nameKey = "fancyminecraft.feature.native_font.preset.sf_cjk",
				descriptionKey = "fancyminecraft.feature.native_font.preset.sf_cjk_desc",
				fontFiles = chain,
			)
		}

		val notoPrimary = findFirst(
			systemMap,
			listOf(
				"harmonyossans-regular.ttf",
				"harmonyos_sans_sc_regular.ttf",
				"misans-regular.ttf",
				"notosanssc-regular.otf",
				"notosanscjksc-regular.otf",
				"sourcehansanssc-regular.otf",
			),
		)
		if (notoPrimary != null) {
			val distinct = buildChain(listOf(notoPrimary), cjkFallbacks)
			presets += FontPreset(
				id = "noto_harmony",
				nameKey = "fancyminecraft.feature.native_font.preset.noto_harmony",
				descriptionKey = "fancyminecraft.feature.native_font.preset.noto_harmony_desc",
				fontFiles = distinct,
			)
		}

		val winMain = findFirst(systemMap, listOf("segoeui.ttf", "seguisb.ttf", "arial.ttf"))
		val winCjk = findFirst(systemMap, listOf("msyh.ttc", "msyh.ttf", "simhei.ttf"))
		if (winMain != null || winCjk != null) {
			val chain = buildChain(listOfNotNull(winMain, winCjk), cjkFallbacks)
			presets += FontPreset(
				id = "windows_segoe_msyh",
				nameKey = "fancyminecraft.feature.native_font.preset.segoe_msyh",
				descriptionKey = "fancyminecraft.feature.native_font.preset.segoe_msyh_desc",
				fontFiles = chain,
			)
		}

		val mono = findFirst(systemMap, listOf("jetbrainsmono-regular.ttf", "cascadiacode.ttf", "cascadiamono.ttf", "consola.ttf"))
		if (mono != null) {
			presets += FontPreset(
				id = "developer_mono",
				nameKey = "fancyminecraft.feature.native_font.preset.mono_cjk",
				descriptionKey = "fancyminecraft.feature.native_font.preset.mono_cjk_desc",
				fontFiles = buildChain(listOf(mono), cjkFallbacks),
			)
		}

		if (presets.isEmpty() && systemMap.isNotEmpty()) {
			val first = systemMap.values.first()
			presets += FontPreset(
				id = "system_fallback",
				nameKey = null,
				nameArg = first.nameWithoutExtension,
				descriptionKey = "fancyminecraft.feature.native_font.preset.system_fallback_desc",
				fontFiles = buildChain(listOf(first), cjkFallbacks),
			)
		}

		return presets
	}

	fun discoverAllFontFiles(gameDir: Path?): List<FontFileEntry> {
		val entries = mutableListOf<FontFileEntry>()
		if (gameDir != null) {
			val customFiles = scanFontDir(ensureCustomFontsDirectory(gameDir))
			for (f in customFiles) {
				entries += FontFileEntry(
					id = f.toAbsolutePath().toString(),
					nameKey = "fancyminecraft.feature.native_font.file.custom",
					rawName = f.nameWithoutExtension,
					path = f,
					isUserCustom = true,
				)
			}
		}

		val sys = scanSystemFonts()
		val seenPaths = entries.mapTo(HashSet()) { it.path.toAbsolutePath().normalize() }
		val preferredLocalized = listOf(
			"msyh.ttc" to "fancyminecraft.feature.native_font.sysfont.msyh",
			"msyhbd.ttc" to "fancyminecraft.feature.native_font.sysfont.msyh_bold",
			"deng.ttf" to "fancyminecraft.feature.native_font.sysfont.deng",
			"simsun.ttc" to "fancyminecraft.feature.native_font.sysfont.simsun",
			"simhei.ttf" to "fancyminecraft.feature.native_font.sysfont.simhei",
		)
		val preferredRaw = listOf(
			"sf-pro-text-regular.otf" to "SF Pro Text",
			"segoeui.ttf" to "Segoe UI",
			"seguisb.ttf" to "Segoe UI Semibold",
			"cascadiamono.ttf" to "Cascadia Mono",
			"consola.ttf" to "Consolas",
			"arial.ttf" to "Arial",
		)
		for ((key, friendly) in preferredRaw) {
			val p = sys[key] ?: continue
			val norm = p.toAbsolutePath().normalize()
			if (seenPaths.add(norm)) {
				entries += FontFileEntry(norm.toString(), null, friendly, p, false)
			}
		}
		for ((key, i18nKey) in preferredLocalized) {
			val p = sys[key] ?: continue
			val norm = p.toAbsolutePath().normalize()
			if (seenPaths.add(norm)) {
				entries += FontFileEntry(norm.toString(), i18nKey, p.nameWithoutExtension, p, false)
			}
		}
		for ((_, p) in sys.entries.sortedBy { it.key }) {
			val norm = p.toAbsolutePath().normalize()
			if (seenPaths.add(norm)) {
				entries += FontFileEntry(norm.toString(), null, p.nameWithoutExtension, p, false)
			}
			if (entries.size >= 48) break
		}
		return entries
	}

	fun buildCjkFallbackChainFromSystem(): List<Path> = buildCjkFallbackChain(scanSystemFonts())

	private fun buildChain(head: List<Path>, tail: List<Path>): List<Path> = buildList {
		for (p in head) if (p !in this) add(p)
		for (p in tail) if (p !in this) add(p)
	}

	private fun scanSystemFonts(): Map<String, Path> {
		val result = LinkedHashMap<String, Path>()
		val candidateDirs = buildList {
			val winDir = System.getenv("WINDIR") ?: "C:\\Windows"
			add(Path.of(winDir, "Fonts"))
			System.getenv("LOCALAPPDATA")?.let { add(Path.of(it, "Microsoft", "Windows", "Fonts")) }
			add(Path.of("/System/Library/Fonts"))
			add(Path.of("/Library/Fonts"))
			add(Path.of("/usr/share/fonts"))
			System.getProperty("user.home")?.let {
				add(Path.of(it, ".local", "share", "fonts"))
				add(Path.of(it, "Library", "Fonts"))
			}
		}
		for (dir in candidateDirs) {
			if (!dir.exists()) continue
			runCatching {
				Files.walk(dir, 3).use { stream ->
					stream.filter { it.isRegularFile() && it.extension.lowercase() in SUPPORTED_EXT }
						.forEach { p -> result.putIfAbsent(p.fileName.toString().lowercase(), p) }
				}
			}
		}
		return result
	}

	private fun scanFontDir(dir: Path): List<Path> {
		if (!dir.exists()) return emptyList()
		return runCatching {
			Files.list(dir).use { stream ->
				stream.filter { it.isRegularFile() && it.extension.lowercase() in SUPPORTED_EXT }
					.sorted()
					.toList()
			}
		}.getOrDefault(emptyList())
	}

	private fun buildCjkFallbackChain(systemMap: Map<String, Path>): List<Path> {
		val preferred = listOf(
			"pingfang.ttc", "pingfangsc-regular.otf", "msyh.ttc", "msyh.ttf",
			"deng.ttf", "simhei.ttf", "notosanscjksc-regular.otf", "notosanssc-regular.otf",
			"arialuni.ttf", "seguisym.ttf", "seguiemj.ttf",
		)
		return preferred.mapNotNull { systemMap[it] }
	}

	private fun findFirst(map: Map<String, Path>, names: List<String>): Path? =
		names.firstNotNullOfOrNull { map[it.lowercase()] }
}
