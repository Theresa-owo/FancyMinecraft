package net.theresa.fancymc.demo

import net.theresa.fancymc.config.ClarityMode
import net.theresa.fancymc.core.Rect
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiNode
import net.theresa.fancymc.font.HdFontConfig
import net.theresa.fancymc.font.HdFontEngine
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.render.ColorUtil
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.theme.UiTokens
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 4-Phase 亚像素高清字体实时多字号样张与引擎性能遥测画布。
 *
 * - 上半区：浅色/深色双对比样张（测试多字号 `LARGE_TITLE`、`TITLE`、`HEADLINE`、`BODY`、`CAPTION` 与双极字重感知补偿）；
 * - 下半区：2×3 实时 GPU 图集/缓存命中率/平均光栅耗时/缺字防呆遥测面板。
 */
class FontStudioCanvas : UiNode() {
	init {
		preferredHeight = 232f
	}

	override fun measureHeight(availableWidth: Float): Float = preferredHeight

	override fun onRender(ctx: UiContext) {
		val r = ctx.renderer
		val t = ctx.theme
		val stats = HdFontEngine.telemetry()

		val gap = 8f
		val halfW = ((bounds.width - gap) * 0.5f).coerceAtLeast(110f)
		val cardH = 118f
		val leftCard = Rect(bounds.x, bounds.y, halfW, cardH)
		val rightCard = Rect(leftCard.right + gap, bounds.y, halfW, cardH)

		// 上左：浅色卡片样张（采用 Refactoring UI Cool Slate 灰阶，摒弃刺眼纯黑 #000000）
		val lightCardBg = 0xFFF8FAFC.toInt()
		r.drawSquircleRect(leftCard.x, leftCard.y, leftCard.width, leftCard.height, t.surfaceRadius, lightCardBg)
		r.drawSquircleBorder(leftCard.x, leftCard.y, leftCard.width, leftCard.height, t.surfaceRadius, 0.6f, 0xFFE2E8F0.toInt())

		var ly = leftCard.y + 8f
		val lx = leftCard.x + 11f
		val lw = leftCard.width - 22f
		r.drawStyledText(I18n.tr("font.canvas.light_tag"), lx, ly, TextStyle.CAPTION, 0xFF2563EB.toInt())
		ly += 13f
		r.drawStyledText(ctx.ellipsize("AaBb 思源雅黑 128 FPS", lw), lx, ly, TextStyle.LARGE_TITLE, 0xFF0F172A.toInt())
		ly += 21f
		r.drawStyledText(ctx.ellipsize("Title · 标题层级 llIil1 0Oo", lw), lx, ly, TextStyle.TITLE, 0xFF1E293B.toInt())
		ly += 17f
		r.drawStyledText(ctx.ellipsize("Headline · 细线竖画均匀对齐检测", lw), lx, ly, TextStyle.HEADLINE, 0xFF334155.toInt())
		ly += 15f
		r.drawStyledText(ctx.ellipsize("Body · Subpixel 4-Phase (0/0.25/0.5/0.75 px)", lw), lx, ly, TextStyle.BODY, 0xFF475569.toInt())
		ly += 14f
		r.drawStyledText(ctx.ellipsize("Caption · 10:25:48 [Info] XYZ: -124, 64, 512", lw), lx, ly, TextStyle.CAPTION, 0xFF64748B.toInt())

		// 上右：深色卡片样张（Slate-900 深岩色板）
		val darkCardBg = 0xFF0F172A.toInt()
		r.drawSquircleRect(rightCard.x, rightCard.y, rightCard.width, rightCard.height, t.surfaceRadius, darkCardBg)
		r.drawSquircleBorder(rightCard.x, rightCard.y, rightCard.width, rightCard.height, t.surfaceRadius, 0.6f, 0xFF1E293B.toInt())

		var ry = rightCard.y + 8f
		val rx = rightCard.x + 11f
		val rw = rightCard.width - 22f
		r.drawStyledText(I18n.tr("font.canvas.dark_tag"), rx, ry, TextStyle.CAPTION, 0xFF60A5FA.toInt())
		ry += 13f
		r.drawStyledText(ctx.ellipsize("Singleplayer · 多人游戏", rw), rx, ry, TextStyle.LARGE_TITLE, 0xFFF8FAFC.toInt())
		ry += 21f
		r.drawStyledText(ctx.ellipsize("Title · Bipolar Shader 消胀", rw), rx, ry, TextStyle.TITLE, 0xFFE2E8F0.toInt())
		ry += 17f
		r.drawStyledText(ctx.ellipsize("Headline · 单色与彩色 §a绿 §b青 §e金 §d粉", rw), rx, ry, TextStyle.HEADLINE, 0xFFCBD5E1.toInt())
		ry += 15f
		r.drawStyledText(ctx.ellipsize("Body · 物理像素锁 ${stats.rasterPixelSize}px (GUI ${stats.guiScale}x)", rw), rx, ry, TextStyle.BODY, 0xFF94A3B8.toInt())
		ry += 14f
		r.drawStyledText(ctx.ellipsize("Caption · §7灰字防丢失 Alpha 无硬切边测试 0123456789", rw), rx, ry, TextStyle.CAPTION, 0xFF64748B.toInt())

		// 下半区：2×3 实时遥测网格卡片
		val gridY = bounds.y + cardH + 8f
		val cellGap = 7f
		val cols = 3
		val cellW = (bounds.width - cellGap * (cols - 1)) / cols.toFloat()
		val cellH = 48f

		val pageSizeMb = ((stats.atlasPageSize.toLong() * stats.atlasPageSize.toLong() * stats.atlasPageCount) / (1024.0 * 1024.0)).roundToInt().coerceAtLeast(1)
		val occPct = (stats.averageOccupancy * 100f).roundToInt().coerceIn(0, 100)
		val hitPct = String.format(Locale.ROOT, "%.1f%%", stats.cacheHitRate * 100f)
		val avgUs = String.format(Locale.ROOT, "%.0f µs", stats.avgRasterizeMicros)
		val modeTag = if (stats.clarityMode == ClarityMode.SUBPIXEL_4X_1X) "4-Phase 1:1" else "MIP x${stats.mipLevels}"

		val metrics = listOf(
			Triple(
				I18n.tr("font.canvas.m_size"),
				if (HdFontConfig.enabled) "${stats.rasterPixelSize}px" else I18n.tr("font.canvas.off"),
				"${stats.activePrimaryName} (${stats.guiScale}x)",
			),
			Triple(
				I18n.tr("font.canvas.m_atlas", stats.atlasPageSize),
				I18n.tr("font.canvas.m_atlas_val", stats.atlasPageCount, pageSizeMb),
				I18n.tr("font.canvas.m_atlas_sub", modeTag, occPct),
			),
			Triple(
				I18n.tr("font.canvas.m_cached"),
				I18n.tr("font.canvas.m_cached_val", stats.cachedGlyphCount),
				I18n.tr("font.canvas.m_cached_sub", stats.loadedFaceCount),
			),
			Triple(
				I18n.tr("font.canvas.m_hit"),
				hitPct,
				I18n.tr("font.canvas.m_hit_sub"),
			),
			Triple(
				I18n.tr("font.canvas.m_time"),
				avgUs,
				I18n.tr("font.canvas.m_time_sub"),
			),
			Triple(
				I18n.tr("font.canvas.m_miss"),
				stats.missingFallbackCount.toString(),
				I18n.tr("font.canvas.m_miss_sub"),
			),
		)

		val tileBg = t.tileBg
		for ((i, m) in metrics.withIndex()) {
			val col = i % cols
			val row = i / cols
			val mx = bounds.x + col * (cellW + cellGap)
			val my = gridY + row * (cellH + cellGap)

			// Refactoring UI: 用柔和无框色块与清晰字重/色阶对比替代拥挤网格框线（主数值用 textPrimary，仅核心命中率点缀强调色）
			r.drawSquircleRect(mx, my, cellW, cellH, t.controlRadius, tileBg)

			val pad = 8.5f
			val mw = cellW - pad * 2f
			val valCol = if (i == 3) t.accent else t.textPrimary
			r.drawStyledText(ctx.ellipsize(m.first, mw), mx + pad, my + 6f, TextStyle.CAPTION, t.textSecondary)
			r.drawStyledText(ctx.ellipsize(m.second, mw), mx + pad, my + 18.5f, TextStyle.HEADLINE, valCol)
			r.drawStyledText(ctx.ellipsize(m.third, mw), mx + pad, my + 34.5f, TextStyle.CAPTION, t.textMuted)
		}
	}
}
