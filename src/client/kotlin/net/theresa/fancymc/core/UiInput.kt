package net.theresa.fancymc.core

import com.mojang.blaze3d.platform.InputConstants

/**
 * Minecraft 26.3 (SDL 3.4) 输入键码统一常量与判定工具。
 *
 * 严格使用 SDL 3 定义：[InputConstants.MOUSE_BUTTON_LEFT] = 1，彻底避免历史 GLFW 遗留 `button == 0` 导致所有点击失效。
 */
object UiInput {
	const val LEFT_BUTTON: Int = InputConstants.MOUSE_BUTTON_LEFT
	const val MIDDLE_BUTTON: Int = InputConstants.MOUSE_BUTTON_MIDDLE
	const val RIGHT_BUTTON: Int = InputConstants.MOUSE_BUTTON_RIGHT
	const val BACK_BUTTON: Int = InputConstants.MOUSE_BUTTON_4

	fun isLeftButton(button: Int): Boolean = button == LEFT_BUTTON

	fun isRightButton(button: Int): Boolean = button == RIGHT_BUTTON

	fun isBackButton(button: Int): Boolean = button == BACK_BUTTON
}
