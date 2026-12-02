package net.theresa.fancymc.core

import net.minecraft.client.input.CharacterEvent
import net.minecraft.client.input.KeyEvent
import net.theresa.fancymc.animation.AnimatedFloat
import net.theresa.fancymc.theme.UiTokens

/**
 * 声明式 UI 节点基类，统一封装边界计算、悬停/按压/焦点阻尼过渡、气泡提示与输入事件路由。
 */
abstract class UiNode {
	var bounds: Rect = Rect.EMPTY
		protected set

	var visible: Boolean = true
	var enabled: Boolean = true
		set(value) {
			field = value
			if (!value) {
				hovered = false
				pressed = false
				hoverAnim.setTarget(0f)
				pressAnim.setTarget(0f)
				focusAnim.setTarget(0f)
			}
		}

	var preferredHeight: Float = 32f
	var tooltip: String? = null
	var searchKeywords: String = ""
		set(value) {
			field = value.lowercase()
		}

	protected val hoverAnim = AnimatedFloat(0f, UiTokens.HOVER_SPEED)
	protected val pressAnim = AnimatedFloat(0f, UiTokens.PRESS_SPEED)
	protected val focusAnim = AnimatedFloat(0f, 18f)

	var hovered: Boolean = false
		private set
	var pressed: Boolean = false
		protected set

	open fun matchesFilter(queryLower: String): Boolean =
		queryLower.isEmpty() || searchKeywords.contains(queryLower)

	protected fun isInteractiveAt(ctx: UiContext, mouseX: Double, mouseY: Double): Boolean =
		visible && enabled && ctx.pointerAllowed && bounds.contains(mouseX, mouseY)

	open fun measureHeight(availableWidth: Float): Float = preferredHeight

	/**
	 * 返回控件的自然内容宽度（如桌面紧凑按钮），返回 `null` 时由容器按弹性宽度分配。
	 */
	open fun measureNaturalWidth(): Float? = null

	open fun layout(bounds: Rect) {
		this.bounds = bounds
	}

	fun render(ctx: UiContext) {
		if (!visible) return
		hovered = enabled && ctx.pointerAllowed && bounds.contains(ctx.mouseX, ctx.mouseY)
		hoverAnim.setTarget(if (hovered) 1f else 0f)
		pressAnim.setTarget(if (pressed && enabled) 1f else 0f)
		focusAnim.setTarget(if (enabled && ctx.isFocused(this)) 1f else 0f)
		hoverAnim.update(ctx.deltaSeconds, ctx.reducedMotion)
		pressAnim.update(ctx.deltaSeconds, ctx.reducedMotion)
		focusAnim.update(ctx.deltaSeconds, ctx.reducedMotion)

		val tip = tooltip
		if (hovered && !tip.isNullOrEmpty()) {
			ctx.overlays.requestTooltip(tip, ctx.mouseX.toFloat(), ctx.mouseY.toFloat())
		}
		onRender(ctx)
	}

	protected abstract fun onRender(ctx: UiContext)

	open fun mouseClicked(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean = false

	open fun mouseReleased(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		if (pressed) {
			pressed = false
		}
		return false
	}

	open fun mouseDragged(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int, dx: Double, dy: Double): Boolean = false

	open fun mouseScrolled(ctx: UiContext, mouseX: Double, mouseY: Double, hAmount: Double, vAmount: Double): Boolean = false

	open fun keyPressed(ctx: UiContext, event: KeyEvent): Boolean = false

	open fun charTyped(ctx: UiContext, event: CharacterEvent): Boolean = false

	open fun onFocusChanged(focused: Boolean) {}
}
