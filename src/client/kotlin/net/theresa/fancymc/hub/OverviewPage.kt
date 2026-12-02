package net.theresa.fancymc.hub

import net.theresa.fancymc.animation.AnimatedFloat
import net.theresa.fancymc.core.Rect
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiInput
import net.theresa.fancymc.core.UiNode
import net.theresa.fancymc.dsl.UiBuilder
import net.theresa.fancymc.feature.FancyFeature
import net.theresa.fancymc.feature.FeatureCategory
import net.theresa.fancymc.feature.FeatureHost
import net.theresa.fancymc.feature.FeatureRegistry
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.layout.ContainerNode
import net.theresa.fancymc.layout.GridLayout
import net.theresa.fancymc.render.ColorUtil
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.theme.UiTokens
import kotlin.math.abs

/**
 * 「总览」与一级领域页中的无框悬浮图标单元（Frameless Icon Tile）。
 *
 * 彻底摒弃厚重实心大卡片与右上角突兀 Toggle：
 * - **常态**：零实心背景色块，仅展示 `38×38` 通透玻璃图标座 + 右下角 `5.8px` 语义状态点 + 居中名称 + 极简状态词；
 * - **交互**：左键单击图标直接进入设置页；右键单击任意区域秒速切换启停；
 * - **悬停**：外围轻柔浮现透明微光轮廓（`alpha ≤ 6%`），底部副词平滑淡变为紧凑微动作 `[关闭/开启] · [设置]`；
 * - 悬停态严格锁定原字重，彻底杜绝文字抖动。
 */
class FramelessFeatureTile(
	val feature: FancyFeature,
	private val host: FeatureHost,
) : UiNode() {
	private val tileHoverAnim = AnimatedFloat(0f, UiTokens.HOVER_SPEED)
	private val tilePressAnim = AnimatedFloat(0f, UiTokens.PRESS_SPEED)
	private val stateAnim = AnimatedFloat(if (feature.enabled) 1f else 0f, 11f)
	private val toggleHoverAnim = AnimatedFloat(0f, UiTokens.HOVER_SPEED)
	private val settingsHoverAnim = AnimatedFloat(0f, UiTokens.HOVER_SPEED)

	private var pressingMode: PressMode = PressMode.NONE

	private enum class PressMode {
		NONE,
		TOGGLE_ACTION,
		SETTINGS_ACTION,
		TILE_BODY,
	}

	init {
		preferredHeight = 90f
	}

	override fun measureHeight(availableWidth: Float): Float = preferredHeight

	override fun matchesFilter(queryLower: String): Boolean {
		if (super.matchesFilter(queryLower)) return true
		val meta = feature.meta
		if (meta.id.lowercase().contains(queryLower)) return true
		if (meta.localizedTitle().lowercase().contains(queryLower)) return true
		if (meta.localizedSummary().lowercase().contains(queryLower)) return true
		if (I18n.tr(meta.category.labelKey).lowercase().contains(queryLower)) return true
		return meta.localizedKeywords().any { it.lowercase().contains(queryLower) }
	}

	private fun computeActionRects(box: Rect): Pair<Rect, Rect> {
		val actionH = 15f
		val actionY = box.bottom - actionH - 5.5f
		val availW = (box.width - 12f).coerceAtLeast(52f)
		if (!feature.meta.supportsToggle) {
			val sw = availW.coerceAtMost(58f)
			return Rect.EMPTY to Rect(box.centerX - sw * 0.5f, actionY, sw, actionH)
		}
		val gap = 4f
		val pillW = ((availW - gap) * 0.5f).coerceIn(28f, 44f)
		val totalW = pillW * 2f + gap
		val startX = box.centerX - totalW * 0.5f
		return Rect(startX, actionY, pillW, actionH) to Rect(startX + pillW + gap, actionY, pillW, actionH)
	}

	override fun onRender(ctx: UiContext) {
		val r = ctx.renderer
		val t = ctx.theme
		val isOn = feature.enabled
		val box = UiTokens.snapRectToPixels(bounds.x, bounds.y, bounds.width, bounds.height)
		val (toggleRect, settingsRect) = computeActionRects(box)

		val hovered = isInteractiveAt(ctx, ctx.mouseX, ctx.mouseY)
		val hoverToggle = hovered && feature.meta.supportsToggle && toggleRect.contains(ctx.mouseX, ctx.mouseY)
		val hoverSettings = hovered && settingsRect.contains(ctx.mouseX, ctx.mouseY)

		tileHoverAnim.setTarget(if (hovered) 1f else 0f)
		val hp = tileHoverAnim.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)
		tilePressAnim.setTarget(if (pressingMode == PressMode.TILE_BODY && hovered) 1f else 0f)
		val pp = tilePressAnim.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)
		stateAnim.setTarget(if (isOn || !feature.meta.supportsToggle) 1f else 0f)
		val onP = stateAnim.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)
		toggleHoverAnim.setTarget(if (hoverToggle) 1f else 0f)
		val togHp = toggleHoverAnim.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)
		settingsHoverAnim.setTarget(if (hoverSettings) 1f else 0f)
		val setHp = settingsHoverAnim.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)

		val pressScale = 1f - pp * 0.025f
		val applyScale = abs(pressScale - 1f) > 0.001f

		r.pushPose()
		if (applyScale) {
			r.translate(box.centerX, box.centerY)
			r.scale(pressScale, pressScale)
			r.translate(-box.centerX, -box.centerY)
		}

		// 1. 常态彻底无卡片大色块；仅在悬停时平滑浮现极轻透明微光轮廓
		if (hp > 0.02f) {
			val hoverFill = if (t.lightTheme) {
				ColorUtil.withAlpha(0xFF0F172A.toInt(), (11 * hp).toInt())
			} else {
				ColorUtil.withAlpha(0xFFFFFFFF.toInt(), (14 * hp).toInt())
			}
			val hoverRim = if (t.lightTheme) {
				ColorUtil.withAlpha(0xFF0F172A.toInt(), (24 * hp).toInt())
			} else {
				ColorUtil.withAlpha(0xFFFFFFFF.toInt(), (32 * hp).toInt())
			}
			r.drawSquircleRect(box.x, box.y, box.width, box.height, t.cardRadius, hoverFill)
			r.drawSquircleBorder(box.x, box.y, box.width, box.height, t.cardRadius, UiTokens.BORDER_HAIRLINE, hoverRim)
		}

		// 2. 居中 38×38 通透玻璃图标座（悬停轻微上浮 1.5px）
		val iconSize = 38f
		val iconX = box.centerX - iconSize * 0.5f
		val iconY = box.y + 11f - hp * 1.5f
		val activeAccent = if (t.lightTheme) t.accent else ColorUtil.mix(t.accent, 0xFFFFFFFF.toInt(), 0.16f)

		val iconBgOff = if (t.lightTheme) {
			ColorUtil.withAlpha(0xFF0F172A.toInt(), 11)
		} else {
			ColorUtil.withAlpha(0xFFFFFFFF.toInt(), 10)
		}
		val iconBgOn = if (t.lightTheme) {
			ColorUtil.withAlpha(ColorUtil.mix(0xFFFFFFFF.toInt(), t.accent, 0.09f), 178)
		} else {
			ColorUtil.withAlpha(ColorUtil.mix(0xFFFFFFFF.toInt(), t.accent, 0.22f), 26)
		}
		val iconBg = ColorUtil.lerp(iconBgOff, iconBgOn, onP)
		val iconRimOff = if (t.lightTheme) {
			ColorUtil.withAlpha(0xFF0F172A.toInt(), 24)
		} else {
			ColorUtil.withAlpha(0xFFFFFFFF.toInt(), 22)
		}
		val iconRimOn = ColorUtil.withAlpha(t.accent, if (t.lightTheme) 62 else 88)
		val iconRim = ColorUtil.lerp(iconRimOff, iconRimOn, onP)
		val iconFg = ColorUtil.lerp(t.textMuted, activeAccent, onP)

		r.drawSquircleRect(iconX, iconY, iconSize, iconSize, t.cardRadius, iconBg)
		r.drawSquircleBorder(iconX, iconY, iconSize, iconSize, t.cardRadius, UiTokens.BORDER_HAIRLINE, iconRim)
		r.drawIcon(feature.meta.icon, iconX + iconSize * 0.5f, iconY + iconSize * 0.5f, 18.5f, iconFg)

		// 3. 右下角极简语义状态微点（替代厚重右上角 Toggle，清晰传达开启/关闭状态）
		if (feature.meta.supportsToggle) {
			val dotCx = iconX + iconSize - 2.2f
			val dotCy = iconY + iconSize - 2.2f
			val cutoutCol = ColorUtil.withAlpha(t.windowBg, if (t.lightTheme) 235 else 245)
			r.drawCircle(dotCx, dotCy, 4.1f, cutoutCol)
			if (onP > 0.05f) {
				val onCol = ColorUtil.lerp(ColorUtil.withAlpha(t.textMuted, 130), t.success, onP)
				r.drawCircle(dotCx, dotCy, 2.85f, onCol)
			} else {
				r.drawCircle(dotCx, dotCy, 2.5f, ColorUtil.withAlpha(t.textMuted, 115))
			}
		}

		// 4. 居中功能名（严格锁定 BODY_MEDIUM，绝不因悬停切换字重产生偏移）
		val innerW = (box.width - 12f).coerceAtLeast(36f)
		val titleY = iconY + iconSize + 6.5f
		val titleLineH = r.styledLineHeight(TextStyle.BODY_MEDIUM)
		val titleCol = ColorUtil.lerp(t.textSecondary, t.textPrimary, 0.35f + 0.65f * maxOf(onP, hp))
		r.drawCenteredStyledText(
			ctx.ellipsize(feature.meta.localizedTitle(), innerW),
			box.centerX,
			titleY,
			TextStyle.BODY_MEDIUM,
			titleCol,
		)

		// 5. 底部双态区域：常态紧贴标题下方展示轻柔状态词，悬停交叉淡变为紧凑双微动作 [关闭/开启] · [设置]
		val capLineH = r.styledLineHeight(TextStyle.CAPTION)
		val statusAlpha = (1f - hp * 1.45f).coerceIn(0f, 1f)
		if (statusAlpha > 0.02f) {
			val statusText = when {
				!feature.meta.supportsToggle -> I18n.tr("fancyminecraft.common.settings")
				isOn -> I18n.tr("fancyminecraft.common.on")
				else -> I18n.tr("fancyminecraft.common.off")
			}
			val statusCol = if (isOn || !feature.meta.supportsToggle) {
				ColorUtil.multiplyAlpha(t.textSecondary, statusAlpha * 0.88f)
			} else {
				ColorUtil.multiplyAlpha(t.textMuted, statusAlpha * 0.90f)
			}
			val statusY = titleY + titleLineH + 4.5f
			r.drawCenteredStyledText(statusText, box.centerX, statusY, TextStyle.CAPTION, statusCol)
		}

		val actionAlpha = ((hp - 0.18f) / 0.82f).coerceIn(0f, 1f)
		if (actionAlpha > 0.02f) {
			if (feature.meta.supportsToggle) {
				val togLabel = I18n.tr(if (isOn) "fancyminecraft.common.disable" else "fancyminecraft.common.enable")
				val togFill = if (!isOn) {
					ColorUtil.withAlpha(t.accent, ((if (t.lightTheme) 26 else 40) + (if (t.lightTheme) 18 else 24) * togHp).toInt())
				} else if (t.lightTheme) {
					ColorUtil.withAlpha(0xFF0F172A.toInt(), (14 + 14 * togHp).toInt())
				} else {
					ColorUtil.withAlpha(0xFFFFFFFF.toInt(), (18 + 18 * togHp).toInt())
				}
				val togFg = if (!isOn) activeAccent else ColorUtil.mix(t.textSecondary, t.textPrimary, 0.55f + 0.45f * togHp)
				r.drawSquircleRect(
					toggleRect.x,
					toggleRect.y,
					toggleRect.width,
					toggleRect.height,
					4.5f,
					ColorUtil.multiplyAlpha(togFill, actionAlpha),
				)
				r.drawCenteredStyledText(
					togLabel,
					toggleRect.centerX,
					toggleRect.y + (toggleRect.height - capLineH) * 0.5f,
					TextStyle.CAPTION,
					ColorUtil.multiplyAlpha(togFg, actionAlpha),
				)
			}

			val setFill = if (t.lightTheme) {
				ColorUtil.withAlpha(0xFF0F172A.toInt(), (14 + 14 * setHp).toInt())
			} else {
				ColorUtil.withAlpha(0xFFFFFFFF.toInt(), (18 + 18 * setHp).toInt())
			}
			val setFg = ColorUtil.mix(t.textSecondary, t.textPrimary, 0.65f + 0.35f * setHp)
			r.drawSquircleRect(
				settingsRect.x,
				settingsRect.y,
				settingsRect.width,
				settingsRect.height,
				4.5f,
				ColorUtil.multiplyAlpha(setFill, actionAlpha),
			)
			r.drawCenteredStyledText(
				I18n.tr("fancyminecraft.common.settings"),
				settingsRect.centerX,
				settingsRect.y + (settingsRect.height - capLineH) * 0.5f,
				TextStyle.CAPTION,
				ColorUtil.multiplyAlpha(setFg, actionAlpha),
			)
		}

		r.popPose()
	}

	override fun mouseClicked(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		if (!isInteractiveAt(ctx, mouseX, mouseY)) return false

		// 右键单击任意区域即刻快速切换启用/停用
		if (UiInput.isRightButton(button)) {
			if (feature.meta.supportsToggle) {
				feature.setEnabled(!feature.enabled, host)
				host.requestRebuild()
			}
			return true
		}

		if (!UiInput.isLeftButton(button)) return false
		val box = UiTokens.snapRectToPixels(bounds.x, bounds.y, bounds.width, bounds.height)
		val (toggleRect, settingsRect) = computeActionRects(box)
		pressingMode = when {
			feature.meta.supportsToggle && toggleRect.contains(mouseX, mouseY) -> PressMode.TOGGLE_ACTION
			settingsRect.contains(mouseX, mouseY) -> PressMode.SETTINGS_ACTION
			else -> PressMode.TILE_BODY
		}
		return true
	}

	override fun mouseReleased(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		if (!UiInput.isLeftButton(button) || pressingMode == PressMode.NONE) return false
		val mode = pressingMode
		pressingMode = PressMode.NONE
		if (!isInteractiveAt(ctx, mouseX, mouseY)) return true

		val box = UiTokens.snapRectToPixels(bounds.x, bounds.y, bounds.width, bounds.height)
		val (toggleRect, settingsRect) = computeActionRects(box)
		when (mode) {
			PressMode.TOGGLE_ACTION -> {
				if (feature.meta.supportsToggle && toggleRect.contains(mouseX, mouseY)) {
					feature.setEnabled(!feature.enabled, host)
					host.requestRebuild()
				}
			}
			PressMode.SETTINGS_ACTION -> {
				if (settingsRect.contains(mouseX, mouseY)) {
					host.navigateToFeature(feature.meta.id)
				}
			}
			PressMode.TILE_BODY -> {
				if (!toggleRect.contains(mouseX, mouseY)) {
					host.navigateToFeature(feature.meta.id)
				}
			}
			PressMode.NONE -> {}
		}
		return true
	}
}

/** 轻量无大色块过滤胶囊（仅在「总览」顶栏右侧呈现「全部 / 已启用」）。 */
private class OverviewFilterPills(
	private val enabledOnly: Boolean,
	private val onSelect: (Boolean) -> Unit,
) : UiNode() {
	private val allHover = AnimatedFloat(0f, UiTokens.HOVER_SPEED)
	private val enabledHover = AnimatedFloat(0f, UiTokens.HOVER_SPEED)
	private var allRect = Rect.EMPTY
	private var enabledRect = Rect.EMPTY

	init {
		preferredHeight = 18f
	}

	override fun measureHeight(availableWidth: Float): Float = preferredHeight

	private fun computePillRects(ctx: UiContext): Pair<Rect, Rect> {
		val r = ctx.renderer
		val allText = I18n.tr("fancyminecraft.overview.filter_all")
		val enText = I18n.tr("fancyminecraft.overview.filter_enabled")
		val allW = (r.styledTextWidth(allText, TextStyle.CAPTION) + 14f).coerceAtLeast(34f)
		val enW = (r.styledTextWidth(enText, TextStyle.CAPTION) + 14f).coerceAtLeast(42f)
		val gap = 4f
		val enR = Rect(bounds.right - enW, bounds.y, enW, bounds.height)
		val allR = Rect(enR.x - gap - allW, bounds.y, allW, bounds.height)
		return allR to enR
	}

	override fun onRender(ctx: UiContext) {
		val r = ctx.renderer
		val t = ctx.theme
		val (rAll, rEn) = computePillRects(ctx)
		allRect = rAll
		enabledRect = rEn

		val capLineH = r.styledLineHeight(TextStyle.CAPTION)
		val activeAccent = if (t.lightTheme) t.accent else ColorUtil.mix(t.accent, 0xFFFFFFFF.toInt(), 0.20f)

		renderPill(ctx, rAll, I18n.tr("fancyminecraft.overview.filter_all"), !enabledOnly, allHover, activeAccent, capLineH)
		renderPill(ctx, rEn, I18n.tr("fancyminecraft.overview.filter_enabled"), enabledOnly, enabledHover, activeAccent, capLineH)
	}

	private fun renderPill(
		ctx: UiContext,
		rect: Rect,
		label: String,
		active: Boolean,
		anim: AnimatedFloat,
		activeAccent: Int,
		capLineH: Float,
	) {
		val r = ctx.renderer
		val t = ctx.theme
		val hovered = !active && ctx.pointerAllowed && rect.contains(ctx.mouseX, ctx.mouseY)
		anim.setTarget(if (hovered) 1f else 0f)
		val hp = anim.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)

		if (active) {
			val fill = ColorUtil.withAlpha(t.accent, if (t.lightTheme) 24 else 38)
			val rim = ColorUtil.withAlpha(t.accent, if (t.lightTheme) 56 else 74)
			r.drawSquircleRect(rect.x, rect.y, rect.width, rect.height, 5.5f, fill)
			r.drawSquircleBorder(rect.x, rect.y, rect.width, rect.height, 5.5f, UiTokens.BORDER_HAIRLINE, rim)
		} else if (hp > 0.02f) {
			val fill = if (t.lightTheme) {
				ColorUtil.withAlpha(0xFF0F172A.toInt(), (13 * hp).toInt())
			} else {
				ColorUtil.withAlpha(0xFFFFFFFF.toInt(), (18 * hp).toInt())
			}
			r.drawSquircleRect(rect.x, rect.y, rect.width, rect.height, 5.5f, fill)
		}

		val fg = if (active) activeAccent else ColorUtil.mix(t.textSecondary, t.textPrimary, hp)
		r.drawCenteredStyledText(label, rect.centerX, rect.y + (rect.height - capLineH) * 0.5f, TextStyle.CAPTION, fg)
	}

	override fun mouseClicked(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		if (!UiInput.isLeftButton(button) || !isInteractiveAt(ctx, mouseX, mouseY)) return false
		if (allRect.contains(mouseX, mouseY)) {
			if (enabledOnly) onSelect(false)
			return true
		}
		if (enabledRect.contains(mouseX, mouseY)) {
			if (!enabledOnly) onSelect(true)
			return true
		}
		return false
	}
}

/**
 * 分类无框图标阵区块（4 列自适应排布，与分组标题保持一致的桌面留白节奏）。
 */
class FeatureCategoryGrid(
	val header: String,
	val subtitle: String? = null,
	private val trailingHeaderControl: UiNode? = null,
) : ContainerNode() {
	private val grid = GridLayout(columns = 4, colGap = 8f, rowGap = 10f)

	init {
		if (trailingHeaderControl != null) {
			addChild(trailingHeaderControl)
		}
		addChild(grid)
	}

	fun addTile(tile: FramelessFeatureTile) {
		grid.add(tile)
	}

	private fun resolveColumns(availableWidth: Float): Int = when {
		availableWidth < 250f -> 2
		availableWidth < 370f -> 3
		else -> 4
	}

	private fun headerHeight(): Float {
		var h = 13.5f
		if (!subtitle.isNullOrEmpty()) {
			h += 2.5f + UiTokens.SECTION_FOOTER_LINE_H
		}
		return h + UiTokens.SECTION_HEADER_GAP + 2f
	}

	override fun measureHeight(availableWidth: Float): Float {
		grid.columns = resolveColumns(availableWidth)
		return headerHeight() + grid.measureHeight(availableWidth)
	}

	override fun layout(bounds: Rect) {
		super.layout(bounds)
		grid.columns = resolveColumns(bounds.width)
		trailingHeaderControl?.layout(Rect(bounds.right - 130f, bounds.y - 1f, 130f, 18f))
		val hh = headerHeight()
		grid.layout(Rect(bounds.x, bounds.y + hh, bounds.width, (bounds.height - hh).coerceAtLeast(0f)))
	}

	override fun onRender(ctx: UiContext) {
		val r = ctx.renderer
		val t = ctx.theme
		val tx = bounds.x + 2f
		val reserveRight = if (trailingHeaderControl != null) 118f else 4f
		val maxW = (bounds.width - reserveRight - 2f).coerceAtLeast(32f)
		r.drawStyledText(ctx.ellipsize(header, maxW), tx, bounds.y, TextStyle.SECTION_TITLE, t.textPrimary)
		if (!subtitle.isNullOrEmpty()) {
			val subMaxW = (bounds.width - 4f).coerceAtLeast(32f)
			r.drawStyledText(ctx.ellipsize(subtitle, subMaxW), tx, bounds.y + 15.5f, TextStyle.CAPTION, t.textSecondary)
		}
		trailingHeaderControl?.render(ctx)
		grid.render(ctx)
	}

	override fun matchesFilter(queryLower: String): Boolean {
		if (queryLower.isEmpty()) return true
		if (header.lowercase().contains(queryLower)) return true
		if (subtitle?.lowercase()?.contains(queryLower) == true) return true
		return grid.children.any { it.matchesFilter(queryLower) }
	}
}

/**
 * 管理系统「总览」与「一级领域」页面构建器（无框悬浮图标阵）。
 */
object OverviewPage {
	/** 总览当前是否仅显示已启用功能（运行时轻量状态）。 */
	var showEnabledOnly: Boolean = false

	fun build(root: UiBuilder, host: FeatureHost) {
		val allFeatures = FeatureRegistry.all()
		if (allFeatures.isEmpty()) {
			root.section(header = I18n.tr("fancyminecraft.overview.empty_header")) {
				text(I18n.tr("fancyminecraft.overview.empty_desc"), muted = true)
			}
			return
		}

		val totalCount = allFeatures.size
		val enabledCount = allFeatures.count { it.enabled }
		val filtered = if (showEnabledOnly) allFeatures.filter { it.enabled } else allFeatures

		val filterControl = OverviewFilterPills(showEnabledOnly) { enabledOnly ->
			showEnabledOnly = enabledOnly
			host.requestRebuild()
		}

		if (filtered.isEmpty()) {
			val emptyGrid = FeatureCategoryGrid(
				header = I18n.tr("fancyminecraft.nav.overview"),
				subtitle = I18n.tr("fancyminecraft.overview.status_footer", enabledCount, totalCount),
				trailingHeaderControl = filterControl,
			)
			root.add(emptyGrid)
			root.section(header = I18n.tr("fancyminecraft.overview.empty_header")) {
				text(I18n.tr("fancyminecraft.overview.empty_enabled_desc"), muted = true)
			}
			return
		}

		val grouped = filtered.groupBy { it.meta.category }.entries.toList()
		for ((index, entry) in grouped.withIndex()) {
			val (category, list) = entry
			val subtitle = if (index == 0) {
				I18n.tr("fancyminecraft.overview.status_footer", enabledCount, totalCount)
			} else {
				null
			}
			val gridSection = FeatureCategoryGrid(
				header = I18n.tr(category.labelKey),
				subtitle = subtitle,
				trailingHeaderControl = if (index == 0) filterControl else null,
			)
			for (feature in list) {
				gridSection.addTile(FramelessFeatureTile(feature, host))
			}
			root.add(gridSection)
		}
	}

	/** 构建单个一级领域的无框图标阵视图（供左侧领域导航点击展示）。 */
	fun buildCategory(root: UiBuilder, category: FeatureCategory, host: FeatureHost) {
		val list = FeatureRegistry.byCategory(category)
		if (list.isEmpty()) {
			root.section(header = I18n.tr("fancyminecraft.overview.empty_header")) {
				text(I18n.tr("fancyminecraft.overview.empty_desc"), muted = true)
			}
			return
		}
		val enabledCount = list.count { it.enabled }
		val gridSection = FeatureCategoryGrid(
			header = I18n.tr(category.labelKey),
			subtitle = I18n.tr("fancyminecraft.overview.status_footer", enabledCount, list.size),
		)
		for (feature in list) {
			gridSection.addTile(FramelessFeatureTile(feature, host))
		}
		root.add(gridSection)
	}
}
