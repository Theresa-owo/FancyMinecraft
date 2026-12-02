package net.theresa.fancymc.core

import net.minecraft.client.input.CharacterEvent
import net.minecraft.client.input.KeyEvent
import net.theresa.fancymc.animation.SpringFloat
import net.theresa.fancymc.render.ColorUtil
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.theme.UiTokens

/**
 * 顶层弹出面板、桌面模态对话框与超椭圆 Tooltip 统一托管管理器。
 *
 * 支持打开与关闭双向弹簧过渡动画（关闭时平滑缩隐，不再瞬间闪逝）。
 */
class OverlayManager {
	interface OverlayPopup {
		fun bounds(): Rect
		fun dimBackdrop(): Boolean = false
		fun dismissOnOutsideClick(): Boolean = true
		fun render(ctx: UiContext, openProgress: Float)
		fun mouseClicked(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean
		fun mouseReleased(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean = false
		fun mouseDragged(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int, dx: Double, dy: Double): Boolean = false
		fun mouseScrolled(ctx: UiContext, mouseX: Double, mouseY: Double, hAmount: Double, vAmount: Double): Boolean = false
		fun keyPressed(ctx: UiContext, event: KeyEvent): Boolean = false
		fun charTyped(ctx: UiContext, event: CharacterEvent): Boolean = false
	}

	private var activeOwner: Any? = null
	private var activePopup: OverlayPopup? = null
	private var dismissing: Boolean = false
	private val popupSpring = SpringFloat.snappy(0f)

	private var tooltipText: String? = null
	private var tooltipX = 0f
	private var tooltipY = 0f
	private val tooltipSpring = SpringFloat.snappy(0f)

	val hasActivePopup: Boolean get() = activePopup != null && !dismissing

	fun isOwnerOpen(owner: Any): Boolean = activePopup != null && !dismissing && activeOwner === owner

	fun beginFrame() {
		tooltipText = null
	}

	fun showPopup(owner: Any, popup: OverlayPopup) {
		activeOwner = owner
		activePopup = popup
		dismissing = false
		popupSpring.snap(0.08f)
		popupSpring.setTarget(1f)
	}

	/** 触发平滑退场弹簧动画（支持 reducedMotion 即刻关闭）。 */
	fun dismissPopup(immediate: Boolean = false) {
		if (activePopup == null) return
		if (immediate) {
			activeOwner = null
			activePopup = null
			dismissing = false
			popupSpring.snap(0f)
		} else {
			dismissing = true
			popupSpring.setTarget(0f)
		}
	}

	fun requestTooltip(text: String, anchorX: Float, anchorY: Float) {
		if (hasActivePopup || text.isEmpty()) return
		tooltipText = text
		tooltipX = anchorX
		tooltipY = anchorY
	}

	fun render(ctx: UiContext) {
		val r = ctx.renderer
		val t = ctx.theme

		activePopup?.let { popup ->
			val open = popupSpring.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1.10f)
			if (dismissing && open <= 0.03f) {
				activeOwner = null
				activePopup = null
				dismissing = false
				popupSpring.snap(0f)
				return
			}
			if (popup.dimBackdrop()) {
				val alpha = open.coerceIn(0f, 1f)
				r.drawRect(
					0f, 0f, ctx.screenWidth.toFloat(), ctx.screenHeight.toFloat(),
					ColorUtil.withAlpha(0xFF020617.toInt(), (72f * alpha).toInt()),
				)
			}
			popup.render(ctx, open)
			return
		}

		val tip = tooltipText
		tooltipSpring.setTarget(if (tip != null) 1f else 0f)
		val tipProgress = tooltipSpring.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)
		if (tip != null && tipProgress > 0.04f) {
			val padX = 7f
			val h = 17f
			val textW = r.styledTextWidth(tip, TextStyle.CAPTION)
			val w = textW + padX * 2f
			val bx = (tooltipX + 10f).coerceIn(6f, (ctx.screenWidth - w - 6f).coerceAtLeast(6f))
			val by = (tooltipY - h - 7f).let { candidate ->
				if (candidate < 6f) (tooltipY + 14f).coerceAtMost(ctx.screenHeight - h - 6f) else candidate
			}
			val tipRad = t.controlRadius
			UiTokens.drawFrostedPanel(
				r = r,
				x = bx,
				y = by,
				w = w,
				h = h,
				radius = tipRad,
				theme = t,
				alphaMul = tipProgress,
				density = 1f,
				elevation = UiTokens.ELEVATION_FLOATING,
				shadowAlphaMul = 0.65f,
				borderAlphaMul = 0.80f,
				snapPixels = true,
			)
			r.drawStyledText(
				tip,
				bx + padX,
				by + (h - r.styledLineHeight(TextStyle.CAPTION)) * 0.5f,
				TextStyle.CAPTION,
				ColorUtil.multiplyAlpha(t.textPrimary, tipProgress),
				false,
			)
		}
	}

	fun mouseClicked(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		val popup = activePopup ?: return false
		if (dismissing) return false
		if (popup.bounds().contains(mouseX, mouseY)) {
			return popup.mouseClicked(ctx, mouseX, mouseY, button)
		}
		if (UiInput.isLeftButton(button) && popup.dismissOnOutsideClick()) {
			dismissPopup()
		}
		return true
	}

	fun mouseReleased(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		val popup = activePopup ?: return false
		if (dismissing) return false
		return popup.mouseReleased(ctx, mouseX, mouseY, button) || true
	}

	fun mouseDragged(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int, dx: Double, dy: Double): Boolean {
		val popup = activePopup ?: return false
		if (dismissing) return false
		return popup.mouseDragged(ctx, mouseX, mouseY, button, dx, dy) || true
	}

	fun mouseScrolled(ctx: UiContext, mouseX: Double, mouseY: Double, hAmount: Double, vAmount: Double): Boolean {
		val popup = activePopup ?: return false
		if (dismissing) return false
		return popup.mouseScrolled(ctx, mouseX, mouseY, hAmount, vAmount) || true
	}

	fun keyPressed(ctx: UiContext, event: KeyEvent): Boolean {
		val popup = activePopup ?: return false
		if (dismissing) return false
		if (event.isEscape) {
			dismissPopup()
			return true
		}
		return popup.keyPressed(ctx, event) || true
	}

	fun charTyped(ctx: UiContext, event: CharacterEvent): Boolean {
		val popup = activePopup ?: return false
		if (dismissing) return false
		return popup.charTyped(ctx, event) || true
	}
}
