package net.theresa.fancymc.demo

import net.theresa.fancymc.core.Rect
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiNode
import net.theresa.fancymc.render.ColorUtil
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.render.UiIcon
import net.theresa.fancymc.render.UiRenderer
import net.theresa.fancymc.theme.UiTokens
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 「UI 设计规范」四大实时可视化蓝图画布：
 * 1. [SpacingBoxModelCanvas]：标准间距阶梯标尺与窗口/卡片盒模型解剖图；
 * 2. [ConcentricRadiiCanvas]：数学同心连续圆角放大象限与五级半径对照；
 * 3. [ElevationPaletteCanvas]：五级物理 Z 轴景深阶梯（含实时 HEX 与相对亮度 L）与语义色板；
 * 4. [TypographyIconGridCanvas]：五级排版字阶基线尺与 20 枚解析 SDF 矢量图标光学网格。
 */
internal object SpecDrawHelper {
	fun drawHMeasure(r: UiRenderer, x0: Float, x1: Float, y: Float, col: Int, label: String? = null) {
		val left = minOf(x0, x1)
		val w = (kotlin.math.abs(x1 - x0)).coerceAtLeast(1f)
		r.drawHairline(left, y, w, 0.8f, col)
		r.drawHairline(left, y - 2.6f, 0.8f, 5.2f, col)
		r.drawHairline(left + w - 0.8f, y - 2.6f, 0.8f, 5.2f, col)
		if (!label.isNullOrEmpty()) {
			r.drawCenteredStyledText(label, left + w * 0.5f, y - 10.5f, TextStyle.CAPTION, col)
		}
	}

	fun drawVMeasure(r: UiRenderer, x: Float, y0: Float, y1: Float, col: Int, label: String? = null) {
		val top = minOf(y0, y1)
		val h = (kotlin.math.abs(y1 - y0)).coerceAtLeast(1f)
		r.drawHairline(x, top, 0.8f, h, col)
		r.drawHairline(x - 2.6f, top, 5.2f, 0.8f, col)
		r.drawHairline(x - 2.6f, top + h - 0.8f, 5.2f, 0.8f, col)
		if (!label.isNullOrEmpty()) {
			r.drawStyledText(label, x + 4f, top + (h - r.styledLineHeight(TextStyle.CAPTION)) * 0.5f, TextStyle.CAPTION, col)
		}
	}

	fun hexRgb(argb: Int): String = String.format(Locale.ROOT, "#%06X", argb and 0xFFFFFF)
}

/**
 * 模块 1：标准间距阶梯尺（2px ~ 18px）与双栏布局盒模型像素解剖图。
 */
class SpacingBoxModelCanvas(
	private val showRedlines: () -> Boolean,
) : UiNode() {
	private data class ScaleSpec(val px: Float, val name: String)

	private val specs = listOf(
		ScaleSpec(2f, "Sub Gap"),
		ScaleSpec(UiTokens.POPOVER_PAD, "Popover"),
		ScaleSpec(UiTokens.CARD_ROW_PAD_Y, "Row Pad"),
		ScaleSpec(UiTokens.CONTROL_GAP, "Ctrl Gap"),
		ScaleSpec(UiTokens.CARD_PAD_X, "Card Pad"),
		ScaleSpec(UiTokens.PAGE_PAD_Y, "Page Y"),
		ScaleSpec(UiTokens.PAGE_PAD_X, "Page X"),
		ScaleSpec(UiTokens.SECTION_GAP, "Section"),
	)

	init {
		preferredHeight = 164f
	}

	override fun measureHeight(availableWidth: Float): Float = preferredHeight

	override fun onRender(ctx: UiContext) {
		val r = ctx.renderer
		val t = ctx.theme
		val redlines = showRedlines()
		val pink = if (t.lightTheme) 0xFFE11D48.toInt() else 0xFFFB7185.toInt()
		val cyan = if (t.lightTheme) 0xFF0284C7.toInt() else 0xFF38BDF8.toInt()

		// 1. 上半区：2×4 间距令牌阶梯卡
		val cols = 4
		val gap = 6f
		val cellW = (bounds.width - gap * (cols - 1)) / cols.toFloat()
		val cellH = 27f
		val bodyH = r.styledLineHeight(TextStyle.BODY_MEDIUM)
		val capH = r.styledLineHeight(TextStyle.CAPTION)

		for ((idx, sp) in specs.withIndex()) {
			val col = idx % cols
			val row = idx / cols
			val cx = bounds.x + col * (cellW + gap)
			val cy = bounds.y + row * (cellH + 5f)
			r.drawSquircleRect(cx, cy, cellW, cellH, t.innerControlRadius, t.tileBg)

			val barW = (sp.px * 1.3f).coerceIn(3f, 24f)
			val bx = cx + 7f
			val by = cy + (cellH - 12f) * 0.5f
			r.drawRoundedRect(bx, by, barW, 12f, 2f, ColorUtil.withAlpha(pink, if (t.lightTheme) 48 else 72))
			r.drawHairline(bx, by, 1f, 12f, pink)
			r.drawHairline(bx + barW - 1f, by, 1f, 12f, pink)

			val tx = bx + barW + 7f
			val pxLabel = if (sp.px == sp.px.roundToInt().toFloat()) "${sp.px.roundToInt()} px" else "${sp.px} px"
			r.drawStyledText(pxLabel, tx, cy + 3.5f, TextStyle.BODY_MEDIUM, t.textPrimary)
			r.drawStyledText(ctx.ellipsize(sp.name, (cx + cellW - tx - 4f).coerceAtLeast(16f)), tx, cy + 3.5f + bodyH + 0.5f, TextStyle.CAPTION, t.textMuted)
		}

		// 2. 下半区：工作台解剖盒模型图
		val diagY = bounds.y + 66f
		val diagH = 98f
		r.drawSquircleRect(bounds.x, diagY, bounds.width, diagH, t.surfaceRadius, t.canvasBg)
		r.drawSquircleBorder(bounds.x, diagY, bounds.width, diagH, t.surfaceRadius, UiTokens.BORDER_HAIRLINE, t.border)

		val winPadX = 10f
		val winPadY = 8f
		val wx = bounds.x + winPadX
		val wy = diagY + winPadY
		val ww = bounds.width - winPadX * 2f
		val wh = diagH - winPadY * 2f
		r.drawSquircleRect(wx, wy, ww, wh, 8f, t.windowBg)
		r.drawSquircleBorder(wx, wy, ww, wh, 8f, UiTokens.BORDER_HAIRLINE, t.borderStrong)

		// 左侧缩微边栏
		val sideW = (ww * 0.24f).coerceIn(72f, 110f)
		r.drawHairline(wx + sideW, wy + 1f, 1f, wh - 2f, t.separator)
		val sItemX = wx + 6f
		val sItemW = sideW - 12f
		r.drawSquircleRect(sItemX, wy + 10f, sItemW, 12f, 4f, t.controlBg)
		r.drawSquircleRect(sItemX, wy + 27f, sItemW, 13f, 4f, ColorUtil.withAlpha(t.accent, 215))
		r.drawSquircleRect(sItemX, wy + 44f, sItemW, 13f, 4f, ColorUtil.withAlpha(t.cardHoverBg, 180))

		// 右侧内容区两张分组卡片示样
		val contentX = wx + sideW
		val contentW = ww - sideW
		val pagePad = 14f
		val cardX = contentX + pagePad
		val cardW = (contentW - pagePad * 2f).coerceAtLeast(60f)
		val c1Y = wy + 11f
		val c1H = 34f
		val secGap = 14f
		val c2Y = c1Y + c1H + secGap
		val c2H = 22f

		if (redlines) {
			// 页面左右留白 16px 色带与分组间距 18px 色带
			val pinkFill = ColorUtil.withAlpha(pink, if (t.lightTheme) 26 else 38)
			val cyanFill = ColorUtil.withAlpha(cyan, if (t.lightTheme) 28 else 42)
			r.drawRect(contentX, wy + 2f, pagePad, wh - 4f, pinkFill)
			r.drawRect(contentX + contentW - pagePad, wy + 2f, pagePad, wh - 4f, pinkFill)
			r.drawRect(cardX, c1Y + c1H, cardW, secGap, pinkFill)
			r.drawRect(wx, wy + 2f, 6f, wh - 4f, cyanFill)
		}

		r.drawSquircleRect(cardX, c1Y, cardW, c1H, 6f, t.cardBg)
		r.drawSquircleBorder(cardX, c1Y, cardW, c1H, 6f, UiTokens.BORDER_HAIRLINE, t.border)
		val rightColW = cardW * 0.54f
		val ctrlX = cardX + cardW - 10f - rightColW
		r.drawRoundedRect(cardX + 10f, c1Y + 13f, (ctrlX - (cardX + 10f) - 10f).coerceAtLeast(18f), 7f, 3.5f, ColorUtil.withAlpha(t.textMuted, 85))
		r.drawSquircleRect(ctrlX, c1Y + 8f, rightColW, 18f, 4f, t.controlBg)

		r.drawSquircleRect(cardX, c2Y, cardW, c2H, 6f, t.cardBg)
		r.drawSquircleBorder(cardX, c2Y, cardW, c2H, 6f, UiTokens.BORDER_HAIRLINE, t.border)
		r.drawRoundedRect(cardX + 10f, c2Y + 8f, 52f, 6f, 3f, ColorUtil.withAlpha(t.textMuted, 75))
		r.drawSquircleRect(cardX + cardW - 46f, c2Y + 4f, 36f, 14f, 4f, t.accent)

		if (redlines) {
			SpecDrawHelper.drawHMeasure(r, contentX, cardX, c1Y - 1f, pink, "16")
			SpecDrawHelper.drawVMeasure(r, cardX + cardW * 0.42f, c1Y + c1H, c2Y, pink, "SECTION 18px")
			SpecDrawHelper.drawHMeasure(r, cardX, cardX + 10f, c1Y + c1H - 4f, cyan)
			r.drawStyledText("PAD 12×6", cardX + 12f, c1Y + c1H - 4f - capH * 0.5f, TextStyle.CAPTION, cyan)
			SpecDrawHelper.drawHMeasure(r, ctrlX, cardX + cardW - 10f, c1Y + 5f, cyan, "56% Col")
		}
	}
}

/**
 * 模块 2：数学同心连续圆角象限放大图与五级圆角半径表。
 */
class ConcentricRadiiCanvas(
	private val showRedlines: () -> Boolean,
) : UiNode() {
	init {
		preferredHeight = 104f
	}

	override fun measureHeight(availableWidth: Float): Float = preferredHeight

	override fun onRender(ctx: UiContext) {
		val r = ctx.renderer
		val t = ctx.theme
		val redlines = showRedlines()
		val pink = if (t.lightTheme) 0xFFE11D48.toInt() else 0xFFFB7185.toInt()
		val cyan = if (t.lightTheme) 0xFF0284C7.toInt() else 0xFF38BDF8.toInt()

		val leftW = (bounds.width * 0.46f).coerceIn(140f, 220f)
		val stageGap = 6f
		val stageW = (leftW - stageGap) * 0.5f
		val stageH = bounds.height

		// 左 1：窗体 12px = 边距 6px + 控件 6px (2.2x 放大视觉呈现)
		val s1 = Rect(bounds.x, bounds.y, stageW, stageH)
		r.drawSquircleRect(s1.x, s1.y, s1.width, s1.height, t.surfaceRadius, t.canvasBg)
		r.drawSquircleBorder(s1.x, s1.y, s1.width, s1.height, t.surfaceRadius, UiTokens.BORDER_HAIRLINE, t.border)
		r.pushScissor(Rect(s1.x + 1f, s1.y + 1f, s1.width - 2f, s1.height - 2f))
		val zoom = 2.2f
		val ox1 = s1.x + 12f
		val oy1 = s1.y + 12f
		val rWin = t.windowRadius * zoom
		val padWin = UiTokens.WINDOW_CORNER_PAD * zoom
		val rCtrl = t.controlRadius * zoom
		r.drawSquircleRect(ox1, oy1, 140f, 140f, rWin, t.cardBg)
		r.drawSquircleBorder(ox1, oy1, 140f, 140f, rWin, 1.0f, cyan)
		r.drawSquircleRect(ox1 + padWin, oy1 + padWin, 120f, 120f, rCtrl, ColorUtil.withAlpha(t.accent, if (t.lightTheme) 34 else 56))
		r.drawSquircleBorder(ox1 + padWin, oy1 + padWin, 120f, 120f, rCtrl, 1.0f, t.accent)
		if (redlines) {
			val centerX = ox1 + rWin
			val centerY = oy1 + rWin
			r.drawCircle(centerX, centerY, 2.0f, pink)
			r.drawHairline(ox1, centerY, rWin, 0.75f, ColorUtil.withAlpha(pink, 170))
			r.drawHairline(centerX, oy1, 0.75f, rWin, ColorUtil.withAlpha(pink, 170))
			r.drawStyledText("R12 = R6+6", ox1 + padWin + 7f, s1.bottom - 16f, TextStyle.CAPTION, t.textPrimary)
		}
		r.popScissor()

		// 左 2：卡片 9px = 3px + 分段槽 6px (1.5px + 滑块 4.5px)
		val s2 = Rect(s1.right + stageGap, bounds.y, stageW, stageH)
		r.drawSquircleRect(s2.x, s2.y, s2.width, s2.height, t.surfaceRadius, t.canvasBg)
		r.drawSquircleBorder(s2.x, s2.y, s2.width, s2.height, t.surfaceRadius, UiTokens.BORDER_HAIRLINE, t.border)
		r.pushScissor(Rect(s2.x + 1f, s2.y + 1f, s2.width - 2f, s2.height - 2f))
		val zoom2 = 2.4f
		val ox2 = s2.x + 10f
		val oy2 = s2.y + 12f
		val rCard = t.cardRadius * zoom2
		val pCard = UiTokens.POPOVER_PAD * zoom2
		val rSeg = t.controlRadius * zoom2
		val pThumb = 1.5f * zoom2
		val rThumb = t.innerControlRadius * zoom2
		r.drawSquircleRect(ox2, oy2, 140f, 140f, rCard, t.cardBg)
		r.drawSquircleBorder(ox2, oy2, 140f, 140f, rCard, 1.0f, cyan)
		r.drawSquircleRect(ox2 + pCard, oy2 + pCard, 130f, 130f, rSeg, t.controlBg)
		r.drawSquircleBorder(ox2 + pCard, oy2 + pCard, 130f, 130f, rSeg, 0.85f, t.borderStrong)
		r.drawSquircleRect(ox2 + pCard + pThumb, oy2 + pCard + pThumb, 120f, 120f, rThumb, ColorUtil.withAlpha(t.accent, if (t.lightTheme) 42 else 64))
		r.drawSquircleBorder(ox2 + pCard + pThumb, oy2 + pCard + pThumb, 120f, 120f, rThumb, 1.0f, t.accent)
		if (redlines) {
			val cx2 = ox2 + rCard
			val cy2 = oy2 + rCard
			r.drawCircle(cx2, cy2, 2.0f, pink)
			r.drawStyledText("R9/R6/R4.5", ox2 + pCard + pThumb + 6f, s2.bottom - 16f, TextStyle.CAPTION, t.textPrimary)
		}
		r.popScissor()

		// 右侧：5 级标准圆角令牌实时明细表
		val listX = s2.right + 10f
		val listW = (bounds.right - listX).coerceAtLeast(80f)
		val items = listOf(
			Triple("windowRadius", "${t.windowRadius} px", "R6 + pad 6"),
			Triple("cardRadius", "${t.cardRadius} px", "R6 + pad 3"),
			Triple("surfaceRadius", "${t.surfaceRadius} px", "Stage / Canvas"),
			Triple("controlRadius", "${t.controlRadius} px", "Base Control"),
			Triple("innerRadius", "${t.innerControlRadius} px", "R6 - pad 1.5"),
		)
		val rowH = stageH / items.size.toFloat()
		val bodyH = r.styledLineHeight(TextStyle.BODY)
		val capH = r.styledLineHeight(TextStyle.CAPTION)
		for ((i, item) in items.withIndex()) {
			val ry = bounds.y + i * rowH
			if (i % 2 == 0) {
				r.drawSquircleRect(listX, ry + 1f, listW, rowH - 2f, t.innerControlRadius, t.tileBg)
			}
			r.drawStyledText(item.first, listX + 7f, ry + (rowH - bodyH) * 0.5f, TextStyle.BODY, t.textPrimary)
			val formulaW = r.styledTextWidth(item.third, TextStyle.CAPTION)
			r.drawStyledText(item.third, listX + listW - 7f - formulaW, ry + (rowH - capH) * 0.5f, TextStyle.CAPTION, t.textMuted)
			val valW = r.styledTextWidth(item.second, TextStyle.BODY_MEDIUM)
			r.drawStyledText(item.second, (listX + listW - 7f - formulaW - 10f - valW).coerceAtLeast(listX + 82f), ry + (rowH - bodyH) * 0.5f, TextStyle.BODY_MEDIUM, t.accent)
		}
	}
}

/**
 * 模块 3：五级物理 Z 轴景深阶梯（实时计算 HEX 与亮度 L%）与语义色板。
 */
class ElevationPaletteCanvas : UiNode() {
	init {
		preferredHeight = 114f
	}

	override fun measureHeight(availableWidth: Float): Float = preferredHeight

	override fun onRender(ctx: UiContext) {
		val r = ctx.renderer
		val t = ctx.theme

		// 1. 顶部：5 级表面景深横向对比卡
		val levels = listOf(
			"0. Inset" to t.controlBg,
			"1. Window" to t.windowBg,
			"2. Card" to t.cardBg,
			"3. Raised" to t.controlSurface,
			"4. Popover" to t.popoverBg,
		)
		val gap = 6f
		val cardW = (bounds.width - gap * (levels.size - 1)) / levels.size.toFloat()
		val cardH = 62f
		val stageBg = t.canvasBg
		r.drawSquircleRect(bounds.x, bounds.y, bounds.width, cardH + 10f, t.surfaceRadius, stageBg)
		r.drawSquircleBorder(bounds.x, bounds.y, bounds.width, cardH + 10f, t.surfaceRadius, UiTokens.BORDER_HAIRLINE, t.border)

		val innerGap = 5f
		val innerPad = 6f
		val tileW = (bounds.width - innerPad * 2f - innerGap * (levels.size - 1)) / levels.size.toFloat()
		val tileH = cardH - 2f
		val tyBase = bounds.y + 6f
		val titleH = r.styledLineHeight(TextStyle.BODY_MEDIUM)
		val capH = r.styledLineHeight(TextStyle.CAPTION)

		for ((i, pair) in levels.withIndex()) {
			val tx = bounds.x + innerPad + i * (tileW + innerGap)
			val col = pair.second
			val rad = t.controlRadius
			when (i) {
				0 -> UiTokens.drawInsetWell(r, tx, tyBase, tileW, tileH, rad, col, t.border, t)
				1 -> {
					r.drawSquircleRect(tx, tyBase, tileW, tileH, rad, col)
					r.drawSquircleBorder(tx, tyBase, tileW, tileH, rad, UiTokens.BORDER_HAIRLINE, t.border)
				}
				2 -> {
					UiTokens.drawCardShadow(r, tx, tyBase, tileW, tileH, rad, t)
					r.drawSquircleRect(tx, tyBase, tileW, tileH, rad, col)
					r.drawLitSquircleBorder(tx, tyBase, tileW, tileH, rad, UiTokens.BORDER_HAIRLINE, t.border)
				}
				3 -> UiTokens.drawControlSurface(r, tx, tyBase, tileW, tileH, rad, col, t.borderStrong, UiTokens.BORDER_LIT_RIM, litBorder = true, elevated = true, theme = t)
				else -> {
					r.drawElevationShadow(tx, tyBase, tileW, tileH, rad, 5f, ColorUtil.multiplyAlpha(t.shadow, 0.65f))
					r.drawSquircleRect(tx, tyBase, tileW, tileH, rad, col)
					r.drawLitSquircleBorder(tx, tyBase, tileW, tileH, rad, UiTokens.BORDER_LIT_RIM, t.borderStrong)
				}
			}

			val lumPct = (ColorUtil.luminance(col) * 100f).roundToInt()
			r.drawCenteredStyledText(pair.first, tx + tileW * 0.5f, tyBase + 9f, TextStyle.BODY_MEDIUM, t.textPrimary)
			r.drawCenteredStyledText(SpecDrawHelper.hexRgb(col), tx + tileW * 0.5f, tyBase + 11f + titleH + 2f, TextStyle.CAPTION, t.textSecondary)
			r.drawCenteredStyledText("L: $lumPct%", tx + tileW * 0.5f, tyBase + 11f + titleH + 2f + capH + 2f, TextStyle.CAPTION, t.accent)
		}

		// 2. 底部：三级文本色阶 + 四类语义柔和状态胶囊
		val row2Y = bounds.y + cardH + 17f
		val pillH = 16f
		val chips = listOf(
			Triple("Primary ${SpecDrawHelper.hexRgb(t.textPrimary)}", t.tileBg, t.textPrimary),
			Triple("Secondary ${SpecDrawHelper.hexRgb(t.textSecondary)}", t.tileBg, t.textSecondary),
			Triple("Muted ${SpecDrawHelper.hexRgb(t.textMuted)}", t.tileBg, t.textMuted),
		)
		val cW = (bounds.width - gap * 2f) / 3f
		for ((i, ch) in chips.withIndex()) {
			val cx = bounds.x + i * (cW + gap)
			r.drawSquircleRect(cx, row2Y, cW, pillH, t.innerControlRadius, ch.second)
			r.drawCenteredStyledText(ch.first, cx + cW * 0.5f, row2Y + (pillH - capH) * 0.5f, TextStyle.CAPTION, ch.third)
		}

		val row3Y = row2Y + pillH + 5f
		val semList = listOf(
			"Accent" to t.accent,
			"Success" to t.success,
			"Warning" to t.warning,
			"Danger" to t.danger,
		)
		val sW = (bounds.width - gap * 3f) / 4f
		for ((i, sem) in semList.withIndex()) {
			val sx = bounds.x + i * (sW + gap)
			val base = sem.second
			val bg = ColorUtil.withAlpha(base, if (t.lightTheme) 26 else 40)
			val fg = if (t.lightTheme) ColorUtil.mix(base, 0xFF0F172A.toInt(), 0.28f) else ColorUtil.mix(base, 0xFFFFFFFF.toInt(), 0.38f)
			r.drawSquircleRect(sx, row3Y, sW, pillH, t.innerControlRadius, bg)
			r.drawCircle(sx + 9f, row3Y + pillH * 0.5f, 2.5f, base)
			r.drawStyledText("${sem.first} ${SpecDrawHelper.hexRgb(base)}", sx + 15f, row3Y + (pillH - capH) * 0.5f, TextStyle.CAPTION, fg)
		}
	}
}

/**
 * 模块 4：五级排版字阶基线尺与全部 20 枚解析距离场矢量图标光学网格。
 */
class TypographyIconGridCanvas(
	private val showRedlines: () -> Boolean,
) : UiNode() {
	init {
		preferredHeight = 148f
	}

	override fun measureHeight(availableWidth: Float): Float = preferredHeight

	override fun onRender(ctx: UiContext) {
		val r = ctx.renderer
		val t = ctx.theme
		val redlines = showRedlines()
		val pink = if (t.lightTheme) 0x88E11D48.toInt() else 0x88FB7185.toInt()
		val cyan = if (t.lightTheme) 0x780284C7 else 0x8838BDF8.toInt()

		val typeSpecs = listOf(
			Triple(TextStyle.HEADLINE, "HEADLINE · Semibold 1.10x", "界面主标题 Typography 123"),
			Triple(TextStyle.SECTION_TITLE, "SECTION · Semibold 1.02x", "分组卡片标题 Section Header"),
			Triple(TextStyle.BODY_MEDIUM, "MEDIUM · Medium 1.00x", "选中导航与高亮项 Active Item"),
			Triple(TextStyle.BODY, "BODY · Regular 1.00x", "标准表单正文与按钮文案 Control"),
			Triple(TextStyle.CAPTION, "CAPTION · Regular 0.86x", "辅助说明与像素标尺读数 Caption"),
		)

		val rowH = 16.5f
		val capH = r.styledLineHeight(TextStyle.CAPTION)
		for ((i, spec) in typeSpecs.withIndex()) {
			val ry = bounds.y + i * rowH
			val lh = r.styledLineHeight(spec.first)
			val ty = ry + (rowH - lh) * 0.5f
			r.drawStyledText(spec.second, bounds.x, ry + (rowH - capH) * 0.5f, TextStyle.CAPTION, t.textMuted)
			val sampleX = bounds.x + 136f
			val maxSampleW = (bounds.right - sampleX - 42f).coerceAtLeast(40f)
			r.drawStyledText(ctx.ellipsize(spec.third, maxSampleW), sampleX, ty, spec.first, t.textPrimary)

			val lhText = String.format(Locale.ROOT, "%.1fpx", lh)
			val lw = r.styledTextWidth(lhText, TextStyle.CAPTION)
			r.drawStyledText(lhText, bounds.right - lw, ry + (rowH - capH) * 0.5f, TextStyle.CAPTION, t.accent)

			if (redlines) {
				r.drawHairline(sampleX, ty + lh - 1.2f, maxSampleW, 0.65f, pink)
			}
		}

		// 下半区：10×2 全部 20 枚内置矢量图标光学网格
		val gridTop = bounds.y + 88f
		val icons = UiIcon.entries
		val cols = 10
		val gap = 4.5f
		val cellW = (bounds.width - gap * (cols - 1)) / cols.toFloat()
		val cellH = 25f
		for ((idx, ic) in icons.withIndex()) {
			val col = idx % cols
			val row = idx / cols
			val cx = bounds.x + col * (cellW + gap)
			val cy = gridTop + row * (cellH + 5f)
			val cellRect = Rect(cx, cy, cellW, cellH)
			val hoveredCell = ctx.pointerAllowed && cellRect.contains(ctx.mouseX, ctx.mouseY)

			r.drawSquircleRect(cx, cy, cellW, cellH, t.innerControlRadius, if (hoveredCell) t.cardHoverBg else t.tileBg)
			if (hoveredCell) {
				r.drawSquircleBorder(cx, cy, cellW, cellH, t.innerControlRadius, UiTokens.BORDER_HAIRLINE, t.accent)
			}

			val centerX = cellRect.centerX
			val centerY = cellRect.centerY
			if (redlines) {
				val boxHalf = UiTokens.ICON_MD * 0.5f
				r.drawSquircleBorder(centerX - boxHalf, centerY - boxHalf, UiTokens.ICON_MD, UiTokens.ICON_MD, 1.5f, 0.55f, cyan)
				r.drawHairline(centerX - boxHalf - 2f, centerY, UiTokens.ICON_MD + 4f, 0.5f, ColorUtil.multiplyAlpha(pink, 0.55f))
			}
			r.drawIcon(ic, centerX, centerY, UiTokens.ICON_MD, if (hoveredCell) t.accent else t.textPrimary)
		}
	}
}
