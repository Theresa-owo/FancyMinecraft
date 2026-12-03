package net.theresa.fancymc.components

import net.theresa.fancymc.animation.SpringFloat
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiInput
import net.theresa.fancymc.core.UiNode
import net.theresa.fancymc.render.ColorUtil
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.theme.UiTokens
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 桌面级单行内联滑块（左标题 · 中右对齐 `2.5px` 纤细滑轨与 `9.5px` 精巧白球 · 最右微胶囊数值读数），
 * 整行仅 `20px` 高，纵向节奏明快工整。
 */
class FancySlider(
	var label: String = "",
	var min: Float = 0f,
	var max: Float = 100f,
	value: Float = 50f,
	var step: Float = 1f,
	var valueFormat: ((Float) -> String)? = null,
	var accentColor: Int? = null,
	var onChanged: ((Float) -> Unit)? = null,
	var onCommit: ((Float) -> Unit)? = null,
) : UiNode() {
	var value: Float = clampAndSnap(value)
		set(v) {
			field = clampAndSnap(v)
		}

	private var dragging = false
	private val thumbScaleSpring = SpringFloat.interactive(1f)
	private val ratioSpring = SpringFloat.snappy(normalizedValue())

	init {
		preferredHeight = if (label.isNotEmpty()) 20f else 16f
	}

	private fun clampAndSnap(raw: Float): Float {
		val clamped = raw.coerceIn(min, max)
		if (step <= 0f) return clamped
		val steps = ((clamped - min) / step).roundToInt()
		return (min + steps * step).coerceIn(min, max)
	}

	private fun normalizedValue(): Float {
		val span = max - min
		return if (span <= 1e-6f) 0f else ((value - min) / span).coerceIn(0f, 1f)
	}

	override fun matchesFilter(queryLower: String): Boolean =
		super.matchesFilter(queryLower) || label.lowercase().contains(queryLower)

	override fun measureHeight(availableWidth: Float): Float =
		if (label.isNotEmpty()) 20f else 16f

	private fun effectiveValuePillWidth(): Float =
		when {
			bounds.width <= 225f -> 44f
			bounds.width <= 330f -> 46f
			else -> UiTokens.VALUE_PILL_W
		}

	private fun effectiveValuePillGap(): Float =
		when {
			bounds.width <= 225f -> 4f
			bounds.width <= 330f -> 6f
			else -> UiTokens.VALUE_PILL_GAP
		}

	private fun trackMetrics(): Triple<Float, Float, Float> {
		val thumbR = 4.5f
		if (label.isEmpty()) {
			val tx = bounds.x
			val tw = bounds.width.coerceAtLeast(16f)
			return Triple(tx, tw, thumbR)
		}
		val valPillW = effectiveValuePillWidth()
		val pillGap = effectiveValuePillGap()
		val rightColW = UiTokens.formRightColWidth(bounds.width)
		val colLeft = bounds.right - rightColW
		val tw = ((bounds.right - valPillW - pillGap) - colLeft).coerceAtLeast(36f)
		return Triple(colLeft, tw, thumbR)
	}

	override fun onRender(ctx: UiContext) {
		val r = ctx.renderer
		val t = ctx.theme
		val accent = accentColor ?: t.accent
		val dimAlpha = if (enabled) 1f else UiTokens.DISABLED_ALPHA

		val (trackX, trackW, thumbR) = trackMetrics()
		val trackH = UiTokens.TRACK_H
		val trackCy = bounds.centerY
		val trackY = trackCy - trackH * 0.5f

		if (label.isNotEmpty()) {
			val bodyLineH = r.styledLineHeight(TextStyle.BODY)
			val labelGap = if (bounds.width <= 330f) 6f else UiTokens.LABEL_CONTROL_GAP
			val maxLabelW = (trackX - bounds.x - labelGap).coerceAtLeast(24f)
			val ly = bounds.y + (bounds.height - bodyLineH) * 0.5f
			r.drawStyledText(ctx.ellipsize(label, maxLabelW), bounds.x, ly, TextStyle.BODY, ColorUtil.multiplyAlpha(t.textPrimary, dimAlpha))

			val valStr = valueFormat?.invoke(value) ?: if (step >= 1f) value.roundToInt().toString() else String.format(Locale.ROOT, "%.2f", value)
			val pillW = effectiveValuePillWidth()
			val pillH = UiTokens.VALUE_PILL_H
			val pillBox = UiTokens.snapRectToPixels(bounds.right - pillW, bounds.y + (bounds.height - pillH) * 0.5f, pillW, pillH)
			// Refactoring UI - Use fewer borders: 只读数值槽依靠柔和色阶对比承载读数，去除冗余硬边框噪音
			r.drawSquircleRect(pillBox.x, pillBox.y, pillBox.width, pillBox.height, t.controlRadius, ColorUtil.multiplyAlpha(t.controlBg, dimAlpha))
			r.drawCenteredStyledText(
				ctx.ellipsize(valStr, pillBox.width - 4f),
				pillBox.centerX,
				pillBox.y + (pillBox.height - bodyLineH) * 0.5f,
				TextStyle.BODY,
				ColorUtil.multiplyAlpha(t.textSecondary, dimAlpha),
			)
		}

		ratioSpring.setTarget(normalizedValue())
		val ratio = ratioSpring.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)
		thumbScaleSpring.setTarget(if (dragging) 1.12f else if (hovered) 1.05f else 1f)
		val thumbScale = thumbScaleSpring.update(ctx.deltaSeconds, ctx.reducedMotion)

		val travelSpan = (trackW - thumbR * 2f).coerceAtLeast(1f)
		val knobCx = trackX + thumbR + travelSpan * ratio
		val curR = thumbR * thumbScale
		val curD = curR * 2f

		// 1. 底层未完成轨道（左端与右栏 56% 起始轴及进度条 100% 铅垂对齐）
		r.drawRoundedRect(trackX, trackY, trackW, trackH, trackH * 0.5f, ColorUtil.multiplyAlpha(t.controlBg, dimAlpha))

		// 2. 先于已完成轨道绘制与按钮同源的统一解析微投影，杜绝阴影压在已完成条上造成视觉截短
		UiTokens.drawControlShadow(r, knobCx - curR, trackCy - curR, curD, curD, curR, t, dimAlpha)

		// 3. 已完成鲜艳轨道直通滑钮圆心，100% 无遮挡顶齐纯白滑钮边缘
		val fillW = (knobCx - trackX).coerceIn(0f, trackW)
		if (fillW > 0.5f && ratio > 0.002f) {
			r.drawRoundedRect(trackX, trackY, fillW, trackH, trackH * 0.5f, ColorUtil.multiplyAlpha(accent, dimAlpha))
		}

		// 4. 纯白实心滑钮 + 区别于灰轨的清晰闭合细边
		r.drawCircle(knobCx, trackCy, curR, ColorUtil.multiplyAlpha(0xFFFFFFFF.toInt(), dimAlpha))
		r.drawRoundedBorder(
			knobCx - curR,
			trackCy - curR,
			curD,
			curD,
			curR,
			UiTokens.BORDER_HAIRLINE,
			ColorUtil.multiplyAlpha(t.borderStrong, dimAlpha),
		)
		if (focusAnim.value > 0.03f) {
			r.drawRoundedBorder(
				knobCx - curR - 1.6f,
				trackCy - curR - 1.6f,
				curD + 3.2f,
				curD + 3.2f,
				curR + 1.6f,
				UiTokens.BORDER_FOCUS_INNER,
				ColorUtil.withAlpha(t.focusRing, (195 * focusAnim.value).toInt()),
			)
		}
	}

	private fun updateFromPointer(mouseX: Double) {
		val (trackX, trackW, thumbR) = trackMetrics()
		val travelSpan = (trackW - thumbR * 2f).coerceAtLeast(1f)
		val ratio = ((mouseX.toFloat() - (trackX + thumbR)) / travelSpan).coerceIn(0f, 1f)
		val next = clampAndSnap(min + ratio * (max - min))
		if (next != value) {
			value = next
			onChanged?.invoke(next)
		}
	}

	override fun mouseClicked(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		if (!UiInput.isLeftButton(button) || !isInteractiveAt(ctx, mouseX, mouseY)) return false
		val (trackX, _, _) = trackMetrics()
		if (label.isNotEmpty() && mouseX.toFloat() < trackX - 6f) return false
		dragging = true
		pressed = true
		ctx.requestFocus(this)
		updateFromPointer(mouseX)
		return true
	}

	override fun mouseDragged(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int, dx: Double, dy: Double): Boolean {
		if (!dragging) return false
		updateFromPointer(mouseX)
		return true
	}

	override fun mouseReleased(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		if (!dragging) return false
		dragging = false
		pressed = false
		onCommit?.invoke(value)
		return true
	}
}
