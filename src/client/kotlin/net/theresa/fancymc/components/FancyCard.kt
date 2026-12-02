package net.theresa.fancymc.components

import net.theresa.fancymc.core.Rect
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiNode
import net.theresa.fancymc.layout.ContainerNode
import net.theresa.fancymc.render.ColorUtil
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.theme.UiTokens

/**
 * 桌面级独立/悬浮卡片容器，统一消费 [UiTokens] 间距、投影阶梯与斜向微光超椭圆描边。
 */
class FancyCard(
	var title: String? = null,
	var subtitle: String? = null,
	var padding: Float = UiTokens.CARD_PAD_X,
	var gap: Float = UiTokens.CONTROL_GAP,
	var elevated: Boolean = false,
	var customRadius: Float? = null,
	var backgroundOverride: Int? = null,
) : ContainerNode() {
	private fun headerHeight(): Float {
		if (title == null && subtitle == null) return 0f
		var h = 0f
		if (title != null) h += 13f
		if (subtitle != null) h += 11.5f
		if (title != null && subtitle != null) h += 2.5f
		return h + 6f
	}

	override fun measureHeight(availableWidth: Float): Float {
		val innerW = (availableWidth - padding * 2f).coerceAtLeast(16f)
		var total = padding * 2f + headerHeight()
		var visibleCount = 0
		for (child in children) {
			if (!child.visible) continue
			total += child.measureHeight(innerW)
			visibleCount++
		}
		if (visibleCount > 1) total += gap * (visibleCount - 1)
		return total.coerceAtLeast(preferredHeight)
	}

	override fun layout(bounds: Rect) {
		super.layout(bounds)
		val innerW = (bounds.width - padding * 2f).coerceAtLeast(16f)
		var curY = bounds.y + padding + headerHeight()
		val innerX = bounds.x + padding
		for (child in children) {
			if (!child.visible) continue
			val h = child.measureHeight(innerW)
			child.layout(Rect(innerX, curY, innerW, h))
			curY += h + gap
		}
	}

	override fun onRender(ctx: UiContext) {
		val r = ctx.renderer
		val t = ctx.theme
		val radius = customRadius ?: t.cardRadius
		val bg = backgroundOverride ?: t.cardBg

		val box = UiTokens.snapRectToPixels(bounds.x, bounds.y, bounds.width, bounds.height)
		if (elevated) {
			r.drawElevationShadow(
				box.x,
				box.y,
				box.width,
				box.height,
				radius,
				UiTokens.ELEVATION_FLOATING,
				ColorUtil.multiplyAlpha(t.shadow, 0.55f),
			)
		} else {
			UiTokens.drawCardShadow(r, box.x, box.y, box.width, box.height, radius, t)
		}
		r.drawSquircleRect(box.x, box.y, box.width, box.height, radius, bg)
		r.drawLitSquircleBorder(box.x, box.y, box.width, box.height, radius, UiTokens.BORDER_HAIRLINE, t.border)

		var ty = bounds.y + padding
		val tx = bounds.x + padding
		val maxTextW = (bounds.width - padding * 2f).coerceAtLeast(16f)
		title?.let {
			r.drawStyledText(ctx.ellipsize(it, maxTextW), tx, ty, TextStyle.SECTION_TITLE, t.textPrimary)
			ty += 13f
		}
		subtitle?.let {
			if (title != null) ty += 2.5f
			r.drawStyledText(ctx.ellipsize(it, maxTextW), tx, ty, TextStyle.CAPTION, t.textSecondary)
		}

		super.onRender(ctx)
	}

	override fun matchesFilter(queryLower: String): Boolean {
		if (queryLower.isEmpty()) return true
		if (super.matchesFilter(queryLower)) return true
		if (title?.lowercase()?.contains(queryLower) == true) return true
		if (subtitle?.lowercase()?.contains(queryLower) == true) return true
		return false
	}
}
