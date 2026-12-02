package net.theresa.fancymc.demo

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry
import net.minecraft.client.DeltaTracker
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.resources.Identifier
import net.theresa.fancymc.components.ToastManager
import net.theresa.fancymc.core.OverlayManager
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.render.Blaze3DUiRenderer
import net.theresa.fancymc.theme.ThemeManager
import kotlin.math.roundToInt

/**
 * 游戏内毛玻璃 HUD 浮岛信息小组件与全局通知队列 HUD 层渲染器。
 *
 * - 严格响应原版 `F1`（`options.hideGui`）界面隐藏开关；
 * - 实时消费 `BackdropBlurManager` 在 `GuiRenderer.render()` 之前生成的 0 延迟 3D 世界离屏真高斯模糊纹理；
 * - 当设置工作台关闭回到游戏画面时，自动无缝接力渲染 [ToastManager.global] 中的桌面毛玻璃通知卡片。
 */
object DemoHudOverlay : HudElement {
	private val HUD_ID = Identifier.fromNamespaceAndPath("fancyminecraft", "hud_widget")
	private val hudOverlayStub = OverlayManager()
	private var lastFrameNanos = System.nanoTime()

	fun register() {
		HudElementRegistry.addLast(HUD_ID, this)
	}

	/** 判断游戏内 HUD 卡片当前是否应当可见（用于驱动游戏内离屏背景模糊的按需调度）。 */
	@JvmStatic
	fun isEffectivelyVisible(mc: Minecraft?): Boolean {
		val client = mc ?: return false
		return DemoState.hudEnabled && client.player != null && !client.gui.hud.isHidden
	}

	override fun extractRenderState(gui: GuiGraphicsExtractor, deltaTracker: DeltaTracker) {
		val mc = Minecraft.getInstance()
		val now = System.nanoTime()
		val dt = ((now - lastFrameNanos) / 1_000_000_000.0).toFloat().coerceIn(0.001f, 0.05f)
		lastFrameNanos = now

		val currentScreen = mc.gui.screen()
		val drawHud = isEffectivelyVisible(mc)
		val drawInGameToasts = currentScreen == null && !mc.gui.hud.isHidden && ToastManager.global.hasActiveEntries
		if (!drawHud && !drawInGameToasts) return

		// 即使未打开设置窗体，也平滑推进主题过渡插值
		if (currentScreen !is FancyDemoScreen) {
			ThemeManager.update(dt, DemoState.reducedMotion)
		}

		val r = Blaze3DUiRenderer(gui, mc.font)
		val t = ThemeManager.current
		val guiW = mc.window.guiScaledWidth.coerceAtLeast(1)
		val guiH = mc.window.guiScaledHeight.coerceAtLeast(1)

		if (drawHud) {
			val p = mc.player!!
			val scale = DemoState.hudScale.coerceIn(0.70f, 1.40f)
			val scaledW = FancyHudWidget.BASE_WIDTH * scale
			val scaledH = FancyHudWidget.measureHeight(DemoState.hudShowCoords) * scale
			val clampedX = DemoState.hudX.coerceIn(6f, (guiW - scaledW - 6f).coerceAtLeast(6f))
			val clampedY = DemoState.hudY.coerceIn(6f, (guiH - scaledH - 6f).coerceAtLeast(6f))
			val facing = resolveCompassLetter(p.yRot)

			FancyHudWidget.render(
				r = r,
				t = t,
				snapshot = FancyHudWidget.Snapshot(
					title = DemoState.hudTitle.ifBlank { "FancyHUD" },
					fps = mc.fps,
					x = p.x.roundToInt(),
					y = p.y.roundToInt(),
					z = p.z.roundToInt(),
					facingShort = facing,
				),
				x = clampedX,
				y = clampedY,
				scale = scale,
				radius = DemoState.hudRadius,
				opacity = DemoState.hudOpacity,
				accent = DemoState.hudAccent,
				showCoords = DemoState.hudShowCoords,
				useLiveFrostedGlass = true,
				snapPixels = true,
			)
		}

		// 当设置窗口未打开时，由 HUD 层无缝接力渲染全局毛玻璃通知队列（停靠屏幕右上角）
		if (drawInGameToasts) {
			ToastManager.global.anchorBounds = null
			val ctx = UiContext(
				rendererOrNull = r,
				theme = t,
				overlays = hudOverlayStub,
				toasts = ToastManager.global,
				deltaSeconds = dt,
				mouseX = -1000.0,
				mouseY = -1000.0,
				screenWidth = guiW,
				screenHeight = guiH,
				reducedMotion = DemoState.reducedMotion,
				pointerAllowed = false,
				focusedNode = null,
			)
			ToastManager.global.render(ctx)
		}
	}

	private fun resolveCompassLetter(yRot: Float): String {
		val norm = ((yRot % 360f) + 360f) % 360f
		return when {
			norm < 45f || norm >= 315f -> "S"
			norm < 135f -> "W"
			norm < 225f -> "N"
			else -> "E"
		}
	}
}
