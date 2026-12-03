package net.theresa.fancymc.components

import net.minecraft.client.input.KeyEvent
import net.theresa.fancymc.animation.AnimatedFloat
import net.theresa.fancymc.core.Rect
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiInput
import net.theresa.fancymc.core.UiNode
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.render.ColorUtil
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.render.UiIcon
import net.theresa.fancymc.theme.UiTokens

/**
 * 桌面级精巧弹出菜单控件（统一 [TextStyle.BODY] 正文、共享右栏列宽、平滑阻尼悬停过渡 + 毛玻璃浮窗）。
 *
 * 支持可选内嵌搜索模式（`searchable = true`）：
 * - 打开即自动聚焦顶部吸顶搜索框，直接键入中英文名或文件名实时过滤数百项列表；
 * - 支持方向键 `↑/↓` 切换、`Enter` 确认、`Esc` 逐级清空/关闭，以及鼠标滚轮与可拖拽滚动条；
 * - 严格锁定 Hover 不切字重，杜绝文字偏移抖动；展开列表体交由同包 [FancyDropdownPopup] 独立承载。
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

		ctx.overlays.showPopup(
			this,
			FancyDropdownPopup(
				options = options,
				optionSearchKeywords = optionSearchKeywords,
				getSelectedIndex = { selectedIndex },
				onSelectIndex = { idx, opt ->
					selectedIndex = idx
					onChanged?.invoke(idx, opt)
				},
				menuRect = menuRect,
				searchRect = searchRect,
				viewportRect = viewportRect,
				rowH = rowH,
				pad = pad,
				opensUpward = opensUpward,
				popupSearchField = popupSearchField,
			),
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
