package net.theresa.fancymc.components

import net.theresa.fancymc.core.OverlayManager
import net.theresa.fancymc.core.Rect
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiInput
import net.theresa.fancymc.core.UiNode
import net.theresa.fancymc.render.ColorUtil
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.theme.UiTokens
import java.util.Locale

/**
 * 桌面级标准色井（`28×20px` 与全站 `CONTROL_H` 等高 + 十六进制读数）与局部毛玻璃同心 HSV 调色浮窗。
 */
class FancyColorPicker(
	var label: String = "",
	color: Int = 0xFF2563EB.toInt(),
	var swatches: List<Int> = listOf(
		0xFF2563EB.toInt(),
		0xFF10B981.toInt(),
		0xFFF59E0B.toInt(),
		0xFFEF4444.toInt(),
		0xFF8B5CF6.toInt(),
		0xFFEC4899.toInt(),
		0xFF6366F1.toInt(),
		0xFF06B6D4.toInt(),
	),
	var onChanged: ((Int) -> Unit)? = null,
) : UiNode() {
	var color: Int = color or 0xFF000000.toInt()
		set(value) {
			val opaque = value or 0xFF000000.toInt()
			field = opaque
			val hsv = FloatArray(3)
			java.awt.Color.RGBtoHSB((opaque ushr 16) and 0xFF, (opaque ushr 8) and 0xFF, opaque and 0xFF, hsv)
			hue = hsv[0]
			sat = hsv[1]
			bright = hsv[2]
		}

	private var hue = 0.58f
	private var sat = 1f
	private var bright = 1f

	init {
		preferredHeight = UiTokens.CONTROL_H
		this.color = color
	}

	override fun matchesFilter(queryLower: String): Boolean =
		super.matchesFilter(queryLower) || label.lowercase().contains(queryLower)

	override fun measureHeight(availableWidth: Float): Float = preferredHeight

	override fun onRender(ctx: UiContext) {
		val r = ctx.renderer
		val t = ctx.theme
		val isOpen = ctx.overlays.isOwnerOpen(this)
		val dimAlpha = if (enabled) 1f else UiTokens.DISABLED_ALPHA

		val wellW = UiTokens.COLOR_WELL_W
		val wellH = UiTokens.COLOR_WELL_H.coerceAtMost(bounds.height)
		val wellBox = UiTokens.snapRectToPixels(bounds.right - wellW, bounds.y + (bounds.height - wellH) * 0.5f, wellW, wellH)

		val hexStr = String.format(Locale.ROOT, "#%06X", color and 0xFFFFFF)
		val hexW = r.styledTextWidth(hexStr, TextStyle.BODY)
		val hexX = wellBox.x - UiTokens.CONTROL_GAP - hexW
		val textY = bounds.y + (bounds.height - r.styledLineHeight(TextStyle.BODY)) * 0.5f

		if (label.isNotEmpty()) {
			val maxLabelW = (hexX - bounds.x - UiTokens.LABEL_CONTROL_GAP).coerceAtLeast(24f)
			r.drawStyledText(ctx.ellipsize(label, maxLabelW), bounds.x, textY, TextStyle.BODY, ColorUtil.multiplyAlpha(t.textPrimary, dimAlpha))
		}

		r.drawStyledText(
			hexStr,
			hexX,
			textY,
			TextStyle.BODY,
			ColorUtil.multiplyAlpha(t.textSecondary, dimAlpha),
		)

		val rawBorder = ColorUtil.mix(
			ColorUtil.mix(color, if (t.lightTheme) 0xFF0F172A.toInt() else 0xFFFFFFFF.toInt(), 0.20f),
			t.accent,
			if (isOpen) 1f else hoverAnim.value * 0.65f,
		)
		UiTokens.drawControlSurface(
			r = r,
			x = wellBox.x,
			y = wellBox.y,
			w = wellBox.width,
			h = wellBox.height,
			radius = t.controlRadius,
			fillArgb = ColorUtil.multiplyAlpha(color, dimAlpha),
			borderArgb = ColorUtil.multiplyAlpha(rawBorder, dimAlpha),
			thickness = if (isOpen) 0.95f else UiTokens.BORDER_LIT_RIM,
			litBorder = true,
			elevated = true,
			theme = t,
			shadowAlphaMul = dimAlpha,
			snapPixels = false,
		)
		UiTokens.drawFocusRing(r, wellBox.x, wellBox.y, wellBox.width, wellBox.height, t.controlRadius, focusAnim.value, t)
	}

	private fun openPicker(ctx: UiContext) {
		if (ctx.overlays.isOwnerOpen(this)) {
			ctx.overlays.dismissPopup()
			return
		}
		val popW = 172f
		val popH = 136f
		val pad = 4.5f
		val px = (bounds.right - popW).coerceIn(10f, (ctx.screenWidth - popW - 10f).coerceAtLeast(10f))
		val py = if (bounds.bottom + 4f + popH <= ctx.screenHeight - 10f) bounds.bottom + 4f else (bounds.y - popH - 4f).coerceAtLeast(10f)
		val popRect = Rect(px, py, popW, popH)

		ctx.overlays.showPopup(
			this,
			object : OverlayManager.OverlayPopup {
				private var dragTarget = 0

				override fun bounds(): Rect = popRect

				private fun svRect() = Rect(popRect.x + pad, popRect.y + pad, popRect.width - pad * 2f, 74f)
				private fun hueRect() = Rect(popRect.x + pad, popRect.y + 85f, popRect.width - pad * 2f, 9f)

				private fun applyHsv(newH: Float, newS: Float, newB: Float) {
					hue = newH.coerceIn(0f, 1f)
					sat = newS.coerceIn(0f, 1f)
					bright = newB.coerceIn(0f, 1f)
					val rgb = java.awt.Color.HSBtoRGB(hue, sat, bright) or 0xFF000000.toInt()
					color = rgb
					onChanged?.invoke(rgb)
				}

				override fun render(ctx: UiContext, openProgress: Float) {
					val r = ctx.renderer
					val t = ctx.theme
					val p = openProgress.coerceIn(0f, 1.06f)
					val alpha = p.coerceIn(0f, 1f)
					val scale = 0.94f + 0.06f * p

					r.pushPose()
					if (kotlin.math.abs(scale - 1f) > 0.001f) {
						r.translate(popRect.centerX, popRect.y)
						r.scale(scale, scale)
						r.translate(-popRect.centerX, -popRect.y)
					}

					val popRad = t.cardRadius
					UiTokens.drawFrostedPanel(
						r = r,
						x = popRect.x,
						y = popRect.y,
						w = popRect.width,
						h = popRect.height,
						radius = popRad,
						theme = t,
						alphaMul = alpha,
						density = 1f,
						elevation = UiTokens.ELEVATION_MODAL,
						shadowAlphaMul = 0.92f,
						borderAlphaMul = 0.84f,
						snapPixels = kotlin.math.abs(scale - 1f) <= 0.001f,
					)

					val sv = svRect()
					val pureHue = java.awt.Color.HSBtoRGB(hue, 1f, 1f) or 0xFF000000.toInt()
					r.drawGradientRect(
						sv.x, sv.y, sv.width, sv.height,
						ColorUtil.multiplyAlpha(0xFFFFFFFF.toInt(), alpha),
						ColorUtil.multiplyAlpha(pureHue, alpha),
						ColorUtil.multiplyAlpha(pureHue, alpha),
						ColorUtil.multiplyAlpha(0xFFFFFFFF.toInt(), alpha),
					)
					r.drawGradientRect(
						sv.x, sv.y, sv.width, sv.height,
						0x00000000, 0x00000000,
						ColorUtil.withAlpha(0xFF000000.toInt(), (255 * alpha).toInt()),
						ColorUtil.withAlpha(0xFF000000.toInt(), (255 * alpha).toInt()),
					)
					// 渐变面板使用贴合边框（避免直角渐变四尖穿出大圆角描边）
					r.drawRoundedBorder(sv.x, sv.y, sv.width, sv.height, 1.0f, UiTokens.BORDER_HAIRLINE, ColorUtil.multiplyAlpha(t.borderStrong, alpha * 0.70f))

					val kx = sv.x + sat * sv.width
					val ky = sv.y + (1f - bright) * sv.height
					UiTokens.drawControlShadow(r, kx - 4.4f, ky - 4.4f, 8.8f, 8.8f, 4.4f, t, alpha)
					r.drawCircle(kx, ky, 4.4f, ColorUtil.multiplyAlpha(0xFFFFFFFF.toInt(), alpha))
					r.drawCircle(kx, ky, 3.0f, ColorUtil.multiplyAlpha(color, alpha))

					val hr = hueRect()
					val hueStops = intArrayOf(
						0xFFFF0000.toInt(), 0xFFFFFF00.toInt(), 0xFF00FF00.toInt(),
						0xFF00FFFF.toInt(), 0xFF0000FF.toInt(), 0xFFFF00FF.toInt(), 0xFFFF0000.toInt(),
					)
					val segW = hr.width / 6f
					for (i in 0 until 6) {
						val c0 = ColorUtil.multiplyAlpha(hueStops[i], alpha)
						val c1 = ColorUtil.multiplyAlpha(hueStops[i + 1], alpha)
						r.drawGradientRect(hr.x + i * segW, hr.y, segW, hr.height, c0, c1, c1, c0)
					}
					r.drawRoundedBorder(hr.x, hr.y, hr.width, hr.height, 1.0f, UiTokens.BORDER_HAIRLINE, ColorUtil.multiplyAlpha(t.borderStrong, alpha * 0.65f))
					val hx = hr.x + hue * hr.width
					UiTokens.drawControlShadow(r, hx - 4.5f, hr.centerY - 4.5f, 9.0f, 9.0f, 4.5f, t, alpha)
					r.drawCircle(hx, hr.centerY, 4.5f, ColorUtil.multiplyAlpha(0xFFFFFFFF.toInt(), alpha))
					r.drawCircle(hx, hr.centerY, 3.1f, ColorUtil.multiplyAlpha(pureHue, alpha))

					val swY = popRect.bottom - 16f
					val swR = 5.4f
					val gap = ((popRect.width - pad * 2f) - swatches.size * swR * 2f) / (swatches.size - 1).coerceAtLeast(1)
					for ((i, swCol) in swatches.withIndex()) {
						val sx = popRect.x + pad + swR + i * (swR * 2f + gap)
						r.drawCircle(sx, swY, swR, ColorUtil.multiplyAlpha(swCol, alpha))
						if ((swCol and 0xFFFFFF) == (color and 0xFFFFFF)) {
							r.drawRing(sx, swY, swR + 1.6f, ColorUtil.multiplyAlpha(t.accent, alpha))
						}
					}

					r.popPose()
				}

				override fun mouseClicked(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
					if (!UiInput.isLeftButton(button)) return false
					val sv = svRect()
					val hr = hueRect()
					if (sv.contains(mouseX, mouseY)) {
						dragTarget = 1
						applyHsv(hue, (mouseX.toFloat() - sv.x) / sv.width, 1f - (mouseY.toFloat() - sv.y) / sv.height)
						return true
					}
					if (hr.contains(mouseX, mouseY)) {
						dragTarget = 2
						applyHsv((mouseX.toFloat() - hr.x) / hr.width, sat, bright)
						return true
					}
					val swY = popRect.bottom - 16f
					val swR = 5.4f
					val gap = ((popRect.width - pad * 2f) - swatches.size * swR * 2f) / (swatches.size - 1).coerceAtLeast(1)
					for ((i, swCol) in swatches.withIndex()) {
						val sx = popRect.x + pad + swR + i * (swR * 2f + gap)
						val dx = mouseX.toFloat() - sx
						val dy = mouseY.toFloat() - swY
						if (dx * dx + dy * dy <= (swR + 3f) * (swR + 3f)) {
							color = swCol
							onChanged?.invoke(color)
							return true
						}
					}
					return true
				}

				override fun mouseDragged(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int, dx: Double, dy: Double): Boolean {
					if (dragTarget == 1) {
						val sv = svRect()
						applyHsv(hue, (mouseX.toFloat() - sv.x) / sv.width, 1f - (mouseY.toFloat() - sv.y) / sv.height)
						return true
					}
					if (dragTarget == 2) {
						val hr = hueRect()
						applyHsv((mouseX.toFloat() - hr.x) / hr.width, sat, bright)
						return true
					}
					return false
				}

				override fun mouseReleased(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
					dragTarget = 0
					return false
				}
			},
		)
	}

	override fun mouseClicked(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		if (!UiInput.isLeftButton(button) || !isInteractiveAt(ctx, mouseX, mouseY)) return false
		openPicker(ctx)
		return true
	}
}
