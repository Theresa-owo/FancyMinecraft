package net.theresa.fancymc.feature.gui.shared

import net.theresa.fancymc.animation.AnimatedFloat
import net.theresa.fancymc.core.Rect
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiInput
import net.theresa.fancymc.core.UiNode
import net.theresa.fancymc.render.ColorUtil
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.render.UiIcon
import net.theresa.fancymc.theme.UiTokens

/**
 * 全站通用通透微玻璃选中列表行（适用于单人世界列表、多人服务器列表、资源包列表、语言列表等）。
 *
 * 严格遵循去大色块与零 Hover 字重跳动纪律：
 * - 常态极轻通透底板，悬停平滑浮现柔光（绝不改变文字字重）；
 * - 选中态采用柔和强调色微染色底 + 左侧 `2.2px` 强调色竖线指示；
 * - 内置双击检测（350ms）与右键触发回调（可用于展开 [net.theresa.fancymc.components.FancyPopoverMenu]）。
 */
class FancySelectableRow(
	var title: String,
	var subtitle: String? = null,
	var metaText: String? = null,
	var badgeText: String? = null,
	var badgeColor: Int? = null,
	var selected: Boolean = false,
	var leadingIcon: UiIcon? = null,
	var rowHeight: Float = 44f,
	var customLeadingDrawer: ((UiContext, Rect) -> Unit)? = null,
	var customTrailingDrawer: ((UiContext, Rect) -> Unit)? = null,
	var trailingReservedWidth: Float = 0f,
	var onSelect: (() -> Unit)? = null,
	var onDoubleClick: (() -> Unit)? = null,
	var onRightClick: ((UiContext, Double, Double) -> Unit)? = null,
) : UiNode() {
	private val rowHoverAnim = AnimatedFloat(0f, UiTokens.HOVER_SPEED)
	private val selectedAnim = AnimatedFloat(if (selected) 1f else 0f, 13f)
	private var lastClickNanos: Long = 0L

	init {
		preferredHeight = rowHeight
	}

	override fun measureHeight(availableWidth: Float): Float = rowHeight

	override fun matchesFilter(queryLower: String): Boolean =
		super.matchesFilter(queryLower) ||
			title.lowercase().contains(queryLower) ||
			subtitle?.lowercase()?.contains(queryLower) == true ||
			metaText?.lowercase()?.contains(queryLower) == true

	override fun onRender(ctx: UiContext) {
		val r = ctx.renderer
		val t = ctx.theme
		val box = UiTokens.snapRectToPixels(bounds.x, bounds.y, bounds.width, bounds.height)
		val hovered = enabled && isInteractiveAt(ctx, ctx.mouseX, ctx.mouseY)

		rowHoverAnim.setTarget(if (hovered) 1f else 0f)
		val hp = rowHoverAnim.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)
		selectedAnim.setTarget(if (selected) 1f else 0f)
		val sp = selectedAnim.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)

		val baseAlpha = if (t.lightTheme) 132 else 66
		val baseBg = ColorUtil.withAlpha(t.cardBg, baseAlpha)
		val hoverBg = ColorUtil.lerp(baseBg, t.cardHoverBg, hp * 0.72f)
		val selTint = ColorUtil.withAlpha(t.accent, if (t.lightTheme) 26 else 38)
		val fill = ColorUtil.lerp(hoverBg, selTint, sp * 0.65f)
		val border = ColorUtil.lerp(
			ColorUtil.withAlpha(t.border, if (hovered) 165 else 110),
			ColorUtil.withAlpha(t.accent, if (t.lightTheme) 92 else 118),
			sp,
		)

		r.drawSquircleRect(box.x, box.y, box.width, box.height, t.cardRadius, fill)
		r.drawSquircleBorder(box.x, box.y, box.width, box.height, t.cardRadius, UiTokens.BORDER_HAIRLINE, border)

		// 左侧选中指示细条
		if (sp > 0.05f) {
			val barH = (box.height * 0.54f).coerceIn(14f, 24f)
			val barY = box.centerY - barH * 0.5f
			r.drawRoundedRect(box.x + 2.5f, barY, 2.2f, barH, 1.1f, ColorUtil.multiplyAlpha(t.accent, sp))
		}

		// 左侧图标槽
		var textStartX = box.x + 11f
		val hasLeading = customLeadingDrawer != null || leadingIcon != null
		if (hasLeading) {
			val iconSize = (box.height - 12f).coerceIn(22f, 32f)
			val iconRect = Rect(box.x + 10f, box.centerY - iconSize * 0.5f, iconSize, iconSize)
			if (customLeadingDrawer != null) {
				customLeadingDrawer?.invoke(ctx, iconRect)
			} else if (leadingIcon != null) {
				val slotBg = if (t.lightTheme) ColorUtil.withAlpha(0xFF0F172A.toInt(), 12) else ColorUtil.withAlpha(0xFFFFFFFF.toInt(), 14)
				r.drawSquircleRect(iconRect.x, iconRect.y, iconRect.width, iconRect.height, 6f, slotBg)
				r.drawIcon(leadingIcon!!, iconRect.centerX, iconRect.centerY, iconSize * 0.56f, if (selected) t.accent else t.textSecondary)
			}
			textStartX = iconRect.right + 9f
		}

		// 右侧自定义绘制区或状态胶囊
		var textRightLimit = box.right - 10f
		if (customTrailingDrawer != null && trailingReservedWidth > 0f) {
			val trRect = Rect(box.right - 10f - trailingReservedWidth, box.y + 4f, trailingReservedWidth, box.height - 8f)
			customTrailingDrawer?.invoke(ctx, trRect)
			textRightLimit = trRect.x - 8f
		}
		val badge = badgeText
		if (!badge.isNullOrEmpty()) {
			val bw = (r.styledTextWidth(badge, TextStyle.CAPTION) + 12f).coerceIn(26f, 96f)
			val bh = 15f
			val bx = textRightLimit - bw
			val by = box.y + 7f
			val col = badgeColor ?: t.accent
			r.drawSquircleRect(bx, by, bw, bh, 4.5f, ColorUtil.withAlpha(col, if (t.lightTheme) 24 else 38))
			r.drawSquircleBorder(bx, by, bw, bh, 4.5f, UiTokens.BORDER_HAIRLINE, ColorUtil.withAlpha(col, if (t.lightTheme) 62 else 82))
			val capH = r.styledLineHeight(TextStyle.CAPTION)
			r.drawCenteredStyledText(ctx.ellipsize(badge, bw - 8f), bx + bw * 0.5f, by + (bh - capH) * 0.5f, TextStyle.CAPTION, col)
			textRightLimit = bx - 8f
		}

		val availW = (textRightLimit - textStartX).coerceAtLeast(36f)
		// 严格锁定字重：仅持久选中为 BODY_MEDIUM，悬停严禁切换字重
		val titleStyle = if (selected) TextStyle.BODY_MEDIUM else TextStyle.BODY
		val titleH = r.styledLineHeight(titleStyle)
		val capH = r.styledLineHeight(TextStyle.CAPTION)
		val sub = subtitle
		val meta = metaText

		val lineCount = 1 + (if (!sub.isNullOrEmpty()) 1 else 0) + (if (!meta.isNullOrEmpty()) 1 else 0)
		val blockH = when (lineCount) {
			1 -> titleH
			2 -> titleH + capH + 2.5f
			else -> titleH + capH * 2f + 4.5f
		}
		var cy = box.y + (box.height - blockH) * 0.5f
		val titleCol = if (enabled) t.textPrimary else ColorUtil.multiplyAlpha(t.textPrimary, UiTokens.DISABLED_ALPHA)
		r.drawStyledText(ctx.ellipsize(title, availW), textStartX, cy, titleStyle, titleCol)
		cy += titleH + 2.5f

		if (!sub.isNullOrEmpty()) {
			r.drawStyledText(ctx.ellipsize(sub, availW), textStartX, cy, TextStyle.CAPTION, t.textSecondary)
			cy += capH + 2f
		}
		if (!meta.isNullOrEmpty()) {
			r.drawStyledText(ctx.ellipsize(meta, availW), textStartX, cy, TextStyle.CAPTION, t.textMuted)
		}
	}

	override fun mouseClicked(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		if (!enabled || !isInteractiveAt(ctx, mouseX, mouseY)) return false
		if (UiInput.isRightButton(button)) {
			onSelect?.invoke()
			onRightClick?.invoke(ctx, mouseX, mouseY)
			return true
		}
		if (!UiInput.isLeftButton(button)) return false
		val now = System.nanoTime()
		val isDouble = (now - lastClickNanos) in 1L..350_000_000L
		lastClickNanos = if (isDouble) 0L else now
		onSelect?.invoke()
		if (isDouble) {
			onDoubleClick?.invoke()
		}
		return true
	}
}
