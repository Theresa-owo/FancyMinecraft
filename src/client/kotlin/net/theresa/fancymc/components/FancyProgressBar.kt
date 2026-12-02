package net.theresa.fancymc.components

import net.theresa.fancymc.animation.SpringFloat
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiNode
import net.theresa.fancymc.render.ColorUtil
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.theme.UiTokens

/**
 * 桌面级单行内联进度条（与 [FancySlider] 精确三段式列对齐：左标题 · 中右柔和进度轨 · 最右百分比胶囊）。
 */
class FancyProgressBar(
	progress: Float = 0f,
	var label: String? = null,
	var showPercent: Boolean = true,
	var barColor: Int? = null,
) : UiNode() {
	var progress: Float = progress.coerceIn(0f, 1f)
		set(value) {
			val clamped = value.coerceIn(0f, 1f)
			field = clamped
			progressSpring.setTarget(clamped)
		}

	private val progressSpring = SpringFloat.smooth(this.progress)

	init {
		preferredHeight = if (label != null) 20f else 10f
	}

	override fun measureHeight(availableWidth: Float): Float =
		if (label != null) 20f else 10f

	override fun onRender(ctx: UiContext) {
		val r = ctx.renderer
		val t = ctx.theme
		val dimAlpha = if (enabled) 1f else UiTokens.DISABLED_ALPHA
		val p = progressSpring.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)
		val fillCol = ColorUtil.multiplyAlpha(barColor ?: t.accent, dimAlpha)
		val barH = UiTokens.TRACK_H
		val radius = barH * 0.5f

		if (label != null) {
			val pillW = if (showPercent) UiTokens.VALUE_PILL_W else 0f
			val rightReserve = if (showPercent) pillW + UiTokens.VALUE_PILL_GAP else 0f
			val rightColW = UiTokens.formRightColWidth(bounds.width)
			val barX = bounds.right - rightColW
			val barW = ((bounds.right - rightReserve) - barX).coerceAtLeast(40f)
			val barY = bounds.centerY - barH * 0.5f
			val bodyLineH = r.styledLineHeight(TextStyle.BODY)

			val maxLabelW = (barX - bounds.x - UiTokens.LABEL_CONTROL_GAP).coerceAtLeast(24f)
			val ly = bounds.y + (bounds.height - bodyLineH) * 0.5f
			r.drawStyledText(ctx.ellipsize(label!!, maxLabelW), bounds.x, ly, TextStyle.BODY, ColorUtil.multiplyAlpha(t.textPrimary, dimAlpha))

			r.drawRoundedRect(barX, barY, barW, barH, radius, ColorUtil.multiplyAlpha(t.controlBg, dimAlpha))
			val fillW = (barW * p).coerceAtLeast(if (p > 0.005f) barH else 0f)
			if (fillW > 0.5f) {
				r.drawRoundedRect(barX, barY, fillW, barH, radius, fillCol)
			}

			if (showPercent) {
				val pctText = "${(p * 100f).toInt()}%"
				val pillH = UiTokens.VALUE_PILL_H
				val pillBox = UiTokens.snapRectToPixels(bounds.right - pillW, bounds.y + (bounds.height - pillH) * 0.5f, pillW, pillH)
				r.drawSquircleRect(pillBox.x, pillBox.y, pillBox.width, pillBox.height, t.controlRadius, ColorUtil.multiplyAlpha(t.controlBg, dimAlpha))
				r.drawCenteredStyledText(
					pctText,
					pillBox.centerX,
					pillBox.y + (pillBox.height - r.styledLineHeight(TextStyle.BODY)) * 0.5f,
					TextStyle.BODY,
					ColorUtil.multiplyAlpha(t.textSecondary, dimAlpha),
				)
			}
			return
		}

		val barY = bounds.centerY - barH * 0.5f
		r.drawRoundedRect(bounds.x, barY, bounds.width, barH, radius, ColorUtil.multiplyAlpha(t.controlBg, dimAlpha))
		val fillW = (bounds.width * p).coerceAtLeast(if (p > 0.005f) barH else 0f)
		if (fillW > 0.5f) {
			r.drawRoundedRect(bounds.x, barY, fillW, barH, radius, fillCol)
		}
	}
}
