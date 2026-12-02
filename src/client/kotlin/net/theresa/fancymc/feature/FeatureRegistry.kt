package net.theresa.fancymc.feature

import net.minecraft.client.Minecraft
import java.util.concurrent.CopyOnWriteArrayList

/**
 * FancyMinecraft 游戏子功能单点注册与生命周期调度中心。
 *
 * 管理页面壳、全局搜索器、统一 HUD 宿主与模块化配置中心均只面向本注册中心读快照，
 * 实现对具体游戏功能模块的彻底解耦。
 */
object FeatureRegistry {
	private val features = CopyOnWriteArrayList<FancyFeature>()

	/** 注册一个子功能（若同 ID 已存在则替换为最新实例，保证幂等）。 */
	@Synchronized
	fun register(feature: FancyFeature) {
		features.removeAll { it.meta.id == feature.meta.id }
		features.add(feature)
	}

	/** 按分类顺序与模块权重返回全部已注册子功能的稳定只读快照。 */
	fun all(): List<FancyFeature> =
		features.sortedWith(compareBy<FancyFeature> { it.meta.category.order }.thenBy { it.meta.order }.thenBy { it.meta.id })

	/** 按稳定功能 ID 查找子功能。 */
	fun findById(id: String): FancyFeature? = features.firstOrNull { it.meta.id == id }

	/** 按分类有序分组返回所有已注册子功能。 */
	fun groupedByCategory(): Map<FeatureCategory, List<FancyFeature>> =
		all().groupBy { it.meta.category }

	/** 返回当前至少包含 1 个已注册功能的一级领域分类列表（空分类自动隐藏）。 */
	fun activeCategories(): List<FeatureCategory> =
		FeatureCategory.entries
			.sortedBy { it.order }
			.filter { cat -> features.any { it.meta.category == cat } }

	/** 返回归属于指定一级领域的全部已注册子功能（按模块权重稳定排序）。 */
	fun byCategory(category: FeatureCategory): List<FancyFeature> =
		all().filter { it.meta.category == category }

	/** 返回当前处于启用状态且声明了 HUD 图层的全部子功能图层。 */
	fun activeHudLayers(): List<FeatureHudLayer> =
		all().mapNotNull { feature ->
			if (feature.enabled) feature.hudLayer() else null
		}

	/** 在配置加载完毕后初始化全部已注册子功能。 */
	fun initializeAll() {
		for (feature in all()) {
			feature.onInitialize()
		}
	}

	/** 派发客户端 Tick 给所有处于启用状态的子功能。 */
	fun tickEnabled(mc: Minecraft) {
		for (feature in features) {
			if (feature.enabled) {
				feature.onClientTick(mc)
			}
		}
	}

	/** 将所有支持独立配置的子功能重置为出厂默认状态。 */
	fun resetAllToDefaults() {
		for (feature in features) {
			feature.configCodec()?.resetToDefaults()
		}
	}

	/** 注销指定 ID 的子功能（供动态扩展或单元测试恢复现场使用）。 */
	@Synchronized
	fun unregister(id: String) {
		features.removeAll { it.meta.id == id }
	}
}
