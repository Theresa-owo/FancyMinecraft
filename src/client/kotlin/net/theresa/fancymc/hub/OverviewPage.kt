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
import net.theresa.fancymc.render.ColorUtil
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.render.UiIcons
import net.theresa.fancymc.theme.UiTokens

/**
 * 「总览」页中的单个游戏子功能行节点。
 *
 * - 左侧：同心柔色图标徽章 + `BODY_MEDIUM` 标题 + `CAPTION` 一句话简介；
 * - 右侧：与 [net.theresa.fancymc.components.FancySwitch] 完全同源的 `26×15` 物理弹簧快捷开关 + 右端导航箭头；
 * - 点击开关热区即时启停子功能；点击其余区域平滑进入该子功能详情设置页。
 */
class FeatureOverviewRow(
	val feature: FancyFeature,
	private val host: FeatureHost,
) : UiNode() {
	private val rowHoverAnim = AnimatedFloat(0f, UiTokens.HOVER_SPEED)
	private val switchSpring = SpringFloat.interactive(if (feature.enabled) 1f else 0f)
	private val switchHoverAnim = AnimatedFloat(0f, UiTokens.HOVER_SPEED)
	private var pressingSwitch = false
	private var pressingRow = false

	init {
		preferredHeight = 36f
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

	private fun switchHitRect(): Rect {
		val sw = UiTokens.SWITCH_W
		val sh = UiTokens.SWITCH_H
		val chevronReserve = 16f
		val sx = bounds.right - chevronReserve - sw
		val sy = bounds.centerY - sh * 0.5f
		return Rect(sx - 4f, sy - 4f, sw + 8f, sh + 8f)
	}

	private fun switchTrackRect(): Rect {
		val sw = UiTokens.SWITCH_W
		val sh = UiTokens.SWITCH_H
		val chevronReserve = 16f
		return Rect(bounds.right - chevronReserve - sw, bounds.centerY - sh * 0.5f, sw, sh)
	}

	override fun onRender(ctx: UiContext) {
		val r = ctx.renderer
		val t = ctx.theme
		val isOn = feature.enabled
		val hoverSw = feature.meta.supportsToggle && isInteractiveAt(ctx, ctx.mouseX, ctx.mouseY) && switchHitRect().contains(ctx.mouseX, ctx.mouseY)
		val hoverRow = isInteractiveAt(ctx, ctx.mouseX, ctx.mouseY) && !hoverSw

		rowHoverAnim.setTarget(if (hoverRow) 1f else 0f)
		val hp = rowHoverAnim.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)
		switchHoverAnim.setTarget(if (hoverSw) 1f else 0f)
		val swHp = switchHoverAnim.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)
		switchSpring.setTarget(if (isOn) 1f else 0f)
		val swP = switchSpring.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)

		// 柔和行内悬停背板（与卡片圆角自然内缩）
		if (hp > 0.02f) {
			r.drawSquircleRect(
				bounds.x - 4f,
				bounds.y + 1f,
				bounds.width + 8f,
				bounds.height - 2f,
				t.controlRadius,
				ColorUtil.multiplyAlpha(t.cardHoverBg, hp * 0.82f),
			)
		}

		// 1. 左侧同心图标徽章（22×22, controlRadius=6px）
		val badgeSize = 22f
		val badgeX = bounds.x
		val badgeY = bounds.centerY - badgeSize * 0.5f
		val badgeBg = ColorUtil.lerp(
			t.tileBg,
			ColorUtil.withAlpha(t.accent, if (t.lightTheme) 26 else 44),
			swP,
		)
		val badgeIconCol = ColorUtil.lerp(t.textMuted, t.accent, swP)
		r.drawSquircleRect(badgeX, badgeY, badgeSize, badgeSize, t.controlRadius, badgeBg)
		r.drawIcon(feature.meta.icon, badgeX + badgeSize * 0.5f, badgeY + badgeSize * 0.5f, UiTokens.ICON_MD, badgeIconCol)

		// 2. 右侧开关与导航箭头（与 FancySwitch 100% 同源：使用主题强调色 t.accent + drawInsetWell 凹陷槽）
		val rightControlEdge = if (feature.meta.supportsToggle) {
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
			val knobPad = 1.6f
			val knobR = (track.height - knobPad * 2f) * 0.5f
			val travel = track.width - knobPad * 2f - knobR * 2f
			val knobCx = track.x + knobPad + knobR + travel * swP
			val knobCy = track.centerY
			r.drawShadow(knobCx - knobR, knobCy - knobR + 0.5f, knobR * 2f, knobR * 2f, knobR, 1.3f, ColorUtil.withAlpha(t.shadow, if (t.lightTheme) 36 else 58))
			r.drawCircle(knobCx, knobCy, knobR, 0xFFFFFFFF.toInt())
			track.x - 10f
		} else {
			bounds.right - 18f
		}

		val chevronCol = ColorUtil.lerp(t.textMuted, t.textPrimary, hp)
		UiIcons.drawChevronRight(r, bounds.right - 5f, bounds.centerY, 8.5f, chevronCol)

		// 3. 中部双级语义排版（标题 BODY_MEDIUM + 简介 CAPTION 严格垂直居中）
		val textX = badgeX + badgeSize + 10f
		val textW = (rightControlEdge - textX).coerceAtLeast(32f)
		val titleH = r.styledLineHeight(TextStyle.BODY_MEDIUM)
		val descH = r.styledLineHeight(TextStyle.CAPTION)
		val textGap = 2f
		val textTop = bounds.y + (bounds.height - (titleH + textGap + descH)) * 0.5f

		val titleCol = if (isOn || !feature.meta.supportsToggle) t.textPrimary else t.textSecondary
		r.drawStyledText(ctx.ellipsize(feature.meta.localizedTitle(), textW), textX, textTop, TextStyle.BODY_MEDIUM, titleCol)
		r.drawStyledText(ctx.ellipsize(feature.meta.localizedSummary(), textW), textX, textTop + titleH + textGap, TextStyle.CAPTION, t.textSecondary)
	}

	override fun mouseClicked(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		if (!UiInput.isLeftButton(button) || !isInteractiveAt(ctx, mouseX, mouseY)) return false
		if (feature.meta.supportsToggle && switchHitRect().contains(mouseX, mouseY)) {
			pressingSwitch = true
			return true
		}
		pressingRow = true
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
		if (pressingRow) {
			pressingRow = false
			if (isInteractiveAt(ctx, mouseX, mouseY) && !switchHitRect().contains(mouseX, mouseY)) {
				host.navigateToFeature(feature.meta.id)
			}
			return true
		}
		return false
	}
}

/**
 * 管理系统首页「总览」页面构建器。
 *
 * 动态消费 [FeatureRegistry] 中的全部已注册子功能，按功能分类组织展示与快捷开关，
 * 未来新增任意游戏功能自动出现在本页，无需改动一行总览代码。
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
			val footer = if (index == categories.lastIndex) {
				I18n.tr("fancyminecraft.overview.status_footer", enabledCount, totalCount)
			} else {
				null
			}
			root.section(
				header = I18n.tr(category.labelKey),
				footer = footer,
			) {
				for (feature in list) {
					control(FeatureOverviewRow(feature, host))
				}
			}
		}
	}
}
