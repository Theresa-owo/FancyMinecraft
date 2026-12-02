package net.theresa.fancymc.i18n

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import net.minecraft.client.Minecraft
import net.theresa.fancymc.config.FancyConfig
import net.theresa.fancymc.config.LanguageMode
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets

/**
 * FancyMinecraft 内嵌资源双语热切换引擎。
 *
 * 所有翻译词条唯一存放在 Mod 内嵌语言资源
 * `/assets/fancyminecraft/lang/zh_cn.json` 与 `/assets/fancyminecraft/lang/en_us.json` 中，
 * 运行期与单元测试环境均通过类路径直接加载，支持「跟随游戏 / 简体中文 / English」零重启即时切换。
 */
object I18n {
	private const val LANG_DIR = "/assets/fancyminecraft/lang/"
	private val gson = Gson()
	private val mapType = object : TypeToken<Map<String, String>>() {}.type

	private val tables: Map<String, Map<String, String>> by lazy {
		mapOf(
			"zh_cn" to loadBundledTable("zh_cn"),
			"en_us" to loadBundledTable("en_us"),
		)
	}

	private fun loadBundledTable(langCode: String): Map<String, String> {
		val resourcePath = "$LANG_DIR$langCode.json"
		val stream = I18n::class.java.getResourceAsStream(resourcePath) ?: return emptyMap()
		return stream.use { input ->
			InputStreamReader(input, StandardCharsets.UTF_8).use { reader ->
				val parsed: Map<String, String>? = runCatching {
					gson.fromJson<Map<String, String>>(reader, mapType)
				}.getOrNull()
				parsed ?: emptyMap()
			}
		}
	}

	/** 解析当前实际生效的语言代码（`zh_cn` 或 `en_us`）。 */
	fun resolveLanguageCode(): String = when (FancyConfig.languageMode) {
		LanguageMode.ZH_CN -> "zh_cn"
		LanguageMode.EN_US -> "en_us"
		LanguageMode.FOLLOW_MC -> {
			val mcLang = runCatching { Minecraft.getInstance().languageManager.selected }.getOrNull()
			if (mcLang == null || mcLang.startsWith("zh", ignoreCase = true)) "zh_cn" else "en_us"
		}
	}

	fun isChinese(): Boolean = resolveLanguageCode() == "zh_cn"

	/**
	 * 按键查找并格式化本地化文本。
	 *
	 * 回退顺序：当前生效语言 -> `en_us` -> `zh_cn` -> 原始键名。
	 */
	fun tr(key: String, vararg args: Any): String {
		val lang = resolveLanguageCode()
		val template = tables[lang]?.get(key)
			?: tables["en_us"]?.get(key)
			?: tables["zh_cn"]?.get(key)
			?: key
		return if (args.isEmpty()) template else runCatching { template.format(*args) }.getOrDefault(template)
	}

	/** 判断指定语言表中是否存在给定翻译键。 */
	fun hasKey(key: String, langCode: String = resolveLanguageCode()): Boolean =
		tables[langCode]?.containsKey(key) == true

	/** 返回指定语言表的只读映射（供测试与审计使用）。 */
	fun table(langCode: String): Map<String, String> = tables[langCode] ?: emptyMap()

	/** 供单元测试核查所有已加载双语词条的只读视图。 */
	fun allEntries(): List<Pair<String, String>> =
		table("zh_cn").toList() + table("en_us").toList()
}
