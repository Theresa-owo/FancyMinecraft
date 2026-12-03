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
 * - 支持响应式多列紧凑网格（`columns = 2, compact = true`）：宽视口自动双列并排并绘制细腻垂直中缝细线，窄视口无缝退回单列；
 * - 支持可选 [showAlignmentGuides] 模式，用于「UI 设计规范」页面直观投射左标签轴、右栏 56% 起始轴与数值槽对齐基准线。
 */
class FancyGroupedSection(
	var header: String? = null,
	var footer: String? = null,
	var showAlignmentGuides: Boolean = false,
	var columns: Int = 1,
	var compact: Boolean = false,
	var minTwoColumnWidth: Float = 368f,
) : ContainerNode() {
	private class RowEntry(
		val kind: Kind,
		val node: UiNode? = null,
		val navTitle: String = "",
		val navValue: String = "",
		val navIcon: UiIcon? = null,
		val navIconBg: Int = 0xFF2563EB.toInt(),
		val onTap: (() -> Unit)? = null,
		val fullSpan: Boolean = false,
	) {
		enum class Kind { CONTROL, NAV_ROW, ACTION_ROW }
		var rowRect: Rect = Rect.EMPTY
		val hoverAnim = AnimatedFloat(0f, UiTokens.HOVER_SPEED)
	}

	private data class VisualRowBand(
		val entries: List<RowEntry>,
		val bandY: Float,
		val bandHeight: Float,
		val isTwoColPair: Boolean,
	)

	private val rows = ArrayList<RowEntry>()
	private var cardRect: Rect = Rect.EMPTY
	private var layoutBands: List<VisualRowBand> = emptyList()
	private var activeColumns: Int = 1

	private var cachedFooterKey: String? = null
	private var cachedFooterWidth: Float = -1f
	private var cachedFooterLineH: Float = -1f
	private var cachedFooterLines: List<String> = emptyList()

	fun addControlRow(control: UiNode, fullSpan: Boolean = false) {
		rows.add(RowEntry(RowEntry.Kind.CONTROL, node = control, fullSpan = fullSpan))
		addChild(control)
	}

	fun addNavRow(
		title: String,
		value: String = "",
		icon: UiIcon? = null,
		iconBg: Int = 0xFF2563EB.toInt(),
		fullSpan: Boolean = false,
		onClick: (() -> Unit)? = null,
	) {
		rows.add(
			RowEntry(
				kind = RowEntry.Kind.NAV_ROW,
				navTitle = title,
				navValue = value,
				navIcon = icon,
				navIconBg = iconBg,
				onTap = onClick,
				fullSpan = fullSpan,
			),
		)
	}

	fun addActionRow(
		title: String,
		color: Int = 0xFF2563EB.toInt(),
		fullSpan: Boolean = false,
		onClick: () -> Unit,
	) {
		rows.add(
			RowEntry(
				kind = RowEntry.Kind.ACTION_ROW,
				navTitle = title,
				navIconBg = color,
				onTap = onClick,
				fullSpan = fullSpan,
			),
		)
	}

	private fun effectiveColumns(availableWidth: Float): Int =
		if (columns >= 2 && availableWidth >= minTwoColumnWidth) 2 else 1

	private fun effectivePadX(): Float = if (compact) (if (columns >= 2) 8.5f else 12f) else UiTokens.CARD_PAD_X
	private fun effectiveRowPadY(): Float = if (compact) (if (columns >= 2) 3.5f else 5.2f) else UiTokens.CARD_ROW_PAD_Y
	private fun effectiveOuterPadY(): Float = if (compact) (if (columns >= 2) 2f else 3f) else UiTokens.CARD_OUTER_PAD_Y
	private fun effectiveNavRowH(): Float = if (compact) (if (columns >= 2) 25f else 30f) else UiTokens.NAV_ROW_H
	private fun effectiveHeaderGap(): Float = if (compact) 5f else UiTokens.SECTION_HEADER_GAP

	private fun visibleRows(): List<RowEntry> =
		rows.filter { it.kind != RowEntry.Kind.CONTROL || (it.node?.visible == true) }

	private fun packEntryGroups(entries: List<RowEntry>, cols: Int): List<List<RowEntry>> {
		if (cols <= 1) return entries.map { listOf(it) }
		val groups = ArrayList<List<RowEntry>>(entries.size)
		var i = 0
		while (i < entries.size) {
			val first = entries[i]
			if (first.fullSpan) {
				groups.add(listOf(first))
				i++
			} else {
				val next = entries.getOrNull(i + 1)
				if (next != null && !next.fullSpan) {
					groups.add(listOf(first, next))
					i += 2
				} else {
					groups.add(listOf(first))
					i++
				}
			}
		}
		return groups
	}

	private fun measureEntryHeight(entry: RowEntry, cellInnerW: Float, padY: Float, navH: Float): Float =
		when (entry.kind) {
			RowEntry.Kind.CONTROL -> (entry.node?.measureHeight(cellInnerW) ?: UiTokens.CONTROL_H) + padY * 2f
			RowEntry.Kind.NAV_ROW, RowEntry.Kind.ACTION_ROW -> navH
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
		return h + effectiveHeaderGap()
	}

	override fun measureHeight(availableWidth: Float): Float {
		val cols = effectiveColumns(availableWidth)
		val padX = effectivePadX()
		val padY = effectiveRowPadY()
		val outerY = effectiveOuterPadY()
		val navH = effectiveNavRowH()
		val fullInnerW = (availableWidth - padX * 2f).coerceAtLeast(16f)
		val halfCellW = ((availableWidth - padX * 2f - TWO_COL_GAP) * 0.5f).coerceAtLeast(16f)
		val vis = visibleRows()
		if (vis.isEmpty()) return headerBlockHeight(availableWidth) + 28f

		val groups = packEntryGroups(vis, cols)
		var cardH = 0f
		for (group in groups) {
			val isFull = cols == 1 || (group.size == 1 && group[0].fullSpan)
			val cellW = if (isFull) fullInnerW else halfCellW
			var bandH = 0f
			for (entry in group) {
				bandH = maxOf(bandH, measureEntryHeight(entry, cellW, padY, navH))
			}
			cardH += bandH
		}
		return headerBlockHeight(availableWidth) + cardH + outerY * 2f
	}

	override fun layout(bounds: Rect) {
		super.layout(bounds)
		val cols = effectiveColumns(bounds.width)
		activeColumns = cols
		val padX = effectivePadX()
		val padY = effectiveRowPadY()
		val outerY = effectiveOuterPadY()
		val navH = effectiveNavRowH()
		val hh = headerBlockHeight(bounds.width)
		val cardH = (bounds.height - hh).coerceAtLeast(24f)
		cardRect = Rect(bounds.x, bounds.y + hh, bounds.width, cardH)

		for (row in rows) {
			if (row.kind == RowEntry.Kind.CONTROL && row.node?.visible != true) {
				row.rowRect = Rect.EMPTY
			}
		}

		val vis = visibleRows()
		val groups = packEntryGroups(vis, cols)
		val bands = ArrayList<VisualRowBand>(groups.size)
		val fullInnerW = (cardRect.width - padX * 2f).coerceAtLeast(16f)
		val halfOuterW = cardRect.width * 0.5f
		val halfInnerW = ((cardRect.width - padX * 2f - TWO_COL_GAP) * 0.5f).coerceAtLeast(16f)
		var curY = cardRect.y + outerY

		for (group in groups) {
			val isFull = cols == 1 || (group.size == 1 && group[0].fullSpan)
			val cellInnerW = if (isFull) fullInnerW else halfInnerW
			var bandH = 0f
			for (entry in group) {
				bandH = maxOf(bandH, measureEntryHeight(entry, cellInnerW, padY, navH))
			}

			if (isFull) {
				val entry = group[0]
				entry.rowRect = Rect(cardRect.x, curY, cardRect.width, bandH)
				if (entry.kind == RowEntry.Kind.CONTROL) {
					val node = entry.node!!
					val ch = node.measureHeight(fullInnerW)
					val cy = curY + (bandH - ch) * 0.5f
					node.layout(Rect(cardRect.x + padX, cy, fullInnerW, ch))
				}
			} else {
				for ((colIdx, entry) in group.withIndex()) {
					val cellOuterX = cardRect.x + colIdx * halfOuterW
					entry.rowRect = Rect(cellOuterX, curY, halfOuterW, bandH)
					if (entry.kind == RowEntry.Kind.CONTROL) {
						val node = entry.node!!
						val ch = node.measureHeight(halfInnerW)
						val cy = curY + (bandH - ch) * 0.5f
						val innerX = if (colIdx == 0) {
							cardRect.x + padX
						} else {
							cardRect.x + padX + halfInnerW + TWO_COL_GAP
						}
						node.layout(Rect(innerX, cy, halfInnerW, ch))
					}
				}
			}

			bands.add(VisualRowBand(group, curY, bandH, isTwoColPair = !isFull && group.size == 2))
			curY += bandH
		}
		layoutBands = bands
	}

	override fun onRender(ctx: UiContext) {
		val r = ctx.renderer
		val t = ctx.theme
		val padX = effectivePadX()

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
		for ((bandIdx, band) in layoutBands.withIndex()) {
			for (row in band.entries) {
				renderRowEntry(ctx, row, padX, bodyLineH, hoverInset)
			}
			// 双列并排时绘制一条极淡优雅的垂直中缝细线
			if (band.isTwoColPair) {
				val midX = cardRect.centerX
				val vPad = 4f
				val vH = (band.bandHeight - vPad * 2f).coerceAtLeast(6f)
				r.drawHairline(midX, band.bandY + vPad, 0.75f, vH, ColorUtil.multiplyAlpha(t.separator, 0.58f))
			}
			// 行间水平细分割线
			if (bandIdx < layoutBands.lastIndex) {
				r.drawHairline(
					cardRect.x + padX,
					band.bandY + band.bandHeight,
					cardRect.width - padX * 2f,
					1f,
					ColorUtil.multiplyAlpha(t.separator, 0.72f),
				)
			}
		}

		// 可选列对齐基准参考线（供「UI 设计规范」页现场验证 1px 级铅垂共线）
		if (showAlignmentGuides && activeColumns == 1 && cBox.height > 12f) {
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

	private fun renderRowEntry(
		ctx: UiContext,
		row: RowEntry,
		padX: Float,
		bodyLineH: Float,
		hoverInset: Float,
	) {
		val r = ctx.renderer
		val t = ctx.theme
		val rr = row.rowRect
		if (rr.isEmpty) return

		val isInteractiveRow = row.kind != RowEntry.Kind.CONTROL && row.onTap != null
		val isHover = isInteractiveRow && ctx.pointerAllowed && rr.contains(ctx.mouseX, ctx.mouseY)
		row.hoverAnim.setTarget(if (isHover) 1f else 0f)
		val hp = row.hoverAnim.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)
		if (hp > 0.02f) {
			r.drawSquircleRect(
				rr.x + hoverInset,
				rr.y + 2f,
				(rr.width - hoverInset * 2f).coerceAtLeast(4f),
				(rr.height - 4f).coerceAtLeast(4f),
				t.controlRadius,
				ColorUtil.multiplyAlpha(t.cardHoverBg, hp * 0.85f),
			)
		}

		when (row.kind) {
			RowEntry.Kind.NAV_ROW -> {
				var tx = rr.x + padX
				row.navIcon?.let { ic ->
					val iconCol = ColorUtil.mix(t.textSecondary, t.textPrimary, hp)
					val iconSize = if (compact) UiTokens.ICON_SM else UiTokens.ICON_MD
					r.drawIcon(ic, tx + iconSize * 0.5f, rr.centerY, iconSize, iconCol)
					tx += iconSize + (if (compact) 7f else UiTokens.ICON_TEXT_GAP)
				}
				val chevronX = rr.right - padX - 2f
				val valStr = row.navValue
				val valW = if (valStr.isNotEmpty()) r.styledTextWidth(valStr, TextStyle.CAPTION) else 0f
				val valAreaW = if (valStr.isNotEmpty()) valW + 8f else 0f
				val rightStop = if (row.onTap != null) chevronX - 8f else rr.right - padX
				val titleAvail = (rightStop - tx - valAreaW).coerceAtLeast(24f)
				val ty = rr.y + (rr.height - bodyLineH) * 0.5f
				r.drawStyledText(ctx.ellipsize(row.navTitle, titleAvail), tx, ty, TextStyle.BODY, t.textPrimary)
				if (valStr.isNotEmpty()) {
					r.drawStyledText(
						valStr,
						rightStop - valW,
						rr.y + (rr.height - r.styledLineHeight(TextStyle.CAPTION)) * 0.5f,
						TextStyle.CAPTION,
						t.textSecondary,
					)
				}
				if (row.onTap != null) {
					val chevCol = ColorUtil.mix(t.textMuted, t.textSecondary, hp)
					UiIcons.drawChevronRight(r, chevronX, rr.centerY, 6.2f, chevCol)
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

	companion object {
		private const val TWO_COL_GAP = 12f
	}
}
