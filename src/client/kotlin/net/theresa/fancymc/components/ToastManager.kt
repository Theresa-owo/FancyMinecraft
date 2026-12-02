package net.theresa.fancymc.components

import net.theresa.fancymc.animation.AnimatedFloat
import net.theresa.fancymc.animation.SpringFloat
import net.theresa.fancymc.core.Rect
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiInput
import net.theresa.fancymc.render.ColorUtil
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.render.UiIcon
import net.theresa.fancymc.theme.UiTokens
import kotlin.math.abs

/**
 * 现代桌面级全局毛玻璃通知队列（支持设置工作台与游戏内 HUD 层无缝接力渲染）：
 * - 统一消费 [UiTokens.drawFrostedPanel] 通透悬浮高斯毛玻璃底板、双层向下偏移柔和投影与顶部受光切边；
 * - 舒展比例（`216×44px` 并随宿主宽度自适应），配备同心微光语义图标徽章、[TextStyle.BODY_MEDIUM] 标题层级与 [TextStyle.CAPTION] 说明；
 * - 底部内置 `1.8px` 平滑语义色倒计时细进度条，鼠标悬停自动暂停倒计时并淡现轻巧关闭按钮；
 * - 双向弹簧滑入/微缩退场动效与多通知队列垂直 `SpringFloat` 平滑补位。
 */
class ToastManager {
	enum class ToastType {
		INFO,
		SUCCESS,
		WARNING,
		ACCENT,
	}

	private class ToastEntry(
		val title: String,
		val message: String,
		val type: ToastType,
		val totalSeconds: Float,
		var remainingSeconds: Float,
		initialY: Float,
	) {
		val slideSpring = SpringFloat.interactive(0f).apply { setTarget(1f) }
		val ySpring = SpringFloat.smooth(initialY)
		val hoverAnim = AnimatedFloat(0f, UiTokens.HOVER_SPEED)
		var dismissing = false
		var lastBounds = Rect.EMPTY
	}

	private val entries = ArrayList<ToastEntry>(4)
	private val cardW = 216f
	private val cardH = 44f
	private val cardGap = 8f
	private val margin = 10f

	/** 可选宿主窗口内容锚点矩形；在设置工作台内停靠于内容区右上角，游戏内留空时自动停靠屏幕右上角。 */
	var anchorBounds: Rect? = null

	val activeCount: Int get() = entries.size
	val hasActiveEntries: Boolean get() = entries.isNotEmpty()

	private fun currentBaseTop(): Float = (anchorBounds?.y ?: 0f) + margin

	fun push(title: String, message: String, type: ToastType = ToastType.INFO, durationSeconds: Float = 3.6f) {
		val liveCount = entries.count { !it.dismissing }
		if (liveCount >= 4) {
			entries.firstOrNull { !it.dismissing }?.let { oldest ->
				oldest.dismissing = true
				oldest.slideSpring.setTarget(0f)
			}
		}
		val safeDuration = durationSeconds.coerceAtLeast(1.2f)
		val startY = currentBaseTop() + entries.count { !it.dismissing } * (cardH + cardGap)
		entries.add(ToastEntry(title, message, type, safeDuration, safeDuration, startY))
	}

	fun clear() {
		entries.clear()
	}

	fun mouseClicked(mouseX: Double, mouseY: Double, button: Int): Boolean {
		if (!UiInput.isLeftButton(button)) return false
		for (i in entries.indices.reversed()) {
			val entry = entries[i]
			if (!entry.dismissing && entry.lastBounds.contains(mouseX, mouseY)) {
				entry.dismissing = true
				entry.slideSpring.setTarget(0f)
				return true
			}
		}
		return false
	}

	fun render(ctx: UiContext) {
		if (entries.isEmpty()) return
		val r = ctx.renderer
		val t = ctx.theme
		val hostW = anchorBounds?.width ?: ctx.screenWidth.toFloat()
		val effectiveW = minOf(cardW, (hostW - margin * 2f).coerceAtLeast(168f))
		val hostRight = anchorBounds?.right ?: ctx.screenWidth.toFloat()
		val anchorX = (hostRight - effectiveW - margin).coerceAtLeast(margin)

		var targetY = currentBaseTop()
		val iter = entries.iterator()
		while (iter.hasNext()) {
			val entry = iter.next()
			val hovering = !entry.dismissing && ctx.pointerAllowed && entry.lastBounds.contains(ctx.mouseX, ctx.mouseY)
			if (!entry.dismissing) {
				if (!hovering) {
					entry.remainingSeconds = (entry.remainingSeconds - ctx.deltaSeconds).coerceAtLeast(0f)
					if (entry.remainingSeconds <= 0f) {
						entry.dismissing = true
						entry.slideSpring.setTarget(0f)
					}
				}
				entry.ySpring.setTarget(targetY)
				targetY += cardH + cardGap
			}

			val p = entry.slideSpring.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1.06f)
			val y = entry.ySpring.update(ctx.deltaSeconds, ctx.reducedMotion)
			entry.hoverAnim.setTarget(if (hovering) 1f else 0f)
			val hp = entry.hoverAnim.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)

			if (entry.dismissing && p <= 0.03f) {
				iter.remove()
				continue
			}

			val alpha = p.coerceIn(0f, 1f)
			val x = anchorX + (1f - p) * 24f
			val scale = 0.95f + 0.05f * p
			entry.lastBounds = Rect(x, y, effectiveW, cardH)

			val cardRad = t.cardRadius
			val settled = abs(scale - 1f) < 0.002f && abs(y - entry.ySpring.target) < 0.05f

			r.pushPose()
			if (abs(scale - 1f) > 0.001f) {
				val cx = x + effectiveW * 0.5f
				val cy = y + cardH * 0.5f
				r.translate(cx, cy)
				r.scale(scale, scale)
				r.translate(-cx, -cy)
			}

			// 1. 悬浮毛玻璃 / 云母 / 纯色玻璃底板（双层偏移投影 + 真实局部模糊 + 顶部受光精切描边）
			UiTokens.drawFrostedPanel(
				r = r,
				x = x,
				y = y,
				w = effectiveW,
				h = cardH,
				radius = cardRad,
				theme = t,
				alphaMul = alpha,
				density = 1f,
				elevation = UiTokens.ELEVATION_FLOATING,
				shadowAlphaMul = 0.84f + hp * 0.10f,
				borderAlphaMul = 0.84f + hp * 0.14f,
				snapPixels = settled,
			)

			val (badgeCol, icon) = when (entry.type) {
				ToastType.SUCCESS -> t.success to UiIcon.CHECK
				ToastType.WARNING -> t.warning to UiIcon.BELL
				ToastType.ACCENT -> t.accent to UiIcon.SPARKLE
				ToastType.INFO -> t.accent to UiIcon.INFO
			}
			val iconFg = if (t.lightTheme) {
				ColorUtil.mix(badgeCol, 0xFF0F172A.toInt(), 0.16f)
			} else {
				ColorUtil.mix(badgeCol, 0xFFFFFFFF.toInt(), 0.26f)
			}

			// 2. 左侧同心语义图标徽章（24×24px, controlRadius = 6px, 柔色玻璃底 + 极细语义环）
			val bodyAreaH = cardH - 5f
			val iconBox = 24f
			val ix = x + 10f
			val iy = y + (bodyAreaH - iconBox) * 0.5f
			r.drawSquircleRect(
				ix,
				iy,
				iconBox,
				iconBox,
				t.controlRadius,
				ColorUtil.withAlpha(badgeCol, ((if (t.lightTheme) 26 else 44) * alpha).toInt()),
			)
			r.drawSquircleBorder(
				ix,
				iy,
				iconBox,
				iconBox,
				t.controlRadius,
				0.55f,
				ColorUtil.withAlpha(badgeCol, ((if (t.lightTheme) 56 else 84) * alpha).toInt()),
			)
			r.drawIcon(icon, ix + iconBox * 0.5f, iy + iconBox * 0.5f, UiTokens.ICON_MD, ColorUtil.multiplyAlpha(iconFg, alpha))

			// 3. 右上角悬停关闭微按钮（悬停时丝滑淡现，不占用常规视觉噪音）
			val closeR = 6.5f
			val closeCx = x + effectiveW - 12.5f
			val closeCy = y + 12.5f
			if (hp > 0.03f) {
				val overClose = hovering &&
					(ctx.mouseX - closeCx) * (ctx.mouseX - closeCx) + (ctx.mouseY - closeCy) * (ctx.mouseY - closeCy) <= (closeR + 2.5f) * (closeR + 2.5f)
				val closeBgCol = if (overClose) {
					ColorUtil.withAlpha(t.danger, (215 * alpha * hp).toInt())
				} else {
					ColorUtil.withAlpha(if (t.lightTheme) 0xFF0F172A.toInt() else 0xFFFFFFFF.toInt(), ((if (t.lightTheme) 20 else 28) * alpha * hp).toInt())
				}
				val closeIconCol = if (overClose) 0xFFFFFFFF.toInt() else t.textSecondary
				r.drawCircle(closeCx, closeCy, closeR, closeBgCol)
				r.drawIcon(UiIcon.CLOSE_X, closeCx, closeCy, 6.6f, ColorUtil.multiplyAlpha(closeIconCol, alpha * hp))
			}

			// 4. 清晰双级排版（标题采用 BODY_MEDIUM 拉开字重层级，说明采用 CAPTION）
			val tx = ix + iconBox + 9f
			val rightReserve = 11f + hp * 14f
			val maxTextW = (effectiveW - (tx - x) - rightReserve).coerceAtLeast(48f)
			val titleH = r.styledLineHeight(TextStyle.BODY_MEDIUM)
			val msgH = r.styledLineHeight(TextStyle.CAPTION)
			val textGap = 3.0f
			val textTop = y + (bodyAreaH - (titleH + textGap + msgH)) * 0.5f
			r.drawStyledText(
				ctx.ellipsize(entry.title, maxTextW),
				tx,
				textTop,
				TextStyle.BODY_MEDIUM,
				ColorUtil.multiplyAlpha(t.textPrimary, alpha),
			)
			r.drawStyledText(
				ctx.ellipsize(entry.message, maxTextW),
				tx,
				textTop + titleH + textGap,
				TextStyle.CAPTION,
				ColorUtil.multiplyAlpha(t.textSecondary, alpha),
			)

			// 5. 底部纤细语义色剩余时间进度条（悬停自动暂停）
			val barPadX = 10f
			val barW = effectiveW - barPadX * 2f
			val barH = 1.8f
			val barX = x + barPadX
			val barY = y + cardH - 4.2f
			val progressRatio = (entry.remainingSeconds / entry.totalSeconds).coerceIn(0f, 1f)
			val trackCol = ColorUtil.withAlpha(if (t.lightTheme) 0xFF0F172A.toInt() else 0xFFFFFFFF.toInt(), ((if (t.lightTheme) 16 else 20) * alpha).toInt())
			r.drawRoundedRect(barX, barY, barW, barH, barH * 0.5f, trackCol)
			val fillW = (barW * progressRatio).coerceAtLeast(if (progressRatio > 0.01f) barH else 0f)
			if (fillW > 0.5f) {
				val fillCol = ColorUtil.withAlpha(badgeCol, ((if (t.lightTheme) 195 else 218) * alpha).toInt())
				r.drawRoundedRect(barX, barY, fillW, barH, barH * 0.5f, fillCol)
			}

			r.popPose()
		}
	}

	companion object {
		/** 全局共享桌面通知队列（设置工作台与游戏内 HUD 层共用）。 */
		@JvmField
		val global: ToastManager = ToastManager()
	}
}
