package net.theresa.fancymc.font

import com.mojang.blaze3d.Blaze3D
import net.theresa.fancymc.i18n.I18n
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.ConcurrentHashMap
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
	val zhName: String? = null,
	val enName: String? = null,
	val disambiguator: String? = null,
) {
	fun resolvedDisplayName(): String {
		val base = when {
			nameKey != null && isUserCustom -> {
				val friendly = if (I18n.isChinese()) (zhName ?: enName ?: rawName) else (enName ?: zhName ?: rawName)
				I18n.tr(nameKey, friendly)
			}
			nameKey != null -> I18n.tr(nameKey)
			I18n.isChinese() -> zhName ?: enName ?: rawName
			else -> enName ?: zhName ?: rawName
		}
		return if (disambiguator.isNullOrEmpty() || base.contains(disambiguator, ignoreCase = true)) {
			base
		} else {
			"$base ($disambiguator)"
		}
	}

	/** 聚合中英文真实名称、本地化名与原始文件名，供下拉列表实时多语种搜索匹配。 */
	fun searchKeywords(): String = buildString {
		append(resolvedDisplayName())
		zhName?.let { append(' ').append(it) }
		enName?.let { append(' ').append(it) }
		append(' ').append(rawName)
		append(' ').append(path.nameWithoutExtension)
		append(' ').append(path.name)
	}

	val displayName: String
		get() = resolvedDisplayName()
}

/**
 * 跨平台全量系统已安装字体与用户自定义字体发现器。
 *
 * 自动发现 `<gameDir>/config/fancyminecraft/fonts/` 内的自定义字体以及操作系统全部已安装的
 * `.ttf` / `.otf` / `.ttc` 矢量字体，通过 [FontNameReader] 极速解析中英文真实字体名称并支持搜索。
 */
object FontDiscovery {
	private val SUPPORTED_EXT = setOf("ttf", "otf", "ttc")

	private data class CachedNameEntry(
		val lastModifiedMillis: Long,
		val names: FontNameReader.ParsedFontNames,
	)

	private val parsedNameCache = ConcurrentHashMap<Path, CachedNameEntry>()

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
				val parsed = readNamesCached(file)
				val friendly = parsed.zhDisplayName ?: parsed.enDisplayName ?: file.nameWithoutExtension
				val chain = buildChain(listOf(file), cjkFallbacks)
				presets += FontPreset(
					id = "custom:${file.name.lowercase()}",
					nameKey = "fancyminecraft.feature.native_font.preset.custom",
					nameArg = friendly,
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
			val parsed = readNamesCached(first)
			presets += FontPreset(
				id = "system_fallback",
				nameKey = null,
				nameArg = parsed.zhDisplayName ?: parsed.enDisplayName ?: first.nameWithoutExtension,
				descriptionKey = "fancyminecraft.feature.native_font.preset.system_fallback_desc",
				fontFiles = buildChain(listOf(first), cjkFallbacks),
			)
		}

		return presets
	}

	/**
	 * 全量扫描所有用户自定义字体与系统已安装字体（彻底取消 48 个文件硬截断），
	 * 自动解析中英文真实字体名称并对同名不同文件进行温和消歧。
	 */
	fun discoverAllFontFiles(gameDir: Path?): List<FontFileEntry> {
		val customEntries = mutableListOf<FontFileEntry>()
		val seenPaths = HashSet<Path>()

		if (gameDir != null) {
			val customFiles = scanFontDir(ensureCustomFontsDirectory(gameDir))
			for (f in customFiles) {
				val norm = f.toAbsolutePath().normalize()
				if (seenPaths.add(norm)) {
					val parsed = readNamesCached(norm)
					customEntries += FontFileEntry(
						id = norm.toString(),
						nameKey = "fancyminecraft.feature.native_font.file.custom",
						rawName = norm.nameWithoutExtension,
						path = norm,
						isUserCustom = true,
						zhName = parsed.zhDisplayName,
						enName = parsed.enDisplayName,
					)
				}
			}
		}

		val sys = scanSystemFonts()
		val featuredEntries = mutableListOf<FontFileEntry>()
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
			"jetbrainsmono-regular.ttf" to "JetBrains Mono",
			"cascadiacode.ttf" to "Cascadia Code",
			"cascadiamono.ttf" to "Cascadia Mono",
			"consola.ttf" to "Consolas",
			"arial.ttf" to "Arial",
		)

		for ((key, i18nKey) in preferredLocalized) {
			val p = sys[key] ?: continue
			val norm = p.toAbsolutePath().normalize()
			if (seenPaths.add(norm)) {
				val parsed = readNamesCached(norm)
				featuredEntries += FontFileEntry(
					id = norm.toString(),
					nameKey = i18nKey,
					rawName = norm.nameWithoutExtension,
					path = norm,
					isUserCustom = false,
					zhName = parsed.zhDisplayName,
					enName = parsed.enDisplayName,
				)
			}
		}
		for ((key, friendly) in preferredRaw) {
			val p = sys[key] ?: continue
			val norm = p.toAbsolutePath().normalize()
			if (seenPaths.add(norm)) {
				val parsed = readNamesCached(norm)
				featuredEntries += FontFileEntry(
					id = norm.toString(),
					nameKey = null,
					rawName = friendly,
					path = norm,
					isUserCustom = false,
					zhName = parsed.zhDisplayName,
					enName = parsed.enDisplayName ?: friendly,
				)
			}
		}

		// 全量收录剩余所有系统已安装字体（无数量截断，按真实名称排序）
		val remainingEntries = mutableListOf<FontFileEntry>()
		for (p in sys.values) {
			val norm = p.toAbsolutePath().normalize()
			if (!seenPaths.add(norm)) continue
			val parsed = readNamesCached(norm)
			remainingEntries += FontFileEntry(
				id = norm.toString(),
				nameKey = null,
				rawName = norm.nameWithoutExtension,
				path = norm,
				isUserCustom = false,
				zhName = parsed.zhDisplayName,
				enName = parsed.enDisplayName,
			)
		}
		remainingEntries.sortWith(
			compareBy<FontFileEntry> { (it.zhName ?: it.enName ?: it.rawName).lowercase() }
				.thenBy { it.path.name.lowercase() },
		)

		val combined = ArrayList<FontFileEntry>(customEntries.size + featuredEntries.size + remainingEntries.size)
		combined.addAll(customEntries)
		combined.addAll(featuredEntries)
		combined.addAll(remainingEntries)

		return disambiguateDuplicateNames(combined)
	}

	/** 若不同文件解析出相同展示名，仅对冲突项附加简洁文件名消歧，保持列表清晰不混淆。 */
	private fun disambiguateDuplicateNames(entries: List<FontFileEntry>): List<FontFileEntry> {
		val zhCounts = HashMap<String, Int>(entries.size)
		val enCounts = HashMap<String, Int>(entries.size)
		for (e in entries) {
			val zhKey = (e.zhName ?: e.enName ?: e.rawName).lowercase()
			val enKey = (e.enName ?: e.zhName ?: e.rawName).lowercase()
			zhCounts[zhKey] = (zhCounts[zhKey] ?: 0) + 1
			enCounts[enKey] = (enCounts[enKey] ?: 0) + 1
		}
		return entries.map { e ->
			val zhKey = (e.zhName ?: e.enName ?: e.rawName).lowercase()
			val enKey = (e.enName ?: e.zhName ?: e.rawName).lowercase()
			if ((zhCounts[zhKey] ?: 0) > 1 || (enCounts[enKey] ?: 0) > 1) {
				e.copy(disambiguator = e.path.nameWithoutExtension)
			} else {
				e
			}
		}
	}

	private fun readNamesCached(path: Path): FontNameReader.ParsedFontNames {
		val mtime = runCatching { Files.getLastModifiedTime(path).toMillis() }.getOrDefault(0L)
		val cached = parsedNameCache[path]
		if (cached != null && cached.lastModifiedMillis == mtime) {
			return cached.names
		}
		val parsed = FontNameReader.readNames(path)
		parsedNameCache[path] = CachedNameEntry(mtime, parsed)
		return parsed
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
			add(Path.of("/usr/local/share/fonts"))
			System.getProperty("user.home")?.let {
				add(Path.of(it, ".local", "share", "fonts"))
				add(Path.of(it, ".fonts"))
				add(Path.of(it, "Library", "Fonts"))
			}
		}
		for (dir in candidateDirs) {
			if (!dir.exists()) continue
			runCatching {
				Files.walk(dir, 4).use { stream ->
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
