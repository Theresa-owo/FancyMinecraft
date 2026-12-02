package net.theresa.fancymc.demo

import net.theresa.fancymc.animation.Easing
import net.theresa.fancymc.animation.SpringFloat
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiInput
import net.theresa.fancymc.core.UiNode
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.render.ColorUtil
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.theme.UiTokens

/**
 * 紧凑物理弹簧 vs 传统 CubicOut 动效对比画布（点击随时中途打断重播）。
 */
class RenderLabCanvas : UiNode() {
	private val springBouncy = SpringFloat.bouncy(0f)
	private val springSmooth = SpringFloat.smooth(0f)
	private val springSnappy = SpringFloat.snappy(0f)
	private var cubicElapsed = 0f
	private var targetSide = 1f

	init {
		preferredHeight = 104f
		replay()
	}

	fun replay() {
		targetSide = if (targetSide > 0.5f) 0f else 1f
		springBouncy.setTarget(targetSide)
		springSmooth.setTarget(targetSide)
		springSnappy.setTarget(targetSide)
		cubicElapsed = 0f
	}

	override fun measureHeight(availableWidth: Float): Float = preferredHeight

	override fun onRender(ctx: UiContext) {
		val r = ctx.renderer
		val t = ctx.theme

		r.drawSquircleRect(bounds.x, bounds.y, bounds.width, bounds.height, t.surfaceRadius, t.tileBg)

		r.drawStyledText(I18n.tr("lab.canvas_title"), bounds.x + 12f, bounds.y + 7f, TextStyle.HEADLINE, t.textPrimary)
		r.drawStyledText(I18n.tr("lab.canvas_sub"), bounds.x + 12f, bounds.y + 20f, TextStyle.CAPTION, t.textSecondary)

		val bouncyP = springBouncy.update(ctx.deltaSeconds, ctx.reducedMotion)
		val smoothP = springSmooth.update(ctx.deltaSeconds, ctx.reducedMotion)
		val snappyP = springSnappy.update(ctx.deltaSeconds, ctx.reducedMotion)

		cubicElapsed = (cubicElapsed + ctx.deltaSeconds * 2.2f).coerceAtMost(1f)
		val cBase = Easing.CUBIC_OUT(cubicElapsed)
		val cubicP = if (targetSide > 0.5f) cBase else 1f - cBase

		val tracks = listOf(
			Triple("Bouncy Spring", bouncyP, t.accent),
			Triple("Smooth Spring", smoothP, t.success),
			Triple("Snappy Spring", snappyP, t.warning),
			Triple(I18n.tr("lab.curve_cubic"), cubicP, t.textMuted),
		)

		val trackStartX = bounds.x + 12f
		val trackW = (bounds.width - 24f).coerceAtLeast(30f)
		var ty = bounds.y + 34f
		for ((name, prog, col) in tracks) {
			r.drawStyledText(name, trackStartX, ty, TextStyle.CAPTION, t.textSecondary)
			val barY = ty + 10f
			r.drawRoundedRect(trackStartX, barY, trackW, 3f, 1.5f, t.controlBg)
			val ballX = trackStartX + 5f + (trackW - 10f) * prog.coerceIn(-0.06f, 1.06f)
			UiTokens.drawControlShadow(r, ballX - 4f, barY - 2.5f, 8f, 8f, 4f, t)
			r.drawCircle(ballX, barY + 1.5f, 4f, col)
			ty += 19.5f
		}
	}

	override fun mouseClicked(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		if (!UiInput.isLeftButton(button) || !isInteractiveAt(ctx, mouseX, mouseY)) return false
		replay()
		return true
	}
}
