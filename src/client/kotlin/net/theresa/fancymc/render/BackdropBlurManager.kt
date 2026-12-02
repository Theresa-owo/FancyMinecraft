package net.theresa.fancymc.render

import com.mojang.blaze3d.framegraph.FrameGraphBuilder
import com.mojang.blaze3d.pipeline.RenderTarget
import com.mojang.blaze3d.pipeline.TextureTarget
import com.mojang.blaze3d.resource.GraphicsResourceAllocator
import com.mojang.blaze3d.resource.ResourceHandle
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.renderpearl.api.GpuFormat
import com.mojang.renderpearl.api.textures.FilterMode
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.render.TextureSetup
import net.minecraft.client.renderer.PostChain
import net.minecraft.resources.Identifier
import net.theresa.fancymc.components.ToastManager
import net.theresa.fancymc.config.FancyConfig
import net.theresa.fancymc.config.WindowMaterial

/**
 * 屏幕级毛玻璃背景模糊源抽象接口（依赖倒置边界）。
 *
 * 任意需要驱动离屏局部毛玻璃的 Screen 在打开时向 [BackdropBlurManager] 挂载自身，
 * 从而彻底消除底层渲染层与 Mixin 对具体 Screen 类的反向依赖。
 */
interface ScreenBlurProvider {
	fun isBlurOverrideActive(): Boolean
	fun getDynamicBlurStrength(): Int
}

/**
 * 窗体局部高斯模糊 / 云母材质离屏背景缓冲管理器。
 *
 * 与原版全屏 `box_blur` 不同：
 * - `minecraft:main` 仅作为只读输入源，**窗口外部的 3D 世界与全景画面保持 100% 原始锐利清晰**；
 * - 4-Pass（1/2 -> 1/4 13-tap 钟形真高斯 -> 1/2 柔滑上采样）结果写入持久化离屏目标 `fancyminecraft:backdrop`；
 * - 窗体底板、侧栏、弹出浮窗、下拉菜单、HUD 与通知横幅在 [UiShaders.GUI_FROSTED_SURFACE] 中直接采样并由超椭圆 SDF 精确裁切。
 */
object BackdropBlurManager {
	@JvmField
	val GAUSSIAN_BLUR_EFFECT_ID: Identifier = Identifier.fromNamespaceAndPath("fancyminecraft", "gaussian_blur")

	@JvmField
	val BACKDROP_TARGET_ID: Identifier = Identifier.fromNamespaceAndPath("fancyminecraft", "backdrop")

	private val EXTERNAL_TARGETS: Set<Identifier> = setOf(PostChain.MAIN_TARGET_ID, BACKDROP_TARGET_ID)

	private var backdropTarget: TextureTarget? = null
	private var cachedSetup: TextureSetup? = null
	private var cachedW: Int = 0
	private var cachedH: Int = 0

	@Volatile
	private var screenBlurProvider: ScreenBlurProvider? = null

	@Volatile
	private var inGameHudBlurChecker: ((Minecraft) -> Boolean)? = null

	@Volatile
	var hasValidBackdrop: Boolean = false
		private set

	/** 挂载当前活跃的屏幕模糊源（由 Screen 在 `init()` 中调用）。 */
	fun attachScreenBlurProvider(provider: ScreenBlurProvider) {
		screenBlurProvider = provider
	}

	/** 卸载指定屏幕模糊源（由 Screen 在关闭或 `removed()` 时调用）。 */
	fun detachScreenBlurProvider(provider: ScreenBlurProvider) {
		if (screenBlurProvider === provider) {
			screenBlurProvider = null
		}
	}

	/** 注册游戏内 HUD 图层的模糊需求检查回调（由 `FancyHudHost` 在启动时注入）。 */
	fun setInGameHudBlurChecker(checker: ((Minecraft) -> Boolean)?) {
		inGameHudBlurChecker = checker
	}

	/** 判断当前是否存在活跃的屏幕级毛玻璃覆盖（供 Mixin 与渲染器查询）。 */
	@JvmStatic
	fun isScreenBlurOverrideActive(): Boolean {
		val provider = screenBlurProvider ?: return false
		return provider.isBlurOverrideActive() && FancyConfig.blurEnabled
	}

	/** 返回当前屏幕级模糊源动态强度（未激活时返回 0）。 */
	@JvmStatic
	fun screenDynamicBlurStrength(): Int {
		val provider = screenBlurProvider ?: return 0
		return if (provider.isBlurOverrideActive() && FancyConfig.blurEnabled) {
			provider.getDynamicBlurStrength().coerceIn(0, 100)
		} else {
			0
		}
	}

	private fun hasInGameHudBlurDemand(mc: Minecraft): Boolean =
		inGameHudBlurChecker?.invoke(mc) == true

	/**
	 * 判断当前帧是否需要在 `GuiRenderer.render()` 之前将 3D 世界刷新至离屏高斯模糊纹理。
	 *
	 * - 纯游戏画面（`mc.gui.screen() == null`）：存在需要模糊的活跃 HUD 图层或存在全局通知即刷新（0 帧延迟）；
	 * - 游戏世界内打开管理界面且底层存在可见模糊 HUD 时也预刷一次，保证首帧无黑块；
	 * - 绝不干扰任何原版菜单界面的模糊管线。
	 */
	@JvmStatic
	fun shouldUpdateInGameBackdrop(minecraft: Minecraft?): Boolean {
		val mc = minecraft ?: return false
		if (mc.level == null) return false
		if (FancyConfig.windowMaterial == WindowMaterial.SOLID || FancyConfig.blurStrength <= 0) return false
		val hudNeedsBlur = hasInGameHudBlurDemand(mc)
		val inWorldOverlay = mc.gui.screen() == null && !mc.gui.hud.isHidden && (hudNeedsBlur || ToastManager.global.hasActiveEntries)
		val underScreenWithHud = isScreenBlurOverrideActive() && hudNeedsBlur
		return inWorldOverlay || underScreenWithHud
	}

	/**
	 * 判断当前帧是否应覆写 `Options.getMenuBackgroundBlurriness()` 全局 Uniform 以驱动自研 4-Pass 真高斯模糊。
	 */
	@JvmStatic
	fun shouldOverrideBlurUniform(): Boolean {
		if (isScreenBlurOverrideActive()) return true
		val mc = runCatching { Minecraft.getInstance() }.getOrNull() ?: return false
		return shouldUpdateInGameBackdrop(mc)
	}

	/**
	 * 返回当前生效的 0..100 模糊强度 Uniform（未激活时返回 0）。
	 */
	@JvmStatic
	fun effectiveBlurStrength(): Int {
		if (isScreenBlurOverrideActive()) {
			return screenDynamicBlurStrength()
		}
		val mc = runCatching { Minecraft.getInstance() }.getOrNull() ?: return 0
		return if (shouldUpdateInGameBackdrop(mc)) FancyConfig.blurStrength.coerceIn(0, 100) else 0
	}

	/**
	 * 判断当前帧提取的 [FrostedSurfaceRenderState] 在随后光栅化阶段是否能采样到本帧新鲜有效的离屏模糊纹理。
	 */
	@JvmStatic
	fun isBackdropExpectedActive(): Boolean {
		if (FancyConfig.windowMaterial == WindowMaterial.SOLID || !FancyConfig.blurEnabled || FancyConfig.blurStrength <= 0) {
			return false
		}
		if (isScreenBlurOverrideActive()) return true
		val mc = runCatching { Minecraft.getInstance() }.getOrNull() ?: return false
		return shouldUpdateInGameBackdrop(mc)
	}

	@JvmStatic
	fun invalidateBackdrop() {
		hasValidBackdrop = false
	}

	/**
	 * 在 `GuiRenderer.prepare()` 之前确保离屏 `backdrop` 纹理目标已按 `1/2` 主屏分辨率就绪。
	 */
	@JvmStatic
	fun ensureTargetForMain(mainWidth: Int, mainHeight: Int): TextureTarget {
		val targetW = (mainWidth / 2).coerceAtLeast(1)
		val targetH = (mainHeight / 2).coerceAtLeast(1)
		val existing = backdropTarget
		if (existing != null && cachedW == targetW && cachedH == targetH && existing.colorTextureView != null) {
			return existing
		}
		existing?.let { runCatching { it.destroyBuffers() } }
		val created = TextureTarget("fancymc_backdrop", targetW, targetH, GpuFormat.RGBA8_UNORM, null)
		backdropTarget = created
		cachedW = targetW
		cachedH = targetH
		val sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR)
		cachedSetup = TextureSetup.singleTexture(created.colorTextureView!!, sampler)
		hasValidBackdrop = false
		return created
	}

	/**
	 * 在 `GameRenderer.processBlurEffect()` 中将当前主画面实时模糊至离屏 `backdrop`（完全不修改 `mainRenderTarget`）。
	 */
	@JvmStatic
	fun updateBackdrop(
		minecraft: Minecraft,
		mainRenderTarget: RenderTarget,
		resourceAllocator: GraphicsResourceAllocator,
	): Boolean {
		val postChain = minecraft.shaderManager.getPostChain(GAUSSIAN_BLUR_EFFECT_ID, EXTERNAL_TARGETS) ?: return false
		val target = ensureTargetForMain(mainRenderTarget.width, mainRenderTarget.height)

		val frameGraph = FrameGraphBuilder()
		val mainHandle = frameGraph.importExternal<RenderTarget>("main", mainRenderTarget)
		val backdropHandle = frameGraph.importExternal<RenderTarget>("fancymc_backdrop", target)

		val bundle = object : PostChain.TargetBundle {
			private var mainRef: ResourceHandle<RenderTarget> = mainHandle
			private var backdropRef: ResourceHandle<RenderTarget> = backdropHandle

			override fun replace(id: Identifier, handle: ResourceHandle<RenderTarget>) {
				when (id) {
					PostChain.MAIN_TARGET_ID -> mainRef = handle
					BACKDROP_TARGET_ID -> backdropRef = handle
				}
			}

			override fun get(id: Identifier): ResourceHandle<RenderTarget>? = when (id) {
				PostChain.MAIN_TARGET_ID -> mainRef
				BACKDROP_TARGET_ID -> backdropRef
				else -> null
			}
		}

		postChain.addToFrame(frameGraph, mainRenderTarget.width, mainRenderTarget.height, bundle)
		frameGraph.execute(resourceAllocator)
		hasValidBackdrop = true
		return true
	}

	/**
	 * 返回供 `FrostedSurfaceRenderState` 绑定的离屏模糊纹理采样器组合；若尚未初始化则自动按当前窗口尺寸分配。
	 */
	fun textureSetupOrNull(): TextureSetup? {
		val mc = runCatching { Minecraft.getInstance() }.getOrNull() ?: return null
		val win = mc.window
		val mainW = win.width.coerceAtLeast(1)
		val mainH = win.height.coerceAtLeast(1)
		if (cachedSetup == null || cachedW != (mainW / 2).coerceAtLeast(1) || cachedH != (mainH / 2).coerceAtLeast(1)) {
			ensureTargetForMain(mainW, mainH)
		}
		return cachedSetup
	}

	fun release() {
		backdropTarget?.let { runCatching { it.destroyBuffers() } }
		backdropTarget = null
		cachedSetup = null
		cachedW = 0
		cachedH = 0
		hasValidBackdrop = false
	}
}
