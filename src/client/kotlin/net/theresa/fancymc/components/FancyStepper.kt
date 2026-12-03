package net.theresa.fancymc.components

import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.client.input.KeyEvent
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
 * 桌面级精巧步进切换控件（`[ ‹ | 当前值 + 微型档位点 | › ]`）。
 *
 * 用于替代 2~8 项离散配置（如界面尺寸、画质预设、区块更新优先级、世界类型等）的非必要下拉框：
 * - 零弹窗遮挡、一键直达上一档/下一档（点击左侧 `‹` 逆切，右侧 `›` 顺切，左键点击中央值顺切，右键逆切）；
 * - 当候选项数为 `2..7` 时，控件底内沿柔和呈现微型档位指示点，当前档位以主题强调色点亮，不展开即可一眼知晓总档数与当前位置；
 * - 紧凑自适应宽度，在单列与双列设置网格中均干练克制，支持键盘聚焦 `←/→/Enter` 调节与禁用态。
 */
class FancyStepper(
	var options: List<String>,
	selectedIndex: Int = 0,
	var label: String = "",
	var wrapAround: Boolean = true,
	var onChanged: ((Int, String) -> Unit)? = null,
) : UiNode() {
	var selectedIndex: Int = if (options.isEmpty()) 0 else selectedIndex.coerceIn(0, options.lastIndex)
		set(value) {
			field = if (options.isEmpty()) 0 else value.coerceIn(0, options.lastIndex)
		}

	private val leftHoverAnim = AnimatedFloat(0f, UiTokens.HOVER_SPEED)
	private val rightHoverAnim = AnimatedFloat(0f, UiTokens.HOVER_SPEED)
	private val centerHoverAnim = AnimatedFloat(0f, UiTokens.HOVER_SPEED)

	init {
		preferredHeight = UiTokens.CONTROL_H
	}

	override fun matchesFilter(queryLower: String): Boolean =
		super.matchesFilter(queryLower) ||
			label.lowercase().contains(queryLower) ||
			options.any { it.lowercase().contains(queryLower) }

	override fun measureHeight(availableWidth: Float): Float = preferredHeight

	private fun computeControlRect(): Rect {
		val h = UiTokens.CONTROL_H.coerceAtMost(bounds.height.coerceAtLeast(18f))
		val y = bounds.y + (bounds.height - h) * 0.5f
		if (label.isEmpty()) return Rect(bounds.x, y, bounds.width, h)

		val rightColW = UiTokens.formRightColWidth(bounds.width)
		if (bounds.width <= 330f) {
			return Rect(bounds.right - rightColW, y, rightColW, h)
		}
		// 单列下按选项内容自然紧凑收口右对齐，精巧克制不拉成空洞巨框
		var longestOptW = 34f
		for (opt in options) {
			longestOptW = maxOf(longestOptW, FancyButton.estimateBodyWidth(opt))
		}
		val naturalW = (longestOptW + ARROW_ZONE_W * 2f + 22f).coerceIn(104f, minOf(164f, rightColW))
		return Rect(bounds.right - naturalW, y, naturalW, h)
	}

	private fun stepBy(delta: Int): Boolean {
		val count = options.size
		if (count <= 1) return false
		val next = if (wrapAround) {
			Math.floorMod(selectedIndex + delta, count)
		} else {
			(selectedIndex + delta).coerceIn(0, count - 1)
		}
		if (next == selectedIndex) return false
		selectedIndex = next
		onChanged?.invoke(next, options[next])
		return true
	}

	override fun onRender(ctx: UiContext) {
		val count = options.size
		if (count <= 0) return
		val r = ctx.renderer
		val t = ctx.theme
		val dimAlpha = if (enabled) 1f else UiTokens.DISABLED_ALPHA
		val rawCtrl = computeControlRect()
		val box = UiTokens.snapRectToPixels(rawCtrl.x, rawCtrl.y, rawCtrl.width, rawCtrl.height)
		val radius = t.controlRadius

		val bodyLineH = r.styledLineHeight(TextStyle.BODY)
		if (label.isNotEmpty()) {
			val labelGap = if (bounds.width <= 310f) 8f else UiTokens.LABEL_CONTROL_GAP
			val maxLabelW = (box.x - bounds.x - labelGap).coerceAtLeast(24f)
			val ly = bounds.y + (bounds.height - bodyLineH) * 0.5f
			r.drawStyledText(ctx.ellipsize(label, maxLabelW), bounds.x, ly, TextStyle.BODY, ColorUtil.multiplyAlpha(t.textPrimary, dimAlpha))
		}

		val arrowW = (if (box.width <= 110f) 14.5f else ARROW_ZONE_W).coerceAtMost(box.width * 0.22f)
		val leftRect = Rect(box.x, box.y, arrowW, box.height)
		val rightRect = Rect(box.right - arrowW, box.y, arrowW, box.height)
		val centerRect = Rect(leftRect.right, box.y, (rightRect.x - leftRect.right).coerceAtLeast(16f), box.height)

		val canInteract = enabled && ctx.pointerAllowed && count > 1
		val canStepPrev = canInteract && (wrapAround || selectedIndex > 0)
		val canStepNext = canInteract && (wrapAround || selectedIndex < count - 1)

		val hoverL = canStepPrev && leftRect.contains(ctx.mouseX, ctx.mouseY)
		val hoverR = canStepNext && rightRect.contains(ctx.mouseX, ctx.mouseY)
		val hoverC = canInteract && centerRect.contains(ctx.mouseX, ctx.mouseY)

		leftHoverAnim.setTarget(if (hoverL) 1f else 0f)
		rightHoverAnim.setTarget(if (hoverR) 1f else 0f)
		centerHoverAnim.setTarget(if (hoverC) 1f else 0f)
		val lp = leftHoverAnim.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)
		val rp = rightHoverAnim.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)
		val cp = centerHoverAnim.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)

		val baseBg = ColorUtil.mix(t.controlSurface, t.controlSurfaceHover, cp * 0.65f)
		UiTokens.drawControlSurface(
			r = r,
			x = box.x,
			y = box.y,
			w = box.width,
			h = box.height,
			radius = radius,
			fillArgb = ColorUtil.multiplyAlpha(baseBg, dimAlpha),
			borderArgb = ColorUtil.multiplyAlpha(t.borderStrong, dimAlpha),
			thickness = UiTokens.BORDER_LIT_RIM,
			litBorder = true,
			elevated = true,
			theme = t,
			shadowAlphaMul = dimAlpha,
			snapPixels = false,
		)
		UiTokens.drawFocusRing(r, box.x, box.y, box.width, box.height, radius, focusAnim.value, t)

		val zoneHoverFill = if (t.lightTheme) 0x12000000 else 0x1CFFFFFF
		if (lp > 0.02f) {
			r.drawSquircleRect(
				leftRect.x + 1.5f,
				leftRect.y + 1.5f,
				(leftRect.width - 2f).coerceAtLeast(4f),
				leftRect.height - 3f,
				t.innerControlRadius,
				ColorUtil.multiplyAlpha(zoneHoverFill, lp * dimAlpha),
			)
		}
		if (rp > 0.02f) {
			r.drawSquircleRect(
				rightRect.x + 0.5f,
				rightRect.y + 1.5f,
				(rightRect.width - 2f).coerceAtLeast(4f),
				rightRect.height - 3f,
				t.innerControlRadius,
				ColorUtil.multiplyAlpha(zoneHoverFill, rp * dimAlpha),
			)
		}

		// 左右步进触点极淡内分割线
		val sepH = box.height * 0.44f
		val sepY = box.y + (box.height - sepH) * 0.5f
		val sepCol = ColorUtil.multiplyAlpha(t.separator, 0.72f * dimAlpha)
		r.drawHairline(leftRect.right, sepY, 0.75f, sepH, sepCol)
		r.drawHairline(rightRect.x, sepY, 0.75f, sepH, sepCol)

		// 左右镜像 SDF 箭头图标
		val leftIconCol = ColorUtil.multiplyAlpha(
			if (!canStepPrev) t.textMuted else ColorUtil.mix(t.textSecondary, t.textPrimary, 0.25f + lp * 0.75f),
			if (canStepPrev) dimAlpha else dimAlpha * 0.45f,
		)
		val rightIconCol = ColorUtil.multiplyAlpha(
			if (!canStepNext) t.textMuted else ColorUtil.mix(t.textSecondary, t.textPrimary, 0.25f + rp * 0.75f),
			if (canStepNext) dimAlpha else dimAlpha * 0.45f,
		)
		r.drawIcon(UiIcon.CHEVRON_LEFT, leftRect.centerX, leftRect.centerY, 7.6f, leftIconCol)
		r.drawIcon(UiIcon.CHEVRON_RIGHT, rightRect.centerX, rightRect.centerY, 7.6f, rightIconCol)

		// 中央当前值 + 底部微型档位指示点（2..7 项展示，一眼洞悉当前位置与总档数）
		val showDots = count in 2..7 && centerRect.width >= 34f
		val textYOffset = if (showDots) -1.9f else 0f
		val currentText = options.getOrNull(selectedIndex) ?: ""
		val shown = ctx.ellipsize(currentText, (centerRect.width - 6f).coerceAtLeast(12f))
		r.drawCenteredStyledText(
			shown,
			centerRect.centerX,
			box.y + (box.height - bodyLineH) * 0.5f + textYOffset,
			TextStyle.BODY,
			ColorUtil.multiplyAlpha(t.textPrimary, dimAlpha),
		)

		if (showDots) {
			val dotW = 3.0f
			val activeDotW = 6.2f
			val dotH = 1.4f
			val dotGap = 2.0f
			val totalDotsW = (count - 1) * dotW + activeDotW + (count - 1) * dotGap
			var dx = centerRect.centerX - totalDotsW * 0.5f
			val dy = box.bottom - 2.6f
			val inactiveCol = ColorUtil.multiplyAlpha(
				if (t.lightTheme) ColorUtil.withAlpha(t.textMuted, 82) else ColorUtil.withAlpha(0xFFFFFFFF.toInt(), 46),
				dimAlpha,
			)
			val activeCol = ColorUtil.multiplyAlpha(t.accent, dimAlpha)
			for (i in 0 until count) {
				val w = if (i == selectedIndex) activeDotW else dotW
				r.drawRoundedRect(dx, dy, w, dotH, dotH * 0.5f, if (i == selectedIndex) activeCol else inactiveCol)
				dx += w + dotGap
			}
		}
	}

	override fun mouseClicked(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		if (!isInteractiveAt(ctx, mouseX, mouseY) || options.size <= 1) return false
		val ctrl = computeControlRect()
		if (!ctrl.contains(mouseX, mouseY)) return false

		val isLeft = UiInput.isLeftButton(button)
		val isRight = UiInput.isRightButton(button)
		if (!isLeft && !isRight) return false

		val arrowW = (if (ctrl.width <= 110f) 14.5f else ARROW_ZONE_W).coerceAtMost(ctrl.width * 0.22f)
		val delta = when {
			isRight -> -1
			mouseX.toFloat() < ctrl.x + arrowW -> -1
			mouseX.toFloat() > ctrl.right - arrowW -> 1
			else -> 1
		}
		ctx.requestFocus(this)
		stepBy(delta)
		return true
	}

	override fun keyPressed(ctx: UiContext, event: KeyEvent): Boolean {
		if (!ctx.isFocused(this) || !enabled || options.size <= 1) return false
		return when {
			event.key() == InputConstants.KEY_LEFT -> stepBy(-1)
			event.key() == InputConstants.KEY_RIGHT || event.isConfirmation -> stepBy(1)
			else -> false
		}
	}

	companion object {
		private const val ARROW_ZONE_W = 17f
	}
}
