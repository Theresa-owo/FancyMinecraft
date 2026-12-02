package net.theresa.fancymc.components

import net.theresa.fancymc.animation.SpringFloat
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiInput
import net.theresa.fancymc.core.UiNode
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.render.ColorUtil
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.theme.UiTheme
import net.theresa.fancymc.theme.UiTokens

/**
 * 桌面级主题预览三联选择卡（`70px` 标准高度 + 同心内嵌微缩双栏窗体预览 + 独立弹簧选中边框）。
 */
class FancyAppearancePicker(
	var themes: List<UiTheme>,
	var selectedId: String,
	var onSelect: ((UiTheme) -> Unit)? = null,
) : UiNode() {
	private val selectSprings = HashMap<String, SpringFloat>()

	init {
		preferredHeight = 70f
	}

	override fun measureHeight(availableWidth: Float): Float = preferredHeight

	override fun onRender(ctx: UiContext) {
		if (themes.isEmpty()) return
		val r = ctx.renderer
		val t = ctx.theme
		val count = themes.size
		val colW = bounds.width / count.toFloat()
		val previewW = (colW - 18f).coerceIn(70f, 104f)
		val previewH = 48f
		val titleGap = 5.5f
		val titleH = r.styledLineHeight(TextStyle.CAPTION)
		val blockH = previewH + titleGap + titleH
		val topOffset = (bounds.height - blockH) * 0.5f

		for ((i, preset) in themes.withIndex()) {
			val centerX = bounds.x + colW * (i + 0.5f)
			val px = centerX - previewW * 0.5f
			val py = bounds.y + topOffset
			val selected = preset.id == selectedId

			val spring = selectSprings.getOrPut(preset.id) { SpringFloat.snappy(if (selected) 1f else 0f) }
			spring.setTarget(if (selected) 1f else 0f)
			val selP = spring.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)

			val winRad = t.cardRadius
			val pBox = UiTokens.snapRectToPixels(px, py, previewW, previewH)
			UiTokens.drawCardShadow(r, pBox.x, pBox.y, pBox.width, pBox.height, winRad, t)
			val isMidnight = preset.id.contains("midnight")
			// 直接消费各主题预设的 Cool Slate 真实色阶，确保缩略图与主窗体色温 100% 一致
			val baseWindowCol = ColorUtil.withAlpha(preset.windowBg, 255)
			r.drawSquircleRect(pBox.x, pBox.y, pBox.width, pBox.height, winRad, baseWindowCol)

			// 内嵌微缩双栏窗体预览（外 9f - 内边距 POPOVER_PAD(3f) = 6f 精确同心，实时联动全局强调色）
			val liveAccent = t.accent
			val sidePad = UiTokens.POPOVER_PAD
			val miniSideW = pBox.width * 0.29f
			val sideCol = ColorUtil.withAlpha(preset.sidebarBg, 255)
			r.drawSquircleRect(pBox.x + sidePad, pBox.y + sidePad, miniSideW, pBox.height - sidePad * 2f, t.controlRadius, sideCol)

			r.drawSquircleRect(pBox.x + sidePad + 2.5f, pBox.y + 7f, miniSideW - 5f, 5.5f, 2.2f, ColorUtil.withAlpha(liveAccent, 220))
			r.drawRoundedRect(pBox.x + sidePad + 3.5f, pBox.y + 16f, miniSideW - 8f, 2.5f, 1.25f, preset.controlBg)
			r.drawRoundedRect(pBox.x + sidePad + 3.5f, pBox.y + 21.5f, miniSideW - 10f, 2.5f, 1.25f, preset.controlBg)

			val cardX = pBox.x + sidePad + miniSideW + 3.5f
			val cardW = pBox.width - sidePad - miniSideW - 7f
			val cardBg = if (preset.lightTheme) 0xFFFFFFFF.toInt() else ColorUtil.withAlpha(preset.controlSurface, 255)
			r.drawSquircleRect(cardX, pBox.y + 5f, cardW, 14.5f, t.innerControlRadius, cardBg)
			r.drawSquircleRect(cardX, pBox.y + 22f, cardW, 16.5f, t.innerControlRadius, cardBg)
			if (!preset.lightTheme) {
				val innerRim = if (isMidnight) 0x486688CC else 0x3894A3B8
				r.drawSquircleBorder(cardX, pBox.y + 5f, cardW, 14.5f, t.innerControlRadius, 0.55f, innerRim)
				r.drawSquircleBorder(cardX, pBox.y + 22f, cardW, 16.5f, t.innerControlRadius, 0.55f, innerRim)
			}

			r.drawRoundedRect(cardX + cardW - 11.5f, pBox.y + 9.5f, 8.5f, 4.8f, 2.4f, liveAccent)
			r.drawCircle(cardX + cardW - 5.4f, pBox.y + 11.9f, 1.8f, 0xFFFFFFFF.toInt())
			r.drawRoundedRect(cardX + 3.5f, pBox.y + 10.8f, (cardW - 19f).coerceAtLeast(7f), 2.5f, 1.25f, preset.controlBg)
			r.drawRoundedRect(cardX + 3.5f, pBox.y + 26.8f, (cardW * 0.60f).coerceAtLeast(9f), 2.5f, 1.25f, liveAccent)
			r.drawRoundedRect(cardX + 3.5f, pBox.y + 32.0f, (cardW * 0.40f).coerceAtLeast(7f), 2.5f, 1.25f, preset.controlBg)

			val defaultRim = if (!t.lightTheme) ColorUtil.withAlpha(t.borderStrong, 200) else t.border
			val borderCol = ColorUtil.lerp(defaultRim, liveAccent, selP)
			val borderThick = 0.78f + selP * 0.44f
			r.drawSquircleBorder(pBox.x, pBox.y, pBox.width, pBox.height, winRad, borderThick, borderCol)

			val title = I18n.tr("theme.${preset.id}")
			val ty = pBox.y + pBox.height + titleGap
			r.drawCenteredStyledText(
				title,
				centerX,
				ty,
				TextStyle.CAPTION,
				ColorUtil.lerp(t.textSecondary, t.textPrimary, selP),
			)
		}
	}

	override fun mouseClicked(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		if (!UiInput.isLeftButton(button) || !isInteractiveAt(ctx, mouseX, mouseY) || themes.isEmpty()) return false
		val colW = bounds.width / themes.size.toFloat()
		val idx = ((mouseX.toFloat() - bounds.x) / colW).toInt().coerceIn(0, themes.lastIndex)
		val picked = themes[idx]
		if (picked.id != selectedId) {
			selectedId = picked.id
			onSelect?.invoke(picked)
		}
		return true
	}
}
