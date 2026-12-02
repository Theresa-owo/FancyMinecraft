package net.theresa.fancymc.components

import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.client.Minecraft
import net.minecraft.client.input.CharacterEvent
import net.minecraft.client.input.KeyEvent
import net.theresa.fancymc.core.Rect
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiInput
import net.theresa.fancymc.core.UiNode
import net.theresa.fancymc.render.ColorUtil
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.render.UiIcon
import net.theresa.fancymc.render.UiIcons
import net.theresa.fancymc.theme.UiTokens

/**
 * 桌面级精巧搜索框 / 单行表单文本输入框（统一 [BODY] 正文排版、共享 [UiTokens.formRightColWidth] 与柔光聚焦外环）。
 */
class FancyTextField(
	value: String = "",
	var placeholder: String = "",
	var label: String = "",
	var maxLength: Int = 256,
	var showSearchIcon: Boolean = false,
	var showClearButton: Boolean = true,
	var onChanged: ((String) -> Unit)? = null,
	var onSubmit: ((String) -> Unit)? = null,
) : UiNode() {
	var value: String = value.take(maxLength)
		set(v) {
			val clamped = v.take(maxLength)
			if (field == clamped) return
			field = clamped
			cursor = cursor.coerceIn(0, clamped.length)
			selectionAnchor = selectionAnchor.coerceIn(0, clamped.length)
			onChanged?.invoke(clamped)
		}

	private var cursor = this.value.length
	private var selectionAnchor = this.value.length
	private var scrollX = 0f
	private var blinkTimer = 0f

	init {
		preferredHeight = UiTokens.CONTROL_H
	}

	override fun matchesFilter(queryLower: String): Boolean =
		super.matchesFilter(queryLower) ||
			label.lowercase().contains(queryLower) ||
			placeholder.lowercase().contains(queryLower) ||
			value.lowercase().contains(queryLower)

	override fun measureHeight(availableWidth: Float): Float = preferredHeight

	override fun onFocusChanged(focused: Boolean) {
		blinkTimer = 0f
		if (!focused) selectionAnchor = cursor
	}

	private fun computeInputRect(): Rect {
		val h = UiTokens.CONTROL_H.coerceAtMost(bounds.height.coerceAtLeast(18f))
		val y = bounds.y + (bounds.height - h) * 0.5f
		if (label.isEmpty()) return Rect(bounds.x, y, bounds.width, h)
		val w = UiTokens.formRightColWidth(bounds.width)
		return Rect(bounds.right - w, y, w, h)
	}

	private fun hasSelection(): Boolean = selectionAnchor != cursor
	private fun selStart(): Int = minOf(cursor, selectionAnchor)
	private fun selEnd(): Int = maxOf(cursor, selectionAnchor)

	private fun replaceSelection(insert: String) {
		val s = selStart()
		val e = selEnd()
		val head = value.substring(0, s)
		val tail = value.substring(e)
		val allowed = insert.take((maxLength - head.length - tail.length).coerceAtLeast(0))
		val next = head + allowed + tail
		cursor = s + allowed.length
		selectionAnchor = cursor
		value = next
		blinkTimer = 0f
	}

	private fun setCursor(pos: Int, keepSelection: Boolean) {
		cursor = pos.coerceIn(0, value.length)
		if (!keepSelection) selectionAnchor = cursor
		blinkTimer = 0f
	}

	private fun findNearestCharIndex(ctx: UiContext, localX: Float): Int {
		if (value.isEmpty() || localX <= 0f) return 0
		var prevW = 0f
		for (i in 1..value.length) {
			val curW = ctx.measureTextWidth(value.substring(0, i))
			val mid = (prevW + curW) * 0.5f
			if (localX <= mid) return i - 1
			prevW = curW
		}
		return value.length
	}

	override fun onRender(ctx: UiContext) {
		val r = ctx.renderer
		val t = ctx.theme
		val focused = ctx.isFocused(this)
		val rawBox = computeInputRect()
		val box = UiTokens.snapRectToPixels(rawBox.x, rawBox.y, rawBox.width, rawBox.height)
		val radius = t.controlRadius
		val dimAlpha = if (enabled) 1f else UiTokens.DISABLED_ALPHA

		val lineH = r.styledLineHeight(TextStyle.BODY)
		if (label.isNotEmpty()) {
			val maxLabelW = (box.x - bounds.x - UiTokens.LABEL_CONTROL_GAP).coerceAtLeast(24f)
			val ly = bounds.y + (bounds.height - lineH) * 0.5f
			r.drawStyledText(ctx.ellipsize(label, maxLabelW), bounds.x, ly, TextStyle.BODY, ColorUtil.multiplyAlpha(t.textPrimary, dimAlpha))
		}

		val focusP = focusAnim.value.coerceIn(0f, 1f)
		if (focused) blinkTimer = (blinkTimer + ctx.deltaSeconds) % 1.0f

		val baseInputBg = if (showSearchIcon && t.lightTheme) {
			ColorUtil.withAlpha(0xFFFFFFFF.toInt(), 182)
		} else {
			t.controlBg
		}
		val hoverInputBg = if (showSearchIcon && t.lightTheme) {
			ColorUtil.withAlpha(0xFFFFFFFF.toInt(), 218)
		} else {
			t.controlHoverBg
		}
		val bg = ColorUtil.mix(baseInputBg, hoverInputBg, (hoverAnim.value * 0.35f + focusP * 0.35f).coerceIn(0f, 1f))
		UiTokens.drawInsetWell(
			r = r,
			x = box.x,
			y = box.y,
			w = box.width,
			h = box.height,
			radius = radius,
			fillArgb = ColorUtil.multiplyAlpha(bg, dimAlpha),
			borderArgb = if (focusP > 0.03f) 0 else ColorUtil.multiplyAlpha(t.border, dimAlpha),
			theme = t,
			alphaMul = dimAlpha,
			snapPixels = false,
		)
		if (focusP > 0.03f) {
			UiTokens.drawFocusRing(r, box.x, box.y, box.width, box.height, radius, focusP, t)
		}

		val leftPad = if (showSearchIcon) 24.5f else 8.5f
		val rightPad = if (showClearButton && value.isNotEmpty()) 19f else 8.5f
		val innerX = box.x + leftPad
		val innerW = (box.width - leftPad - rightPad).coerceAtLeast(8f)

		if (showSearchIcon) {
			val iconCol = ColorUtil.mix(t.textMuted, t.textSecondary, 0.42f + focusP * 0.45f)
			r.drawIcon(UiIcon.SEARCH, box.x + 12.5f, box.centerY, 11.2f, ColorUtil.multiplyAlpha(iconCol, dimAlpha))
		}

		if (showClearButton && value.isNotEmpty() && enabled) {
			val cx = box.right - 10f
			val cy = box.centerY
			r.drawCircle(cx, cy, 4.8f, ColorUtil.withAlpha(t.textMuted, 85))
			UiIcons.drawCloseX(r, cx, cy, 4.1f, 0xFFFFFFFF.toInt())
		}

		val cursorW = r.styledTextWidth(value.substring(0, cursor.coerceIn(0, value.length)), TextStyle.BODY)
		if (cursorW - scrollX > innerW - 3f) {
			scrollX = (cursorW - innerW + 7f).coerceAtLeast(0f)
		} else if (cursorW - scrollX < 2f) {
			scrollX = (cursorW - 5f).coerceAtLeast(0f)
		}

		val textY = box.y + (box.height - lineH) * 0.5f

		r.pushScissor(Rect(innerX - 1f, box.y + 1f, innerW + 2f, box.height - 2f))
		if (value.isEmpty() && placeholder.isNotEmpty()) {
			r.drawStyledText(ctx.ellipsize(placeholder, innerW), innerX, textY, TextStyle.BODY, ColorUtil.multiplyAlpha(t.textMuted, dimAlpha))
		} else if (value.isNotEmpty()) {
			val drawX = innerX - scrollX
			if (focused && hasSelection()) {
				val s = selStart()
				val e = selEnd()
				val x0 = drawX + r.styledTextWidth(value.substring(0, s), TextStyle.BODY)
				val x1 = drawX + r.styledTextWidth(value.substring(0, e), TextStyle.BODY)
				r.drawRoundedRect(x0, textY - 0.5f, (x1 - x0).coerceAtLeast(2f), lineH + 1f, 2f, t.accentSoft)
			}
			r.drawStyledText(value, drawX, textY, TextStyle.BODY, ColorUtil.multiplyAlpha(t.textPrimary, dimAlpha))
		}

		if (focused && enabled && blinkTimer < 0.55f) {
			val caretX = (innerX - scrollX + cursorW).coerceIn(innerX, innerX + innerW)
			r.drawRoundedRect(caretX, textY - 0.5f, 1.1f, lineH + 1f, 0.55f, t.accent)
		}
		r.popScissor()
	}

	override fun mouseClicked(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		if (!UiInput.isLeftButton(button) || !isInteractiveAt(ctx, mouseX, mouseY)) return false
		val box = computeInputRect()
		ctx.requestFocus(this)

		if (showClearButton && value.isNotEmpty() && mouseX >= box.right - 19f) {
			cursor = 0
			selectionAnchor = 0
			scrollX = 0f
			value = ""
			return true
		}

		val leftPad = if (showSearchIcon) 24.5f else 8.5f
		val localX = (mouseX.toFloat() - (box.x + leftPad) + scrollX).coerceAtLeast(0f)
		setCursor(findNearestCharIndex(ctx, localX), keepSelection = false)
		return true
	}

	override fun keyPressed(ctx: UiContext, event: KeyEvent): Boolean {
		if (!enabled || !ctx.isFocused(this)) return false
		val shift = event.hasShiftDown()

		if (event.isSelectAll) {
			selectionAnchor = 0
			cursor = value.length
			return true
		}
		if (event.isCopy) {
			if (hasSelection()) Minecraft.getInstance().keyboardHandler.clipboard = value.substring(selStart(), selEnd())
			return true
		}
		if (event.isCut) {
			if (hasSelection()) {
				Minecraft.getInstance().keyboardHandler.clipboard = value.substring(selStart(), selEnd())
				replaceSelection("")
			}
			return true
		}
		if (event.isPaste) {
			val clip = Minecraft.getInstance().keyboardHandler.clipboard.replace('\n', ' ').replace('\r', ' ')
			if (clip.isNotEmpty()) replaceSelection(clip)
			return true
		}
		if (event.isConfirmation) {
			onSubmit?.invoke(value)
			return true
		}
		if (event.isEscape) {
			ctx.clearFocus()
			return true
		}
		if (event.isLeft || event.key() == InputConstants.KEY_LEFT) {
			setCursor((cursor - 1).coerceAtLeast(0), shift)
			return true
		}
		if (event.isRight || event.key() == InputConstants.KEY_RIGHT) {
			setCursor((cursor + 1).coerceAtMost(value.length), shift)
			return true
		}
		if (event.key() == InputConstants.KEY_HOME) {
			setCursor(0, shift)
			return true
		}
		if (event.key() == InputConstants.KEY_END) {
			setCursor(value.length, shift)
			return true
		}
		if (event.key() == InputConstants.KEY_BACKSPACE || event.keycode() == InputConstants.KEYCODE_BACKSPACE) {
			if (hasSelection()) replaceSelection("")
			else if (cursor > 0) {
				val next = value.removeRange(cursor - 1, cursor)
				cursor--
				selectionAnchor = cursor
				value = next
			}
			return true
		}
		if (event.key() == InputConstants.KEY_DELETE) {
			if (hasSelection()) replaceSelection("")
			else if (cursor < value.length) {
				val next = value.removeRange(cursor, cursor + 1)
				selectionAnchor = cursor
				value = next
			}
			return true
		}
		return false
	}

	override fun charTyped(ctx: UiContext, event: CharacterEvent): Boolean {
		if (!enabled || !ctx.isFocused(this)) return false
		if (!event.isAllowedChatCharacter) return false
		replaceSelection(event.codepointAsString())
		return true
	}
}
