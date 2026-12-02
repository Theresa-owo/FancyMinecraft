package net.theresa.fancymc.demo

import net.minecraft.client.Minecraft
import net.theresa.fancymc.core.Rect
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiInput
import net.theresa.fancymc.core.UiNode
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.render.ColorUtil
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.theme.UiTokens

/**
 * HUD 小组件 1:1 同源交互预览舞台：
 * - 内部绘制柔和环境渐变天际线 + 精密辅助参考网格，直观呈现毛玻璃卡片的半透通透度与双层悬浮投影；
 * - 卡片本体 100% 复用 [FancyHudWidget.render]，与实机游戏内 HUD 外观像素级一致；
 * - 支持鼠标左键按住卡片直接平滑拖拽定位并实时同步 [DemoState] 与坐标滑块。
 */
class HudPreviewCanvas(
	var onPositionChanged: (() -> Unit)? = null,
) : UiNode() {
	private var dragging = false
	private var dragOffsetX = 0f
	private var dragOffsetY = 0f

	companion object {
		const val VIRTUAL_SCREEN_W = 540f
		const val VIRTUAL_SCREEN_H = 304f
	}

	init {
		preferredHeight = 164f
	}

	override fun measureHeight(availableWidth: Float): Float = preferredHeight

	private fun previewCardScale(): Float {
		val baseRatio = (bounds.width / VIRTUAL_SCREEN_W).coerceIn(0.62f, 0.92f)
		return (DemoState.hudScale.coerceIn(0.70f, 1.40f) * baseRatio).coerceIn(0.55f, 1.15f)
	}

	private fun computePreviewCardRect(): Rect {
		val scale = previewCardScale()
		val cw = FancyHudWidget.BASE_WIDTH * scale
		val ch = FancyHudWidget.measureHeight(DemoState.hudShowCoords) * scale
		val scaleX = bounds.width / VIRTUAL_SCREEN_W
		val scaleY = bounds.height / VIRTUAL_SCREEN_H
		val minX = bounds.x + 8f
		val minY = bounds.y + 8f
		val maxX = (bounds.right - cw - 8f).coerceAtLeast(minX)
		val maxY = (bounds.bottom - ch - 8f).coerceAtLeast(minY)
		val px = (bounds.x + DemoState.hudX * scaleX).coerceIn(minX, maxX)
		val py = (bounds.y + DemoState.hudY * scaleY).coerceIn(minY, maxY)
		return Rect(px, py, cw, ch)
	}

	override fun onRender(ctx: UiContext) {
		val r = ctx.renderer
		val t = ctx.theme
		val rad = t.surfaceRadius

		// 1. 柔和环境光影模拟背景舞台（全程使用超椭圆与内收高斯光晕，杜绝四角直角外溢）
		val skyBase = if (t.lightTheme) 0xFFE3EEF9.toInt() else 0xFF121C31.toInt()
		r.drawSquircleRect(bounds.x, bounds.y, bounds.width, bounds.height, rad, skyBase)
		r.pushScissor(Rect(bounds.x + 1f, bounds.y + 1f, (bounds.width - 2f).coerceAtLeast(1f), (bounds.height - 2f).coerceAtLeast(1f)))

		// 模拟远景柔和光斑与景物层次（位于内收安全区，衬托卡片透明玻璃质感且不触碰四角）
		val glowA = if (t.lightTheme) ColorUtil.withAlpha(t.accent, 44) else ColorUtil.withAlpha(t.accent, 64)
		val glowB = if (t.lightTheme) ColorUtil.withAlpha(t.success, 38) else ColorUtil.withAlpha(t.success, 48)
		val glowC = if (t.lightTheme) ColorUtil.withAlpha(0xFFF59E0B.toInt(), 30) else ColorUtil.withAlpha(0xFF8B5CF6.toInt(), 46)
		r.drawShadow(bounds.x + bounds.width * 0.16f, bounds.y + bounds.height * 0.24f, 64f, 44f, 22f, 24f, glowA)
		r.drawShadow(bounds.x + bounds.width * 0.58f, bounds.y + bounds.height * 0.44f, 80f, 44f, 22f, 26f, glowB)
		r.drawShadow(bounds.x + bounds.width * 0.40f, bounds.y + bounds.height * 0.18f, 52f, 34f, 17f, 20f, glowC)

		// 细腻三分法辅助网格线
		val gridCol = ColorUtil.withAlpha(if (t.lightTheme) t.textSecondary else t.textPrimary, if (t.lightTheme) 26 else 22)
		for (c in 1..3) {
			val gx = bounds.x + bounds.width * c / 4f
			r.drawHairline(gx, bounds.y + 6f, 1f, bounds.height - 12f, gridCol)
		}
		for (row in 1..2) {
			val gy = bounds.y + bounds.height * row / 3f
			r.drawHairline(bounds.x + 6f, gy, bounds.width - 12f, 1f, gridCol)
		}

		if (!DemoState.hudEnabled) {
			r.drawCenteredStyledText(
				I18n.tr("hud.toast_off"),
				bounds.centerX,
				bounds.centerY - r.styledLineHeight(TextStyle.BODY) * 0.5f,
				TextStyle.BODY,
				t.textMuted,
			)
			r.popScissor()
			r.drawSquircleBorder(bounds.x, bounds.y, bounds.width, bounds.height, rad, UiTokens.BORDER_HAIRLINE, t.border)
			return
		}

		// 2. 1:1 复用实机 FancyHudWidget 渲染（实时反映所有参数与当前 FPS）
		val cardRect = computePreviewCardRect()
		val scale = previewCardScale()
		val liveFps = runCatching { Minecraft.getInstance().fps }.getOrDefault(144).coerceAtLeast(1)
		FancyHudWidget.render(
			r = r,
			t = t,
			snapshot = FancyHudWidget.Snapshot(
				title = DemoState.hudTitle.ifBlank { "FancyHUD" },
				fps = liveFps,
				x = 128,
				y = 64,
				z = -32,
				facingShort = "N",
			),
			x = cardRect.x,
			y = cardRect.y,
			scale = scale,
			radius = DemoState.hudRadius,
			opacity = DemoState.hudOpacity,
			accent = DemoState.hudAccent,
			showCoords = DemoState.hudShowCoords,
			useLiveFrostedGlass = false,
			snapPixels = !dragging,
		)

		// 拖拽中显示微妙的坐标定位辅助线与实时 XY 坐标角标
		if (dragging) {
			val guideCol = ColorUtil.withAlpha(t.accent, 145)
			r.drawHairline(cardRect.x, bounds.y + 2f, 1f, bounds.height - 4f, guideCol)
			r.drawHairline(bounds.x + 2f, cardRect.y, bounds.width - 4f, 1f, guideCol)
		}

		val coordHint = "X ${DemoState.hudX.toInt()} · Y ${DemoState.hudY.toInt()}"
		val hw = r.styledTextWidth(coordHint, TextStyle.CAPTION)
		val badgeW = hw + 10f
		val badgeH = 15f
		val bx = bounds.right - badgeW - 7f
		val by = bounds.bottom - badgeH - 6f
		r.drawSquircleRect(bx, by, badgeW, badgeH, t.innerControlRadius, ColorUtil.withAlpha(t.cardBg, 195))
		r.drawCenteredStyledText(
			coordHint,
			bx + badgeW * 0.5f,
			by + (badgeH - r.styledLineHeight(TextStyle.CAPTION)) * 0.5f,
			TextStyle.CAPTION,
			t.textSecondary,
		)

		r.popScissor()
		r.drawSquircleBorder(bounds.x, bounds.y, bounds.width, bounds.height, rad, UiTokens.BORDER_HAIRLINE, t.border)
	}

	override fun mouseClicked(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		if (!UiInput.isLeftButton(button) || !isInteractiveAt(ctx, mouseX, mouseY) || !DemoState.hudEnabled) return false
		val cardRect = computePreviewCardRect()
		dragging = true
		if (cardRect.contains(mouseX, mouseY)) {
			dragOffsetX = mouseX.toFloat() - cardRect.x
			dragOffsetY = mouseY.toFloat() - cardRect.y
		} else {
			dragOffsetX = cardRect.width * 0.5f
			dragOffsetY = cardRect.height * 0.5f
			applyPointerPosition(mouseX.toFloat(), mouseY.toFloat())
		}
		return true
	}

	override fun mouseDragged(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int, dx: Double, dy: Double): Boolean {
		if (!dragging) return false
		applyPointerPosition(mouseX.toFloat(), mouseY.toFloat())
		return true
	}

	private fun applyPointerPosition(mouseX: Float, mouseY: Float) {
		val scale = previewCardScale()
		val cw = FancyHudWidget.BASE_WIDTH * scale
		val ch = FancyHudWidget.measureHeight(DemoState.hudShowCoords) * scale
		val scaleX = (bounds.width / VIRTUAL_SCREEN_W).coerceAtLeast(0.1f)
		val scaleY = (bounds.height / VIRTUAL_SCREEN_H).coerceAtLeast(0.1f)
		val maxLocalX = (bounds.width - cw - 8f).coerceAtLeast(8f)
		val maxLocalY = (bounds.height - ch - 8f).coerceAtLeast(8f)
		val newLocalX = (mouseX - dragOffsetX - bounds.x).coerceIn(8f, maxLocalX)
		val newLocalY = (mouseY - dragOffsetY - bounds.y).coerceIn(8f, maxLocalY)
		DemoState.hudX = (newLocalX / scaleX).coerceIn(0f, 480f)
		DemoState.hudY = (newLocalY / scaleY).coerceIn(0f, 260f)
		onPositionChanged?.invoke()
	}

	override fun mouseReleased(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		if (!dragging) return false
		dragging = false
		return true
	}
}
