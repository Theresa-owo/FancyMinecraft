package net.theresa.fancymc.feature.gui.ingame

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
 * 开放式悬浮暂停菜单纯数学响应式几何快照（与开放式全景标题屏幕共享视觉基因）。
 *
 * - 右侧半幅以上区域完整敞开 3D 实时游戏画面，仅左缘采用四段柔和暗角渐变羽化；
 * - 左侧无框排版导航舞台：标题与当前世界副标 + 主动作「返回游戏」+ 玩法/设置菜单项 + 克制危红退出；
 * - 底部居中轻盈悬浮玻璃工具 Dock（收纳社交举报、反馈、Bug 报告、主题切换与 FancyMinecraft 快捷钮）。
 */
data class PauseScreenLayout(
	val scrimWidth: Float,
	val navLeftX: Float,
	val headerTopY: Float,
	val returnRect: Rect,
	val topDividerY: Float,
	val middleRects: List<Rect>,
	val bottomDividerY: Float,
	val disconnectRect: Rect,
	val dividerWidth: Float,
	val dockRect: Rect,
	val dockButtonRects: List<Rect>,
	val dockSeparatorX: Float,
) {
	companion object {
		const val DOCK_HEIGHT: Float = 28f
		const val DOCK_PAD: Float = 4f
		const val DOCK_BTN_SIZE: Float = UiTokens.CONTROL_H

		val EMPTY = PauseScreenLayout(
			scrimWidth = 0f,
			navLeftX = 32f,
			headerTopY = 32f,
			returnRect = Rect.EMPTY,
			topDividerY = 0f,
			middleRects = emptyList(),
			bottomDividerY = 0f,
			disconnectRect = Rect.EMPTY,
			dividerWidth = 42f,
			dockRect = Rect.EMPTY,
			dockButtonRects = emptyList(),
			dockSeparatorX = 0f,
		)

		fun compute(
			screenWidth: Int,
			screenHeight: Int,
			middleCount: Int,
			dockCount: Int,
			dockSeparatorBeforeIndex: Int,
		): PauseScreenLayout {
			val sw = screenWidth.coerceAtLeast(320).toFloat()
			val sh = screenHeight.coerceAtLeast(240).toFloat()
			val compactH = sh < 300f
			val ultraCompactH = sh < 256f

			val scrimWidth = (sw * 0.48f).coerceIn(216f, 380f)
			val navLeftX = (sw * 0.068f).coerceIn(22f, 52f)
			val navWidth = (sw * 0.30f).coerceIn(156f, 212f)

			val dockMarginBottom = when {
				ultraCompactH -> 26f
				compactH -> 30f
				else -> 34f
			}
			val dockY = (sh - dockMarginBottom - DOCK_HEIGHT).coerceAtLeast(8f)

			var headerH = if (ultraCompactH) 22f else if (compactH) 28f else 34f
			var headerGap = if (ultraCompactH) 5f else if (compactH) 10f else 16f
			var primaryH = if (ultraCompactH) 20f else if (compactH) 24f else 28f
			var itemH = if (ultraCompactH) 16.5f else if (compactH) 20f else 23f
			var itemGap = if (ultraCompactH) 1.5f else if (compactH) 2f else 3.5f
			var divGap = if (ultraCompactH) 3.5f else if (compactH) 5.5f else 7.5f

			fun computeGroupHeight(): Float {
				val midH = if (middleCount > 0) middleCount * itemH + (middleCount - 1) * itemGap else 0f
				return headerH + headerGap + primaryH + divGap * 2f + 1f + midH + divGap * 2f + 1f + itemH
			}

			var totalGroupH = computeGroupHeight()
			val maxBodySpan = (dockY - 14f).coerceAtLeast(100f)
			if (totalGroupH > maxBodySpan && totalGroupH > 1f) {
				val ratio = (maxBodySpan / totalGroupH).coerceIn(0.62f, 1f)
				headerH *= ratio
				headerGap *= ratio
				primaryH *= ratio
				itemH *= ratio
				itemGap *= ratio
				divGap *= ratio
				totalGroupH = computeGroupHeight()
			}

			val minTop = if (ultraCompactH) 6f else if (compactH) 10f else 20f
			val maxTop = (dockY - 8f - totalGroupH).coerceAtLeast(minTop)
			val headerTopY = ((dockY - 12f - totalGroupH) * 0.46f).coerceIn(minTop, maxTop)

			var y = headerTopY + headerH + headerGap
			val returnRect = UiTokens.snapRectToPixels(navLeftX, y, navWidth, primaryH)
			y += primaryH

			val topDividerY = y + divGap
			y = topDividerY + 1f + divGap

			val middleRects = ArrayList<Rect>(middleCount)
			for (i in 0 until middleCount) {
				middleRects += UiTokens.snapRectToPixels(navLeftX, y, navWidth, itemH)
				y += itemH + itemGap
			}
			if (middleCount > 0) y -= itemGap

			val bottomDividerY = y + divGap
			y = bottomDividerY + 1f + divGap
			val disconnectRect = UiTokens.snapRectToPixels(navLeftX, y, navWidth, itemH)

			// 底部悬浮玻璃工具 Dock
			val btnSize = DOCK_BTN_SIZE
			val btnGap = 4f
			val sepPad = 5f
			val hasSep = dockSeparatorBeforeIndex in 1 until dockCount
			val sepExtra = if (hasSep) (sepPad * 2f + 1f - btnGap) else 0f
			val dockW = if (dockCount > 0) {
				DOCK_PAD * 2f + dockCount * btnSize + (dockCount - 1) * btnGap + sepExtra
			} else {
				0f
			}
			val dockRect = if (dockCount > 0) {
				UiTokens.snapRectToPixels((sw - dockW) * 0.5f, dockY, dockW, DOCK_HEIGHT)
			} else {
				Rect.EMPTY
			}
			val dockBtnRects = ArrayList<Rect>(dockCount)
			var sepX = 0f
			if (dockCount > 0) {
				val btnY = dockRect.y + (dockRect.height - btnSize) * 0.5f
				var bx = dockRect.x + DOCK_PAD
				for (i in 0 until dockCount) {
					if (hasSep && i == dockSeparatorBeforeIndex) {
						bx += sepPad - btnGap
						sepX = bx
						bx += 1f + sepPad
					}
					dockBtnRects += UiTokens.snapRectToPixels(bx, btnY, btnSize, btnSize)
					bx += btnSize + btnGap
				}
			}

			return PauseScreenLayout(
				scrimWidth = scrimWidth,
				navLeftX = navLeftX,
				headerTopY = headerTopY,
				returnRect = returnRect,
				topDividerY = topDividerY,
				middleRects = middleRects,
				bottomDividerY = bottomDividerY,
				disconnectRect = disconnectRect,
				dividerWidth = 44f,
				dockRect = dockRect,
				dockButtonRects = dockBtnRects,
				dockSeparatorX = sepX,
			)
		}
	}
}

/**
 * 暂停菜单左侧无框悬浮导航项（严格锁定字重，悬停零抖动，零大色块）。
 */
internal class PauseNavLink(
	var text: String,
	val icon: UiIcon,
	val kind: Kind = Kind.NORMAL,
	var showAlertDot: Boolean = false,
	var onClick: (() -> Unit)? = null,
) : UiNode() {
	enum class Kind {
		PRIMARY,
		NORMAL,
		ACCENT,
		DANGER,
	}

	private val linkHoverAnim = AnimatedFloat(0f, UiTokens.HOVER_SPEED)
	private val linkPressAnim = AnimatedFloat(0f, UiTokens.PRESS_SPEED)
	private var linkPressed = false
	var alphaMultiplier: Float = 1f

	override fun measureHeight(availableWidth: Float): Float = bounds.height.takeIf { it > 0f } ?: 23f

	override fun onRender(ctx: UiContext) {
		val r = ctx.renderer
		val t = ctx.theme
		val hovered = isInteractiveAt(ctx, ctx.mouseX, ctx.mouseY)
		linkHoverAnim.setTarget(if (hovered) 1f else 0f)
		linkPressAnim.setTarget(if (linkPressed && hovered) 1f else 0f)
		val hp = linkHoverAnim.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)
		val pp = linkPressAnim.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)
		val dim = (if (enabled) 1f else 0.42f) * alphaMultiplier.coerceIn(0f, 1f)

		val box = UiTokens.snapRectToPixels(bounds.x, bounds.y, bounds.width, bounds.height)
		val softAccent = ColorUtil.mix(t.accent, 0xFFFFFFFF.toInt(), 0.24f)
		val softDanger = ColorUtil.mix(t.danger, 0xFFFFFFFF.toInt(), 0.16f)

		// 极轻悬停微光背衬（危红项仅悬停浮现克制暖红微光，常态彻底透明零红块）
		if (hp > 0.02f || kind == Kind.PRIMARY) {
			val baseCol = if (kind == Kind.DANGER) t.danger else 0xFFFFFFFF.toInt()
			val baseAlpha = when (kind) {
				Kind.PRIMARY -> 18f + 26f * hp + 12f * pp
				Kind.DANGER -> 28f * hp + 16f * pp
				else -> 26f * hp + 14f * pp
			}
			val finalAlpha = (baseAlpha * dim).toInt().coerceIn(0, 62)
			if (finalAlpha > 1) {
				r.drawSquircleRect(box.x, box.y, box.width, box.height, t.controlRadius, ColorUtil.withAlpha(baseCol, finalAlpha))
			}
		}

		// 左沿 2.2px 指示光条
		val barProgress = if (kind == Kind.PRIMARY) (0.38f + 0.62f * hp) else hp
		if (barProgress > 0.03f) {
			val maxBarH = (box.height * 0.56f).coerceIn(10f, 16f)
			val barH = maxBarH * barProgress
			val barY = box.centerY - barH * 0.5f
			val barCol = if (kind == Kind.DANGER) softDanger else softAccent
			val barAlpha = if (kind == Kind.PRIMARY) (0.65f + 0.35f * hp) else hp
			r.drawRoundedRect(box.x + 2.5f, barY, 2.2f, barH, 1.1f, ColorUtil.multiplyAlpha(barCol, dim * barAlpha))
		}

		val shiftX = hp * 3.5f - pp * 1.0f
		val iconCx = box.x + 15.5f + shiftX
		val iconSize = if (kind == Kind.PRIMARY) 11.2f else 10.0f
		val style = if (kind == Kind.PRIMARY) TextStyle.TITLE else TextStyle.BODY_MEDIUM
		val lineH = r.styledLineHeight(style)
		val textX = box.x + 28.5f + shiftX
		val textY = box.y + (box.height - lineH) * 0.5f
		val rightReserve = if (showAlertDot) 18f else 8f
		val maxTextW = (box.right - textX - rightReserve).coerceAtLeast(32f)
		val shown = ctx.ellipsize(text, maxTextW * (TextStyle.BODY.ptScale / style.ptScale))

		val iconCol = when {
			!enabled -> ColorUtil.withAlpha(0xFFCBD5E1.toInt(), 180)
			kind == Kind.DANGER -> ColorUtil.mix(0xFFFCA5A5.toInt(), softDanger, 0.35f + 0.65f * hp)
			kind == Kind.PRIMARY || kind == Kind.ACCENT -> ColorUtil.mix(softAccent, 0xFFFFFFFF.toInt(), hp * 0.28f)
			else -> ColorUtil.mix(0xFFE2E8F0.toInt(), 0xFFFFFFFF.toInt(), 0.45f + 0.55f * hp)
		}
		r.drawIcon(icon, iconCx + 0.4f, box.centerY + 0.9f, iconSize, ColorUtil.withAlpha(0xFF020617.toInt(), (155f * dim).toInt()))
		r.drawIcon(icon, iconCx, box.centerY, iconSize, ColorUtil.multiplyAlpha(iconCol, dim))

		r.drawStyledText(shown, textX, textY + 1.3f, style, ColorUtil.withAlpha(0xFF020617.toInt(), (125f * dim).toInt()))
		r.drawStyledText(shown, textX + 0.45f, textY + 0.78f, style, ColorUtil.withAlpha(0xFF020617.toInt(), (175f * dim).toInt()))
		val textCol = when {
			!enabled -> 0xFFCBD5E1.toInt()
			kind == Kind.DANGER -> ColorUtil.mix(0xFFFECACA.toInt(), 0xFFFFFFFF.toInt(), hp * 0.35f)
			kind == Kind.PRIMARY -> 0xFFFFFFFF.toInt()
			else -> ColorUtil.mix(0xFFF1F5F9.toInt(), 0xFFFFFFFF.toInt(), hp)
		}
		r.drawStyledText(shown, textX, textY, style, ColorUtil.multiplyAlpha(textCol, dim))

		if (showAlertDot) {
			r.drawCircle(box.right - 9f, box.centerY, 2.8f, ColorUtil.multiplyAlpha(t.warning, dim))
		}
	}

	override fun mouseClicked(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		if (!UiInput.isLeftButton(button) || !isInteractiveAt(ctx, mouseX, mouseY)) return false
		linkPressed = true
		return true
	}

	override fun mouseReleased(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		if (!UiInput.isLeftButton(button) || !linkPressed) return false
		linkPressed = false
		if (isInteractiveAt(ctx, mouseX, mouseY)) {
			onClick?.invoke()
		}
		return true
	}
}

/**
 * 暂停菜单底部悬浮玻璃工具 Dock 专属无框图标按钮。
 */
internal class PauseDockButton(
	val icon: UiIcon,
	val accentTint: Boolean = false,
	var onClick: (() -> Unit)? = null,
) : UiNode() {
	private val dockHoverAnim = AnimatedFloat(0f, UiTokens.HOVER_SPEED)
	private val dockPressAnim = AnimatedFloat(0f, UiTokens.PRESS_SPEED)
	private var dockPressed = false
	var alphaMultiplier: Float = 1f

	override fun measureHeight(availableWidth: Float): Float = PauseScreenLayout.DOCK_BTN_SIZE

	override fun onRender(ctx: UiContext) {
		val r = ctx.renderer
		val t = ctx.theme
		val hovered = isInteractiveAt(ctx, ctx.mouseX, ctx.mouseY)
		dockHoverAnim.setTarget(if (hovered) 1f else 0f)
		dockPressAnim.setTarget(if (dockPressed && hovered) 1f else 0f)
		val hp = dockHoverAnim.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)
		val pp = dockPressAnim.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)
		val dim = (if (enabled) 1f else UiTokens.DISABLED_ALPHA) * alphaMultiplier.coerceIn(0f, 1f)

		val box = UiTokens.snapRectToPixels(bounds.x, bounds.y, bounds.width, bounds.height)
		if (hp > 0.02f || pp > 0.02f) {
			val fillCol = if (t.lightTheme) {
				ColorUtil.withAlpha(0xFF0F172A.toInt(), (16 * hp + 12 * pp).toInt())
			} else {
				ColorUtil.withAlpha(0xFFFFFFFF.toInt(), (24 * hp + 16 * pp).toInt())
			}
			r.drawSquircleRect(box.x, box.y, box.width, box.height, t.controlRadius, ColorUtil.multiplyAlpha(fillCol, dim))
		}

		val softAccent = if (t.lightTheme) t.accent else ColorUtil.mix(t.accent, 0xFFFFFFFF.toInt(), 0.22f)
		val iconCol = if (accentTint) {
			ColorUtil.mix(softAccent, t.textPrimary, hp * 0.20f)
		} else {
			ColorUtil.mix(t.textSecondary, t.textPrimary, 0.40f + 0.60f * hp)
		}
		val iconScale = 1f - pp * 0.06f
		r.drawIcon(icon, box.centerX, box.centerY, 10.6f * iconScale, ColorUtil.multiplyAlpha(iconCol, dim))
	}

	override fun mouseClicked(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		if (!UiInput.isLeftButton(button) || !isInteractiveAt(ctx, mouseX, mouseY)) return false
		dockPressed = true
		return true
	}

	override fun mouseReleased(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		if (!UiInput.isLeftButton(button) || !dockPressed) return false
		dockPressed = false
		if (isInteractiveAt(ctx, mouseX, mouseY)) {
			onClick?.invoke()
		}
		return true
	}
}
