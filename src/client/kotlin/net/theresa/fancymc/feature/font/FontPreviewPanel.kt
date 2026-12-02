package net.theresa.fancymc.feature.font

import net.theresa.fancymc.config.ClarityMode
import net.theresa.fancymc.core.Rect
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiNode
import net.theresa.fancymc.font.HdFontConfig
import net.theresa.fancymc.font.HdFontEngine
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.render.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 原生字体接管模块的实时双明暗对比样张与渲染状态面板。
 *
 * - 上半区：浅色 `Slate-50` 与深色 `Slate-900` 双对比卡，覆盖五级字号与中英数字混排，方便调参即时验收清晰度与字重；
 * - 下半区：2×3 无框柔和色块状态格，直观展示当前光栅像素、图集占用、字形缓存、命中率、耗时与缺字回退。
 */
class FontPreviewPanel : UiNode() {
	init {
		preferredHeight = 232f
	}

	override fun measureHeight(availableWidth: Float): Float = preferredHeight

	override fun matchesFilter(queryLower: String): Boolean =
		super.matchesFilter(queryLower) ||
			I18n.tr("fancyminecraft.feature.native_font.preview.light_tag").lowercase().contains(queryLower) ||
			I18n.tr("fancyminecraft.feature.native_font.preview.dark_tag").lowercase().contains(queryLower)

	override fun onRender(ctx: UiContext) {
		val r = ctx.renderer
		val t = ctx.theme
		val stats = HdFontEngine.telemetry()

		val gap = 8f
		val halfW = ((bounds.width - gap) * 0.5f).coerceAtLeast(110f)
		val cardH = 118f
		val leftCard = Rect(bounds.x, bounds.y, halfW, cardH)
		val rightCard = Rect(leftCard.right + gap, bounds.y, halfW, cardH)

		// 上左：浅色 Cool Slate 对比卡片（遵循 PDF 规范，绝不使用刺眼 #000000）
		r.drawSquircleRect(leftCard.x, leftCard.y, leftCard.width, leftCard.height, t.surfaceRadius, LIGHT_CARD_BG)
		r.drawSquircleBorder(leftCard.x, leftCard.y, leftCard.width, leftCard.height, t.surfaceRadius, 0.6f, LIGHT_CARD_BORDER)

		r.pushScissor(leftCard)
		var ly = leftCard.y + 8f
		val lx = leftCard.x + 11f
		val lw = leftCard.width - 22f
		r.drawStyledText(I18n.tr("fancyminecraft.feature.native_font.preview.light_tag"), lx, ly, TextStyle.CAPTION, LIGHT_ACCENT)
		ly += 13f
		drawFitLine(ctx, I18n.tr("fancyminecraft.feature.native_font.preview.sample_large"), lx, ly, lw, TextStyle.LARGE_TITLE, LIGHT_TEXT_PRIMARY)
		ly += 21f
		drawFitLine(ctx, I18n.tr("fancyminecraft.feature.native_font.preview.sample_title"), lx, ly, lw, TextStyle.TITLE, LIGHT_TEXT_HEADLINE)
		ly += 17f
		drawFitLine(ctx, I18n.tr("fancyminecraft.feature.native_font.preview.sample_headline"), lx, ly, lw, TextStyle.HEADLINE, LIGHT_TEXT_STRONG)
		ly += 15f
		drawFitLine(ctx, I18n.tr("fancyminecraft.feature.native_font.preview.sample_body"), lx, ly, lw, TextStyle.BODY, LIGHT_TEXT_SECONDARY)
		ly += 14f
		drawFitLine(ctx, I18n.tr("fancyminecraft.feature.native_font.preview.sample_caption"), lx, ly, lw, TextStyle.CAPTION, LIGHT_TEXT_MUTED)
		r.popScissor()

		// 上右：深色 Slate-900 对比卡片
		r.drawSquircleRect(rightCard.x, rightCard.y, rightCard.width, rightCard.height, t.surfaceRadius, DARK_CARD_BG)
		r.drawSquircleBorder(rightCard.x, rightCard.y, rightCard.width, rightCard.height, t.surfaceRadius, 0.6f, DARK_CARD_BORDER)

		r.pushScissor(rightCard)
		var ry = rightCard.y + 8f
		val rx = rightCard.x + 11f
		val rw = rightCard.width - 22f
		r.drawStyledText(I18n.tr("fancyminecraft.feature.native_font.preview.dark_tag"), rx, ry, TextStyle.CAPTION, DARK_ACCENT)
		ry += 13f
		drawFitLine(ctx, I18n.tr("fancyminecraft.feature.native_font.preview.dark_large"), rx, ry, rw, TextStyle.LARGE_TITLE, DARK_TEXT_PRIMARY)
		ry += 21f
		drawFitLine(ctx, I18n.tr("fancyminecraft.feature.native_font.preview.dark_title"), rx, ry, rw, TextStyle.TITLE, DARK_TEXT_HEADLINE)
		ry += 17f
		drawFitLine(ctx, I18n.tr("fancyminecraft.feature.native_font.preview.dark_headline"), rx, ry, rw, TextStyle.HEADLINE, DARK_TEXT_STRONG)
		ry += 15f
		val darkBody = I18n.tr("fancyminecraft.feature.native_font.preview.dark_body", stats.rasterPixelSize, stats.guiScale)
		drawFitLine(ctx, darkBody, rx, ry, rw, TextStyle.BODY, DARK_TEXT_SECONDARY)
		ry += 14f
		drawFitLine(ctx, I18n.tr("fancyminecraft.feature.native_font.preview.dark_caption"), rx, ry, rw, TextStyle.CAPTION, DARK_TEXT_MUTED)
		r.popScissor()

		// 下半区：2×3 无框柔和色块运行指标
		val gridY = bounds.y + cardH + 8f
		val cellGap = 7f
		val cols = 3
		val cellW = (bounds.width - cellGap * (cols - 1)) / cols.toFloat()
		val cellH = 48f

		val pageSizeMb = ((stats.atlasPageSize.toLong() * stats.atlasPageSize.toLong() * stats.atlasPageCount) / (1024.0 * 1024.0))
			.roundToInt()
			.coerceAtLeast(1)
		val occPct = (stats.averageOccupancy * 100f).roundToInt().coerceIn(0, 100)
		val hitPct = String.format(Locale.ROOT, "%.1f%%", stats.cacheHitRate * 100f)
		val avgUs = I18n.tr("fancyminecraft.feature.native_font.preview.unit_us", stats.avgRasterizeMicros.roundToInt())
		val modeTag = if (stats.clarityMode == ClarityMode.SUBPIXEL_4X_1X) {
			I18n.tr("fancyminecraft.feature.native_font.preview.mode_subpixel")
		} else {
			I18n.tr("fancyminecraft.feature.native_font.preview.mode_mipmap", stats.mipLevels)
		}

		val metrics = listOf(
			Triple(
				I18n.tr("fancyminecraft.feature.native_font.preview.m_size"),
				if (HdFontConfig.enabled) I18n.tr("fancyminecraft.feature.native_font.preview.unit_px", stats.rasterPixelSize)
				else I18n.tr("fancyminecraft.common.off"),
				"${stats.activePrimaryName} (${stats.guiScale}x)",
			),
			Triple(
				I18n.tr("fancyminecraft.feature.native_font.preview.m_atlas", stats.atlasPageSize),
				I18n.tr("fancyminecraft.feature.native_font.preview.m_atlas_val", stats.atlasPageCount, pageSizeMb),
				I18n.tr("fancyminecraft.feature.native_font.preview.m_atlas_sub", modeTag, occPct),
			),
			Triple(
				I18n.tr("fancyminecraft.feature.native_font.preview.m_cached"),
				I18n.tr("fancyminecraft.feature.native_font.preview.m_cached_val", stats.cachedGlyphCount),
				I18n.tr("fancyminecraft.feature.native_font.preview.m_cached_sub", stats.loadedFaceCount),
			),
			Triple(
				I18n.tr("fancyminecraft.feature.native_font.preview.m_hit"),
				hitPct,
				I18n.tr("fancyminecraft.feature.native_font.preview.m_hit_sub"),
			),
			Triple(
				I18n.tr("fancyminecraft.feature.native_font.preview.m_time"),
				avgUs,
				I18n.tr("fancyminecraft.feature.native_font.preview.m_time_sub"),
			),
			Triple(
				I18n.tr("fancyminecraft.feature.native_font.preview.m_miss"),
				stats.missingFallbackCount.toString(),
				I18n.tr("fancyminecraft.feature.native_font.preview.m_miss_sub"),
			),
		)

		val tileBg = t.tileBg
		for ((i, m) in metrics.withIndex()) {
			val col = i % cols
			val row = i / cols
			val mx = bounds.x + col * (cellW + cellGap)
			val my = gridY + row * (cellH + cellGap)

			r.drawSquircleRect(mx, my, cellW, cellH, t.controlRadius, tileBg)

			val pad = 8.5f
			val mw = cellW - pad * 2f
			val valCol = if (i == 3) t.accent else t.textPrimary
			r.drawStyledText(ctx.ellipsize(m.first, mw), mx + pad, my + 6f, TextStyle.CAPTION, t.textSecondary)
			r.drawStyledText(ctx.ellipsize(m.second, mw), mx + pad, my + 18.5f, TextStyle.HEADLINE, valCol)
			r.drawStyledText(ctx.ellipsize(m.third, mw), mx + pad, my + 34.5f, TextStyle.CAPTION, t.textMuted)
		}
	}

	private fun drawFitLine(
		ctx: UiContext,
		text: String,
		x: Float,
		y: Float,
		maxWidth: Float,
		style: TextStyle,
		argb: Int,
	) {
		val scaledWidth = (maxWidth * (TextStyle.BODY.ptScale / style.ptScale)).coerceAtLeast(16f)
		ctx.renderer.drawStyledText(ctx.ellipsize(text, scaledWidth), x, y, style, argb)
	}

	private companion object {
		const val LIGHT_CARD_BG = 0xFFF8FAFC.toInt()
		const val LIGHT_CARD_BORDER = 0xFFE2E8F0.toInt()
		const val LIGHT_ACCENT = 0xFF2563EB.toInt()
		const val LIGHT_TEXT_PRIMARY = 0xFF0F172A.toInt()
		const val LIGHT_TEXT_HEADLINE = 0xFF1E293B.toInt()
		const val LIGHT_TEXT_STRONG = 0xFF334155.toInt()
		const val LIGHT_TEXT_SECONDARY = 0xFF475569.toInt()
		const val LIGHT_TEXT_MUTED = 0xFF64748B.toInt()

		const val DARK_CARD_BG = 0xFF0F172A.toInt()
		const val DARK_CARD_BORDER = 0xFF1E293B.toInt()
		const val DARK_ACCENT = 0xFF60A5FA.toInt()
		const val DARK_TEXT_PRIMARY = 0xFFF8FAFC.toInt()
		const val DARK_TEXT_HEADLINE = 0xFFE2E8F0.toInt()
		const val DARK_TEXT_STRONG = 0xFFCBD5E1.toInt()
		const val DARK_TEXT_SECONDARY = 0xFF94A3B8.toInt()
		const val DARK_TEXT_MUTED = 0xFF64748B.toInt()
	}
}
