package net.theresa.fancymc.feature.gui.options

import net.minecraft.client.input.CharacterEvent
import net.minecraft.client.input.KeyEvent
import net.theresa.fancymc.components.FancyButton
import net.theresa.fancymc.components.FancyTextField
import net.theresa.fancymc.core.Rect
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiInput
import net.theresa.fancymc.feature.gui.shared.VanillaOptionBinder
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.render.ColorUtil
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.render.UiIcon
import net.theresa.fancymc.theme.UiTokens

/**
 * 统一设置中心右侧悬浮毛玻璃顶栏。
 *
 * 承载返回图标按钮、当前分区标题（或跨分类搜索命中数）、按键页「全部重置」按钮以及顶部全量跨分类搜索框。
 */
internal class OptionsTopbar(
	private val onBackClick: () -> Unit,
	private val onResetAllKeysClick: () -> Unit,
	private val onSearchChanged: (String) -> Unit,
) {
	var bounds: Rect = Rect.EMPTY
		private set

	private val backButton = FancyButton("", FancyButton.Variant.PLAIN, leadingIcon = UiIcon.ARROW_LEFT) {
		onBackClick()
	}.apply {
		tooltip = I18n.tr("fancyminecraft.nav.back")
	}

	private val resetAllKeysButton = FancyButton(
		text = VanillaOptionBinder.vanillaText("controls.resetAll"),
		variant = FancyButton.Variant.PLAIN,
		onClick = onResetAllKeysClick,
	)

	val searchField = FancyTextField(
		value = "",
		placeholder = I18n.tr("fancyminecraft.gui.options.search_placeholder"),
		showSearchIcon = true,
		onChanged = onSearchChanged,
	)

	fun layout(topbarRect: Rect) {
		bounds = topbarRect
		if (topbarRect.isEmpty) return
		val ctrlH = UiTokens.CONTROL_H
		val ctrlY = topbarRect.y + (topbarRect.height - ctrlH) * 0.5f
		backButton.layout(UiTokens.snapRectToPixels(topbarRect.x + 10f, ctrlY, ctrlH, ctrlH))

		var rightCursor = topbarRect.right - 10f
		val searchW = (topbarRect.width * 0.36f).coerceIn(104f, 178f)
		rightCursor -= searchW
		searchField.layout(UiTokens.snapRectToPixels(rightCursor, ctrlY, searchW, ctrlH))

		val resetW = resetAllKeysButton.measureNaturalWidth().coerceIn(54f, 96f)
		rightCursor -= 6f + resetW
		resetAllKeysButton.layout(UiTokens.snapRectToPixels(rightCursor, ctrlY, resetW, ctrlH))
	}

	fun syncResetAllState(visible: Boolean, enabled: Boolean) {
		resetAllKeysButton.visible = visible
		resetAllKeysButton.enabled = enabled
	}

	fun refreshLocalizedLabels() {
		backButton.tooltip = I18n.tr("fancyminecraft.nav.back")
		resetAllKeysButton.text = VanillaOptionBinder.vanillaText("controls.resetAll")
		searchField.placeholder = I18n.tr("fancyminecraft.gui.options.search_placeholder")
		layout(bounds)
	}

	fun clearSearchSilently() {
		if (searchField.value.isNotEmpty()) {
			searchField.value = ""
		}
	}

	fun render(
		ctx: UiContext,
		activeTab: OptionsTab,
		isSearching: Boolean,
		searchHitCount: Int,
		alphaMul: Float,
		scrollP: Float,
	) {
		val r = ctx.renderer
		val t = ctx.theme
		val wRad = t.windowRadius

		if (scrollP > 0.01f) {
			r.pushScissor(bounds)
			val tintA = ((if (t.lightTheme) 96 else 84) * scrollP * alphaMul).toInt()
			if (tintA > 1) {
				r.drawSquircleRect(bounds.x - wRad, bounds.y, bounds.width + wRad, bounds.height + wRad, wRad, ColorUtil.withAlpha(t.topbarBg, tintA))
			}
			r.popScissor()
		}
		r.drawHairline(bounds.x, bounds.bottom, bounds.width - 1f, 1f, ColorUtil.multiplyAlpha(t.separator, alphaMul * (0.14f + 0.76f * scrollP)))

		backButton.alphaMultiplier = alphaMul
		backButton.render(ctx)

		val titleX = backButton.bounds.right + 8f
		val rightLimit = if (resetAllKeysButton.visible) resetAllKeysButton.bounds.x - 8f else searchField.bounds.x - 8f
		val availW = (rightLimit - titleX).coerceAtLeast(40f)
		val headScaledMax = availW * (TextStyle.BODY.ptScale / TextStyle.HEADLINE.ptScale)
		val headH = r.styledLineHeight(TextStyle.HEADLINE)
		if (isSearching) {
			val titleText = I18n.tr("fancyminecraft.gui.options.search_results_title")
			val subText = I18n.tr("fancyminecraft.gui.options.search_results_count", searchHitCount)
			val capH = r.styledLineHeight(TextStyle.CAPTION)
			val topY = bounds.y + (bounds.height - (headH + capH + 1f)) * 0.5f
			r.drawStyledText(ctx.ellipsize(titleText, headScaledMax), titleX, topY, TextStyle.HEADLINE, ColorUtil.multiplyAlpha(t.textPrimary, alphaMul))
			r.drawStyledText(ctx.ellipsize(subText, availW), titleX, topY + headH + 1f, TextStyle.CAPTION, ColorUtil.multiplyAlpha(t.textSecondary, alphaMul))
		} else {
			r.drawStyledText(
				ctx.ellipsize(activeTab.headerTitle(), headScaledMax),
				titleX,
				bounds.y + (bounds.height - headH) * 0.5f,
				TextStyle.HEADLINE,
				ColorUtil.multiplyAlpha(t.textPrimary, alphaMul),
			)
		}

		if (resetAllKeysButton.visible) {
			resetAllKeysButton.alphaMultiplier = alphaMul
			resetAllKeysButton.render(ctx)
		}
		searchField.render(ctx)
	}

	fun mouseClicked(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		if (!UiInput.isLeftButton(button)) return false
		if (backButton.mouseClicked(ctx, mouseX, mouseY, button)) return true
		if (resetAllKeysButton.visible && resetAllKeysButton.mouseClicked(ctx, mouseX, mouseY, button)) return true
		if (searchField.mouseClicked(ctx, mouseX, mouseY, button)) return true
		if (bounds.contains(mouseX, mouseY)) {
			ctx.clearFocus()
			return true
		}
		return false
	}

	fun mouseReleased(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		var handled = false
		handled = backButton.mouseReleased(ctx, mouseX, mouseY, button) || handled
		if (resetAllKeysButton.visible) {
			handled = resetAllKeysButton.mouseReleased(ctx, mouseX, mouseY, button) || handled
		}
		handled = searchField.mouseReleased(ctx, mouseX, mouseY, button) || handled
		return handled
	}

	fun keyPressed(ctx: UiContext, event: KeyEvent): Boolean {
		if (searchField.keyPressed(ctx, event)) return true
		if (backButton.keyPressed(ctx, event)) return true
		if (resetAllKeysButton.visible && resetAllKeysButton.keyPressed(ctx, event)) return true
		return false
	}

	fun charTyped(ctx: UiContext, event: CharacterEvent): Boolean =
		searchField.charTyped(ctx, event)
}
