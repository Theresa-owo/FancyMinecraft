package net.theresa.fancymc.components

import net.theresa.fancymc.animation.AnimatedFloat
import net.theresa.fancymc.core.Rect
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiInput
import net.theresa.fancymc.core.UiNode
import net.theresa.fancymc.layout.ContainerNode
import net.theresa.fancymc.render.ColorUtil
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.render.UiIcon
import net.theresa.fancymc.render.UiIcons
import net.theresa.fancymc.theme.UiTokens

/**
 * 桌面级分组表单卡片容器：
 * - 全部边距、行高与描边厚度唯一消费 [UiTokens]；
 * - 支持可选 [showAlignmentGuides] 模式，用于「UI 设计规范」页面直观投射左标签轴、右栏 56% 起始轴与数值槽对齐基准线。
 */
class FancyGroupedSection(
	var header: String? = null,
	var footer: String? = null,
	var showAlignmentGuides: Boolean = false,
) : ContainerNode() {
	private class RowEntry(
		val kind: Kind,
		val node: UiNode? = null,
		val navTitle: String = "",
		val navValue: String = "",
		val navIcon: UiIcon? = null,
		val navIconBg: Int = 0xFF2563EB.toInt(),
		val onTap: (() -> Unit)? = null,
	) {
		enum class Kind { CONTROL, NAV_ROW, ACTION_ROW }
		var rowRect: Rect = Rect.EMPTY
		val hoverAnim = AnimatedFloat(0f, UiTokens.HOVER_SPEED)
	}

	private val rows = ArrayList<RowEntry>()
	private var cardRect: Rect = Rect.EMPTY

	private var cachedFooterKey: String? = null
	private var cachedFooterWidth: Float = -1f
	private var cachedFooterLineH: Float = -1f
	private var cachedFooterLines: List<String> = emptyList()

	fun addControlRow(control: UiNode) {
		rows.add(RowEntry(RowEntry.Kind.CONTROL, node = control))
		addChild(control)
	}

	fun addNavRow(
		title: String,
		value: String = "",
		icon: UiIcon? = null,
		iconBg: Int = 0xFF2563EB.toInt(),
		onClick: (() -> Unit)? = null,
	) {
		rows.add(RowEntry(RowEntry.Kind.NAV_ROW, navTitle = title, navValue = value, navIcon = icon, navIconBg = iconBg, onTap = onClick))
	}

	fun addActionRow(
		title: String,
		color: Int = 0xFF2563EB.toInt(),
		onClick: () -> Unit,
	) {
		rows.add(RowEntry(RowEntry.Kind.ACTION_ROW, navTitle = title, navIconBg = color, onTap = onClick))
	}

	private fun getWrappedDetail(maxW: Float): List<String> {
		val text = footer
		if (text.isNullOrEmpty()) return emptyList()
		val fontScale = net.theresa.fancymc.font.HdFontConfig.fontSizePt
		if (cachedFooterKey == text && kotlin.math.abs(cachedFooterWidth - maxW) < 0.5f && kotlin.math.abs(cachedFooterLineH - fontScale) < 0.05f) {
			return cachedFooterLines
		}
		val lines = ArrayList<String>(3)
		val cur = StringBuilder()
		for (ch in text) {
			if (ch == '\n') {
				lines.add(cur.toString())
				cur.setLength(0)
				continue
			}
			val next = cur.toString() + ch
			if (FancyButton.estimateCaptionWidth(next) > maxW && cur.isNotEmpty()) {
				lines.add(cur.toString())
				cur.setLength(0)
			}
			cur.append(ch)
		}
		if (cur.isNotEmpty()) lines.add(cur.toString())
		cachedFooterKey = text
		cachedFooterWidth = maxW
		cachedFooterLineH = fontScale
		cachedFooterLines = lines
		return lines
	}

	private fun headerBlockHeight(availableWidth: Float): Float {
		val hasTitle = !header.isNullOrEmpty()
		val detailLines = getWrappedDetail((availableWidth - 4f).coerceAtLeast(48f))
		val hasDetail = detailLines.isNotEmpty()
		if (!hasTitle && !hasDetail) return 0f
		var h = 0f
		if (hasTitle) h += 12.5f
		if (hasTitle && hasDetail) h += 2.5f
		if (hasDetail) h += detailLines.size * UiTokens.SECTION_FOOTER_LINE_H
		return h + UiTokens.SECTION_HEADER_GAP
	}

	override fun measureHeight(availableWidth: Float): Float {
		val padX = UiTokens.CARD_PAD_X
		val padY = UiTokens.CARD_ROW_PAD_Y
		val outerY = UiTokens.CARD_OUTER_PAD_Y
		val innerW = (availableWidth - padX * 2f).coerceAtLeast(16f)
		var cardH = 0f
		var visibleRows = 0
		for (row in rows) {
			if (row.kind == RowEntry.Kind.CONTROL) {
				val node = row.node ?: continue
				if (!node.visible) continue
				cardH += node.measureHeight(innerW) + padY * 2f
			} else {
				cardH += UiTokens.NAV_ROW_H
			}
			visibleRows++
		}
		cardH = if (visibleRows == 0) 28f else cardH + outerY * 2f
		return headerBlockHeight(availableWidth) + cardH
	}

	override fun layout(bounds: Rect) {
		super.layout(bounds)
		val padX = UiTokens.CARD_PAD_X
		val padY = UiTokens.CARD_ROW_PAD_Y
		val outerY = UiTokens.CARD_OUTER_PAD_Y
		val hh = headerBlockHeight(bounds.width)
		val cardH = (bounds.height - hh).coerceAtLeast(24f)
		cardRect = Rect(bounds.x, bounds.y + hh, bounds.width, cardH)

		var curY = cardRect.y + outerY
		val innerW = (cardRect.width - padX * 2f).coerceAtLeast(16f)
		for (row in rows) {
			when (row.kind) {
				RowEntry.Kind.CONTROL -> {
					val node = row.node ?: continue
					if (!node.visible) {
						row.rowRect = Rect.EMPTY
						continue
					}
					val ch = node.measureHeight(innerW)
					val rh = ch + padY * 2f
					row.rowRect = Rect(cardRect.x, curY, cardRect.width, rh)
					node.layout(Rect(cardRect.x + padX, curY + padY, innerW, ch))
					curY += rh
				}
				RowEntry.Kind.NAV_ROW, RowEntry.Kind.ACTION_ROW -> {
					val rh = UiTokens.NAV_ROW_H
					row.rowRect = Rect(cardRect.x, curY, cardRect.width, rh)
					curY += rh
				}
			}
		}
	}

	override fun onRender(ctx: UiContext) {
		val r = ctx.renderer
		val t = ctx.theme
		val padX = UiTokens.CARD_PAD_X

		val detailLines = getWrappedDetail((bounds.width - 4f).coerceAtLeast(48f))
		var topCursor = bounds.y
		val headerLeft = bounds.x
		header?.takeIf { it.isNotEmpty() }?.let { hText ->
			val hLineH = r.styledLineHeight(TextStyle.SECTION_TITLE)
			r.drawStyledText(
				ctx.ellipsize(hText, bounds.width - 4f),
				headerLeft,
				topCursor + (12.5f - hLineH) * 0.5f,
				TextStyle.SECTION_TITLE,
				t.textPrimary,
			)
			topCursor += 12.5f
			if (detailLines.isNotEmpty()) topCursor += 2.5f
		}
		if (detailLines.isNotEmpty()) {
			val dLineH = r.styledLineHeight(TextStyle.CAPTION)
			for (line in detailLines) {
				r.drawStyledText(
					line,
					headerLeft,
					topCursor + (UiTokens.SECTION_FOOTER_LINE_H - dLineH) * 0.5f,
					TextStyle.CAPTION,
					t.textMuted,
				)
				topCursor += UiTokens.SECTION_FOOTER_LINE_H
			}
		}

		val radius = t.cardRadius
		val cBox = UiTokens.snapRectToPixels(cardRect.x, cardRect.y, cardRect.width, cardRect.height)
		UiTokens.drawCardShadow(r, cBox.x, cBox.y, cBox.width, cBox.height, radius, t)
		r.drawSquircleRect(cBox.x, cBox.y, cBox.width, cBox.height, radius, t.cardBg)
		r.drawLitSquircleBorder(cBox.x, cBox.y, cBox.width, cBox.height, radius, UiTokens.BORDER_HAIRLINE, t.border)

		val bodyLineH = r.styledLineHeight(TextStyle.BODY)
		val hoverInset = UiTokens.POPOVER_PAD
		val visibleRows = rows.filter { it.kind != RowEntry.Kind.CONTROL || (it.node?.visible == true) }
		for ((i, row) in visibleRows.withIndex()) {
			val rr = row.rowRect
			if (rr.isEmpty) continue

			val isInteractiveRow = row.kind != RowEntry.Kind.CONTROL && row.onTap != null
			val isHover = isInteractiveRow && ctx.pointerAllowed && rr.contains(ctx.mouseX, ctx.mouseY)
			row.hoverAnim.setTarget(if (isHover) 1f else 0f)
			val hp = row.hoverAnim.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)
			if (hp > 0.02f) {
				// 卡片内缩 POPOVER_PAD(3) + controlRadius(6) = cardRadius(9) 精确同心
				r.drawSquircleRect(
					rr.x + hoverInset,
					rr.y + 2f,
					rr.width - hoverInset * 2f,
					rr.height - 4f,
					t.controlRadius,
					ColorUtil.multiplyAlpha(t.cardHoverBg, hp * 0.85f),
				)
			}

			when (row.kind) {
				RowEntry.Kind.NAV_ROW -> {
					var tx = rr.x + padX
					row.navIcon?.let { ic ->
						val iconCol = ColorUtil.mix(t.textSecondary, t.textPrimary, hp)
						r.drawIcon(ic, tx + UiTokens.ICON_MD * 0.5f, rr.centerY, UiTokens.ICON_MD, iconCol)
						tx += UiTokens.ICON_MD + UiTokens.ICON_TEXT_GAP
					}
					val chevronX = rr.right - padX - 2f
					val valStr = row.navValue
					val valW = if (valStr.isNotEmpty()) r.styledTextWidth(valStr, TextStyle.CAPTION) else 0f
					val valAreaW = if (valStr.isNotEmpty()) valW + 10f else 0f
					val rightStop = if (row.onTap != null) chevronX - 8f else rr.right - padX
					val titleAvail = (rightStop - tx - valAreaW).coerceAtLeast(24f)
					val ty = rr.y + (rr.height - bodyLineH) * 0.5f
					r.drawStyledText(ctx.ellipsize(row.navTitle, titleAvail), tx, ty, TextStyle.BODY, t.textPrimary)
					if (valStr.isNotEmpty()) {
						r.drawStyledText(valStr, rightStop - valW, rr.y + (rr.height - r.styledLineHeight(TextStyle.CAPTION)) * 0.5f, TextStyle.CAPTION, t.textSecondary)
					}
					if (row.onTap != null) {
						val chevCol = ColorUtil.mix(t.textMuted, t.textSecondary, hp)
						UiIcons.drawChevronRight(r, chevronX, rr.centerY, 6.5f, chevCol)
					}
				}
				RowEntry.Kind.ACTION_ROW -> {
					val ty = rr.y + (rr.height - bodyLineH) * 0.5f
					r.drawStyledText(ctx.ellipsize(row.navTitle, rr.width - padX * 2f), rr.x + padX, ty, TextStyle.BODY, row.navIconBg)
				}
				RowEntry.Kind.CONTROL -> {
					row.node?.render(ctx)
				}
			}

			if (i < visibleRows.lastIndex) {
				r.drawHairline(rr.x + padX, rr.bottom, rr.width - padX * 2f, 1f, ColorUtil.multiplyAlpha(t.separator, 0.78f))
			}
		}

		// 可选列对齐基准参考线（供「UI 设计规范」页现场验证 1px 级铅垂共线）
		if (showAlignmentGuides && cBox.height > 12f) {
			val innerW = (cBox.width - padX * 2f).coerceAtLeast(16f)
			val rightColW = UiTokens.formRightColWidth(innerW)
			val guideCyan = if (t.lightTheme) 0x700284C7 else 0x8838BDF8.toInt()
			val guidePink = if (t.lightTheme) 0x66E11D48 else 0x80FB7185.toInt()
			val xLeft = cBox.x + padX
			val xRight = cBox.right - padX
			val xColStart = xRight - rightColW
			val xPillLeft = xRight - UiTokens.VALUE_PILL_W
			r.drawHairline(xLeft, cBox.y + 3f, 0.75f, cBox.height - 6f, guidePink)
			r.drawHairline(xColStart, cBox.y + 3f, 0.75f, cBox.height - 6f, guideCyan)
			r.drawHairline(xPillLeft, cBox.y + 3f, 0.75f, cBox.height - 6f, ColorUtil.multiplyAlpha(guideCyan, 0.65f))
			r.drawHairline(xRight, cBox.y + 3f, 0.75f, cBox.height - 6f, guidePink)
		}
	}

	override fun matchesFilter(queryLower: String): Boolean {
		if (queryLower.isEmpty()) return true
		if (super.matchesFilter(queryLower)) return true
		if (header?.lowercase()?.contains(queryLower) == true) return true
		if (footer?.lowercase()?.contains(queryLower) == true) return true
		return rows.any { row ->
			row.navTitle.lowercase().contains(queryLower) ||
				row.navValue.lowercase().contains(queryLower) ||
				(row.node?.matchesFilter(queryLower) == true)
		}
	}

	override fun mouseClicked(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		if (!visible || !enabled || !ctx.pointerAllowed) return false
		if (super.mouseClicked(ctx, mouseX, mouseY, button)) return true
		if (!UiInput.isLeftButton(button)) return false
		for (row in rows) {
			if (row.kind != RowEntry.Kind.CONTROL && row.onTap != null && row.rowRect.contains(mouseX, mouseY)) {
				row.onTap.invoke()
				return true
			}
		}
		return false
	}
}
