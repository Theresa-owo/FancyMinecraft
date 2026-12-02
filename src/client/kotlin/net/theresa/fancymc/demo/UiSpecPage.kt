package net.theresa.fancymc.demo

import net.theresa.fancymc.components.FancyAccentColorPicker
import net.theresa.fancymc.components.FancyButton
import net.theresa.fancymc.components.FancyGroupedSection
import net.theresa.fancymc.components.FancyProgressBar
import net.theresa.fancymc.components.ToastManager
import net.theresa.fancymc.core.Rect
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiNode
import net.theresa.fancymc.dsl.UiBuilder
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.layout.ContainerNode
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.render.UiIcon
import net.theresa.fancymc.theme.UiTokens
import kotlin.math.roundToInt

/**
 * 标准「UI 设计规范（UI Spec）」页面构建器：
 * 集中呈现边距标尺盒模型、数学同心圆角、物理景深色阶、排版图标网格、按钮全变体矩阵与表单铅垂共线检验台。
 */
object UiSpecPage {
	/**
	 * 按钮四变体 + 20×20 正方形纯图标按钮「常态 / 禁用态」双行对照矩阵节点。
	 */
	private class ButtonStateMatrixNode(
		onShowToast: (String, String, ToastManager.ToastType) -> Unit,
	) : ContainerNode() {
		private val normalButtons = listOf(
			FancyButton(I18n.tr("spec.btn.filled"), variant = FancyButton.Variant.FILLED) {
				onShowToast(I18n.tr("spec.btn.filled"), "Variant.FILLED · 20px / R6", ToastManager.ToastType.ACCENT)
			},
			FancyButton(I18n.tr("spec.btn.tinted"), variant = FancyButton.Variant.TINTED) {
				onShowToast(I18n.tr("spec.btn.tinted"), "Variant.TINTED · Soft Accent", ToastManager.ToastType.INFO)
			},
			FancyButton(I18n.tr("spec.btn.plain"), variant = FancyButton.Variant.PLAIN) {
				onShowToast(I18n.tr("spec.btn.plain"), "Variant.PLAIN · Raised Surface", ToastManager.ToastType.INFO)
			},
			FancyButton(I18n.tr("spec.btn.danger"), variant = FancyButton.Variant.DESTRUCTIVE) {
				onShowToast(I18n.tr("spec.btn.danger"), "Variant.DESTRUCTIVE · Soft Danger", ToastManager.ToastType.WARNING)
			},
			FancyButton("", leadingIcon = UiIcon.SETTINGS, variant = FancyButton.Variant.PLAIN) {
				onShowToast("20×20 Icon", "1:1 Pixel-Snapped Square", ToastManager.ToastType.SUCCESS)
			},
			FancyButton("", leadingIcon = UiIcon.CLOSE_X, variant = FancyButton.Variant.PLAIN, hoverDanger = true) {
				onShowToast("20×20 Close", "Hover Danger · R6 Concentric", ToastManager.ToastType.WARNING)
			},
		)

		private val disabledButtons = listOf(
			FancyButton(I18n.tr("spec.btn.filled"), variant = FancyButton.Variant.FILLED).apply { enabled = false },
			FancyButton(I18n.tr("spec.btn.tinted"), variant = FancyButton.Variant.TINTED).apply { enabled = false },
			FancyButton(I18n.tr("spec.btn.plain"), variant = FancyButton.Variant.PLAIN).apply { enabled = false },
			FancyButton(I18n.tr("spec.btn.danger"), variant = FancyButton.Variant.DESTRUCTIVE).apply { enabled = false },
			FancyButton("", leadingIcon = UiIcon.SETTINGS, variant = FancyButton.Variant.PLAIN).apply { enabled = false },
			FancyButton("", leadingIcon = UiIcon.CLOSE_X, variant = FancyButton.Variant.PLAIN).apply { enabled = false },
		)

		init {
			for (b in normalButtons) addChild(b)
			for (b in disabledButtons) addChild(b)
		}

		override fun measureHeight(availableWidth: Float): Float =
			UiTokens.CONTROL_H * 2f + UiTokens.CONTROL_GAP

		override fun layout(bounds: Rect) {
			super.layout(bounds)
			layoutRow(normalButtons, bounds.y)
			layoutRow(disabledButtons, bounds.y + UiTokens.CONTROL_H + UiTokens.CONTROL_GAP)
		}

		private fun layoutRow(rowButtons: List<FancyButton>, rowY: Float) {
			val gap = 6f
			var curX = bounds.right
			for (i in rowButtons.indices.reversed()) {
				val btn = rowButtons[i]
				val bw = btn.measureNaturalWidth()
				curX -= bw
				btn.layout(Rect(curX, rowY, bw, UiTokens.CONTROL_H))
				curX -= gap
			}
		}

		override fun onRender(ctx: UiContext) {
			val r = ctx.renderer
			val t = ctx.theme
			val lineH = r.styledLineHeight(TextStyle.BODY)
			val y0 = bounds.y + (UiTokens.CONTROL_H - lineH) * 0.5f
			val y1 = bounds.y + UiTokens.CONTROL_H + UiTokens.CONTROL_GAP + (UiTokens.CONTROL_H - lineH) * 0.5f
			r.drawStyledText(I18n.tr("spec.state.normal"), bounds.x, y0, TextStyle.BODY, t.textPrimary)
			r.drawStyledText(I18n.tr("spec.state.disabled"), bounds.x, y1, TextStyle.BODY, t.textMuted)
			super.onRender(ctx)
		}
	}

	fun build(
		root: UiBuilder,
		onShowToast: (String, String, ToastManager.ToastType) -> Unit,
	) {
		val alignBenchHolder = arrayOfNulls<FancyGroupedSection>(1)

		// 0. 顶部标尺与参考线交互控制
		root.section(
			header = I18n.tr("spec.sec_tools.header"),
			footer = I18n.tr("spec.sec_tools.footer"),
		) {
			switch(
				label = I18n.tr("spec.sw_redlines"),
				description = I18n.tr("spec.sw_redlines_desc"),
				checked = DemoState.specShowRedlines,
				onChanged = { on -> DemoState.specShowRedlines = on },
			)
			switch(
				label = I18n.tr("spec.sw_guides"),
				description = I18n.tr("spec.sw_guides_desc"),
				checked = DemoState.specShowGuides,
				onChanged = { on ->
					DemoState.specShowGuides = on
					alignBenchHolder[0]?.showAlignmentGuides = on
				},
			)
		}

		// 1. 间距标尺与布局盒模型
		root.section(
			header = I18n.tr("spec.sec_spacing.header"),
			footer = I18n.tr("spec.sec_spacing.footer"),
		) {
			control(SpacingBoxModelCanvas { DemoState.specShowRedlines })
		}

		// 2. 数学同心连续圆角
		root.section(
			header = I18n.tr("spec.sec_radii.header"),
			footer = I18n.tr("spec.sec_radii.footer"),
		) {
			control(ConcentricRadiiCanvas { DemoState.specShowRedlines })
		}

		// 3. 物理景深阶梯与语义色板
		root.section(
			header = I18n.tr("spec.sec_elevation.header"),
			footer = I18n.tr("spec.sec_elevation.footer"),
		) {
			control(ElevationPaletteCanvas())
		}

		// 4. 排版字阶与光学矢量图标网格
		root.section(
			header = I18n.tr("spec.sec_type.header"),
			footer = I18n.tr("spec.sec_type.footer"),
		) {
			control(TypographyIconGridCanvas { DemoState.specShowRedlines })
		}

		// 5. 按钮全变体与状态矩阵
		root.section(
			header = I18n.tr("spec.sec_buttons.header"),
			footer = I18n.tr("spec.sec_buttons.footer"),
		) {
			control(ButtonStateMatrixNode(onShowToast))
		}

		// 6. 全站表单控件铅垂共线检验台（实时投射对齐基准线）
		var syncedProgress: FancyProgressBar? = null
		val bench = root.section(
			header = I18n.tr("spec.sec_align.header"),
			footer = I18n.tr("spec.sec_align.footer"),
			showAlignmentGuides = DemoState.specShowGuides,
		) {
			textField(
				label = I18n.tr("spec.align.input"),
				value = DemoState.specInputText,
				placeholder = "UiTokens.CONTROL_H = 20px",
				onChanged = { DemoState.specInputText = it },
			)
			segmented(
				label = I18n.tr("spec.align.segment"),
				options = listOf("Inset", "Raised", "Popover"),
				selectedIndex = DemoState.specSegmentIndex,
				onChanged = { idx, _ -> DemoState.specSegmentIndex = idx },
			)
			dropdown(
				label = I18n.tr("spec.align.dropdown"),
				options = listOf("Cool Slate Palette", "Top Light Highlight", "Two-Part Shadow"),
				selectedIndex = DemoState.specDropdownIndex,
				onChanged = { idx, _ -> DemoState.specDropdownIndex = idx },
			)
			slider(
				label = I18n.tr("spec.align.slider"),
				min = 0f,
				max = 100f,
				value = DemoState.specSliderValue,
				step = 1f,
				format = { "${it.roundToInt()}%" },
				onChanged = { v ->
					DemoState.specSliderValue = v
					syncedProgress?.progress = v / 100f
				},
			)
			syncedProgress = progress(
				progress = DemoState.specSliderValue / 100f,
				label = I18n.tr("spec.align.progress"),
			)
			switch(
				label = I18n.tr("spec.align.switch"),
				checked = DemoState.specSwitchOn,
				onChanged = { DemoState.specSwitchOn = it },
			)
			accentPicker(
				label = I18n.tr("spec.align.palette"),
				options = listOf(
					FancyAccentColorPicker.AccentOption("auto", null, I18n.tr("accent.auto")),
					FancyAccentColorPicker.AccentOption("blue", 0xFF2563EB.toInt(), I18n.tr("accent.blue")),
					FancyAccentColorPicker.AccentOption("green", 0xFF10B981.toInt(), I18n.tr("accent.green")),
					FancyAccentColorPicker.AccentOption("orange", 0xFFF59E0B.toInt(), I18n.tr("accent.orange")),
					FancyAccentColorPicker.AccentOption("pink", 0xFFEC4899.toInt(), I18n.tr("accent.pink")),
				),
				selectedKey = DemoState.specAccentKey,
				onSelect = { DemoState.specAccentKey = it.key },
			)
			colorPicker(
				label = I18n.tr("spec.align.color"),
				color = DemoState.specWellColor,
				onChanged = { DemoState.specWellColor = it },
			)
		}
		alignBenchHolder[0] = bench
	}
}
