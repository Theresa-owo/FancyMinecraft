package net.theresa.fancymc.font

import com.mojang.blaze3d.Blaze3D
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.extension
import kotlin.io.path.isRegularFile
import kotlin.io.path.name
import kotlin.io.path.nameWithoutExtension

data class FontPreset(
	val id: String,
	val displayName: String,
	val description: String,
	val fontFiles: List<Path>,
	val isUserCustom: Boolean = false,
)

data class FontFileEntry(
	val id: String,
	val displayName: String,
	val path: Path,
	val isUserCustom: Boolean,
)

/**
 * 跨平台高清字体与用户自定义字体发现器。
 *
 * 自动发现 `<gameDir>/config/fancyminecraft/fonts/` 内的自定义字体以及系统安装的高清矢量字库，
 * 并拼接完整的 CJK 回退链（苹方 / 思源黑体 / 微软雅黑等），保证中英文混排零豆腐块。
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
				Files.writeString(
					readme,
					"""
					FancyMinecraft 全局自定义高清字体目录
					======================================
					将任意 .ttf / .otf / .ttc 字体文件放入本目录，
					即可在游戏「自定义高清字体」分页点击「重新扫描字体」实时热加载，
					也可分别选作英文主字体或中文 CJK 回退字体。
					""".trimIndent(),
				)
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
					displayName = "自定义 · ${file.nameWithoutExtension}",
					description = "用户放入自定义目录 (${file.name})",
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
				displayName = "SF Pro + 中文回退",
				description = "现代无衬线西文配高清中文回退链",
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
				displayName = "思源 / 鸿蒙黑体",
				description = "现代无衬线中英混排字库",
				fontFiles = distinct,
			)
		}

		val winMain = findFirst(systemMap, listOf("segoeui.ttf", "seguisb.ttf", "arial.ttf"))
		val winCjk = findFirst(systemMap, listOf("msyh.ttc", "msyh.ttf", "simhei.ttf"))
		if (winMain != null || winCjk != null) {
			val chain = buildChain(listOfNotNull(winMain, winCjk), cjkFallbacks)
			presets += FontPreset(
				id = "windows_segoe_msyh",
				displayName = "Segoe UI + 微软雅黑",
				description = "双轨紧凑西文配高清中文混排字体链",
				fontFiles = chain,
			)
		}

		val mono = findFirst(systemMap, listOf("jetbrainsmono-regular.ttf", "cascadiacode.ttf", "cascadiamono.ttf", "consola.ttf"))
		if (mono != null) {
			presets += FontPreset(
				id = "developer_mono",
				displayName = "等宽编程字体 + CJK",
				description = "JetBrains Mono / Cascadia / Consolas 代码风",
				fontFiles = buildChain(listOf(mono), cjkFallbacks),
			)
		}

		if (presets.isEmpty() && systemMap.isNotEmpty()) {
			val first = systemMap.values.first()
			presets += FontPreset(
				id = "system_fallback",
				displayName = first.nameWithoutExtension,
				description = "系统默认矢量字体",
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
					displayName = "[自定义] ${f.nameWithoutExtension}",
					path = f,
					isUserCustom = true,
				)
			}
		}

		val sys = scanSystemFonts()
		val seenPaths = entries.mapTo(HashSet()) { it.path.toAbsolutePath().normalize() }
		val preferredKeys = listOf(
			"sf-pro-text-regular.otf" to "SF Pro Text",
			"segoeui.ttf" to "Segoe UI",
			"seguisb.ttf" to "Segoe UI Semibold",
			"msyh.ttc" to "微软雅黑 / Microsoft YaHei",
			"msyhbd.ttc" to "微软雅黑 Bold",
			"deng.ttf" to "等线 / DengXian",
			"simsun.ttc" to "宋体 / SimSun",
			"simhei.ttf" to "黑体 / SimHei",
			"cascadiamono.ttf" to "Cascadia Mono",
			"consola.ttf" to "Consolas",
			"arial.ttf" to "Arial",
		)
		for ((key, friendly) in preferredKeys) {
			val p = sys[key] ?: continue
			val norm = p.toAbsolutePath().normalize()
			if (seenPaths.add(norm)) {
				entries += FontFileEntry(norm.toString(), friendly, p, false)
			}
		}
		for ((_, p) in sys.entries.sortedBy { it.key }) {
			val norm = p.toAbsolutePath().normalize()
			if (seenPaths.add(norm)) {
				entries += FontFileEntry(norm.toString(), p.nameWithoutExtension, p, false)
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
