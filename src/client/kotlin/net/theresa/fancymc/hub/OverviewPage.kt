package net.theresa.fancymc.hub

import net.theresa.fancymc.animation.AnimatedFloat
import net.theresa.fancymc.animation.SpringFloat
import net.theresa.fancymc.core.Rect
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiInput
import net.theresa.fancymc.core.UiNode
import net.theresa.fancymc.dsl.UiBuilder
import net.theresa.fancymc.feature.FancyFeature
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
 * 「总览」页中的现代桌面图标型功能磁贴（Icon Tile）。
 *
 * 严格遵循设计规范（Ch.02 ~ Ch.05）：
 * - 独立浮起超椭圆卡片（`cardRadius = 9px` + [UiTokens.drawCardShadow] 冷岩双层投影 + 顶部受光精切描边）；
 * - 右上角内嵌与 [net.theresa.fancymc.components.FancySwitch] 同源的紧凑快捷开关（点击即刻启停不跳转）；
 * - 居中 `36×36` 超椭圆大图标徽章 + `BODY_MEDIUM` 标题 + `CAPTION` 简介（点击磁贴其余区域直达详情配置页）。
 */
class FeatureOverviewTile(
	val feature: FancyFeature,
	private val host: FeatureHost,
) : UiNode() {
	private val tileHoverAnim = AnimatedFloat(0f, UiTokens.HOVER_SPEED)
	private val tilePressAnim = AnimatedFloat(0f, UiTokens.PRESS_SPEED)
	private val switchSpring = SpringFloat.interactive(if (feature.enabled) 1f else 0f)
	private val switchHoverAnim = AnimatedFloat(0f, UiTokens.HOVER_SPEED)
	private var pressingSwitch = false
	private var pressingTile = false

	init {
		preferredHeight = 104f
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

	private fun switchTrackRect(): Rect {
		val sw = 23f
		val sh = 13.5f
		return Rect(bounds.right - 9f - sw, bounds.y + 9f, sw, sh)
	}

	private fun switchHitRect(): Rect {
		val t = switchTrackRect()
		return Rect(t.x - 4f, t.y - 4f, t.width + 8f, t.height + 8f)
	}

	override fun onRender(ctx: UiContext) {
		val r = ctx.renderer
		val t = ctx.theme
		val isOn = feature.enabled
		val interactive = isInteractiveAt(ctx, ctx.mouseX, ctx.mouseY)
		val hoverSw = feature.meta.supportsToggle && interactive && switchHitRect().contains(ctx.mouseX, ctx.mouseY)
		val hoverTile = interactive && !hoverSw

		tileHoverAnim.setTarget(if (hoverTile) 1f else 0f)
		val hp = tileHoverAnim.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)
		tilePressAnim.setTarget(if (pressingTile && hoverTile) 1f else 0f)
		val pp = tilePressAnim.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)
		switchHoverAnim.setTarget(if (hoverSw) 1f else 0f)
		val swHp = switchHoverAnim.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)
		switchSpring.setTarget(if (isOn) 1f else 0f)
		val swP = switchSpring.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)

		val box = UiTokens.snapRectToPixels(bounds.x, bounds.y, bounds.width, bounds.height)
		val cardRad = t.cardRadius
		val pressScale = 1f - pp * 0.022f
		val applyScale = abs(pressScale - 1f) > 0.001f

		r.pushPose()
		if (applyScale) {
			r.translate(box.centerX, box.centerY)
			r.scale(pressScale, pressScale)
			r.translate(-box.centerX, -box.centerY)
		}

		// 1. 浮起磁贴卡片表面（冷岩双层偏移阴影 + 卡片底色 + 悬停高光收边）
		UiTokens.drawCardShadow(r, box.x, box.y, box.width, box.height, cardRad, t)
		val fillCol = ColorUtil.lerp(t.cardBg, t.cardHoverBg, hp * 0.85f)
		val baseBorder = if (t.lightTheme) ColorUtil.multiplyAlpha(t.border, 0.80f) else ColorUtil.multiplyAlpha(t.borderStrong, 0.72f)
		val activeBorder = ColorUtil.withAlpha(t.accent, if (t.lightTheme) 150 else 175)
		val borderCol = ColorUtil.lerp(baseBorder, activeBorder, hp * 0.78f)
		r.drawSquircleRect(box.x, box.y, box.width, box.height, cardRad, fillCol)
		if (hp > 0.05f || !t.lightTheme) {
			r.drawLitSquircleBorder(box.x, box.y, box.width, box.height, cardRad, UiTokens.BORDER_HAIRLINE, borderCol)
		} else {
			r.drawSquircleBorder(box.x, box.y, box.width, box.height, cardRad, UiTokens.BORDER_HAIRLINE, borderCol)
		}

		// 2. 右上角快捷总开关（与 FancySwitch 100% 同源）
		if (feature.meta.supportsToggle) {
			val track = switchTrackRect()
			val trackRad = track.height * 0.5f
			val offTrack = ColorUtil.mix(t.controlBg, t.controlHoverBg, swHp * 0.7f)
			val onTrack = ColorUtil.mix(t.accent, ColorUtil.mix(t.accent, 0xFFFFFFFF.toInt(), 0.14f), swHp * 0.55f)
			val trackCol = ColorUtil.mix(offTrack, onTrack, swP)
			UiTokens.drawInsetWell(
				r = r,
				x = track.x,
				y = track.y,
				w = track.width,
				h = track.height,
				radius = trackRad,
				fillArgb = trackCol,
				borderArgb = if (swP < 0.96f) ColorUtil.multiplyAlpha(t.border, 1f - swP) else 0,
				theme = t,
				alphaMul = 1f - swP,
				snapPixels = false,
			)
			val knobPad = 1.55f
			val knobR = (track.height - knobPad * 2f) * 0.5f
			val travel = track.width - knobPad * 2f - knobR * 2f
			val knobCx = track.x + knobPad + knobR + travel * swP
			val knobCy = track.centerY
			r.drawShadow(knobCx - knobR, knobCy - knobR + 0.45f, knobR * 2f, knobR * 2f, knobR, 1.2f, ColorUtil.withAlpha(t.shadow, if (t.lightTheme) 36 else 56))
			r.drawCircle(knobCx, knobCy, knobR, 0xFFFFFFFF.toInt())
		}

		// 3. 居中大号超椭圆图标座（36×36, cardRadius=9px）
		val iconBoxSize = 36f
		val iconBoxX = box.centerX - iconBoxSize * 0.5f
		val iconBoxY = box.y + 18f
		val iconBgOff = t.tileBg
		val iconBgOn = ColorUtil.withAlpha(t.accent, if (t.lightTheme) 26 else 44)
		val iconBg = ColorUtil.lerp(iconBgOff, iconBgOn, swP)
		val iconRim = ColorUtil.lerp(
			ColorUtil.multiplyAlpha(t.border, 0.55f),
			ColorUtil.withAlpha(t.accent, if (t.lightTheme) 72 else 110),
			swP,
		)
		val iconCol = ColorUtil.lerp(t.textMuted, t.accent, swP)
		r.drawSquircleRect(iconBoxX, iconBoxY, iconBoxSize, iconBoxSize, cardRad, iconBg)
		r.drawSquircleBorder(iconBoxX, iconBoxY, iconBoxSize, iconBoxSize, cardRad, UiTokens.BORDER_HAIRLINE, iconRim)
		r.drawIcon(feature.meta.icon, box.centerX, iconBoxY + iconBoxSize * 0.5f, 17.5f, iconCol)

		// 4. 居中双级排版（BODY_MEDIUM 功能名 + CAPTION 简介）
		val innerW = (box.width - 18f).coerceAtLeast(36f)
		val titleY = iconBoxY + iconBoxSize + 10f
		val titleCol = if (isOn || !feature.meta.supportsToggle) t.textPrimary else t.textSecondary
		r.drawCenteredStyledText(
			ctx.ellipsize(feature.meta.localizedTitle(), innerW),
			box.centerX,
			titleY,
			TextStyle.BODY_MEDIUM,
			titleCol,
		)

		val summaryY = titleY + r.styledLineHeight(TextStyle.BODY_MEDIUM) + 3.5f
		val capScaledW = innerW * (TextStyle.BODY.ptScale / TextStyle.CAPTION.ptScale)
		r.drawCenteredStyledText(
			ctx.ellipsize(feature.meta.localizedSummary(), capScaledW),
			box.centerX,
			summaryY,
			TextStyle.CAPTION,
			t.textSecondary,
		)

		r.popPose()
	}

	override fun mouseClicked(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		if (!UiInput.isLeftButton(button) || !isInteractiveAt(ctx, mouseX, mouseY)) return false
		if (feature.meta.supportsToggle && switchHitRect().contains(mouseX, mouseY)) {
			pressingSwitch = true
			return true
		}
		pressingTile = true
		return true
	}

	override fun mouseReleased(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		if (!UiInput.isLeftButton(button)) return false
		if (pressingSwitch) {
			pressingSwitch = false
			if (isInteractiveAt(ctx, mouseX, mouseY) && switchHitRect().contains(mouseX, mouseY)) {
				feature.setEnabled(!feature.enabled, host)
			}
			return true
		}
		if (pressingTile) {
			pressingTile = false
			if (isInteractiveAt(ctx, mouseX, mouseY) && !switchHitRect().contains(mouseX, mouseY)) {
				host.navigateToFeature(feature.meta.id)
			}
			return true
		}
		return false
	}
}

/**
 * 分类图标网格区块（与 [net.theresa.fancymc.components.FancyGroupedSection] 共享完全一致的标题与说明文字排版节奏）。
 */
class FeatureCategoryGrid(
	val header: String,
	val subtitle: String? = null,
) : ContainerNode() {
	private val grid = GridLayout(columns = 3, colGap = 10f, rowGap = 10f)

	init {
		addChild(grid)
	}

	fun addTile(tile: FeatureOverviewTile) {
		grid.add(tile)
	}

	private fun resolveColumns(availableWidth: Float): Int =
		if (availableWidth < 330f) 2 else 3

	private fun headerHeight(): Float {
		var h = 12.5f
		if (!subtitle.isNullOrEmpty()) {
			h += 2.5f + UiTokens.SECTION_FOOTER_LINE_H
		}
		return h + UiTokens.SECTION_HEADER_GAP
	}

	override fun measureHeight(availableWidth: Float): Float {
		grid.columns = resolveColumns(availableWidth)
		return headerHeight() + grid.measureHeight(availableWidth)
	}

	override fun layout(bounds: Rect) {
		super.layout(bounds)
		grid.columns = resolveColumns(bounds.width)
		val hh = headerHeight()
		grid.layout(Rect(bounds.x, bounds.y + hh, bounds.width, (bounds.height - hh).coerceAtLeast(0f)))
	}

	override fun onRender(ctx: UiContext) {
		val r = ctx.renderer
		val t = ctx.theme
		val tx = bounds.x + 2f
		val maxW = (bounds.width - 4f).coerceAtLeast(32f)
		r.drawStyledText(ctx.ellipsize(header, maxW), tx, bounds.y, TextStyle.SECTION_TITLE, t.textPrimary)
		if (!subtitle.isNullOrEmpty()) {
			r.drawStyledText(ctx.ellipsize(subtitle, maxW), tx, bounds.y + 15f, TextStyle.CAPTION, t.textSecondary)
		}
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
 * 管理系统首页「总览」页面构建器（现代桌面图标磁贴网格模式）。
 *
 * 动态消费 [FeatureRegistry] 中的全部已注册子功能，按分类渲染响应式 3 列图标磁贴，
 * 未来新增任意游戏功能自动排入对应分类网格，零改动总览代码。
 */
object OverviewPage {
	fun build(root: UiBuilder, host: FeatureHost) {
		val grouped = FeatureRegistry.groupedByCategory()
		if (grouped.isEmpty()) {
			root.section(header = I18n.tr("fancyminecraft.overview.empty_header")) {
				text(I18n.tr("fancyminecraft.overview.empty_desc"), muted = true)
			}
			return
		}

		val totalCount = grouped.values.sumOf { it.size }
		val enabledCount = grouped.values.sumOf { list -> list.count { it.enabled } }

		val categories = grouped.entries.toList()
		for ((index, entry) in categories.withIndex()) {
			val (category, list) = entry
			val subtitle = if (index == 0) {
				I18n.tr("fancyminecraft.overview.status_footer", enabledCount, totalCount)
			} else {
				null
			}
			val gridSection = FeatureCategoryGrid(
				header = I18n.tr(category.labelKey),
				subtitle = subtitle,
			)
			for (feature in list) {
				gridSection.addTile(FeatureOverviewTile(feature, host))
			}
			root.add(gridSection)
		}
	}

	/** 构建单个一级领域的图标网格视图（供左侧领域导航点击展示）。 */
	fun buildCategory(root: UiBuilder, category: net.theresa.fancymc.feature.FeatureCategory, host: FeatureHost) {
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
			gridSection.addTile(FeatureOverviewTile(feature, host))
		}
		root.add(gridSection)
	}
}
