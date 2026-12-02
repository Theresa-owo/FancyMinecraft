package net.theresa.fancymc.layout

import net.minecraft.client.input.CharacterEvent
import net.minecraft.client.input.KeyEvent
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiNode

/**
 * 声明式子组件容器基类，统一处理裁剪绘制与倒序命中事件分发。
 */
abstract class ContainerNode : UiNode() {
	protected val items = mutableListOf<UiNode>()
	var paddingX: Float = 0f
	var paddingY: Float = 0f
	var clipChildren: Boolean = false

	val children: List<UiNode> get() = items

	fun addChild(child: UiNode) {
		items.add(child)
	}

	fun clearChildren() {
		items.clear()
	}

	override fun matchesFilter(queryLower: String): Boolean {
		if (super.matchesFilter(queryLower)) return true
		return items.any { it.matchesFilter(queryLower) }
	}

	override fun onRender(ctx: UiContext) {
		if (clipChildren) ctx.renderer.pushScissor(bounds)
		for (child in items) {
			if (child.visible) child.render(ctx)
		}
		if (clipChildren) ctx.renderer.popScissor()
	}

	override fun mouseClicked(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		if (!visible || !enabled) return false
		for (i in items.indices.reversed()) {
			val child = items[i]
			if (child.visible && child.enabled && child.mouseClicked(ctx, mouseX, mouseY, button)) {
				return true
			}
		}
		return false
	}

	override fun mouseReleased(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		var handled = false
		for (i in items.indices.reversed()) {
			if (items[i].mouseReleased(ctx, mouseX, mouseY, button)) handled = true
		}
		return super.mouseReleased(ctx, mouseX, mouseY, button) || handled
	}

	override fun mouseDragged(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int, dx: Double, dy: Double): Boolean {
		for (i in items.indices.reversed()) {
			val child = items[i]
			if (child.visible && child.enabled && child.mouseDragged(ctx, mouseX, mouseY, button, dx, dy)) return true
		}
		return false
	}

	override fun mouseScrolled(ctx: UiContext, mouseX: Double, mouseY: Double, hAmount: Double, vAmount: Double): Boolean {
		if (!visible || !enabled) return false
		for (i in items.indices.reversed()) {
			val child = items[i]
			if (child.visible && child.enabled && child.mouseScrolled(ctx, mouseX, mouseY, hAmount, vAmount)) return true
		}
		return false
	}

	override fun keyPressed(ctx: UiContext, event: KeyEvent): Boolean {
		if (!visible || !enabled) return false
		for (i in items.indices.reversed()) {
			val child = items[i]
			if (child.visible && child.enabled && child.keyPressed(ctx, event)) return true
		}
		return false
	}

	override fun charTyped(ctx: UiContext, event: CharacterEvent): Boolean {
		if (!visible || !enabled) return false
		for (i in items.indices.reversed()) {
			val child = items[i]
			if (child.visible && child.enabled && child.charTyped(ctx, event)) return true
		}
		return false
	}
}
