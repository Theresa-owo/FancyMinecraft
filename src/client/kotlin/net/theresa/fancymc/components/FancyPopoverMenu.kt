package net.theresa.fancymc.components

import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.client.input.KeyEvent
import net.theresa.fancymc.animation.SpringFloat
import net.theresa.fancymc.core.OverlayManager
import net.theresa.fancymc.core.Rect
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiInput
import net.theresa.fancymc.render.ColorUtil
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.render.UiIcon
import net.theresa.fancymc.render.UiIcons
import net.theresa.fancymc.theme.UiTokens
import kotlin.math.abs

/**
 * 桌面级精巧锚定气泡菜单（替代宽大居中移动端 ActionSheet）。
 *
 * 设计要点：
 * - 自动紧贴触发控件边缘展开（空间不足时自动上下翻转），不遮黑整个屏幕；
 * - 无冗余标题区与底部大「取消」钮，点击外部或按 `Esc` 轻盈收起；
 * - 行内结构：`[色点或单色图标] + [左对齐文字] + [右端柔和强调色勾选]`；
 * - 悬停态严格禁用字重切换（彻底杜绝文字抖动），仅使用极克制的中性微光滑块。
 */
class FancyPopoverMenu(
	val entries: List<Entry>,
	val anchor: Rect,
	val placement: Placement = Placement.BELOW_RIGHT,
	val minWidth: Float = 112f,
	val maxWidth: Float = 176f,
) {
	enum class Placement {
		BELOW_RIGHT,
		BELOW_LEFT,
		BELOW_CENTER,
		ABOVE_CENTER,
	}

	sealed interface Entry

	data class MenuItem(
		val label: String,
		val selected: Boolean = false,
		val swatchArgb: Int? = null,
		val icon: UiIcon? = null,
		val destructive: Boolean = false,
		val enabled: Boolean = true,
		val onClick: () -> Unit,
	) : Entry

	data object Separator : Entry

	data class PopoverLayout(
		val menuRect: Rect,
		val opensUpward: Boolean,
		val rowTops: FloatArray,
		val rowHeights: FloatArray,
		val hasLeadingVisual: Boolean,
		val hasAnyCheck: Boolean,
	)

	fun show(ctx: UiContext, owner: Any = this) {
		if (entries.isEmpty()) return
		if (ctx.overlays.isOwnerOpen(owner)) {
			ctx.overlays.dismissPopup()
			return
		}

		val layout = computeLayout(
			entries = entries,
			anchor = anchor,
			screenWidth = ctx.screenWidth,
			screenHeight = ctx.screenHeight,
			placement = placement,
			minWidth = minWidth,
			maxWidth = maxWidth,
			measureLabel = { text, selected ->
				val renderer = ctx.rendererOrNull
				if (renderer != null) {
					renderer.styledTextWidth(text, if (selected) TextStyle.BODY_MEDIUM else TextStyle.BODY)
				} else {
					FancyButton.estimateBodyWidth(text)
				}
			},
		)

		ctx.overlays.showPopup(
			owner,
			object : OverlayManager.OverlayPopup {
				private val hoverYSpring = SpringFloat.snappy(0f)
				private val hoverAlphaSpring = SpringFloat.snappy(0f)
				private var keyboardIdx: Int = -1
				private var lastMouseX: Double = Double.NaN
				private var lastMouseY: Double = Double.NaN

				override fun bounds(): Rect = layout.menuRect
				override fun dimBackdrop(): Boolean = false

				override fun render(ctx: UiContext, openProgress: Float) {
					val r = ctx.renderer
					val t = ctx.theme
					val p = openProgress.coerceIn(0f, 1.06f)
					val alpha = p.coerceIn(0f, 1f)
					val scale = 0.95f + 0.05f * p
					val slideOffset = (1f - alpha) * (if (layout.opensUpward) 4f else -4f)
					val rect = layout.menuRect
					val pad = UiTokens.POPOVER_PAD

					// 鼠标移动后取消键盘接管，让指针自然主导悬停
					if (lastMouseX.isNaN() || abs(ctx.mouseX - lastMouseX) > 0.5 || abs(ctx.mouseY - lastMouseY) > 0.5) {
						if (!lastMouseX.isNaN()) {
							keyboardIdx = -1
						}
						lastMouseX = ctx.mouseX
						lastMouseY = ctx.mouseY
					}

					var activeIdx = keyboardIdx
					if (activeIdx < 0 && rect.contains(ctx.mouseX, ctx.mouseY)) {
						for (i in entries.indices) {
							val item = entries[i] as? MenuItem ?: continue
							if (!item.enabled) continue
							val rowRect = Rect(rect.x + pad, layout.rowTops[i], rect.width - pad * 2f, layout.rowHeights[i])
							if (rowRect.contains(ctx.mouseX, ctx.mouseY)) {
								activeIdx = i
								break
							}
						}
					}

					val pivotY = if (layout.opensUpward) rect.bottom else rect.y
					r.pushPose()
					if (abs(slideOffset) > 0.05f || abs(scale - 1f) > 0.001f) {
						r.translate(rect.centerX, pivotY + slideOffset)
						r.scale(scale, scale)
						r.translate(-rect.centerX, -pivotY)
					}

					val snapped = abs(scale - 1f) <= 0.001f && abs(slideOffset) <= 0.05f
					UiTokens.drawFrostedPanel(
						r = r,
						x = rect.x,
						y = rect.y,
						w = rect.width,
						h = rect.height,
						radius = t.cardRadius,
						theme = t,
						alphaMul = alpha,
						density = 1f,
						elevation = UiTokens.ELEVATION_MODAL,
						shadowAlphaMul = 0.86f,
						borderAlphaMul = 0.84f,
						snapPixels = snapped,
					)

					if (activeIdx >= 0) {
						val targetY = layout.rowTops[activeIdx]
						if (hoverAlphaSpring.current < 0.05f) {
							hoverYSpring.snap(targetY)
						} else {
							hoverYSpring.setTarget(targetY)
						}
						hoverAlphaSpring.setTarget(1f)
					} else {
						hoverAlphaSpring.setTarget(0f)
					}
					val smoothY = hoverYSpring.update(ctx.deltaSeconds, ctx.reducedMotion)
					val hoverAlpha = hoverAlphaSpring.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)

					if (hoverAlpha > 0.03f && activeIdx in entries.indices) {
						val activeItem = entries[activeIdx] as? MenuItem
						val isDest = activeItem?.destructive == true
						val hlCol = when {
							isDest -> ColorUtil.withAlpha(t.danger, if (t.lightTheme) 24 else 38)
							t.lightTheme -> ColorUtil.withAlpha(0xFF0F172A.toInt(), 15)
							else -> ColorUtil.withAlpha(0xFFFFFFFF.toInt(), 21)
						}
						r.drawSquircleRect(
							rect.x + pad,
							smoothY,
							rect.width - pad * 2f,
							ROW_H,
							t.controlRadius,
							ColorUtil.multiplyAlpha(hlCol, alpha * hoverAlpha),
						)
					}

					val checkAccent = if (t.lightTheme) t.accent else ColorUtil.mix(t.accent, 0xFFFFFFFF.toInt(), 0.22f)
					val leadingLeftX = rect.x + pad + ITEM_PAD_X
					val textStartX = leadingLeftX + if (layout.hasLeadingVisual) LEADING_SLOT_W else 0f
					val checkCenterX = rect.right - pad - 9.5f
					val maxTextW = (
						rect.right - pad - ITEM_PAD_X -
							(if (layout.hasAnyCheck) CHECK_SLOT_W else 0f) -
							textStartX
						).coerceAtLeast(24f)

					for (i in entries.indices) {
						val rowTop = layout.rowTops[i]
						val rowH = layout.rowHeights[i]
						when (val entry = entries[i]) {
							Separator -> {
								val sy = rowTop + rowH * 0.5f
								r.drawHairline(
									rect.x + pad + 6f,
									sy,
									rect.width - pad * 2f - 12f,
									1f,
									ColorUtil.multiplyAlpha(t.separator, alpha * 0.72f),
								)
							}
							is MenuItem -> {
								val hovered = i == activeIdx
								val itemAlpha = alpha * if (entry.enabled) 1f else UiTokens.DISABLED_ALPHA
								val cy = rowTop + rowH * 0.5f

								// 1. 左侧预览色点或单色图标
								val swatch = entry.swatchArgb
								if (swatch != null) {
									val dotSize = 7.5f
									val dx = leadingLeftX + 1.5f
									val dy = cy - dotSize * 0.5f
									val solidSwatch = ColorUtil.withAlpha(swatch, 255)
									r.drawCircle(dx + dotSize * 0.5f, dy + dotSize * 0.5f, dotSize * 0.5f, ColorUtil.multiplyAlpha(solidSwatch, itemAlpha))
									val rimCol = if (t.lightTheme) {
										ColorUtil.withAlpha(0xFF0F172A.toInt(), 56)
									} else {
										ColorUtil.withAlpha(0xFFFFFFFF.toInt(), 72)
									}
									r.drawRoundedBorder(
										dx,
										dy,
										dotSize,
										dotSize,
										dotSize * 0.5f,
										UiTokens.BORDER_HAIRLINE,
										ColorUtil.multiplyAlpha(rimCol, itemAlpha),
									)
								} else if (entry.icon != null) {
									val iconCol = when {
										entry.destructive -> t.danger
										entry.selected -> checkAccent
										hovered -> t.textPrimary
										else -> t.textSecondary
									}
									UiIcons.drawIcon(
										r,
										entry.icon,
										leadingLeftX + 5f,
										cy,
										9.4f,
										ColorUtil.multiplyAlpha(iconCol, itemAlpha),
									)
								}

								// 2. 左对齐标题：严格禁止 Hover 切字重，彻底杜绝文字抖动
								val style = if (entry.selected) TextStyle.BODY_MEDIUM else TextStyle.BODY
								val lineH = r.styledLineHeight(style)
								val fg = when {
									entry.destructive -> t.danger
									hovered || entry.selected -> t.textPrimary
									else -> ColorUtil.mix(t.textSecondary, t.textPrimary, 0.84f)
								}
								r.drawStyledText(
									ctx.ellipsize(entry.label, maxTextW),
									textStartX,
									rowTop + (rowH - lineH) * 0.5f,
									style,
									ColorUtil.multiplyAlpha(fg, itemAlpha),
								)

								// 3. 右端柔和强调色勾选
								if (entry.selected) {
									UiIcons.drawCheckmark(
										r,
										checkCenterX,
										cy,
										6.2f,
										ColorUtil.multiplyAlpha(checkAccent, itemAlpha),
									)
								}
							}
						}
					}

					r.popPose()
				}

				override fun mouseClicked(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
					if (!UiInput.isLeftButton(button)) return false
					val rect = layout.menuRect
					val pad = UiTokens.POPOVER_PAD
					for (i in entries.indices) {
						val item = entries[i] as? MenuItem ?: continue
						if (!item.enabled) continue
						val rowRect = Rect(rect.x + pad, layout.rowTops[i], rect.width - pad * 2f, layout.rowHeights[i])
						if (rowRect.contains(mouseX, mouseY)) {
							ctx.overlays.dismissPopup()
							item.onClick()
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
					val enabledIndices = entries.indices.filter { (entries[it] as? MenuItem)?.enabled == true }
					if (enabledIndices.isEmpty()) return false
					when {
						event.isDown || event.key() == InputConstants.KEY_DOWN -> {
							val pos = enabledIndices.indexOf(keyboardIdx)
							keyboardIdx = enabledIndices[(pos + 1) % enabledIndices.size]
							return true
						}
						event.isUp || event.key() == InputConstants.KEY_UP -> {
							val pos = enabledIndices.indexOf(keyboardIdx)
							keyboardIdx = enabledIndices[if (pos <= 0) enabledIndices.lastIndex else pos - 1]
							return true
						}
						event.isConfirmation || event.key() == InputConstants.KEY_SPACE -> {
							val item = entries.getOrNull(keyboardIdx) as? MenuItem
							if (item != null && item.enabled) {
								ctx.overlays.dismissPopup()
								item.onClick()
								return true
							}
						}
					}
					return false
				}
			},
		)
	}

	companion object {
		const val ROW_H = 22f
		const val SEPARATOR_H = 7f
		const val ITEM_PAD_X = 7.5f
		const val LEADING_SLOT_W = 15.5f
		const val CHECK_SLOT_W = 15f
		const val ANCHOR_GAP = 5f
		const val EDGE_MARGIN = 8f

		/**
		 * 纯计算锚定气泡布局与上下自动翻转（供运行时渲染与单元测试共同校验）。
		 */
		fun computeLayout(
			entries: List<Entry>,
			anchor: Rect,
			screenWidth: Int,
			screenHeight: Int,
			placement: Placement = Placement.BELOW_RIGHT,
			minWidth: Float = 112f,
			maxWidth: Float = 176f,
			measureLabel: (String, Boolean) -> Float = { text, _ -> FancyButton.estimateBodyWidth(text) },
		): PopoverLayout {
			val pad = UiTokens.POPOVER_PAD
			val hasLeading = entries.any { it is MenuItem && (it.swatchArgb != null || it.icon != null) }
			val hasCheck = entries.any { it is MenuItem && it.selected }

			var maxTextW = 0f
			for (entry in entries) {
				if (entry is MenuItem) {
					maxTextW = maxOf(maxTextW, measureLabel(entry.label, entry.selected))
				}
			}
			val contentW = pad * 2f + ITEM_PAD_X * 2f +
				(if (hasLeading) LEADING_SLOT_W else 0f) +
				maxTextW +
				(if (hasCheck) CHECK_SLOT_W else 6f)
			val safeMaxW = maxWidth.coerceAtLeast(minWidth).coerceAtMost((screenWidth - EDGE_MARGIN * 2f).coerceAtLeast(minWidth))
			val menuW = contentW.coerceIn(minWidth, safeMaxW)

			val rowHeights = FloatArray(entries.size) { i ->
				when (entries[i]) {
					is MenuItem -> ROW_H
					Separator -> SEPARATOR_H
				}
			}
			val totalContentH = rowHeights.sum()
			val menuH = totalContentH + pad * 2f

			val rawX = when (placement) {
				Placement.BELOW_RIGHT -> anchor.right - menuW
				Placement.BELOW_LEFT -> anchor.x
				Placement.BELOW_CENTER, Placement.ABOVE_CENTER -> anchor.centerX - menuW * 0.5f
			}
			val maxX = (screenWidth - menuW - EDGE_MARGIN).coerceAtLeast(EDGE_MARGIN)
			val menuX = rawX.coerceIn(EDGE_MARGIN, maxX)

			val belowY = anchor.bottom + ANCHOR_GAP
			val aboveY = anchor.y - menuH - ANCHOR_GAP
			val prefersAbove = placement == Placement.ABOVE_CENTER
			val opensUpward: Boolean
			val rawY: Float
			if (prefersAbove) {
				if (aboveY >= EDGE_MARGIN) {
					opensUpward = true
					rawY = aboveY
				} else {
					opensUpward = false
					rawY = belowY
				}
			} else {
				if (belowY + menuH <= screenHeight - EDGE_MARGIN) {
					opensUpward = false
					rawY = belowY
				} else if (aboveY >= EDGE_MARGIN) {
					opensUpward = true
					rawY = aboveY
				} else {
					opensUpward = false
					rawY = belowY
				}
			}
			val maxY = (screenHeight - menuH - EDGE_MARGIN).coerceAtLeast(EDGE_MARGIN)
			val menuY = rawY.coerceIn(EDGE_MARGIN, maxY)

			val rowTops = FloatArray(entries.size)
			var cursorY = menuY + pad
			for (i in entries.indices) {
				rowTops[i] = cursorY
				cursorY += rowHeights[i]
			}

			return PopoverLayout(
				menuRect = Rect(menuX, menuY, menuW, menuH),
				opensUpward = opensUpward,
				rowTops = rowTops,
				rowHeights = rowHeights,
				hasLeadingVisual = hasLeading,
				hasAnyCheck = hasCheck,
			)
		}
	}
}
