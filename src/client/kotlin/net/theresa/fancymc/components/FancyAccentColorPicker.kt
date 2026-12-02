package net.theresa.fancymc.components

import net.theresa.fancymc.animation.AnimatedFloat
import net.theresa.fancymc.animation.SpringFloat
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiInput
import net.theresa.fancymc.core.UiNode
import net.theresa.fancymc.render.ColorUtil
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.render.UiIcons
import net.theresa.fancymc.theme.UiTokens

/**
 * 桌面级精巧强调色选择器（统一 [UiTokens.CONTROL_H] 行高 + [TextStyle.BODY] 标签 + 选中外环弹簧滑行跟随）。
 */
class FancyAccentColorPicker(
	var options: List<AccentOption>,
	var selectedKey: String,
	var label: String = "",
	var onSelect: ((AccentOption) -> Unit)? = null,
) : UiNode() {
	data class AccentOption(
		val key: String,
		val color: Int?,
		val displayName: String,
	)

	private val ringIndexSpring = SpringFloat.interactive(options.indexOfFirst { it.key == selectedKey }.coerceAtLeast(0).toFloat())
	private val dotHoverAnims = HashMap<String, AnimatedFloat>()

	init {
		preferredHeight = UiTokens.CONTROL_H
	}

	override fun matchesFilter(queryLower: String): Boolean =
		super.matchesFilter(queryLower) ||
			label.lowercase().contains(queryLower) ||
			options.any { it.displayName.lowercase().contains(queryLower) }

	override fun measureHeight(availableWidth: Float): Float = preferredHeight

	override fun onRender(ctx: UiContext) {
		if (options.isEmpty()) return
		val r = ctx.renderer
		val t = ctx.theme
		val dimAlpha = if (enabled) 1f else UiTokens.DISABLED_ALPHA
		val radius = 5.4f
		val gap = 6.6f
		val step = radius * 2f + gap
		val totalW = options.size * radius * 2f + (options.size - 1) * gap
		val startX = bounds.right - totalW + radius
		val cy = bounds.centerY

		if (label.isNotEmpty()) {
			val maxLabelW = (bounds.right - totalW - bounds.x - UiTokens.LABEL_CONTROL_GAP).coerceAtLeast(24f)
			val ly = bounds.y + (bounds.height - r.styledLineHeight(TextStyle.BODY)) * 0.5f
			r.drawStyledText(ctx.ellipsize(label, maxLabelW), bounds.x, ly, TextStyle.BODY, ColorUtil.multiplyAlpha(t.textPrimary, dimAlpha))
		}

		val selIdx = options.indexOfFirst { it.key == selectedKey }
		if (selIdx >= 0) {
			ringIndexSpring.setTarget(selIdx.toFloat())
			val smoothIdx = ringIndexSpring.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, options.lastIndex.toFloat())
			val rx = startX + smoothIdx * step
			val ringCol = options[selIdx].color ?: t.accent
			r.drawCircle(rx, cy, radius + 2.0f, ColorUtil.withAlpha(ringCol, (220 * dimAlpha).toInt()))
			r.drawCircle(rx, cy, radius + 0.9f, t.cardBg)
		}

		for ((i, opt) in options.withIndex()) {
			val cx = startX + i * step
			val isSel = opt.key == selectedKey
			val dx = ctx.mouseX.toFloat() - cx
			val dy = ctx.mouseY.toFloat() - cy
			val isHover = enabled && !isSel && dx * dx + dy * dy <= (radius + 2.5f) * (radius + 2.5f) && ctx.pointerAllowed
			val hoverAnimDot = dotHoverAnims.getOrPut(opt.key) { AnimatedFloat(0f, UiTokens.HOVER_SPEED) }
			hoverAnimDot.setTarget(if (isHover) 1f else 0f)
			val hp = hoverAnimDot.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)

			if (hp > 0.03f) {
				r.drawRing(cx, cy, radius + 1.5f, ColorUtil.multiplyAlpha(t.borderStrong, hp * dimAlpha))
			}

			val fillCol = opt.color
			if (fillCol == null) {
				r.drawMulticolorRing(cx, cy, radius, ColorUtil.multiplyAlpha(0xFFFFFFFF.toInt(), dimAlpha))
				if (isSel) {
					r.drawCircle(cx, cy, 3.6f, ColorUtil.withAlpha(0xFF000000.toInt(), (105 * dimAlpha).toInt()))
					UiIcons.drawCheckmark(r, cx, cy, 6.8f, ColorUtil.multiplyAlpha(0xFFFFFFFF.toInt(), dimAlpha))
				} else {
					r.drawCircle(cx, cy, 1.6f, ColorUtil.multiplyAlpha(0xFFFFFFFF.toInt(), dimAlpha))
				}
			} else {
				r.drawCircle(cx, cy, radius, ColorUtil.multiplyAlpha(fillCol, dimAlpha))
				r.drawRoundedBorder(
					cx - radius,
					cy - radius,
					radius * 2f,
					radius * 2f,
					radius,
					0.5f,
					ColorUtil.withAlpha(0xFF000000.toInt(), ((if (t.lightTheme) 24 else 38) * dimAlpha).toInt()),
				)
				if (isSel) {
					UiIcons.drawCheckmark(r, cx, cy, 7.6f, ColorUtil.multiplyAlpha(ColorUtil.bestForeground(fillCol), dimAlpha))
				}
			}
		}
	}

	override fun mouseClicked(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		if (!UiInput.isLeftButton(button) || !isInteractiveAt(ctx, mouseX, mouseY) || options.isEmpty()) return false
		val radius = 5.4f
		val gap = 6.6f
		val step = radius * 2f + gap
		val totalW = options.size * radius * 2f + (options.size - 1) * gap
		val startX = bounds.right - totalW + radius
		val cy = bounds.centerY

		for ((i, opt) in options.withIndex()) {
			val cx = startX + i * step
			val dx = mouseX.toFloat() - cx
			val dy = mouseY.toFloat() - cy
			if (dx * dx + dy * dy <= (radius + 3.0f) * (radius + 3.0f)) {
				if (opt.key != selectedKey) {
					selectedKey = opt.key
					onSelect?.invoke(opt)
				}
				return true
			}
		}
		return false
	}
}
