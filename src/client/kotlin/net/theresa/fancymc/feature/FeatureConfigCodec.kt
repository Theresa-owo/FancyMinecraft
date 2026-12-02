package net.theresa.fancymc.feature

import com.google.gson.Gson
import com.google.gson.JsonElement

/**
 * 子功能独立配置编解码契约。
 *
 * 每个子功能在 `settings.json -> features.<featureId>` 命名空间下独立存取，
 * 自行负责强类型序列化、边界裁剪（sanitize）以及向运行时的双向同步，
 * 从而保证新增或删除任意游戏功能时无需修改核心配置中心代码。
 */
interface FeatureConfigCodec {
	/** 从当前运行时状态编码为 JSON 节点写入配置文件。 */
	fun encodeToJson(gson: Gson): JsonElement

	/** 从配置 JSON 反序列化、执行边界校验并立即应用到运行时（`element == null` 时应用默认值）。 */
	fun decodeAndApply(element: JsonElement?, gson: Gson)

	/** 将该子功能恢复为出厂默认配置并同步至运行时。 */
	fun resetToDefaults()
}
