package net.theresa.fancymc.ui

import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.Screen
import org.slf4j.LoggerFactory
import java.util.concurrent.CopyOnWriteArrayList

/**
 * 原版界面接管适配器契约。
 *
 * 后续每接管一个新的 Minecraft 原版界面（标题屏幕、暂停菜单、设置、世界选择、多人列表等），
 * 只需实现此契约并注册到 [GuiTakeoverRouter]，无需新增额外 Mixin。
 */
interface ScreenAdapter {
	/** 适配器唯一标识（用于幂等注册与测试隔离）。 */
	val id: String

	/** 判断给定原版 Screen 是否满足接管条件（需综合检查具体界面分开关与原版特殊态）。 */
	fun matches(screen: Screen): Boolean

	/** 根据被拦截的原版 Screen 实例构造对应的 Fancy 界面。 */
	fun createReplacement(original: Screen): Screen
}

/**
 * 全量 Minecraft 原生 GUI 接管统一拦截网关。
 *
 * 由唯一的 `GuiSetScreenMixin` 在 `Gui.setScreen(Screen)` 入口调用：
 * - 当全局开关关闭、处于试玩模式（Demo）或未命中任何已注册适配器时，原样透传零干预；
 * - 支持在需要强制打开原版界面时通过 [runBypassed] 临时跳过接管。
 */
object GuiTakeoverRouter {
	private val LOGGER = LoggerFactory.getLogger("FancyMinecraft/GuiTakeover")
	private val adapters = CopyOnWriteArrayList<ScreenAdapter>()

	@Volatile
	private var globalEnabledSupplier: () -> Boolean = { false }

	@Volatile
	private var titleScreenReplacedSupplier: () -> Boolean = { false }

	@Volatile
	private var managerScreenFactory: ((Screen?) -> Screen)? = null

	private val bypassDepth = ThreadLocal.withInitial { 0 }

	/** 绑定全局接管总开关提供器（由 `VanillaGuiFeature` 在初始化时注入）。 */
	fun setGlobalEnabledSupplier(supplier: () -> Boolean) {
		globalEnabledSupplier = supplier
	}

	/** 绑定标题屏幕接管状态提供器，供原版回退入口 Mixin 无耦合查询。 */
	fun setTitleScreenReplacedSupplier(supplier: () -> Boolean) {
		titleScreenReplacedSupplier = supplier
	}

	/** 绑定管理系统主界面工厂，使 Mixin 与外围界面无需直接依赖具体 `FancyManagerScreen` 类。 */
	fun setManagerScreenFactory(factory: (Screen?) -> Screen) {
		managerScreenFactory = factory
	}

	/** 查询当前是否已接管标题屏幕（供原版回退按钮 Mixin 调用）。 */
	@JvmStatic
	fun isTitleScreenReplaced(): Boolean = titleScreenReplacedSupplier()

	/** 通过注册的工厂打开管理系统界面。 */
	@JvmStatic
	fun openManagerScreen(parent: Screen?) {
		val factory = managerScreenFactory ?: return
		Minecraft.getInstance().gui.setScreen(factory(parent))
	}

	/** 注册一个界面接管适配器（同 ID 幂等替换）。 */
	@Synchronized
	fun register(adapter: ScreenAdapter) {
		adapters.removeAll { it.id == adapter.id }
		adapters.add(adapter)
	}

	/** 注销指定 ID 的适配器。 */
	@Synchronized
	fun unregister(id: String) {
		adapters.removeAll { it.id == id }
	}

	/** 返回已注册适配器只读快照。 */
	fun registeredAdapters(): List<ScreenAdapter> = adapters.toList()

	/** 在当前线程临时绕过接管路由执行代码块（用于回退打开原版界面）。 */
	fun <T> runBypassed(block: () -> T): T {
		val prev = bypassDepth.get()
		bypassDepth.set(prev + 1)
		return try {
			block()
		} finally {
			bypassDepth.set(prev)
		}
	}

	/**
	 * 以异常兜底策略执行单条匹配与构造：任意步骤抛出异常时自动记录错误并透明返回原始对象。
	 */
	fun <T> safeResolve(
		adapterId: String,
		original: T,
		matcher: () -> Boolean,
		factory: () -> T,
	): T {
		val matched = runCatching(matcher)
			.onFailure { LOGGER.error("GUI 接管适配器 {} 匹配检查失败，安全透传原版界面", adapterId, it) }
			.getOrDefault(false)
		if (!matched) return original
		return runCatching(factory)
			.onFailure { LOGGER.error("GUI 接管适配器 {} 构建失败，安全回退原版界面", adapterId, it) }
			.getOrDefault(original)
	}

	/**
	 * 拦截 `Gui.setScreen(Screen)` 入参并决定是否替换为 Fancy 接管界面。
	 */
	@JvmStatic
	fun intercept(screen: Screen?): Screen? {
		if (screen == null) return null
		if (bypassDepth.get() > 0) return screen
		if (!globalEnabledSupplier()) return screen
		if (screen is FancyScreenBase) return screen

		// 试玩模式（Demo）下保留原版特殊流程，确保零兼容问题
		val isDemo = runCatching { Minecraft.getInstance().isDemo }.getOrDefault(false)
		if (isDemo) return screen

		for (adapter in adapters) {
			val resolved = safeResolve(
				adapterId = adapter.id,
				original = screen,
				matcher = { adapter.matches(screen) },
				factory = { adapter.createReplacement(screen) },
			)
			if (resolved !== screen) {
				return resolved
			}
		}
		return screen
	}
}
