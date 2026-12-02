package net.theresa.fancymc.components

import net.minecraft.client.input.KeyEvent
import net.theresa.fancymc.animation.AnimatedFloat
import net.theresa.fancymc.animation.SpringFloat
import net.theresa.fancymc.core.OverlayManager
import net.theresa.fancymc.core.Rect
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiInput
import net.theresa.fancymc.core.UiNode
import net.theresa.fancymc.render.ColorUtil
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.render.UiIcon
import net.theresa.fancymc.render.UiIcons
import net.theresa.fancymc.theme.UiTokens

/**
 * 桌面级精巧弹出菜单控件（统一 [BODY] 正文、共享右栏列宽、平滑阻尼悬停过渡 + [UiTheme.popoverBg] 统一毛玻璃菜单）。
 */
class FancyDropdown(
	var label: String = "",
	var options: List<String> = emptyList(),
	selectedIndex: Int = 0,
	var onChanged: ((Int, String) -> Unit)? = null,
) : UiNode() {
	var selectedIndex: Int = if (options.isEmpty()) 0 else selectedIndex.coerceIn(0, options.lastIndex)
		set(value) {
			field = if (options.isEmpty()) 0 else value.coerceIn(0, options.lastIndex)
		}

	private val triggerHoverAnim = AnimatedFloat(0f, UiTokens.HOVER_SPEED)

	init {
		preferredHeight = UiTokens.CONTROL_H
	}

	override fun matchesFilter(queryLower: String): Boolean =
		super.matchesFilter(queryLower) ||
			label.lowercase().contains(queryLower) ||
			options.any { it.lowercase().contains(queryLower) }

	override fun measureHeight(availableWidth: Float): Float = preferredHeight

	private fun computeTriggerRect(): Rect {
		val h = UiTokens.CONTROL_H.coerceAtMost(bounds.height.coerceAtLeast(18f))
		val y = bounds.y + (bounds.height - h) * 0.5f
		if (label.isEmpty()) return Rect(bounds.x, y, bounds.width, h)
		// 与输入框、滑块共用同一右栏列宽规范，保持表单整体纵向齐平
		val w = UiTokens.formRightColWidth(bounds.width)
		return Rect(bounds.right - w, y, w, h)
	}

	override fun onRender(ctx: UiContext) {
		val r = ctx.renderer
		val t = ctx.theme
		val isOpen = ctx.overlays.isOwnerOpen(this)
		val dimAlpha = if (enabled) 1f else UiTokens.DISABLED_ALPHA
		val trig = computeTriggerRect()
		val radius = t.controlRadius

		val bodyLineH = r.styledLineHeight(TextStyle.BODY)
		if (label.isNotEmpty()) {
			val maxLabelW = (trig.x - bounds.x - UiTokens.LABEL_CONTROL_GAP).coerceAtLeast(24f)
			val ly = bounds.y + (bounds.height - bodyLineH) * 0.5f
			r.drawStyledText(ctx.ellipsize(label, maxLabelW), bounds.x, ly, TextStyle.BODY, ColorUtil.multiplyAlpha(t.textPrimary, dimAlpha))
		}

		val overTrig = enabled && ctx.pointerAllowed && trig.contains(ctx.mouseX, ctx.mouseY)
		triggerHoverAnim.setTarget(if (isOpen || overTrig) 1f else 0f)
		val hoverP = triggerHoverAnim.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)
		val bg = ColorUtil.mix(t.controlSurface, t.controlSurfaceHover, hoverP * 0.9f)
		val box = UiTokens.snapRectToPixels(trig.x, trig.y, trig.width, trig.height)

		UiTokens.drawControlSurface(
			r = r,
			x = box.x,
			y = box.y,
			w = box.width,
			h = box.height,
			radius = radius,
			fillArgb = ColorUtil.multiplyAlpha(bg, dimAlpha),
			borderArgb = ColorUtil.multiplyAlpha(if (isOpen) t.accent else t.borderStrong, dimAlpha),
			thickness = UiTokens.BORDER_LIT_RIM,
			litBorder = true,
			elevated = true,
			theme = t,
			shadowAlphaMul = dimAlpha,
			snapPixels = false,
		)
		UiTokens.drawFocusRing(r, box.x, box.y, box.width, box.height, radius, focusAnim.value, t)

		val selectedText = options.getOrNull(selectedIndex) ?: ""
		val lineY = box.y + (box.height - bodyLineH) * 0.5f
		val chevronReserve = 20f
		val shown = ctx.ellipsize(selectedText, (box.width - chevronReserve - 8.5f).coerceAtLeast(16f))
		r.drawStyledText(shown, box.x + 8.5f, lineY, TextStyle.BODY, ColorUtil.multiplyAlpha(t.textPrimary, dimAlpha))

		// 克制干净的单色右端双箭头图标（悬停/展开平滑提亮，消除多余嵌套小方块噪音）
		val chevCol = if (isOpen) t.accent else ColorUtil.mix(t.textMuted, t.textPrimary, 0.35f + hoverP * 0.65f)
		r.drawIcon(
			UiIcon.CHEVRON_UP_DOWN,
			box.right - 9.5f,
			box.centerY,
			8.6f,
			ColorUtil.multiplyAlpha(chevCol, dimAlpha),
		)
	}

	private fun openPopup(ctx: UiContext) {
		if (options.isEmpty()) return
		if (ctx.overlays.isOwnerOpen(this)) {
			ctx.overlays.dismissPopup()
			return
		}

		val trig = computeTriggerRect()
		val rowH = 22f
		val pad = UiTokens.POPOVER_PAD
		var longestW = trig.width
		for (opt in options) {
			longestW = maxOf(longestW, FancyButton.estimateBodyWidth(opt) + 34f)
		}
		val w = longestW.coerceIn(trig.width, 232f)
		val h = options.size * rowH + pad * 2f
		val px = (trig.right.coerceAtMost(ctx.screenWidth - 10f) - w).coerceAtLeast(10f)
		val belowY = trig.bottom + 4f
		val py = if (belowY + h <= ctx.screenHeight - 10f) belowY else (trig.y - h - 4f).coerceAtLeast(10f)
		val menuRect = Rect(px, py, w, h)

		ctx.overlays.showPopup(
			this,
			object : OverlayManager.OverlayPopup {
				private val hoverIdxSpring = SpringFloat.snappy(selectedIndex.toFloat())
				private val hoverAlphaSpring = SpringFloat.snappy(0f)

				override fun bounds(): Rect = menuRect

				override fun render(ctx: UiContext, openProgress: Float) {
					val r = ctx.renderer
					val t = ctx.theme
					val p = openProgress.coerceIn(0f, 1.06f)
					val alpha = p.coerceIn(0f, 1f)
					val scale = 0.94f + 0.06f * p
					val menuRad = t.cardRadius

					r.pushPose()
					if (kotlin.math.abs(scale - 1f) > 0.001f) {
						r.translate(menuRect.centerX, menuRect.y)
						r.scale(scale, scale)
						r.translate(-menuRect.centerX, -menuRect.y)
					}

					UiTokens.drawFrostedPanel(
						r = r,
						x = menuRect.x,
						y = menuRect.y,
						w = menuRect.width,
						h = menuRect.height,
						radius = menuRad,
						theme = t,
						alphaMul = alpha,
						density = 1f,
						elevation = UiTokens.ELEVATION_MODAL,
						shadowAlphaMul = 0.90f,
						borderAlphaMul = 0.82f,
						snapPixels = kotlin.math.abs(scale - 1f) <= 0.001f,
					)

					var hoveredIdx = -1
					for (i in options.indices) {
						val itemRect = Rect(menuRect.x + pad, menuRect.y + pad + i * rowH, menuRect.width - pad * 2f, rowH)
						if (itemRect.contains(ctx.mouseX, ctx.mouseY)) {
							hoveredIdx = i
							break
						}
					}

					if (hoveredIdx >= 0) {
						hoverIdxSpring.setTarget(hoveredIdx.toFloat())
						hoverAlphaSpring.setTarget(1f)
					} else {
						hoverAlphaSpring.setTarget(0f)
					}
					val smoothIdx = hoverIdxSpring.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, (options.size - 1).coerceAtLeast(0).toFloat())
					val hoverAlpha = hoverAlphaSpring.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)
					if (hoverAlpha > 0.03f) {
						// 外菜单 cardRadius(9f) - POPOVER_PAD(3f) = controlRadius(6f) 精确数学同心
						r.drawSquircleRect(
							menuRect.x + pad,
							menuRect.y + pad + smoothIdx * rowH,
							menuRect.width - pad * 2f,
							rowH,
							t.controlRadius,
							ColorUtil.multiplyAlpha(t.accent, alpha * hoverAlpha),
						)
					}

					val lineH = r.styledLineHeight(TextStyle.BODY)
					for ((i, opt) in options.withIndex()) {
						val itemRect = Rect(menuRect.x + pad, menuRect.y + pad + i * rowH, menuRect.width - pad * 2f, rowH)
						val hover = i == hoveredIdx
						val sel = i == selectedIndex
						val fg = if (hover) ColorUtil.bestForeground(t.accent) else t.textPrimary
						if (sel) {
							UiIcons.drawCheckmark(r, itemRect.x + 9f, itemRect.centerY, 6.5f, ColorUtil.multiplyAlpha(if (hover) fg else t.accent, alpha))
						}
						r.drawStyledText(
							ctx.ellipsize(opt, itemRect.width - 24f),
							itemRect.x + 19f,
							itemRect.y + (rowH - lineH) * 0.5f,
							TextStyle.BODY,
							ColorUtil.multiplyAlpha(fg, alpha),
						)
					}

					r.popPose()
				}

				override fun mouseClicked(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
					if (!UiInput.isLeftButton(button)) return false
					for ((i, opt) in options.withIndex()) {
						val itemRect = Rect(menuRect.x + pad, menuRect.y + pad + i * rowH, menuRect.width - pad * 2f, rowH)
						if (itemRect.contains(mouseX, mouseY)) {
							if (i != selectedIndex) {
								selectedIndex = i
								onChanged?.invoke(i, opt)
							}
							ctx.overlays.dismissPopup()
							return true
						}
					}
					return true
				}

				override fun keyPressed(ctx: UiContext, event: KeyEvent): Boolean {
					if (event.isEscape) {
						ctx.overlays.dismissPopup()
						return true
					}
					return false
				}
			},
		)
	}

	override fun mouseClicked(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		if (!UiInput.isLeftButton(button) || !isInteractiveAt(ctx, mouseX, mouseY)) return false
		ctx.requestFocus(this)
		openPopup(ctx)
		return true
	}

	override fun keyPressed(ctx: UiContext, event: KeyEvent): Boolean {
		if (ctx.isFocused(this) && event.isConfirmation) {
			openPopup(ctx)
			return true
		}
		return false
	}
}
