package net.theresa.fancymc.components

import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.client.input.CharacterEvent
import net.minecraft.client.input.KeyEvent
import net.theresa.fancymc.animation.AnimatedFloat
import net.theresa.fancymc.animation.SpringFloat
import net.theresa.fancymc.core.OverlayManager
import net.theresa.fancymc.core.Rect
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiInput
import net.theresa.fancymc.core.UiNode
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.render.ColorUtil
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.render.UiIcon
import net.theresa.fancymc.render.UiIcons
import net.theresa.fancymc.theme.UiTokens
import kotlin.math.abs

/**
 * 桌面级精巧弹出菜单控件（统一 [TextStyle.BODY] 正文、共享右栏列宽、平滑阻尼悬停过渡 + 毛玻璃浮窗）。
 *
 * 支持可选内嵌搜索模式（`searchable = true`）：
 * - 打开即自动聚焦顶部吸顶搜索框，直接键入中英文名或文件名实时过滤数百项列表；
 * - 支持方向键 `↑/↓` 切换、`Enter` 确认、`Esc` 逐级清空/关闭，以及鼠标滚轮与可拖拽滚动条；
 * - 严格锁定 Hover 不切字重，杜绝文字偏移抖动。
 */
class FancyDropdown(
	var label: String = "",
	var options: List<String> = emptyList(),
	selectedIndex: Int = 0,
	var onChanged: ((Int, String) -> Unit)? = null,
	var searchable: Boolean = false,
	var searchPlaceholder: String = "",
	var optionSearchKeywords: List<String> = emptyList(),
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
			options.any { it.lowercase().contains(queryLower) } ||
			optionSearchKeywords.any { it.lowercase().contains(queryLower) }

	override fun measureHeight(availableWidth: Float): Float = preferredHeight

	private fun computeTriggerRect(): Rect {
		val h = UiTokens.CONTROL_H.coerceAtMost(bounds.height.coerceAtLeast(18f))
		val y = bounds.y + (bounds.height - h) * 0.5f
		if (label.isEmpty()) return Rect(bounds.x, y, bounds.width, h)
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
		val enableSearch = searchable
		val searchHeaderH = if (enableSearch) UiTokens.CONTROL_H + 6f else 0f

		var longestW = trig.width
		// 对超大列表仅采样前 120 项避免冗余估算，其余靠精巧省略号保障性能
		val sampleLimit = minOf(options.size, 120)
		for (i in 0 until sampleLimit) {
			longestW = maxOf(longestW, FancyButton.estimateBodyWidth(options[i]) + 34f)
		}
		val maxCapW = if (enableSearch) 286f else 260f
		val maxW = maxOf(trig.width, maxCapW).coerceAtMost(maxOf(trig.width, ctx.screenWidth - 20f))
		val w = longestW.coerceIn(trig.width, maxW)

		val contentH = options.size * rowH
		val maxMenuH = (ctx.screenHeight - 24f).coerceIn(
			searchHeaderH + rowH * 2f + pad * 2f,
			if (enableSearch) 246f else 224f,
		)
		val minSearchMenuH = if (enableSearch) searchHeaderH + rowH * minOf(options.size.coerceAtLeast(1), 4) + pad * 2f else 0f
		val h = maxOf((contentH + searchHeaderH + pad * 2f).coerceAtMost(maxMenuH), minSearchMenuH.coerceAtMost(maxMenuH))
		val viewportH = (h - searchHeaderH - pad * 2f).coerceAtLeast(rowH)

		val px = (trig.right.coerceAtMost(ctx.screenWidth - 10f) - w).coerceAtLeast(10f)
		val belowY = trig.bottom + 4f
		val opensUpward: Boolean
		val py: Float
		if (belowY + h <= ctx.screenHeight - 10f) {
			opensUpward = false
			py = belowY
		} else {
			val aboveY = trig.y - h - 4f
			if (aboveY >= 10f) {
				opensUpward = true
				py = aboveY
			} else {
				opensUpward = false
				py = (ctx.screenHeight - h - 10f).coerceAtLeast(10f)
			}
		}

		val menuRect = Rect(px, py, w, h)
		val searchRect = if (enableSearch) {
			Rect(menuRect.x + pad + 1f, menuRect.y + pad + 1f, menuRect.width - (pad + 1f) * 2f, UiTokens.CONTROL_H)
		} else {
			Rect.EMPTY
		}
		val viewportRect = Rect(menuRect.x + pad, menuRect.y + pad + searchHeaderH, menuRect.width - pad * 2f, viewportH)

		val popupSearchField = if (enableSearch) {
			FancyTextField(
				value = "",
				placeholder = searchPlaceholder.ifEmpty { I18n.tr("fancyminecraft.app.search_placeholder") },
				showSearchIcon = true,
			).apply {
				layout(searchRect)
			}
		} else {
			null
		}
		if (popupSearchField != null) {
			ctx.requestFocus(popupSearchField)
		}

		val initialFiltered = filterOptionIndices(options, optionSearchKeywords, "")
		val initMaxScroll = (initialFiltered.size * rowH - viewportH).coerceAtLeast(0f)
		val initialSelPos = initialFiltered.indexOf(selectedIndex).coerceAtLeast(0)
		val initialScroll = (initialSelPos * rowH - (viewportH - rowH) * 0.5f).coerceIn(0f, initMaxScroll)

		ctx.overlays.showPopup(
			this,
			object : OverlayManager.OverlayPopup {
				private val hoverIdxSpring = SpringFloat.snappy(initialSelPos.toFloat())
				private val hoverAlphaSpring = SpringFloat.snappy(0f)
				private var filteredIndices: List<Int> = initialFiltered
				private var lastQuery: String = ""
				private var scrollOffset: Float = initialScroll
				private var keyboardPos: Int = -1
				private var lastMouseX: Double = Double.NaN
				private var lastMouseY: Double = Double.NaN
				private var draggingScrollbar: Boolean = false
				private var scrollbarDragStartY: Float = 0f
				private var scrollbarDragStartOffset: Float = 0f

				private fun maxScrollForCurrent(): Float =
					(filteredIndices.size * rowH - viewportH).coerceAtLeast(0f)

				private fun refreshFilterIfNeeded() {
					val q = popupSearchField?.value ?: ""
					if (q == lastQuery) return
					lastQuery = q
					filteredIndices = filterOptionIndices(options, optionSearchKeywords, q)
					val maxS = maxScrollForCurrent()
					if (q.isBlank()) {
						val selPos = filteredIndices.indexOf(selectedIndex).coerceAtLeast(0)
						scrollOffset = (selPos * rowH - (viewportH - rowH) * 0.5f).coerceIn(0f, maxS)
						keyboardPos = -1
					} else {
						scrollOffset = 0f
						keyboardPos = if (filteredIndices.isNotEmpty()) 0 else -1
					}
					hoverIdxSpring.snap(keyboardPos.coerceAtLeast(0).toFloat())
				}

				private fun ensureVisible(listPos: Int) {
					if (listPos !in filteredIndices.indices) return
					val rowTop = listPos * rowH
					val rowBottom = rowTop + rowH
					if (rowTop < scrollOffset) {
						scrollOffset = rowTop
					} else if (rowBottom > scrollOffset + viewportH) {
						scrollOffset = (rowBottom - viewportH).coerceIn(0f, maxScrollForCurrent())
					}
				}

				private fun popupCtx(base: UiContext): UiContext = UiContext(
					rendererOrNull = base.rendererOrNull,
					theme = base.theme,
					overlays = base.overlays,
					toasts = base.toasts,
					deltaSeconds = base.deltaSeconds,
					mouseX = base.mouseX,
					mouseY = base.mouseY,
					screenWidth = base.screenWidth,
					screenHeight = base.screenHeight,
					reducedMotion = base.reducedMotion,
					pointerAllowed = true,
					focusedNode = base.focusedNode,
				)

				private fun syncFocusBack(base: UiContext, local: UiContext) {
					val target = local.focusedNode
					if (target !== base.focusedNode) {
						if (target != null) base.requestFocus(target) else base.clearFocus()
					}
				}

				private fun commitSelection(ctx: UiContext, listPos: Int) {
					val origIdx = filteredIndices.getOrNull(listPos) ?: return
					val opt = options.getOrNull(origIdx) ?: return
					if (origIdx != selectedIndex) {
						selectedIndex = origIdx
						onChanged?.invoke(origIdx, opt)
					}
					ctx.overlays.dismissPopup()
				}

				private fun scrollbarTrackRect(): Rect =
					Rect(viewportRect.right - 5.5f, viewportRect.y + 2f, 5.5f, (viewportH - 4f).coerceAtLeast(8f))

				override fun bounds(): Rect = menuRect

				override fun render(ctx: UiContext, openProgress: Float) {
					refreshFilterIfNeeded()
					val r = ctx.renderer
					val t = ctx.theme
					val p = openProgress.coerceIn(0f, 1.06f)
					val alpha = p.coerceIn(0f, 1f)
					val scale = 0.94f + 0.06f * p
					val menuRad = t.cardRadius
					val pivotY = if (opensUpward) menuRect.bottom else menuRect.y

					r.pushPose()
					if (abs(scale - 1f) > 0.001f) {
						r.translate(menuRect.centerX, pivotY)
						r.scale(scale, scale)
						r.translate(-menuRect.centerX, -pivotY)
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
						snapPixels = abs(scale - 1f) <= 0.001f,
					)

					// 1. 顶部吸顶内嵌搜索框（始终固定不随长列表滚动）
					if (popupSearchField != null) {
						val pCtx = popupCtx(ctx)
						popupSearchField.render(pCtx)
						r.drawHairline(
							menuRect.x + pad + 2f,
							viewportRect.y - 2.5f,
							menuRect.width - (pad + 2f) * 2f,
							1f,
							ColorUtil.multiplyAlpha(t.separator, alpha * 0.72f),
						)
					}

					// 鼠标移动后取消键盘接管，让指针自然主导悬停
					if (lastMouseX.isNaN() || abs(ctx.mouseX - lastMouseX) > 0.5 || abs(ctx.mouseY - lastMouseY) > 0.5) {
						if (!lastMouseX.isNaN() && viewportRect.contains(ctx.mouseX, ctx.mouseY)) {
							keyboardPos = -1
						}
						lastMouseX = ctx.mouseX
						lastMouseY = ctx.mouseY
					}

					val maxScroll = maxScrollForCurrent()
					scrollOffset = scrollOffset.coerceIn(0f, maxScroll)
					val hasScroll = maxScroll > 0.5f
					val itemW = viewportRect.width - (if (hasScroll) 6.5f else 0f)

					var activePos = keyboardPos
					if (activePos < 0 && !draggingScrollbar && viewportRect.contains(ctx.mouseX, ctx.mouseY)) {
						val relX = ctx.mouseX.toFloat() - viewportRect.x
						if (relX <= itemW) {
							val relY = ctx.mouseY.toFloat() - viewportRect.y + scrollOffset
							val idx = (relY / rowH).toInt()
							if (idx in filteredIndices.indices) {
								activePos = idx
							}
						}
					}

					if (activePos >= 0 && filteredIndices.isNotEmpty()) {
						if (hoverAlphaSpring.current < 0.05f) {
							hoverIdxSpring.snap(activePos.toFloat())
						} else {
							hoverIdxSpring.setTarget(activePos.toFloat())
						}
						hoverAlphaSpring.setTarget(1f)
					} else {
						hoverAlphaSpring.setTarget(0f)
					}
					val smoothIdx = hoverIdxSpring.update(ctx.deltaSeconds, ctx.reducedMotion)
						.coerceIn(0f, (filteredIndices.size - 1).coerceAtLeast(0).toFloat())
					val hoverAlpha = hoverAlphaSpring.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)

					r.pushScissor(viewportRect)
					if (filteredIndices.isEmpty()) {
						val emptyMsg = I18n.tr("fancyminecraft.dropdown.no_matches")
						val capH = r.styledLineHeight(TextStyle.CAPTION)
						r.drawCenteredStyledText(
							emptyMsg,
							viewportRect.centerX,
							viewportRect.y + (minOf(viewportH, rowH * 2.5f) - capH) * 0.5f,
							TextStyle.CAPTION,
							ColorUtil.multiplyAlpha(t.textMuted, alpha),
						)
					} else {
						if (hoverAlpha > 0.03f) {
							val hlY = viewportRect.y + smoothIdx * rowH - scrollOffset
							val softFill = if (t.lightTheme) {
								ColorUtil.withAlpha(0xFF0F172A.toInt(), 15)
							} else {
								ColorUtil.withAlpha(0xFFFFFFFF.toInt(), 21)
							}
							r.drawSquircleRect(
								viewportRect.x,
								hlY,
								itemW,
								rowH,
								t.controlRadius,
								ColorUtil.multiplyAlpha(softFill, alpha * hoverAlpha),
							)
						}

						val checkAccent = if (t.lightTheme) t.accent else ColorUtil.mix(t.accent, 0xFFFFFFFF.toInt(), 0.20f)
						val firstVisible = ((scrollOffset / rowH).toInt() - 1).coerceAtLeast(0)
						val lastVisible = (((scrollOffset + viewportH) / rowH).toInt() + 1).coerceAtMost(filteredIndices.lastIndex)
						for (pos in firstVisible..lastVisible) {
							val origIdx = filteredIndices[pos]
							val opt = options[origIdx]
							val iy = viewportRect.y + pos * rowH - scrollOffset
							val itemRect = Rect(viewportRect.x, iy, itemW, rowH)
							val hover = pos == activePos
							val sel = origIdx == selectedIndex
							// 仅持久选中项采用 BODY_MEDIUM；悬停/键盘高亮严格锁死原字重，绝不引起字形偏移
							val style = if (sel) TextStyle.BODY_MEDIUM else TextStyle.BODY
							val lineH = r.styledLineHeight(style)
							val fg = if (hover || sel) t.textPrimary else ColorUtil.mix(t.textSecondary, t.textPrimary, 0.85f)
							if (sel) {
								UiIcons.drawCheckmark(r, itemRect.x + 9f, itemRect.centerY, 6.5f, ColorUtil.multiplyAlpha(checkAccent, alpha))
							}
							r.drawStyledText(
								ctx.ellipsize(opt, itemRect.width - 24f),
								itemRect.x + 19f,
								itemRect.y + (rowH - lineH) * 0.5f,
								style,
								ColorUtil.multiplyAlpha(fg, alpha),
							)
						}
					}
					r.popScissor()

					// 2. 长列表右侧克制滚动条（支持鼠标拖拽与点击快跳）
					if (hasScroll) {
						val track = scrollbarTrackRect()
						val totalH = filteredIndices.size * rowH
						val thumbH = ((viewportH / totalH) * track.height).coerceIn(18f, track.height)
						val progress = (scrollOffset / maxScroll).coerceIn(0f, 1f)
						val thumbY = track.y + (track.height - thumbH) * progress
						val thumbX = viewportRect.right - 3.6f
						val overTrack = draggingScrollbar || track.contains(ctx.mouseX, ctx.mouseY)
						val thumbCol = if (overTrack) t.textSecondary else t.textMuted
						r.drawRoundedRect(
							thumbX,
							thumbY,
							if (overTrack) 3.0f else 2.2f,
							thumbH,
							1.5f,
							ColorUtil.multiplyAlpha(thumbCol, alpha * (if (overTrack) 0.88f else 0.65f)),
						)
					}

					r.popPose()
				}

				override fun mouseClicked(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
					if (!UiInput.isLeftButton(button)) return false
					refreshFilterIfNeeded()

					if (popupSearchField != null && searchRect.contains(mouseX, mouseY)) {
						val pCtx = popupCtx(ctx)
						val handled = popupSearchField.mouseClicked(pCtx, mouseX, mouseY, button)
						syncFocusBack(ctx, pCtx)
						refreshFilterIfNeeded()
						return handled || true
					}

					val maxScroll = maxScrollForCurrent()
					if (maxScroll > 0.5f && scrollbarTrackRect().contains(mouseX, mouseY)) {
						draggingScrollbar = true
						scrollbarDragStartY = mouseY.toFloat()
						scrollbarDragStartOffset = scrollOffset
						val track = scrollbarTrackRect()
						val ratio = ((mouseY.toFloat() - track.y) / track.height).coerceIn(0f, 1f)
						scrollOffset = (ratio * maxScroll).coerceIn(0f, maxScroll)
						scrollbarDragStartOffset = scrollOffset
						return true
					}

					if (viewportRect.contains(mouseX, mouseY)) {
						val relY = mouseY.toFloat() - viewportRect.y + scrollOffset
						val pos = (relY / rowH).toInt()
						if (pos in filteredIndices.indices) {
							commitSelection(ctx, pos)
							return true
						}
					}
					return true
				}

				override fun mouseDragged(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int, dx: Double, dy: Double): Boolean {
					if (!UiInput.isLeftButton(button)) return false
					if (draggingScrollbar) {
						val maxScroll = maxScrollForCurrent()
						if (maxScroll > 0.5f) {
							val track = scrollbarTrackRect()
							val totalH = filteredIndices.size * rowH
							val thumbH = ((viewportH / totalH) * track.height).coerceIn(18f, track.height)
							val movable = (track.height - thumbH).coerceAtLeast(1f)
							val deltaY = mouseY.toFloat() - scrollbarDragStartY
							scrollOffset = (scrollbarDragStartOffset + (deltaY / movable) * maxScroll).coerceIn(0f, maxScroll)
						}
						return true
					}
					if (popupSearchField != null && ctx.isFocused(popupSearchField)) {
						val pCtx = popupCtx(ctx)
						val handled = popupSearchField.mouseDragged(pCtx, mouseX, mouseY, button, dx, dy)
						syncFocusBack(ctx, pCtx)
						return handled
					}
					return false
				}

				override fun mouseReleased(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
					if (draggingScrollbar && UiInput.isLeftButton(button)) {
						draggingScrollbar = false
						return true
					}
					if (popupSearchField != null) {
						val pCtx = popupCtx(ctx)
						val handled = popupSearchField.mouseReleased(pCtx, mouseX, mouseY, button)
						syncFocusBack(ctx, pCtx)
						return handled
					}
					return false
				}

				override fun mouseScrolled(ctx: UiContext, mouseX: Double, mouseY: Double, hAmount: Double, vAmount: Double): Boolean {
					refreshFilterIfNeeded()
					val maxScroll = maxScrollForCurrent()
					if (maxScroll <= 0.5f || !menuRect.contains(mouseX, mouseY)) return false
					scrollOffset = (scrollOffset - vAmount.toFloat() * rowH * 2.2f).coerceIn(0f, maxScroll)
					return true
				}

				override fun keyPressed(ctx: UiContext, event: KeyEvent): Boolean {
					refreshFilterIfNeeded()
					if (event.isEscape) {
						if (popupSearchField != null && popupSearchField.value.isNotEmpty()) {
							popupSearchField.value = ""
							refreshFilterIfNeeded()
							return true
						}
						ctx.overlays.dismissPopup()
						return true
					}

					if (event.isDown || event.key() == InputConstants.KEY_DOWN) {
						if (filteredIndices.isNotEmpty()) {
							keyboardPos = if (keyboardPos < 0) 0 else (keyboardPos + 1) % filteredIndices.size
							ensureVisible(keyboardPos)
						}
						return true
					}
					if (event.isUp || event.key() == InputConstants.KEY_UP) {
						if (filteredIndices.isNotEmpty()) {
							keyboardPos = if (keyboardPos <= 0) filteredIndices.lastIndex else keyboardPos - 1
							ensureVisible(keyboardPos)
						}
						return true
					}
					if (event.isConfirmation) {
						val targetPos = if (keyboardPos in filteredIndices.indices) keyboardPos else if (filteredIndices.isNotEmpty()) 0 else -1
						if (targetPos >= 0) {
							commitSelection(ctx, targetPos)
							return true
						}
					}

					if (popupSearchField != null) {
						val pCtx = popupCtx(ctx)
						if (!pCtx.isFocused(popupSearchField)) {
							pCtx.requestFocus(popupSearchField)
						}
						val handled = popupSearchField.keyPressed(pCtx, event)
						syncFocusBack(ctx, pCtx)
						refreshFilterIfNeeded()
						return handled
					}
					return false
				}

				override fun charTyped(ctx: UiContext, event: CharacterEvent): Boolean {
					if (popupSearchField == null) return false
					val pCtx = popupCtx(ctx)
					if (!pCtx.isFocused(popupSearchField)) {
						pCtx.requestFocus(popupSearchField)
					}
					val handled = popupSearchField.charTyped(pCtx, event)
					syncFocusBack(ctx, pCtx)
					refreshFilterIfNeeded()
					return handled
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

	companion object {
		/**
		 * 针对下拉菜单选项执行多词不区分大小写模糊检索（同时匹配显示名与附加检索词），
		 * 将前缀精确命中项自然前置，其余项维持原始稳定顺序。
		 */
		fun filterOptionIndices(
			options: List<String>,
			searchKeywords: List<String>,
			query: String,
		): List<Int> {
			val trimmed = query.trim().lowercase()
			if (trimmed.isEmpty()) return options.indices.toList()
			val tokens = trimmed.split(Regex("\\s+")).filter { it.isNotEmpty() }
			val prefixHits = ArrayList<Int>()
			val containHits = ArrayList<Int>()

			for (i in options.indices) {
				val labelLower = options[i].lowercase()
				val kwLower = searchKeywords.getOrNull(i)?.lowercase().orEmpty()
				val matchesAll = tokens.all { tok -> labelLower.contains(tok) || kwLower.contains(tok) }
				if (!matchesAll) continue

				if (labelLower.startsWith(trimmed) || kwLower.startsWith(trimmed)) {
					prefixHits.add(i)
				} else {
					containHits.add(i)
				}
			}
			prefixHits.addAll(containHits)
			return prefixHits
		}
	}
}
