package net.theresa.fancymc.dsl

import net.theresa.fancymc.components.FancyAccentColorPicker
import net.theresa.fancymc.components.FancyAppearancePicker
import net.theresa.fancymc.components.FancyBadge
import net.theresa.fancymc.components.FancyButton
import net.theresa.fancymc.components.FancyCard
import net.theresa.fancymc.components.FancyColorPicker
import net.theresa.fancymc.components.FancyDropdown
import net.theresa.fancymc.components.FancyGroupedSection
import net.theresa.fancymc.components.FancyProgressBar
import net.theresa.fancymc.components.FancySegmentedControl
import net.theresa.fancymc.components.FancySlider
import net.theresa.fancymc.components.FancyStepper
import net.theresa.fancymc.components.FancySwitch
import net.theresa.fancymc.components.FancyTextField
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiNode
import net.theresa.fancymc.layout.Column
import net.theresa.fancymc.layout.ContainerNode
import net.theresa.fancymc.layout.GridLayout
import net.theresa.fancymc.layout.Row
import net.theresa.fancymc.layout.ScrollContainer
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.render.UiIcon
import net.theresa.fancymc.theme.UiTheme

@DslMarker
annotation class UiDslMarker

/**
 * 声明式轻量文本节点（用于分段标签、动态信息回显与分组说明）。
 */
class TextNode(
	var text: String = "",
	var style: TextStyle = TextStyle.BODY,
	var muted: Boolean = false,
	var customColor: Int? = null,
) : UiNode() {
	init {
		preferredHeight = when (style) {
			TextStyle.LARGE_TITLE -> 20f
			TextStyle.TITLE -> 16f
			TextStyle.HEADLINE -> 14f
			TextStyle.SECTION_TITLE, TextStyle.BODY_MEDIUM, TextStyle.BODY -> 13f
			TextStyle.CAPTION -> 11f
		}
	}

	override fun matchesFilter(queryLower: String): Boolean =
		super.matchesFilter(queryLower) || text.lowercase().contains(queryLower)

	override fun measureHeight(availableWidth: Float): Float = preferredHeight

	override fun onRender(ctx: UiContext) {
		if (text.isEmpty()) return
		val r = ctx.renderer
		val t = ctx.theme
		val fg = customColor ?: if (muted) t.textSecondary else t.textPrimary
		val lineH = r.styledLineHeight(style)
		val ty = bounds.y + (bounds.height - lineH) * 0.5f
		r.drawStyledText(ctx.ellipsize(text, bounds.width), bounds.x, ty, style, fg)
	}
}

/**
 * 声明式弹性空白占位节点。
 */
class SpacerNode(val height: Float = 6f, val width: Float = 6f) : UiNode() {
	init {
		preferredHeight = height
	}

	override fun measureHeight(availableWidth: Float): Float = height
	override fun onRender(ctx: UiContext) {}
}

/**
 * 类型安全的 Kotlin 声明式 UI 构建器（DSL）。
 *
 * 设计铁律：所有交互叶控件（`button`, `switch`, `slider`, `segmented`, `dropdown`, `textField`, `colorPicker` 等）
 * 严禁同时提供回调 lambda 与尾部配置 block，确保尾部 lambda 永远唯一绑定交互事件回调，杜绝构建期误执行副作用。
 */
@UiDslMarker
class UiBuilder(private val target: ContainerNode) {
	fun <T : UiNode> add(node: T): T {
		if (target is Row) {
			target.addWeighted(node, 1f)
		} else {
			target.addChild(node)
		}
		return node
	}

	fun column(gap: Float = 7f, padX: Float = 0f, padY: Float = 0f, block: UiBuilder.() -> Unit): Column =
		add(Column(gap = gap, padX = padX, padY = padY)).also { UiBuilder(it).block() }

	fun row(
		gap: Float = 6f,
		padX: Float = 0f,
		padY: Float = 0f,
		align: Row.Alignment = Row.Alignment.STRETCH,
		block: UiBuilder.() -> Unit,
	): Row = add(Row(gap = gap, padX = padX, padY = padY, align = align)).also { UiBuilder(it).block() }

	fun grid(columns: Int = 2, colGap: Float = 8f, rowGap: Float = 8f, padX: Float = 0f, padY: Float = 0f, block: UiBuilder.() -> Unit): GridLayout =
		add(GridLayout(columns = columns, colGap = colGap, rowGap = rowGap, padX = padX, padY = padY)).also { UiBuilder(it).block() }

	fun scroll(padX: Float = 12f, padY: Float = 10f, gap: Float = 8f, block: UiBuilder.() -> Unit): ScrollContainer {
		val col = Column(gap = gap)
		UiBuilder(col).block()
		return add(ScrollContainer(col).padding(padX, padY))
	}

	fun card(title: String? = null, subtitle: String? = null, padding: Float = 10f, gap: Float = 5f, block: UiBuilder.() -> Unit): FancyCard =
		add(FancyCard(title = title, subtitle = subtitle, padding = padding, gap = gap)).also { UiBuilder(it).block() }

	fun section(
		header: String? = null,
		footer: String? = null,
		showAlignmentGuides: Boolean = false,
		columns: Int = 1,
		compact: Boolean = false,
		block: SectionBuilder.() -> Unit,
	): FancyGroupedSection =
		add(
			FancyGroupedSection(
				header = header,
				footer = footer,
				showAlignmentGuides = showAlignmentGuides,
				columns = columns,
				compact = compact,
			),
		).also { SectionBuilder(it).block() }

	fun text(text: String, style: TextStyle = TextStyle.BODY, muted: Boolean = false, color: Int? = null): TextNode =
		add(TextNode(text, style, muted, color))

	fun spacer(height: Float = 6f, width: Float = 6f): SpacerNode =
		add(SpacerNode(height, width))

	fun switch(label: String, checked: Boolean = false, description: String? = null, onChanged: ((Boolean) -> Unit)? = null): FancySwitch =
		add(FancySwitch(label, checked, description, onChanged = onChanged))

	fun slider(label: String = "", min: Float = 0f, max: Float = 100f, value: Float = 50f, step: Float = 1f, format: ((Float) -> String)? = null, onChanged: ((Float) -> Unit)? = null): FancySlider =
		add(FancySlider(label, min, max, value, step, format, onChanged = onChanged))

	fun button(text: String, variant: FancyButton.Variant = FancyButton.Variant.TINTED, tooltip: String? = null, onClick: (() -> Unit)? = null): FancyButton =
		add(FancyButton(text, variant, onClick = onClick).also { it.tooltip = tooltip })

	fun segmented(options: List<String>, selectedIndex: Int = 0, label: String = "", onChanged: ((Int, String) -> Unit)? = null): FancySegmentedControl =
		add(FancySegmentedControl(options, selectedIndex, label = label, onChanged = onChanged))

	fun stepper(
		options: List<String>,
		selectedIndex: Int = 0,
		label: String = "",
		wrapAround: Boolean = true,
		onChanged: ((Int, String) -> Unit)? = null,
	): FancyStepper =
		add(FancyStepper(options, selectedIndex, label = label, wrapAround = wrapAround, onChanged = onChanged))

	fun dropdown(
		label: String = "",
		options: List<String>,
		selectedIndex: Int = 0,
		searchable: Boolean = false,
		searchPlaceholder: String = "",
		optionSearchKeywords: List<String> = emptyList(),
		onChanged: ((Int, String) -> Unit)? = null,
	): FancyDropdown =
		add(FancyDropdown(label, options, selectedIndex, onChanged, searchable, searchPlaceholder, optionSearchKeywords))

	fun textField(value: String = "", placeholder: String = "", label: String = "", showSearchIcon: Boolean = false, onChanged: ((String) -> Unit)? = null): FancyTextField =
		add(FancyTextField(value, placeholder, label = label, showSearchIcon = showSearchIcon, onChanged = onChanged))

	fun progress(progress: Float = 0f, label: String? = null, showPercent: Boolean = true): FancyProgressBar =
		add(FancyProgressBar(progress, label, showPercent))

	fun badge(text: String, color: Int? = null, filled: Boolean = false): FancyBadge =
		add(FancyBadge(text, color, filled))

	fun colorPicker(label: String = "", color: Int = 0xFF2563EB.toInt(), onChanged: ((Int) -> Unit)? = null): FancyColorPicker =
		add(FancyColorPicker(label, color, onChanged = onChanged))
}

@UiDslMarker
class SectionBuilder(private val section: FancyGroupedSection) {
	fun <T : UiNode> control(node: T, fullSpan: Boolean = false): T {
		section.addControlRow(node, fullSpan = fullSpan)
		return node
	}

	fun switch(label: String, checked: Boolean = false, description: String? = null, onChanged: ((Boolean) -> Unit)? = null): FancySwitch =
		control(FancySwitch(label, checked, description, onChanged = onChanged))

	fun slider(label: String = "", min: Float = 0f, max: Float = 100f, value: Float = 50f, step: Float = 1f, format: ((Float) -> String)? = null, onChanged: ((Float) -> Unit)? = null): FancySlider =
		control(FancySlider(label, min, max, value, step, format, onChanged = onChanged))

	fun segmented(options: List<String>, selectedIndex: Int = 0, label: String = "", onChanged: ((Int, String) -> Unit)? = null): FancySegmentedControl =
		control(FancySegmentedControl(options, selectedIndex, label = label, onChanged = onChanged))

	fun stepper(
		options: List<String>,
		selectedIndex: Int = 0,
		label: String = "",
		wrapAround: Boolean = true,
		onChanged: ((Int, String) -> Unit)? = null,
	): FancyStepper =
		control(FancyStepper(options, selectedIndex, label = label, wrapAround = wrapAround, onChanged = onChanged))

	fun dropdown(
		label: String = "",
		options: List<String>,
		selectedIndex: Int = 0,
		searchable: Boolean = false,
		searchPlaceholder: String = "",
		optionSearchKeywords: List<String> = emptyList(),
		onChanged: ((Int, String) -> Unit)? = null,
	): FancyDropdown =
		control(FancyDropdown(label, options, selectedIndex, onChanged, searchable, searchPlaceholder, optionSearchKeywords))

	fun textField(value: String = "", placeholder: String = "", label: String = "", showSearchIcon: Boolean = false, onChanged: ((String) -> Unit)? = null): FancyTextField =
		control(FancyTextField(value, placeholder, label = label, showSearchIcon = showSearchIcon, onChanged = onChanged))

	fun progress(progress: Float = 0f, label: String? = null, showPercent: Boolean = true): FancyProgressBar =
		control(FancyProgressBar(progress, label, showPercent))

	fun colorPicker(label: String = "", color: Int = 0xFF2563EB.toInt(), onChanged: ((Int) -> Unit)? = null): FancyColorPicker =
		control(FancyColorPicker(label, color, onChanged = onChanged))

	fun appearancePicker(themes: List<UiTheme>, selectedId: String, onSelect: ((UiTheme) -> Unit)? = null): FancyAppearancePicker =
		control(FancyAppearancePicker(themes, selectedId, onSelect))

	fun accentPicker(
		options: List<FancyAccentColorPicker.AccentOption>,
		selectedKey: String,
		label: String = "",
		onSelect: ((FancyAccentColorPicker.AccentOption) -> Unit)? = null,
	): FancyAccentColorPicker = control(FancyAccentColorPicker(options, selectedKey, label = label, onSelect = onSelect))

	fun text(text: String, style: TextStyle = TextStyle.BODY, muted: Boolean = false, color: Int? = null): TextNode =
		control(TextNode(text, style, muted, color))

	/**
	 * 桌面设置标准紧凑按钮栏：默认按按钮自然文本宽度右对齐排布。
	 */
	fun buttonRow(gap: Float = 8f, align: Row.Alignment = Row.Alignment.END, block: UiBuilder.() -> Unit): Row =
		control(Row(gap = gap, padX = 0f, padY = 0f, align = align)).also { UiBuilder(it).block() }

	fun navRow(
		title: String,
		value: String = "",
		icon: UiIcon? = null,
		iconBg: Int = 0xFF2563EB.toInt(),
		fullSpan: Boolean = false,
		onClick: (() -> Unit)? = null,
	) {
		section.addNavRow(title, value, icon, iconBg, fullSpan = fullSpan, onClick = onClick)
	}

	fun actionRow(title: String, color: Int = 0xFF2563EB.toInt(), fullSpan: Boolean = false, onClick: () -> Unit) {
		section.addActionRow(title, color, fullSpan = fullSpan, onClick = onClick)
	}
}
