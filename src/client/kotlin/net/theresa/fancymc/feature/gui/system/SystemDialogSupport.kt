package net.theresa.fancymc.feature.gui.system

import net.minecraft.client.Minecraft
import net.theresa.fancymc.components.FancyButton
import net.theresa.fancymc.components.ToastManager
import net.theresa.fancymc.core.Rect
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiNode
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.render.ColorUtil
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.render.UiIcon
import net.theresa.fancymc.theme.UiTokens
import kotlin.math.abs

/**
 * 系统弹窗域内部共享视觉组件与纯逻辑辅助工具。
 *
 * 严格遵循通透微玻璃层级规范：
 * - 零大色块，全部表面与语义色调实时跟随浅色 / 深色 / 午夜三套主题；
 * - 全部折行与测宽逻辑仅依赖纯数学估算宽度，保证点击阶段（`ctx.rendererOrNull == null`）零异常。
 */
internal object SystemDialogSupport {

	/**
	 * 将文本安全写入系统剪贴板并推送全局毛玻璃通知。
	 */
	fun copyToClipboardWithToast(
		minecraft: Minecraft,
		text: String,
		successMessageKey: String,
	) {
		val copied = runCatching {
			minecraft.keyboardHandler.setClipboard(text)
		}.isSuccess
		if (copied) {
			ToastManager.global.push(
				I18n.tr("fancyminecraft.gui.system.toast.copied_title"),
				I18n.tr(successMessageKey),
				ToastManager.ToastType.SUCCESS,
			)
		} else {
			ToastManager.global.push(
				I18n.tr("fancyminecraft.gui.system.toast.copy_failed_title"),
				I18n.tr("fancyminecraft.gui.system.toast.copy_failed"),
				ToastManager.ToastType.WARNING,
			)
		}
	}

	/**
	 * 在极窄窗口或较长双语译文下对底部多按钮执行防溢出等比排布。
	 *
	 * 若原排布已完全处于对话框左右留白内则原样保留；若最左侧按钮越界，
	 * 则在安全内边距范围内按自然宽度比例收缩各按钮宽度（文字由 [FancyButton] 自动省略）。
	 */
	fun fitFooterButtons(dialogRect: Rect, buttons: List<FancyButton>) {
		if (buttons.isEmpty() || dialogRect.isEmpty) return
		val marginX = 16f
		val leftLimit = dialogRect.x + marginX
		if (buttons.first().bounds.x >= leftLimit - 0.5f) return

		val availW = (dialogRect.width - marginX * 2f).coerceAtLeast(80f)
		val gap = if (buttons.size >= 3) 6f else 8f
		val totalGaps = gap * (buttons.size - 1)
		val usableW = (availW - totalGaps).coerceAtLeast(buttons.size * 44f)
		val naturalWidths = buttons.map { it.measureNaturalWidth().coerceAtLeast(52f) }
		val naturalSum = naturalWidths.sum().coerceAtLeast(1f)
		val scale = (usableW / naturalSum).coerceAtMost(1f)

		val btnY = buttons.first().bounds.y
		val btnH = buttons.first().bounds.height.coerceAtLeast(UiTokens.CONTROL_H)
		var rx = dialogRect.right - marginX
		for (i in buttons.indices.reversed()) {
			val bw = (naturalWidths[i] * scale).coerceAtLeast(44f)
			rx -= bw
			buttons[i].layout(Rect(rx, btnY, bw, btnH))
			rx -= gap
		}
	}

	/**
	 * 格式化防误触倒计时提示文本（将剩余游戏刻向上取整换算为秒）。
	 */
	fun formatUnlockCountdown(ticksRemaining: Int): String {
		val seconds = ((ticksRemaining + 19) / 20).coerceAtLeast(1)
		return I18n.tr("fancyminecraft.gui.system.confirm.unlock_countdown", seconds)
	}

	/**
	 * 按可用宽度对中英文及无空格长 URL 执行纯数学安全折行（支持 `\r\n` / `\n` 显式分段）。
	 */
	fun wrapLines(text: String, maxWidth: Float, style: TextStyle): List<String> {
		val safeW = maxWidth.coerceAtLeast(48f)
		val normalized = text.replace("\r\n", "\n").replace('\r', '\n')
		if (normalized.isEmpty()) return listOf("")
		val out = ArrayList<String>(4)
		val cur = StringBuilder()
		for (ch in normalized) {
			if (ch == '\n') {
				out.add(cur.toString())
				cur.setLength(0)
				continue
			}
			val next = cur.toString() + ch
			val est = estimateWidth(next, style)
			if (est > safeW && cur.isNotEmpty()) {
				out.add(cur.toString())
				cur.setLength(0)
			}
			cur.append(ch)
		}
		if (cur.isNotEmpty() || normalized.endsWith('\n')) {
			out.add(cur.toString())
		}
		return if (out.isEmpty()) listOf("") else out
	}

	private fun estimateWidth(text: String, style: TextStyle): Float = when (style) {
		TextStyle.CAPTION -> FancyButton.estimateCaptionWidth(text)
		else -> FancyButton.estimateBodyWidth(text)
	}
}

/**
 * 对话框内嵌柔和语义提示横幅（通透轻染色底 + 极细语义描边 + 图标 + 自动折行小字说明）。
 */
internal class SystemNoticeBanner(
	var text: String,
	var icon: UiIcon = UiIcon.ALERT,
	var tone: Tone = Tone.WARNING,
) : UiNode() {
	enum class Tone {
		ACCENT,
		WARNING,
		DANGER,
	}

	private var cachedText: String = ""
	private var cachedWidth: Float = -1f
	private var cachedLines: List<String> = emptyList()

	private val padX = 10f
	private val padY = 8f
	private val iconSize = UiTokens.ICON_SM
	private val iconGap = 7f
	private val lineStep = 12f

	private fun linesFor(totalWidth: Float): List<String> {
		val textW = (totalWidth - padX * 2f - iconSize - iconGap).coerceAtLeast(48f)
		if (cachedText == text && abs(cachedWidth - textW) < 0.5f && cachedLines.isNotEmpty()) {
			return cachedLines
		}
		cachedText = text
		cachedWidth = textW
		cachedLines = SystemDialogSupport.wrapLines(text, textW, TextStyle.CAPTION)
		return cachedLines
	}

	override fun measureHeight(availableWidth: Float): Float {
		val lines = linesFor(availableWidth)
		return (padY * 2f + lines.size.coerceAtLeast(1) * lineStep).coerceAtLeast(28f)
	}

	override fun onRender(ctx: UiContext) {
		val r = ctx.renderer
		val t = ctx.theme
		val tint = when (tone) {
			Tone.ACCENT -> t.accent
			Tone.WARNING -> t.warning
			Tone.DANGER -> t.danger
		}
		val bg = ColorUtil.withAlpha(tint, if (t.lightTheme) 22 else 34)
		val border = ColorUtil.withAlpha(tint, if (t.lightTheme) 62 else 82)
		val fg = ColorUtil.mix(tint, t.textPrimary, if (t.lightTheme) 0.34f else 0.44f)

		val box = UiTokens.snapRectToPixels(bounds.x, bounds.y, bounds.width, bounds.height)
		r.drawSquircleRect(box.x, box.y, box.width, box.height, t.controlRadius, bg)
		r.drawSquircleBorder(box.x, box.y, box.width, box.height, t.controlRadius, UiTokens.BORDER_HAIRLINE, border)

		val iconCx = box.x + padX + iconSize * 0.5f
		val iconCy = box.y + padY + lineStep * 0.5f
		r.drawIcon(icon, iconCx, iconCy, iconSize, tint)

		val lines = linesFor(box.width)
		val tx = box.x + padX + iconSize + iconGap
		val lineH = r.styledLineHeight(TextStyle.CAPTION)
		var ty = box.y + padY + (lineStep - lineH) * 0.5f
		for (line in lines) {
			r.drawStyledText(line, tx, ty, TextStyle.CAPTION, fg)
			ty += lineStep
		}
	}
}

/**
 * 对话框内嵌凹陷微玻璃详情盒（适用于高亮展示目标 URI、断连原因或详细报错文本）。
 */
internal class SystemDetailWell(
	var text: String,
	var label: String? = null,
	var highlightAccent: Boolean = false,
	var textStyle: TextStyle = TextStyle.BODY,
) : UiNode() {
	private var cachedText: String = ""
	private var cachedWidth: Float = -1f
	private var cachedLines: List<String> = emptyList()

	private val padX = 11f
	private val padY = 8f
	private val labelH = 12f
	private val labelGap = 4f

	private fun lineStep(): Float = if (textStyle == TextStyle.CAPTION) 12.5f else 14f

	private fun linesFor(totalWidth: Float): List<String> {
		val innerW = (totalWidth - padX * 2f).coerceAtLeast(48f)
		if (cachedText == text && abs(cachedWidth - innerW) < 0.5f && cachedLines.isNotEmpty()) {
			return cachedLines
		}
		cachedText = text
		cachedWidth = innerW
		cachedLines = SystemDialogSupport.wrapLines(text, innerW, textStyle)
		return cachedLines
	}

	override fun measureHeight(availableWidth: Float): Float {
		val lines = linesFor(availableWidth)
		val headerExtra = if (!label.isNullOrBlank()) labelH + labelGap else 0f
		return (padY * 2f + headerExtra + lines.size.coerceAtLeast(1) * lineStep()).coerceAtLeast(30f)
	}

	override fun onRender(ctx: UiContext) {
		val r = ctx.renderer
		val t = ctx.theme
		UiTokens.drawInsetWell(
			r = r,
			x = bounds.x,
			y = bounds.y,
			w = bounds.width,
			h = bounds.height,
			radius = t.controlRadius,
			fillArgb = t.controlBg,
			borderArgb = t.border,
			theme = t,
		)

		val tx = bounds.x + padX
		var ty = bounds.y + padY
		val innerW = (bounds.width - padX * 2f).coerceAtLeast(32f)
		label?.takeIf { it.isNotBlank() }?.let { caption ->
			val capH = r.styledLineHeight(TextStyle.CAPTION)
			r.drawStyledText(
				ctx.ellipsize(caption, innerW),
				tx,
				ty + (labelH - capH) * 0.5f,
				TextStyle.CAPTION,
				t.textMuted,
			)
			ty += labelH + labelGap
		}

		val fg = if (highlightAccent) {
			ColorUtil.mix(t.accent, t.textPrimary, if (t.lightTheme) 0.14f else 0.30f)
		} else {
			t.textPrimary
		}
		val step = lineStep()
		val bodyH = r.styledLineHeight(textStyle)
		val lines = linesFor(bounds.width)
		var lineY = ty + (step - bodyH) * 0.5f
		for (line in lines) {
			if (line.isNotEmpty()) {
				r.drawStyledText(line, tx, lineY, textStyle, fg)
			}
			lineY += step
		}
	}
}
