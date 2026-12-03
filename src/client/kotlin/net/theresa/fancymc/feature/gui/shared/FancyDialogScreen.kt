package net.theresa.fancymc.feature.gui.shared

import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.CharacterEvent
import net.minecraft.client.input.KeyEvent
import net.minecraft.network.chat.Component
import net.theresa.fancymc.components.FancyButton
import net.theresa.fancymc.core.Rect
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiNode
import net.theresa.fancymc.dsl.UiBuilder
import net.theresa.fancymc.layout.Column
import net.theresa.fancymc.layout.ScrollContainer
import net.theresa.fancymc.render.ColorUtil
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.render.UiIcon
import net.theresa.fancymc.theme.UiTokens
import net.theresa.fancymc.ui.FancyScreenBase
import kotlin.math.abs

/**
 * 原版系统弹窗与表单对话框通用毛玻璃底座。
 *
 * 适用于确认对话框、外链确认、备份确认、提示/错误/断连、添加/编辑服务器、直接连接、安全警告等居中精巧界面：
 * - 自动根据正文行数与中间控件计算自然高度，超矮屏自动启用内部平滑滚动；
 * - 统一语义图标徽章 + 标题 + 自动换行正文 + 可选表单区 + 底部清晰动作按钮。
 */
abstract class FancyDialogScreen(
	title: Component,
	parentScreen: Screen? = null,
) : FancyScreenBase(title, parentScreen) {

	protected open val dialogMaxWidth: Float = 360f
	protected open val dialogIcon: UiIcon? = null
	protected open val dialogIconTint: Int? = null
	protected open val centerHeader: Boolean = false

	protected var dialogRect: Rect = Rect.EMPTY
		private set
	private var bodyScroll: ScrollContainer? = null
	private val actionButtons = ArrayList<FancyButton>()
	private var pendingRebuild: Boolean = false

	protected open fun dialogTitle(): String = title.string

	/** 可选多行说明文本（自动按窗口宽度折行展示）。 */
	protected open fun dialogMessage(): String? = null

	/** 构建可选表单或自定义内容区（输入框、开关、详情卡片等）。 */
	protected open fun buildDialogBody(root: UiBuilder) {}

	/** 构建底部动作按钮（自左向右排列，主操作建议置最右侧）。 */
	protected open fun buildDialogActions(actions: MutableList<FancyButton>) {}

	protected fun requestRebuild() {
		pendingRebuild = true
	}

	override fun onInitContent() {
		rebuildDialogNow()
	}

	protected fun rebuildDialogNow() {
		pendingRebuild = false
		val col = Column(gap = 8f)
		val msg = dialogMessage()
		if (!msg.isNullOrBlank()) {
			col.addChild(WrappedTextNode(msg))
		}
		buildDialogBody(UiBuilder(col))
		bodyScroll = ScrollContainer(col).padding(16f, 6f)

		actionButtons.clear()
		buildDialogActions(actionButtons)
		onLayoutContent()
	}

	override fun onBeforeRenderContent(dt: Float, reducedMotion: Boolean) {
		if (pendingRebuild) {
			rebuildDialogNow()
		}
	}

	override fun onLayoutContent() {
		val maxW = (width - 28f).coerceIn(220f.coerceAtMost(width - 12f), dialogMaxWidth)
		val headerH = if (dialogIcon != null) 42f else 34f
		val footerH = if (actionButtons.isEmpty()) 12f else 42f
		val bodyMeasuredH = bodyScroll?.content?.measureHeight((maxW - 32f).coerceAtLeast(120f))?.plus(12f) ?: 16f
		val maxH = (height - 28f).coerceAtLeast(140f)
		val totalH = (headerH + bodyMeasuredH + footerH).coerceIn(110f.coerceAtMost(maxH), maxH)
		val bodyH = (totalH - headerH - footerH).coerceAtLeast(20f)

		dialogRect = UiTokens.snapRectToPixels((width - maxW) * 0.5f, (height - totalH) * 0.5f, maxW, totalH)
		toasts.anchorBounds = dialogRect
		bodyScroll?.layout(Rect(dialogRect.x, dialogRect.y + headerH, dialogRect.width, bodyH))

		if (actionButtons.isNotEmpty()) {
			val ctrlH = UiTokens.CONTROL_H
			val btnY = dialogRect.bottom - footerH + (footerH - ctrlH) * 0.5f
			val gap = 8f
			var rx = dialogRect.right - 16f
			for (btn in actionButtons.asReversed()) {
				val bw = btn.measureNaturalWidth().coerceAtLeast(62f)
				rx -= bw
				btn.layout(Rect(rx, btnY, bw, ctrlH))
				rx -= gap
			}
		}
	}

	override fun onRenderContent(
		gui: GuiGraphicsExtractor,
		ctx: UiContext,
		openProgress: Float,
		alphaMul: Float,
		modalDepth: Float,
		partialTick: Float,
	) {
		val r = ctx.renderer
		val t = ctx.theme
		val scale = (0.94f + 0.06f * openProgress) * (1f - modalDepth * 0.02f)
		val applyScale = abs(scale - 1f) > 0.001f

		r.pushPose()
		if (applyScale) {
			r.translate(dialogRect.centerX, dialogRect.centerY)
			r.scale(scale, scale)
			r.translate(-dialogRect.centerX, -dialogRect.centerY)
		}

		UiTokens.drawFrostedPanel(
			r = r,
			x = dialogRect.x,
			y = dialogRect.y,
			w = dialogRect.width,
			h = dialogRect.height,
			radius = t.windowRadius,
			theme = t,
			alphaMul = alphaMul,
			density = 1f,
			elevation = UiTokens.ELEVATION_MODAL,
			snapPixels = !applyScale,
		)

		// 标题与语义图标
		val icon = dialogIcon
		val titleH = r.styledLineHeight(TextStyle.TITLE)
		val headerH = if (icon != null) 42f else 34f
		val titleY = dialogRect.y + (headerH - titleH) * 0.5f
		val titleScale = TextStyle.BODY.ptScale / TextStyle.TITLE.ptScale
		if (icon != null) {
			val tint = dialogIconTint ?: t.accent
			val badgeSize = 22f
			val bx = dialogRect.x + 16f
			val by = dialogRect.y + (headerH - badgeSize) * 0.5f
			val badgeBg = ColorUtil.withAlpha(tint, if (t.lightTheme) 26 else 42)
			val badgeRim = ColorUtil.withAlpha(tint, if (t.lightTheme) 56 else 86)
			r.drawSquircleRect(bx, by, badgeSize, badgeSize, 6f, ColorUtil.multiplyAlpha(badgeBg, alphaMul))
			r.drawSquircleBorder(bx, by, badgeSize, badgeSize, 6f, UiTokens.BORDER_HAIRLINE, ColorUtil.multiplyAlpha(badgeRim, alphaMul))
			r.drawIcon(icon, bx + badgeSize * 0.5f, by + badgeSize * 0.5f, 11.5f, ColorUtil.multiplyAlpha(tint, alphaMul))
			val tx = bx + badgeSize + 9f
			val availW = (dialogRect.right - tx - 16f).coerceAtLeast(48f)
			r.drawStyledText(ctx.ellipsize(dialogTitle(), availW * titleScale), tx, titleY, TextStyle.TITLE, ColorUtil.multiplyAlpha(t.textPrimary, alphaMul))
		} else if (centerHeader) {
			r.drawCenteredStyledText(
				ctx.ellipsize(dialogTitle(), (dialogRect.width - 32f) * titleScale),
				dialogRect.centerX,
				titleY,
				TextStyle.TITLE,
				ColorUtil.multiplyAlpha(t.textPrimary, alphaMul),
			)
		} else {
			r.drawStyledText(
				ctx.ellipsize(dialogTitle(), (dialogRect.width - 32f) * titleScale),
				dialogRect.x + 16f,
				titleY,
				TextStyle.TITLE,
				ColorUtil.multiplyAlpha(t.textPrimary, alphaMul),
			)
		}

		bodyScroll?.render(ctx)

		if (actionButtons.isNotEmpty()) {
			val footerTop = dialogRect.bottom - 42f
			r.drawHairline(
				dialogRect.x + 12f,
				footerTop,
				dialogRect.width - 24f,
				1f,
				ColorUtil.multiplyAlpha(t.separator, alphaMul * 0.78f),
			)
			for (btn in actionButtons) btn.render(ctx)
		}

		r.popPose()
	}

	override fun onContentMouseClicked(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		for (btn in actionButtons) {
			if (btn.mouseClicked(ctx, mouseX, mouseY, button)) return true
		}
		return bodyScroll?.mouseClicked(ctx, mouseX, mouseY, button) == true
	}

	override fun onContentMouseReleased(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		for (btn in actionButtons) {
			if (btn.mouseReleased(ctx, mouseX, mouseY, button)) return true
		}
		return bodyScroll?.mouseReleased(ctx, mouseX, mouseY, button) == true
	}

	override fun onContentMouseDragged(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int, dx: Double, dy: Double): Boolean {
		return bodyScroll?.mouseDragged(ctx, mouseX, mouseY, button, dx, dy) == true
	}

	override fun onContentMouseScrolled(ctx: UiContext, mouseX: Double, mouseY: Double, hAmount: Double, vAmount: Double): Boolean {
		return bodyScroll?.mouseScrolled(ctx, mouseX, mouseY, hAmount, vAmount) == true
	}

	override fun onContentKeyPressed(ctx: UiContext, event: KeyEvent): Boolean {
		if (bodyScroll?.keyPressed(ctx, event) == true) return true
		for (btn in actionButtons) {
			if (btn.keyPressed(ctx, event)) return true
		}
		return false
	}

	override fun onContentCharTyped(ctx: UiContext, event: CharacterEvent): Boolean {
		return bodyScroll?.charTyped(ctx, event) == true
	}

	/** 自动按宽度折行的多行说明文本节点（支持中英文混排与显式换行符）。 */
	class WrappedTextNode(
		var text: String,
		var style: TextStyle = TextStyle.BODY,
		var muted: Boolean = true,
		var customColor: Int? = null,
	) : UiNode() {
		private var cachedWidth: Float = -1f
		private var cachedText: String = ""
		private var cachedStyle: TextStyle = style
		private var cachedLines: List<String> = emptyList()

		private fun linesFor(width: Float): List<String> {
			val safeW = width.coerceAtLeast(48f)
			if (abs(cachedWidth - safeW) < 0.5f && cachedText == text && cachedStyle == style && cachedLines.isNotEmpty()) {
				return cachedLines
			}
			val out = ArrayList<String>()
			val cur = StringBuilder()
			for (ch in text) {
				if (ch == '\n') {
					out.add(cur.toString())
					cur.setLength(0)
					continue
				}
				val next = cur.toString() + ch
				val est = if (style == TextStyle.CAPTION) FancyButton.estimateCaptionWidth(next) else FancyButton.estimateBodyWidth(next)
				if (est > safeW && cur.isNotEmpty()) {
					out.add(cur.toString())
					cur.setLength(0)
				}
				cur.append(ch)
			}
			if (cur.isNotEmpty()) out.add(cur.toString())
			cachedWidth = safeW
			cachedText = text
			cachedStyle = style
			cachedLines = out
			return out
		}

		override fun measureHeight(availableWidth: Float): Float {
			val lines = linesFor(availableWidth)
			val lineStep = if (style == TextStyle.CAPTION) 12.5f else 14f
			return (lines.size.coerceAtLeast(1) * lineStep).coerceAtLeast(lineStep)
		}

		override fun onRender(ctx: UiContext) {
			val r = ctx.renderer
			val t = ctx.theme
			val fg = customColor ?: if (muted) t.textSecondary else t.textPrimary
			val lines = linesFor(bounds.width)
			val lineStep = if (style == TextStyle.CAPTION) 12.5f else 14f
			var y = bounds.y
			for (line in lines) {
				r.drawStyledText(line, bounds.x, y, style, fg)
				y += lineStep
			}
		}
	}
}
