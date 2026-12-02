package net.theresa.fancymc.components

import net.minecraft.client.input.KeyEvent
import net.theresa.fancymc.animation.SpringFloat
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiInput
import net.theresa.fancymc.core.UiNode
import net.theresa.fancymc.render.ColorUtil
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.theme.UiTokens

/**
 * 桌面级精巧开关控件（`26×15px` 比例轨道 + 解析平滑圆球 + 双行标题与副标题整体严格垂直居中）。
 */
class FancySwitch(
	var label: String = "",
	checked: Boolean = false,
	var description: String? = null,
	var activeColor: Int? = null,
	var onChanged: ((Boolean) -> Unit)? = null,
) : UiNode() {
	var checked: Boolean = checked
		set(value) {
			field = value
			thumbSpring.setTarget(if (value) 1f else 0f)
		}

	private val thumbSpring = SpringFloat.interactive(if (checked) 1f else 0f)
	private val stretchSpring = SpringFloat.snappy(0f)

	init {
		preferredHeight = if (description != null) UiTokens.SWITCH_DESC_ROW_H else UiTokens.CONTROL_H
	}

	override fun matchesFilter(queryLower: String): Boolean =
		super.matchesFilter(queryLower) ||
			label.lowercase().contains(queryLower) ||
			(description?.lowercase()?.contains(queryLower) == true)

	override fun measureHeight(availableWidth: Float): Float =
		if (description != null) UiTokens.SWITCH_DESC_ROW_H else UiTokens.CONTROL_H

	override fun onRender(ctx: UiContext) {
		val r = ctx.renderer
		val t = ctx.theme
		val dimAlpha = if (enabled) 1f else UiTokens.DISABLED_ALPHA

		val swW = UiTokens.SWITCH_W
		val swH = UiTokens.SWITCH_H
		val swX = bounds.right - swW
		val swY = bounds.y + (bounds.height - swH) * 0.5f
		val bodyLineH = r.styledLineHeight(TextStyle.BODY)

		if (label.isNotEmpty()) {
			val maxTextW = (swX - bounds.x - UiTokens.LABEL_CONTROL_GAP).coerceAtLeast(24f)
			if (description != null) {
				val descH = r.styledLineHeight(TextStyle.CAPTION)
				val gap = 3f
				val blockH = bodyLineH + gap + descH
				val labelY = bounds.y + (bounds.height - blockH) * 0.5f
				val descY = labelY + bodyLineH + gap
				r.drawStyledText(ctx.ellipsize(label, maxTextW), bounds.x, labelY, TextStyle.BODY, ColorUtil.multiplyAlpha(t.textPrimary, dimAlpha))
				r.drawStyledText(ctx.ellipsize(description, maxTextW), bounds.x, descY, TextStyle.CAPTION, ColorUtil.multiplyAlpha(t.textSecondary, dimAlpha))
			} else {
				val ly = bounds.y + (bounds.height - bodyLineH) * 0.5f
				r.drawStyledText(ctx.ellipsize(label, maxTextW), bounds.x, ly, TextStyle.BODY, ColorUtil.multiplyAlpha(t.textPrimary, dimAlpha))
			}
		}

		val p = thumbSpring.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)
		stretchSpring.setTarget(if (pressed) 1f else 0f)
		val stretch = stretchSpring.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)

		val offBg = ColorUtil.mix(t.controlBg, t.controlHoverBg, hoverAnim.value * 0.7f)
		val onBase = activeColor ?: t.accent
		val onBg = ColorUtil.mix(onBase, ColorUtil.mix(onBase, 0xFFFFFFFF.toInt(), 0.14f), hoverAnim.value * 0.55f)
		val trackCol = ColorUtil.multiplyAlpha(ColorUtil.mix(offBg, onBg, p), dimAlpha)
		UiTokens.drawInsetWell(
			r = r,
			x = swX,
			y = swY,
			w = swW,
			h = swH,
			radius = swH * 0.5f,
			fillArgb = trackCol,
			borderArgb = if (p < 0.96f) ColorUtil.multiplyAlpha(t.border, dimAlpha * (1f - p)) else 0,
			theme = t,
			alphaMul = dimAlpha * (1f - p),
			snapPixels = false,
		)
		UiTokens.drawFocusRing(r, swX, swY, swW, swH, swH * 0.5f, focusAnim.value, t)

		val knobPad = 1.6f
		val knobD = swH - knobPad * 2f
		val knobW = knobD + stretch * 2.6f
		val knobH = knobD
		val travel = swW - knobPad * 2f - knobW
		val knobX = swX + knobPad + travel * p
		val knobY = swY + knobPad
		UiTokens.drawControlShadow(r, knobX, knobY, knobW, knobH, knobH * 0.5f, t, dimAlpha)
		r.drawRoundedRect(
			knobX,
			knobY,
			knobW,
			knobH,
			knobH * 0.5f,
			ColorUtil.multiplyAlpha(0xFFFFFFFF.toInt(), dimAlpha),
		)
	}

	private fun toggle() {
		checked = !checked
		onChanged?.invoke(checked)
	}

	override fun mouseClicked(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		if (!UiInput.isLeftButton(button) || !isInteractiveAt(ctx, mouseX, mouseY)) return false
		pressed = true
		ctx.requestFocus(this)
		return true
	}

	override fun mouseReleased(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		if (!UiInput.isLeftButton(button) || !pressed) return false
		pressed = false
		if (isInteractiveAt(ctx, mouseX, mouseY)) {
			toggle()
		}
		return true
	}

	override fun keyPressed(ctx: UiContext, event: KeyEvent): Boolean {
		if (ctx.isFocused(this) && event.isConfirmation) {
			toggle()
			return true
		}
		return false
	}
}
