package net.theresa.fancymc.core

import net.minecraft.client.Minecraft
import net.theresa.fancymc.components.ToastManager
import net.theresa.fancymc.render.UiRenderer
import net.theresa.fancymc.theme.UiTheme

/**
 * UI 渲染与交互共享帧上下文。
 *
 * 交互事件帧中 [rendererOrNull] 为 `null`；通过 [measureTextWidth] 统一安全测宽，
 * 避免点击文本框等需要光标测量的控件在无渲染器上下文触发崩溃。
 */
class UiContext(
	val rendererOrNull: UiRenderer?,
	val theme: UiTheme,
	val overlays: OverlayManager,
	val toasts: ToastManager,
	val deltaSeconds: Float,
	val mouseX: Double,
	val mouseY: Double,
	val screenWidth: Int,
	val screenHeight: Int,
	val reducedMotion: Boolean,
	val pointerAllowed: Boolean,
	focusedNode: UiNode?,
) {
	var focusedNode: UiNode? = focusedNode
		private set

	val renderer: UiRenderer
		get() = checkNotNull(rendererOrNull) { "UiContext.renderer 仅可在绘制阶段访问" }

	fun isFocused(node: UiNode): Boolean = focusedNode === node

	fun requestFocus(node: UiNode) {
		if (focusedNode === node) return
		focusedNode?.onFocusChanged(false)
		focusedNode = node
		node.onFocusChanged(true)
	}

	fun clearFocus() {
		focusedNode?.onFocusChanged(false)
		focusedNode = null
	}

	/**
	 * 无论当前是否处于绘制阶段都能安全测算字符串视觉宽度（交互阶段自动回退 Minecraft Font，无 MC 实例时估算）。
	 */
	fun measureTextWidth(text: String): Float {
		if (text.isEmpty()) return 0f
		rendererOrNull?.let { return it.textWidth(text) }
		return runCatching {
			Minecraft.getInstance().font.width(text).toFloat()
		}.getOrElse { approxTextWidth(text) }
	}

	fun ellipsize(text: String?, maxWidth: Float): String {
		if (text.isNullOrEmpty() || maxWidth <= 4f) return ""
		if (measureTextWidth(text) <= maxWidth) return text
		val suffix = "..."
		val suffixW = measureTextWidth(suffix)
		if (suffixW >= maxWidth) return ""
		var end = text.length
		while (end > 0 && measureTextWidth(text.substring(0, end)) + suffixW > maxWidth) {
			end--
		}
		return if (end <= 0) "" else text.substring(0, end) + suffix
	}

	fun withPointerAllowed(allowed: Boolean): UiContext {
		if (allowed == this.pointerAllowed) return this
		return UiContext(
			rendererOrNull = rendererOrNull,
			theme = theme,
			overlays = overlays,
			toasts = toasts,
			deltaSeconds = deltaSeconds,
			mouseX = mouseX,
			mouseY = mouseY,
			screenWidth = screenWidth,
			screenHeight = screenHeight,
			reducedMotion = reducedMotion,
			pointerAllowed = allowed,
			focusedNode = focusedNode,
		)
	}

	private fun approxTextWidth(text: String): Float {
		var w = 0f
		for (c in text) {
			w += when {
				c.code >= 0x2E80 -> 9.0f
				c.isWhitespace() -> 3.0f
				c.isUpperCase() -> 6.0f
				else -> 5.2f
			}
		}
		return w
	}
}
