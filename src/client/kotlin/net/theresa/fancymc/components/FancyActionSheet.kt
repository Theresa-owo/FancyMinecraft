package net.theresa.fancymc.components

import net.minecraft.client.input.KeyEvent
import net.theresa.fancymc.animation.AnimatedFloat
import net.theresa.fancymc.animation.SpringFloat
import net.theresa.fancymc.core.OverlayManager
import net.theresa.fancymc.core.Rect
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiInput
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.render.ColorUtil
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.theme.UiTokens

/**
 * 桌面级悬浮操作面板：
 * - 外轮廓 `cardRadius (9px)` 与内部选项/取消按钮缩进 `POPOVER_PAD (3px)` + `controlRadius (6px)` 严格同心；
 * - 底部取消按钮共享 [UiTokens.drawControlSurface] 凸起表面与双层微投影。
 */
class FancyActionSheet(
	val title: String? = null,
	val message: String? = null,
	val actions: List<SheetAction>,
	val cancelText: String = I18n.tr("fancyminecraft.common.cancel"),
	val onCancel: (() -> Unit)? = null,
) {
	data class SheetAction(
		val title: String,
		val destructive: Boolean = false,
		val onClick: () -> Unit,
	)

	fun show(ctx: UiContext, owner: Any = this) {
		ctx.overlays.showPopup(
			owner,
			object : OverlayManager.OverlayPopup {
				private val sheetW = 204f
				private val rowH = 23f
				private val pad = UiTokens.POPOVER_PAD
				private val cancelH = UiTokens.CONTROL_H
				private val hoverIdxSpring = SpringFloat.snappy(0f)
				private val hoverAlphaSpring = SpringFloat.snappy(0f)
				private val cancelHoverAnim = AnimatedFloat(0f, UiTokens.HOVER_SPEED)

				private fun headerHeight(): Float {
					if (title == null && message == null) return 0f
					var h = 9f
					if (title != null) h += 13.5f
					if (message != null) h += 11.5f
					return h + 5f
				}

				private fun computeMainRect(screenW: Int, screenH: Int): Rect {
					val hh = headerHeight()
					val totalH = hh + pad + actions.size * rowH + 6f + cancelH + pad
					val sx = (screenW - sheetW) * 0.5f
					val sy = (screenH - totalH) * 0.5f
					return Rect(sx, sy, sheetW, totalH)
				}

				private fun computeCancelRect(main: Rect): Rect =
					Rect(main.x + pad, main.bottom - cancelH - pad, main.width - pad * 2f, cancelH)

				override fun bounds(): Rect = computeMainRect(ctx.screenWidth, ctx.screenHeight)
				override fun dimBackdrop(): Boolean = true

				override fun render(ctx: UiContext, openProgress: Float) {
					val r = ctx.renderer
					val t = ctx.theme
					val p = openProgress.coerceIn(0f, 1.06f)
					val alpha = p.coerceIn(0f, 1f)
					val scale = 0.93f + 0.07f * p

					val main = computeMainRect(ctx.screenWidth, ctx.screenHeight)
					val cancel = computeCancelRect(main)
					val sheetRad = t.cardRadius

					r.pushPose()
					if (kotlin.math.abs(scale - 1f) > 0.001f) {
						r.translate(main.centerX, main.centerY)
						r.scale(scale, scale)
						r.translate(-main.centerX, -main.centerY)
					}

					UiTokens.drawFrostedPanel(
						r = r,
						x = main.x,
						y = main.y,
						w = main.width,
						h = main.height,
						radius = sheetRad,
						theme = t,
						alphaMul = alpha,
						density = 1f,
						elevation = UiTokens.ELEVATION_MODAL,
						shadowAlphaMul = 0.90f,
						borderAlphaMul = 0.84f,
						snapPixels = kotlin.math.abs(scale - 1f) <= 0.001f,
					)

					val hh = headerHeight()
					if (hh > 0f) {
						var ty = main.y + 8.5f
						title?.let {
							r.drawCenteredStyledText(it, main.centerX, ty, TextStyle.SECTION_TITLE, ColorUtil.multiplyAlpha(t.textPrimary, alpha))
							ty += 13.5f
						}
						message?.let {
							r.drawCenteredStyledText(it, main.centerX, ty, TextStyle.CAPTION, ColorUtil.multiplyAlpha(t.textSecondary, alpha))
						}
						r.drawHairline(main.x + pad * 2f, main.y + hh, main.width - pad * 4f, 1f, ColorUtil.multiplyAlpha(t.separator, alpha * 0.72f))
					}

					var hoveredIdx = -1
					for (i in actions.indices) {
						val rRect = Rect(main.x + pad, main.y + hh + pad + i * rowH, main.width - pad * 2f, rowH)
						if (rRect.contains(ctx.mouseX, ctx.mouseY)) {
							hoveredIdx = i
							break
						}
					}
					if (hoveredIdx >= 0) {
						if (hoverAlphaSpring.current < 0.05f) {
							hoverIdxSpring.snap(hoveredIdx.toFloat())
						} else {
							hoverIdxSpring.setTarget(hoveredIdx.toFloat())
						}
						hoverAlphaSpring.setTarget(1f)
					} else {
						hoverAlphaSpring.setTarget(0f)
					}
					val smoothIdx = hoverIdxSpring.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, (actions.size - 1).coerceAtLeast(0).toFloat())
					val hoverAlpha = hoverAlphaSpring.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)
					if (hoverAlpha > 0.03f && actions.isNotEmpty()) {
						val isDest = hoveredIdx >= 0 && actions[hoveredIdx].destructive
						val hlX = main.x + pad
						val hlY = main.y + hh + pad + smoothIdx * rowH
						val hlW = main.width - pad * 2f
						// 极克制中性微光悬停滑块（危险项使用极柔红晕，杜绝高饱和整行红框）
						val softFill = if (isDest) {
							ColorUtil.withAlpha(t.danger, if (t.lightTheme) 24 else 38)
						} else if (t.lightTheme) {
							ColorUtil.withAlpha(0xFF0F172A.toInt(), 15)
						} else {
							ColorUtil.withAlpha(0xFFFFFFFF.toInt(), 21)
						}
						r.drawSquircleRect(
							hlX,
							hlY,
							hlW,
							rowH,
							t.controlRadius,
							ColorUtil.multiplyAlpha(softFill, alpha * hoverAlpha),
						)
					}

					val itemLineH = r.styledLineHeight(TextStyle.BODY)
					for ((i, act) in actions.withIndex()) {
						val rRect = Rect(main.x + pad, main.y + hh + pad + i * rowH, main.width - pad * 2f, rowH)
						val hover = i == hoveredIdx
						// 悬停严禁切换字重/字号，彻底杜绝文本居中偏移与抖动
						val fg = when {
							act.destructive -> t.danger
							hover -> t.textPrimary
							else -> ColorUtil.mix(t.textSecondary, t.textPrimary, 0.85f)
						}
						r.drawCenteredStyledText(
							act.title,
							rRect.centerX,
							rRect.y + (rowH - itemLineH) * 0.5f,
							TextStyle.BODY,
							ColorUtil.multiplyAlpha(fg, alpha),
						)
					}

					cancelHoverAnim.setTarget(if (cancel.contains(ctx.mouseX, ctx.mouseY)) 1f else 0f)
					val ch = cancelHoverAnim.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)
					val cancelBg = ColorUtil.mix(t.controlSurface, t.controlSurfaceHover, ch)
					// 外框 cardRadius(9f) - POPOVER_PAD(3f) = controlRadius(6f) 严格数学同心
					UiTokens.drawControlSurface(
						r = r,
						x = cancel.x,
						y = cancel.y,
						w = cancel.width,
						h = cancel.height,
						radius = t.controlRadius,
						fillArgb = ColorUtil.multiplyAlpha(cancelBg, alpha),
						borderArgb = ColorUtil.multiplyAlpha(t.borderStrong, alpha),
						thickness = UiTokens.BORDER_LIT_RIM,
						litBorder = true,
						elevated = true,
						theme = t,
						shadowAlphaMul = alpha,
						snapPixels = false,
					)
					r.drawCenteredStyledText(
						cancelText,
						cancel.centerX,
						cancel.y + (cancel.height - itemLineH) * 0.5f,
						TextStyle.BODY,
						ColorUtil.multiplyAlpha(t.textPrimary, alpha),
					)

					r.popPose()
				}

				override fun mouseClicked(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
					if (!UiInput.isLeftButton(button)) return false
					val main = computeMainRect(ctx.screenWidth, ctx.screenHeight)
					val cancel = computeCancelRect(main)
					if (cancel.contains(mouseX, mouseY)) {
						ctx.overlays.dismissPopup()
						onCancel?.invoke()
						return true
					}
					val hh = headerHeight()
					for ((i, act) in actions.withIndex()) {
						val rRect = Rect(main.x + pad, main.y + hh + pad + i * rowH, main.width - pad * 2f, rowH)
						if (rRect.contains(mouseX, mouseY)) {
							ctx.overlays.dismissPopup()
							act.onClick()
							return true
						}
					}
					return true
				}

				override fun keyPressed(ctx: UiContext, event: KeyEvent): Boolean {
					if (event.isEscape) {
						ctx.overlays.dismissPopup()
						onCancel?.invoke()
						return true
					}
					return false
				}
			},
		)
	}
}
