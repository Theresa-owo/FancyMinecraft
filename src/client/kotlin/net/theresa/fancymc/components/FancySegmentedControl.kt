package net.theresa.fancymc.components

import net.theresa.fancymc.animation.SpringFloat
import net.theresa.fancymc.core.Rect
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiInput
import net.theresa.fancymc.core.UiNode
import net.theresa.fancymc.render.ColorUtil
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.theme.UiTokens

/**
 * 桌面级精巧分段控件（统一 [UiTokens.CONTROL_H] 高度 + [BODY] 清晰正文 + 同心微光滑块 + 键盘聚焦环与禁用态支持）。
 */
class FancySegmentedControl(
	var options: List<String>,
	selectedIndex: Int = 0,
	var label: String = "",
	var onChanged: ((Int, String) -> Unit)? = null,
) : UiNode() {
	var selectedIndex: Int = selectedIndex.coerceIn(0, (options.size - 1).coerceAtLeast(0))
		set(value) {
			val clamped = if (options.isEmpty()) 0 else value.coerceIn(0, options.lastIndex)
			field = clamped
			thumbIndexSpring.setTarget(clamped.toFloat())
		}

	private val thumbIndexSpring = SpringFloat.interactive(this.selectedIndex.toFloat())

	init {
		preferredHeight = UiTokens.CONTROL_H
	}

	override fun matchesFilter(queryLower: String): Boolean =
		super.matchesFilter(queryLower) ||
			label.lowercase().contains(queryLower) ||
			options.any { it.lowercase().contains(queryLower) }

	override fun measureHeight(availableWidth: Float): Float = preferredHeight

	private fun computeTrackRect(): Rect {
		val count = options.size.coerceAtLeast(1)
		val h = UiTokens.CONTROL_H.coerceAtMost(bounds.height.coerceAtLeast(18f))
		val y = bounds.y + (bounds.height - h) * 0.5f
		val compactCell = label.isNotEmpty() && bounds.width <= 310f

		val minSegW = if (compactCell) 34f else 46f
		val segPad = if (compactCell) 10f else 18f
		var maxOptW = minSegW
		for (opt in options) {
			maxOptW = maxOf(maxOptW, FancyButton.estimateBodyWidth(opt) + segPad)
		}
		val minNeededW = (maxOptW * count + 4f).coerceAtLeast(count * minSegW)

		return if (label.isNotEmpty()) {
			val rightColW = UiTokens.formRightColWidth(bounds.width)
			val minLabelReserve = if (compactCell) 56f else 84f
			val maxAllowed = (bounds.width - minLabelReserve).coerceAtLeast(rightColW)
			// 按选项真实内容宽度自然紧凑右对齐（现代桌面分段器节奏），绝不把 2~3 项短文案虚胖拉满整行
			val w = if (compactCell) {
				minNeededW.coerceIn(rightColW.coerceAtMost(maxAllowed), maxAllowed).coerceAtMost(bounds.width)
			} else {
				minNeededW.coerceIn(104f.coerceAtMost(rightColW), maxAllowed).coerceAtMost(bounds.width)
			}
			Rect(bounds.right - w, y, w, h)
		} else {
			val w = minNeededW.coerceAtMost(bounds.width)
			Rect(bounds.x + (bounds.width - w) * 0.5f, y, w, h)
		}
	}

	override fun onRender(ctx: UiContext) {
		val count = options.size
		if (count <= 0) return
		val r = ctx.renderer
		val t = ctx.theme
		val dimAlpha = if (enabled) 1f else UiTokens.DISABLED_ALPHA
		val rawTrack = computeTrackRect()
		val track = UiTokens.snapRectToPixels(rawTrack.x, rawTrack.y, rawTrack.width, rawTrack.height)
		// 外圆角 6.0 - 内边距 1.5 = 内圆角 4.5 精确数学同心
		val pad = 1.5f
		val radius = t.controlRadius
		val thumbRadius = t.innerControlRadius

		if (label.isNotEmpty()) {
			val labelGap = if (bounds.width <= 310f) 8f else UiTokens.LABEL_CONTROL_GAP
			val maxLabelW = (track.x - bounds.x - labelGap).coerceAtLeast(24f)
			val ly = bounds.y + (bounds.height - r.styledLineHeight(TextStyle.BODY)) * 0.5f
			r.drawStyledText(ctx.ellipsize(label, maxLabelW), bounds.x, ly, TextStyle.BODY, ColorUtil.multiplyAlpha(t.textPrimary, dimAlpha))
		}

		// Refactoring UI 凹陷轨道底槽（Inset Well，去除外圈硬黑框，依靠色阶与顶部微弱内沉衬托凸起滑块）
		UiTokens.drawInsetWell(
			r = r,
			x = track.x,
			y = track.y,
			w = track.width,
			h = track.height,
			radius = radius,
			fillArgb = ColorUtil.multiplyAlpha(t.controlBg, dimAlpha),
			borderArgb = ColorUtil.multiplyAlpha(ColorUtil.withAlpha(t.border, if (t.lightTheme) 150 else 170), dimAlpha),
			theme = t,
			alphaMul = dimAlpha,
			snapPixels = false,
		)
		UiTokens.drawFocusRing(r, track.x, track.y, track.width, track.height, radius, focusAnim.value, t)

		val innerW = (track.width - pad * 2f).coerceAtLeast(1f)
		val segW = innerW / count.toFloat()
		val thumbIdx = thumbIndexSpring.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, (count - 1).toFloat())

		// 未选中项悬停轻反馈
		if (enabled && ctx.pointerAllowed && track.contains(ctx.mouseX, ctx.mouseY)) {
			val hoverIdx = (((ctx.mouseX.toFloat() - (track.x + pad)) / segW).toInt()).coerceIn(0, count - 1)
			if (hoverIdx != selectedIndex) {
				val hx = track.x + pad + hoverIdx * segW
				val hoverTint = if (t.lightTheme) 0x0C000000 else 0x14FFFFFF
				r.drawSquircleRect(hx, track.y + pad, segW, track.height - pad * 2f, thumbRadius, ColorUtil.multiplyAlpha(hoverTint, dimAlpha))
			}
		}

		for (i in 1 until count) {
			val dist = kotlin.math.abs(thumbIdx - (i - 0.5f))
			val alphaMul = ((dist - 0.38f) / 0.28f).coerceIn(0f, 1f)
			if (alphaMul > 0.05f) {
				val sx = track.x + pad + i * segW
				val sepH = track.height * 0.42f
				val sy = track.y + (track.height - sepH) * 0.5f
				r.drawHairline(sx, sy, 1f, sepH, ColorUtil.multiplyAlpha(t.separator, alphaMul * 0.65f * dimAlpha))
			}
		}

		// 同心洁净选中滑块：与按钮共享统一闭合描边与极轻盈底部微影
		val tx = track.x + pad + thumbIdx * segW
		val ty = track.y + pad
		val th = track.height - pad * 2f
		val thumbSettled = kotlin.math.abs(thumbIdx - selectedIndex.toFloat()) < 0.01f
		val thumbBorder = ColorUtil.multiplyAlpha(t.borderStrong, dimAlpha)
		UiTokens.drawControlSurface(
			r = r,
			x = tx,
			y = ty,
			w = segW,
			h = th,
			radius = thumbRadius,
			fillArgb = ColorUtil.multiplyAlpha(t.segmentThumb, dimAlpha),
			borderArgb = thumbBorder,
			thickness = UiTokens.BORDER_HAIRLINE,
			litBorder = true,
			elevated = true,
			theme = t,
			shadowAlphaMul = dimAlpha,
			snapPixels = thumbSettled,
		)

		for (i in 0 until count) {
			val sx = track.x + pad + i * segW
			val isSel = i == selectedIndex
			val segStyle = if (isSel) TextStyle.BODY_MEDIUM else TextStyle.BODY
			val lineH = r.styledLineHeight(segStyle)
			val textY = track.y + (track.height - lineH) * 0.5f
			val fg = ColorUtil.multiplyAlpha(if (isSel) t.textPrimary else t.textSecondary, dimAlpha)
			val text = ctx.ellipsize(options[i], (segW - 8f).coerceAtLeast(12f))
			r.drawCenteredStyledText(text, sx + segW * 0.5f, textY, segStyle, fg, shadow = false)
		}
	}

	override fun mouseClicked(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		if (!UiInput.isLeftButton(button) || !isInteractiveAt(ctx, mouseX, mouseY) || options.isEmpty()) return false
		val track = computeTrackRect()
		if (!track.contains(mouseX, mouseY)) return false
		val pad = 1.5f
		val segW = ((track.width - pad * 2f).coerceAtLeast(1f)) / options.size.toFloat()
		val idx = (((mouseX.toFloat() - (track.x + pad)) / segW).toInt()).coerceIn(0, options.lastIndex)
		if (idx != selectedIndex) {
			selectedIndex = idx
			onChanged?.invoke(idx, options[idx])
		}
		ctx.requestFocus(this)
		return true
	}
}
