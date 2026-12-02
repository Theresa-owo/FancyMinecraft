package net.theresa.fancymc.components

import net.minecraft.client.input.KeyEvent
import net.theresa.fancymc.animation.AnimatedFloat
import net.theresa.fancymc.core.OverlayManager
import net.theresa.fancymc.core.Rect
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiInput
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.render.ColorUtil
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.theme.UiTokens

/**
 * 桌面级确认对话框（统一消费 [UiTokens.DIALOG_PAD]、[UiTheme.popoverBg] 与 [FancyButton] 同源按钮表面）。
 */
class FancyAlertDialog(
	val title: String,
	val message: String,
	val confirmText: String = I18n.tr("fancyminecraft.common.confirm"),
	val cancelText: String? = I18n.tr("fancyminecraft.common.cancel"),
	val destructive: Boolean = false,
	val onConfirm: (() -> Unit)? = null,
	val onCancel: (() -> Unit)? = null,
) {
	fun show(ctx: UiContext, owner: Any = this) {
		ctx.overlays.showPopup(
			owner,
			object : OverlayManager.OverlayPopup {
				private val cardW = 216f
				private val pad = UiTokens.DIALOG_PAD
				private val btnH = UiTokens.CONTROL_H
				private val cancelHoverAnim = AnimatedFloat(0f, UiTokens.HOVER_SPEED)
				private val confirmHoverAnim = AnimatedFloat(0f, UiTokens.HOVER_SPEED)

				private fun wrapMessage(text: String, maxW: Float): List<String> {
					if (text.isEmpty()) return emptyList()
					val out = ArrayList<String>()
					val cur = StringBuilder()
					for (ch in text) {
						if (ch == '\n') {
							out.add(cur.toString())
							cur.setLength(0)
							continue
						}
						val next = cur.toString() + ch
						if (FancyButton.estimateCaptionWidth(next) > maxW && cur.isNotEmpty()) {
							out.add(cur.toString())
							cur.setLength(0)
						}
						cur.append(ch)
					}
					if (cur.isNotEmpty()) out.add(cur.toString())
					return out
				}

				private fun computeRect(screenW: Int, screenH: Int): Rect {
					val msgLines = wrapMessage(message, cardW - pad * 2f)
					val totalH = pad + 14f + 5f + msgLines.size * UiTokens.SECTION_FOOTER_LINE_H + 12f + btnH + pad
					return Rect((screenW - cardW) * 0.5f, (screenH - totalH) * 0.5f, cardW, totalH)
				}

				private fun buttonRects(rect: Rect): Pair<Rect?, Rect> {
					val by = rect.bottom - btnH - pad
					val fullW = rect.width - pad * 2f
					if (cancelText == null) {
						return null to Rect(rect.x + pad, by, fullW, btnH)
					}
					val gap = UiTokens.CONTROL_GAP
					val bw = (fullW - gap) * 0.5f
					return Rect(rect.x + pad, by, bw, btnH) to Rect(rect.x + pad + bw + gap, by, bw, btnH)
				}

				override fun bounds(): Rect = computeRect(ctx.screenWidth, ctx.screenHeight)
				override fun dimBackdrop(): Boolean = true
				override fun dismissOnOutsideClick(): Boolean = cancelText != null

				override fun render(ctx: UiContext, openProgress: Float) {
					val r = ctx.renderer
					val t = ctx.theme
					val p = openProgress.coerceIn(0f, 1.06f)
					val alpha = p.coerceIn(0f, 1f)
					val scale = 0.92f + 0.08f * p
					val rect = computeRect(ctx.screenWidth, ctx.screenHeight)
					val dialogRad = t.windowRadius

					r.pushPose()
					if (kotlin.math.abs(scale - 1f) > 0.001f) {
						r.translate(rect.centerX, rect.centerY)
						r.scale(scale, scale)
						r.translate(-rect.centerX, -rect.centerY)
					}

					UiTokens.drawFrostedPanel(
						r = r,
						x = rect.x,
						y = rect.y,
						w = rect.width,
						h = rect.height,
						radius = dialogRad,
						theme = t,
						alphaMul = alpha,
						density = 1f,
						elevation = UiTokens.ELEVATION_MODAL,
						shadowAlphaMul = 0.96f,
						borderAlphaMul = 0.84f,
						snapPixels = kotlin.math.abs(scale - 1f) <= 0.001f,
					)

					var ty = rect.y + pad
					r.drawCenteredStyledText(title, rect.centerX, ty, TextStyle.HEADLINE, ColorUtil.multiplyAlpha(t.textPrimary, alpha))
					ty += 19f

					val lines = wrapMessage(message, rect.width - pad * 2f)
					for (line in lines) {
						r.drawCenteredStyledText(line, rect.centerX, ty, TextStyle.CAPTION, ColorUtil.multiplyAlpha(t.textSecondary, alpha))
						ty += UiTokens.SECTION_FOOTER_LINE_H
					}

					val (cancelRect, confirmRect) = buttonRects(rect)
					val btnLineH = r.styledLineHeight(TextStyle.BODY)
					val btnRad = t.controlRadius
					cancelRect?.let { cr ->
						cancelHoverAnim.setTarget(if (cr.contains(ctx.mouseX, ctx.mouseY)) 1f else 0f)
						val ch = cancelHoverAnim.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)
						val cBg = ColorUtil.mix(t.controlSurface, t.controlSurfaceHover, ch)
						UiTokens.drawControlSurface(
							r = r,
							x = cr.x,
							y = cr.y,
							w = cr.width,
							h = cr.height,
							radius = btnRad,
							fillArgb = ColorUtil.multiplyAlpha(cBg, alpha),
							borderArgb = ColorUtil.multiplyAlpha(t.borderStrong, alpha),
							thickness = UiTokens.BORDER_LIT_RIM,
							litBorder = true,
							elevated = true,
							theme = t,
							shadowAlphaMul = alpha,
							snapPixels = false,
						)
						r.drawCenteredStyledText(
							cancelText ?: "",
							cr.centerX,
							cr.y + (cr.height - btnLineH) * 0.5f,
							TextStyle.BODY,
							ColorUtil.multiplyAlpha(t.textPrimary, alpha),
						)
					}

					confirmHoverAnim.setTarget(if (confirmRect.contains(ctx.mouseX, ctx.mouseY)) 1f else 0f)
					val fh = confirmHoverAnim.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)
					val accentBase = if (destructive) t.danger else t.accent
					val confirmBg = ColorUtil.mix(accentBase, ColorUtil.mix(accentBase, 0xFFFFFFFF.toInt(), if (t.lightTheme) 0.12f else 0.16f), fh)
					val confirmBorder = ColorUtil.mix(accentBase, if (t.lightTheme) 0xFF0F172A.toInt() else 0xFFFFFFFF.toInt(), if (t.lightTheme) 0.16f else 0.18f)
					UiTokens.drawControlSurface(
						r = r,
						x = confirmRect.x,
						y = confirmRect.y,
						w = confirmRect.width,
						h = confirmRect.height,
						radius = btnRad,
						fillArgb = ColorUtil.multiplyAlpha(confirmBg, alpha),
						borderArgb = ColorUtil.multiplyAlpha(confirmBorder, alpha),
						thickness = UiTokens.BORDER_LIT_RIM,
						litBorder = true,
						elevated = true,
						theme = t,
						shadowAlphaMul = alpha,
						snapPixels = false,
					)
					r.drawCenteredStyledText(
						confirmText,
						confirmRect.centerX,
						confirmRect.y + (confirmRect.height - btnLineH) * 0.5f,
						TextStyle.BODY,
						ColorUtil.multiplyAlpha(ColorUtil.bestForeground(accentBase), alpha),
					)

					r.popPose()
				}

				override fun mouseClicked(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
					if (!UiInput.isLeftButton(button)) return false
					val rect = computeRect(ctx.screenWidth, ctx.screenHeight)
					val (cancelRect, confirmRect) = buttonRects(rect)
					if (cancelRect != null && cancelRect.contains(mouseX, mouseY)) {
						ctx.overlays.dismissPopup()
						onCancel?.invoke()
						return true
					}
					if (confirmRect.contains(mouseX, mouseY)) {
						ctx.overlays.dismissPopup()
						onConfirm?.invoke()
						return true
					}
					return true
				}

				override fun keyPressed(ctx: UiContext, event: KeyEvent): Boolean {
					if (event.isEscape) {
						ctx.overlays.dismissPopup()
						onCancel?.invoke()
						return true
					}
					if (event.isConfirmation) {
						ctx.overlays.dismissPopup()
						onConfirm?.invoke()
						return true
					}
					return false
				}
			},
		)
	}
}
