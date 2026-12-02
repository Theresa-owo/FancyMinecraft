package net.theresa.fancymc.components

import net.minecraft.client.input.KeyEvent
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiInput
import net.theresa.fancymc.core.UiNode
import net.theresa.fancymc.render.ColorUtil
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.render.UiIcon
import net.theresa.fancymc.theme.UiTokens

/**
 * 桌面级精巧标准按钮：
 * - 统一采用 [UiTokens.CONTROL_H] (`20px`) 高度、[UiTheme.controlRadius] (`6px`) 圆角与 [UiTokens.drawControlSurface] 表面合成；
 * - 支持带文案按钮与纯图标工具栏按钮（如顶栏关闭按钮），确保全界面按钮圆角、描边与交互反馈 100% 同源大统一。
 */
class FancyButton(
	var text: String,
	var variant: Variant = Variant.TINTED,
	var customAccent: Int? = null,
	var leadingIcon: UiIcon? = null,
	var hoverDanger: Boolean = false,
	var alphaMultiplier: Float = 1f,
	var onClick: (() -> Unit)? = null,
) : UiNode() {
	enum class Variant {
		FILLED,
		TINTED,
		PLAIN,
		DESTRUCTIVE,
	}

	init {
		preferredHeight = UiTokens.CONTROL_H
	}

	override fun matchesFilter(queryLower: String): Boolean =
		super.matchesFilter(queryLower) || text.lowercase().contains(queryLower)

	override fun measureHeight(availableWidth: Float): Float = preferredHeight

	override fun measureNaturalWidth(): Float {
		if (text.isEmpty()) {
			return if (leadingIcon != null) UiTokens.CONTROL_H else 36f
		}
		val textW = estimateBodyWidth(text)
		val iconExtra = if (leadingIcon != null) UiTokens.ICON_SM + 4.5f else 0f
		return (textW + iconExtra + 16f).coerceIn(44f, 168f)
	}

	override fun onRender(ctx: UiContext) {
		val r = ctx.renderer
		val t = ctx.theme
		val accent = customAccent ?: t.accent
		val h = bounds.height.coerceAtLeast(18f)
		val radius = t.controlRadius

		val baseBg: Int
		val hoverBg: Int
		val baseFg: Int
		val hoverFg: Int
		val baseBorderCol: Int
		val hoverBorderCol: Int
		when (variant) {
			Variant.FILLED -> {
				baseBg = accent
				hoverBg = ColorUtil.mix(accent, 0xFFFFFFFF.toInt(), if (t.lightTheme) 0.12f else 0.16f)
				baseFg = ColorUtil.bestForeground(accent)
				hoverFg = baseFg
				baseBorderCol = ColorUtil.mix(accent, if (t.lightTheme) 0xFF0F172A.toInt() else 0xFFFFFFFF.toInt(), if (t.lightTheme) 0.16f else 0.18f)
				hoverBorderCol = baseBorderCol
			}
			Variant.TINTED -> {
				baseBg = ColorUtil.withAlpha(accent, if (t.lightTheme) 26 else 40)
				hoverBg = ColorUtil.withAlpha(accent, if (t.lightTheme) 42 else 62)
				// Refactoring UI: 彩色柔和底配高对比同色相文字，省去杂乱外框线噪音
				baseFg = if (t.lightTheme) ColorUtil.mix(accent, 0xFF0F172A.toInt(), 0.20f) else ColorUtil.mix(accent, 0xFFFFFFFF.toInt(), 0.35f)
				hoverFg = baseFg
				baseBorderCol = ColorUtil.withAlpha(accent, if (t.lightTheme) 16 else 24)
				hoverBorderCol = ColorUtil.withAlpha(accent, if (t.lightTheme) 48 else 64)
			}
			Variant.PLAIN -> {
				baseBg = t.controlSurface
				hoverBg = if (hoverDanger) t.danger else t.controlSurfaceHover
				baseFg = if (text.isEmpty()) t.textSecondary else t.textPrimary
				hoverFg = if (hoverDanger) 0xFFFFFFFF.toInt() else t.textPrimary
				baseBorderCol = t.borderStrong
				hoverBorderCol = if (hoverDanger) ColorUtil.mix(t.danger, 0xFF0F172A.toInt(), 0.14f) else t.borderStrong
			}
			Variant.DESTRUCTIVE -> {
				baseBg = ColorUtil.withAlpha(t.danger, if (t.lightTheme) 22 else 36)
				hoverBg = ColorUtil.withAlpha(t.danger, if (t.lightTheme) 38 else 58)
				baseFg = if (t.lightTheme) ColorUtil.mix(t.danger, 0xFF0F172A.toInt(), 0.18f) else ColorUtil.mix(t.danger, 0xFFFFFFFF.toInt(), 0.28f)
				hoverFg = baseFg
				baseBorderCol = ColorUtil.withAlpha(t.danger, if (t.lightTheme) 18 else 26)
				hoverBorderCol = ColorUtil.withAlpha(t.danger, if (t.lightTheme) 52 else 68)
			}
		}

		val hp = hoverAnim.value.coerceIn(0f, 1f)
		val bg = ColorUtil.mix(baseBg, hoverBg, if (hoverDanger) hp * 0.94f else hp * 0.90f)
		val fg = ColorUtil.mix(baseFg, hoverFg, hp)
		val borderCol = ColorUtil.mix(baseBorderCol, hoverBorderCol, hp)
		val dimAlpha = (if (enabled) 1f else UiTokens.DISABLED_ALPHA) * alphaMultiplier.coerceIn(0f, 1f)
		val press = pressAnim.value
		val scale = 1f - press * 0.024f

		val box = UiTokens.snapRectToPixels(bounds.x, bounds.y, bounds.width, h)
		val cx = box.centerX
		val cy = box.centerY
		val scaled = kotlin.math.abs(scale - 1f) > 0.001f

		r.pushPose()
		if (scaled) {
			r.translate(cx, cy)
			r.scale(scale, scale)
			r.translate(-cx, -cy)
		}

		val isElevated = variant == Variant.PLAIN || variant == Variant.FILLED
		UiTokens.drawControlSurface(
			r = r,
			x = box.x,
			y = box.y,
			w = box.width,
			h = box.height,
			radius = radius,
			fillArgb = ColorUtil.multiplyAlpha(bg, dimAlpha),
			borderArgb = ColorUtil.multiplyAlpha(borderCol, dimAlpha),
			thickness = if (isElevated) UiTokens.BORDER_LIT_RIM else UiTokens.BORDER_HAIRLINE,
			litBorder = isElevated,
			elevated = isElevated,
			theme = t,
			shadowAlphaMul = dimAlpha * (1f - press * 0.5f),
			snapPixels = false,
		)

		UiTokens.drawFocusRing(r, box.x, box.y, box.width, box.height, radius, focusAnim.value, t)

		val ic = leadingIcon
		val finalFg = ColorUtil.multiplyAlpha(fg, dimAlpha)
		val textStyle = TextStyle.BODY
		val lineH = r.styledLineHeight(textStyle)
		val ty = box.y + (box.height - lineH) * 0.5f
		if (text.isEmpty() && ic != null) {
			r.drawIcon(ic, box.centerX, box.centerY, UiTokens.ICON_SM, finalFg)
		} else if (ic != null) {
			val iconSz = UiTokens.ICON_SM
			val gap = 4.5f
			val maxLabelW = (box.width - iconSz - gap - 13f).coerceAtLeast(12f)
			val label = ctx.ellipsize(text, maxLabelW)
			val labelW = r.styledTextWidth(label, textStyle)
			val totalW = iconSz + gap + labelW
			val startX = box.centerX - totalW * 0.5f
			r.drawIcon(ic, startX + iconSz * 0.5f, box.centerY, iconSz, finalFg)
			r.drawStyledText(label, startX + iconSz + gap, ty, textStyle, finalFg)
		} else if (text.isNotEmpty()) {
			val label = ctx.ellipsize(text, (box.width - 12f).coerceAtLeast(16f))
			r.drawCenteredStyledText(label, box.centerX, ty, textStyle, finalFg)
		}
		r.popPose()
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
			onClick?.invoke()
		}
		return true
	}

	override fun keyPressed(ctx: UiContext, event: KeyEvent): Boolean {
		if (!ctx.isFocused(this) || !enabled) return false
		if (event.isConfirmation) {
			pressAnim.snap(1f)
			onClick?.invoke()
			return true
		}
		return false
	}

	companion object {
		fun estimateBodyWidth(text: String): Float = estimateStringWidth(text, cjkUnit = 8.4f, asciiUnit = 5.1f)
		fun estimateCaptionWidth(text: String): Float = estimateStringWidth(text, cjkUnit = 7.3f, asciiUnit = 4.4f)

		private fun estimateStringWidth(text: String, cjkUnit: Float, asciiUnit: Float): Float {
			var w = 0f
			for (ch in text) {
				w += when {
					ch == ' ' -> asciiUnit * 0.55f
					ch.code > 0x2E80 -> cjkUnit
					else -> asciiUnit
				}
			}
			return w
		}
	}
}
