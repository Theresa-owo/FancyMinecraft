package net.theresa.fancymc.hub

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry
import net.minecraft.client.DeltaTracker
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.resources.Identifier
import net.theresa.fancymc.components.ToastManager
import net.theresa.fancymc.config.FancyConfig
import net.theresa.fancymc.core.OverlayManager
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.feature.FeatureRegistry
import net.theresa.fancymc.render.BackdropBlurManager
import net.theresa.fancymc.render.Blaze3DUiRenderer
import net.theresa.fancymc.theme.ThemeManager

/**
 * FancyMinecraft 统一游戏内 HUD 与全局毛玻璃通知宿主。
 *
 * - 严格响应原版 `F1`（`mc.gui.hud.isHidden`）界面隐藏开关；
 * - 动态调度所有已启用且声明了 [net.theresa.fancymc.feature.FeatureHudLayer] 的游戏子功能；
 * - 当管理页面关闭回到游戏世界时，自动无缝接力渲染 [ToastManager.global] 中的悬浮毛玻璃通知队列；
 * - 向 [BackdropBlurManager] 注入按需模糊检查回调，仅当存在可见毛玻璃 HUD 时唤醒离屏高斯模糊。
 */
object FancyHudHost : HudElement {
	private val HUD_ID = Identifier.fromNamespaceAndPath("fancyminecraft", "feature_hud_host")
	private val hudOverlayStub = OverlayManager()
	private var lastFrameNanos = System.nanoTime()

	fun register() {
		HudElementRegistry.addLast(HUD_ID, this)
		BackdropBlurManager.setInGameHudBlurChecker { mc -> hasVisibleBlurringHudLayer(mc) }
	}

	/** 判断当前帧是否存在至少一个可见且需要离屏背景模糊的子功能 HUD 图层。 */
	fun hasVisibleBlurringHudLayer(mc: Minecraft): Boolean {
		if (mc.player == null || mc.gui.hud.isHidden) return false
		return FeatureRegistry.activeHudLayers().any { layer ->
			layer.requiresBackdropBlur && layer.isVisible(mc)
		}
	}

	override fun extractRenderState(gui: GuiGraphicsExtractor, deltaTracker: DeltaTracker) {
		val mc = Minecraft.getInstance()
		val now = System.nanoTime()
		val dt = ((now - lastFrameNanos) / 1_000_000_000.0).toFloat().coerceIn(0.001f, 0.05f)
		lastFrameNanos = now

		if (mc.gui.hud.isHidden) return

		val currentScreen = mc.gui.screen()
		val visibleLayers = if (mc.player != null) {
			FeatureRegistry.activeHudLayers().filter { it.isVisible(mc) }
		} else {
			emptyList()
		}
		val drawInGameToasts = currentScreen == null && ToastManager.global.hasActiveEntries
		if (visibleLayers.isEmpty() && !drawInGameToasts) return

		if (currentScreen !is FancyManagerScreen) {
			ThemeManager.update(dt, FancyConfig.reducedMotion)
		}

		val renderer = Blaze3DUiRenderer(gui, mc.font)
		val theme = ThemeManager.current

		for (layer in visibleLayers) {
			layer.render(mc, renderer, theme, dt)
		}

		if (drawInGameToasts) {
			val guiW = mc.window.guiScaledWidth.coerceAtLeast(1)
			val guiH = mc.window.guiScaledHeight.coerceAtLeast(1)
			ToastManager.global.anchorBounds = null
			val ctx = UiContext(
				rendererOrNull = renderer,
				theme = theme,
				overlays = hudOverlayStub,
				toasts = ToastManager.global,
				deltaSeconds = dt,
				mouseX = -1000.0,
				mouseY = -1000.0,
				screenWidth = guiW,
				screenHeight = guiH,
				reducedMotion = FancyConfig.reducedMotion,
				pointerAllowed = false,
				focusedNode = null,
			)
			ToastManager.global.render(ctx)
		}
	}
}
