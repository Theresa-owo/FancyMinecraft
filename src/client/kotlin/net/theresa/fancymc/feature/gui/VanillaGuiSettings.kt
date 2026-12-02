package net.theresa.fancymc.feature.gui

import com.google.gson.Gson
import com.google.gson.JsonElement
import net.theresa.fancymc.feature.FeatureConfigCodec

/**
 * 「界面（原版 GUI 接管）」子功能独立配置模型。
 *
 * 存储于 `settings.json -> features.vanilla_gui` 命名空间下，
 * 未来第 2~5 期新增暂停菜单、设置页、世界选择、多人服务器列表的分开关直接扩展在此类中。
 */
data class VanillaGuiSettings(
	var enabled: Boolean = true,
	var replaceTitleScreen: Boolean = true,
	var titleShowVanillaLogo: Boolean = true,
	var titleShowSplash: Boolean = true,
	var titleShowRealms: Boolean = true,
	var titleShowFpsBadge: Boolean = true,
) {
	fun sanitize(): VanillaGuiSettings = this
}

/**
 * 界面接管运行期状态与配置编解码器。
 */
object VanillaGuiConfig : FeatureConfigCodec {
	@Volatile
	var enabled: Boolean = true

	@Volatile
	var replaceTitleScreen: Boolean = true

	@Volatile
	var titleShowVanillaLogo: Boolean = true

	@Volatile
	var titleShowSplash: Boolean = true

	@Volatile
	var titleShowRealms: Boolean = true

	@Volatile
	var titleShowFpsBadge: Boolean = true

	fun snapshot(): VanillaGuiSettings = VanillaGuiSettings(
		enabled = enabled,
		replaceTitleScreen = replaceTitleScreen,
		titleShowVanillaLogo = titleShowVanillaLogo,
		titleShowSplash = titleShowSplash,
		titleShowRealms = titleShowRealms,
		titleShowFpsBadge = titleShowFpsBadge,
	)

	fun apply(settings: VanillaGuiSettings) {
		val s = settings.sanitize()
		enabled = s.enabled
		replaceTitleScreen = s.replaceTitleScreen
		titleShowVanillaLogo = s.titleShowVanillaLogo
		titleShowSplash = s.titleShowSplash
		titleShowRealms = s.titleShowRealms
		titleShowFpsBadge = s.titleShowFpsBadge
	}

	override fun encodeToJson(gson: Gson): JsonElement =
		gson.toJsonTree(snapshot())

	override fun decodeAndApply(element: JsonElement?, gson: Gson) {
		val parsed = if (element == null || element.isJsonNull) {
			VanillaGuiSettings()
		} else {
			runCatching { gson.fromJson(element, VanillaGuiSettings::class.java) }.getOrNull() ?: VanillaGuiSettings()
		}
		apply(parsed)
	}

	override fun resetToDefaults() {
		apply(VanillaGuiSettings())
	}
}
