package net.theresa.fancymc.feature.gui.system

import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.GenericMessageScreen
import net.minecraft.network.chat.Component
import net.theresa.fancymc.components.FancyButton
import net.theresa.fancymc.core.Rect
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.render.ColorUtil
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.theme.UiTokens
import net.theresa.fancymc.ui.FancyScreenBase
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * 原版 [GenericMessageScreen] 极简悬浮微玻璃状态消息条（如「正在保存世界…」）。
 *
 * 视觉与行为契约：
 * - 居中轻盈通透毛玻璃状态条 + 3 枚细腻呼吸加载点（严格遵循 `reducedMotion` 无障碍开关）；
 * - 窗外世界或 3D 全景保持 100% 锐利，无厚重遮罩与大色块；
 * - `shouldCloseOnEsc()` 与 `shouldNarrateNavigation()` 均返回 `false`，与原版过渡屏严格一致。
 */
class FancyGenericMessageScreen(
	title: Component,
) : FancyScreenBase(title) {

	private var cardRect: Rect = Rect.EMPTY
	private var wrappedLines: List<String> = emptyList()
	private var singleLineLayout: Boolean = true
	private var elapsedSeconds: Float = 0f

	override fun shouldCloseOnEsc(): Boolean = false

	override fun shouldNarrateNavigation(): Boolean = false

	override fun useExitAnimation(): Boolean = false

	override fun onInitContent() {
		toasts.anchorBounds = null
		onLayoutContent()
	}

	override fun onBeforeRenderContent(dt: Float, reducedMotion: Boolean) {
		if (!reducedMotion) {
			elapsedSeconds = (elapsedSeconds + dt) % 60f
		}
	}

	override fun onLayoutContent() {
		val message = title.string.trim()
		val safeScreenW = width.coerceAtLeast(160).toFloat()
		val safeScreenH = height.coerceAtLeast(120).toFloat()
		val maxCardW = (safeScreenW - 36f).coerceIn(148f, 400f)
		val padX = 20f
		val dotsBlockW = 26f
		val dotsGap = 10f

		val hasExplicitBreak = message.contains('\n') || message.contains('\r')
		val singleEstW = FancyButton.estimateBodyWidth(message)
		val singleTotalW = padX * 2f + dotsBlockW + dotsGap + singleEstW

		if (!hasExplicitBreak && singleTotalW <= maxCardW) {
			singleLineLayout = true
			wrappedLines = listOf(message)
			val minCardW = 176f.coerceAtMost(maxCardW)
			val cardW = singleTotalW.coerceIn(minCardW, maxCardW)
			val cardH = 44f
			cardRect = UiTokens.snapRectToPixels(
				(safeScreenW - cardW) * 0.5f,
				(safeScreenH - cardH) * 0.5f,
				cardW,
				cardH,
			)
		} else {
			singleLineLayout = false
			val textAreaW = (maxCardW - padX * 2f).coerceAtLeast(80f)
			wrappedLines = SystemDialogSupport.wrapLines(message, textAreaW, TextStyle.BODY_MEDIUM)
			val maxLineW = wrappedLines.maxOfOrNull { FancyButton.estimateBodyWidth(it) } ?: 80f
			val minCardW = 196f.coerceAtMost(maxCardW)
			val cardW = (maxLineW + padX * 2f).coerceIn(minCardW, maxCardW)
			val maxCardH = (safeScreenH - 32f).coerceAtLeast(62f)
			val cardH = (16f + wrappedLines.size * 15f + 10f + 10f + 14f).coerceIn(62f, maxCardH)
			cardRect = UiTokens.snapRectToPixels(
				(safeScreenW - cardW) * 0.5f,
				(safeScreenH - cardH) * 0.5f,
				cardW,
				cardH,
			)
		}
	}

	override fun onRenderContent(
		gui: GuiGraphicsExtractor,
		ctx: UiContext,
		openProgress: Float,
		alphaMul: Float,
		modalDepth: Float,
		partialTick: Float,
	) {
		val r = ctx.renderer
		val t = ctx.theme
		val scale = (0.95f + 0.05f * openProgress) * (1f - modalDepth * 0.02f)
		val applyScale = abs(scale - 1f) > 0.001f

		r.pushPose()
		if (applyScale) {
			r.translate(cardRect.centerX, cardRect.centerY)
			r.scale(scale, scale)
			r.translate(-cardRect.centerX, -cardRect.centerY)
		}

		UiTokens.drawFrostedPanel(
			r = r,
			x = cardRect.x,
			y = cardRect.y,
			w = cardRect.width,
			h = cardRect.height,
			radius = t.windowRadius,
			theme = t,
			alphaMul = alphaMul,
			density = 1f,
			elevation = UiTokens.ELEVATION_FLOATING,
			snapPixels = !applyScale,
		)

		val textColor = ColorUtil.multiplyAlpha(t.textPrimary, alphaMul)
		val lineH = r.styledLineHeight(TextStyle.BODY_MEDIUM)
		if (singleLineLayout) {
			val label = wrappedLines.firstOrNull().orEmpty()
			val dotsSpan = 22f
			val dotsGap = 11f
			val maxLabelW = (cardRect.width - 36f - dotsSpan - dotsGap).coerceAtLeast(32f)
			val shown = ctx.ellipsize(label, maxLabelW)
			val labelW = r.styledTextWidth(shown, TextStyle.BODY_MEDIUM)
			val contentW = dotsSpan + dotsGap + labelW
			val startX = cardRect.centerX - contentW * 0.5f

			drawBreathingDots(
				ctx = ctx,
				centerX = startX + dotsSpan * 0.5f,
				centerY = cardRect.centerY,
				alphaMul = alphaMul,
			)
			val textY = cardRect.y + (cardRect.height - lineH) * 0.5f
			r.drawStyledText(shown, startX + dotsSpan + dotsGap, textY, TextStyle.BODY_MEDIUM, textColor)
		} else {
			val step = 15f
			val textBlockH = wrappedLines.size * step
			val dotsSectionH = 12f
			val gapY = 8f
			var curY = cardRect.y + (cardRect.height - (textBlockH + gapY + dotsSectionH)) * 0.5f
			val maxLineW = (cardRect.width - 32f).coerceAtLeast(48f)
			for (line in wrappedLines) {
				if (line.isNotEmpty()) {
					r.drawCenteredStyledText(
						ctx.ellipsize(line, maxLineW),
						cardRect.centerX,
						curY + (step - lineH) * 0.5f,
						TextStyle.BODY_MEDIUM,
						textColor,
					)
				}
				curY += step
			}
			drawBreathingDots(
				ctx = ctx,
				centerX = cardRect.centerX,
				centerY = curY + gapY + dotsSectionH * 0.5f,
				alphaMul = alphaMul,
			)
		}

		r.popPose()
	}

	private fun drawBreathingDots(ctx: UiContext, centerX: Float, centerY: Float, alphaMul: Float) {
		val r = ctx.renderer
		val t = ctx.theme
		val spacing = 8.2f
		val baseColor = ColorUtil.mix(t.accent, t.textPrimary, if (t.lightTheme) 0.10f else 0.22f)
		val phaseStep = (PI * 0.42).toFloat()

		for (i in 0 until 3) {
			val cx = centerX + (i - 1) * spacing
			val wave = if (ctx.reducedMotion) {
				0.55f
			} else {
				0.5f + 0.5f * sin(elapsedSeconds * 4.4f - i * phaseStep)
			}
			val radius = if (ctx.reducedMotion) 2.0f else 1.75f + 0.65f * wave
			val dotAlpha = (0.30f + 0.66f * wave) * alphaMul
			r.drawCircle(cx, centerY, radius, ColorUtil.multiplyAlpha(baseColor, dotAlpha))
		}
	}

	companion object {
		fun fromVanilla(original: GenericMessageScreen): FancyGenericMessageScreen =
			FancyGenericMessageScreen(original.title)
	}
}
