package net.theresa.fancymc.feature.font

import net.minecraft.client.Minecraft
import net.theresa.fancymc.components.FancyButton
import net.theresa.fancymc.components.ToastManager
import net.theresa.fancymc.config.ClarityMode
import net.theresa.fancymc.config.HintingMode
import net.theresa.fancymc.dsl.UiBuilder
import net.theresa.fancymc.feature.FancyFeature
import net.theresa.fancymc.feature.FeatureCategory
import net.theresa.fancymc.feature.FeatureConfigCodec
import net.theresa.fancymc.feature.FeatureHost
import net.theresa.fancymc.feature.FeatureMeta
import net.theresa.fancymc.font.FontDiscovery
import net.theresa.fancymc.font.HdFontConfig
import net.theresa.fancymc.font.HdFontEngine
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.render.UiIcon
import java.util.Locale
import kotlin.math.roundToInt

/**
 * FancyMinecraft 第一个正式游戏子功能：MC 原生字体接管。
 *
 * 将自研 FreeType 4-Phase 亚像素双轨字体引擎封装为标准 [FancyFeature]，
 * 具备一键启停接管、系统与自定义字体源管理、清晰度管线选择、光学排版微调与实时对比预览能力。
 */
object NativeFontFeature : FancyFeature {
	const val ID: String = "native_font"

	override val meta: FeatureMeta = FeatureMeta(
		id = ID,
		titleKey = "fancyminecraft.feature.native_font.title",
		summaryKey = "fancyminecraft.feature.native_font.summary",
		icon = UiIcon.FONT,
		category = FeatureCategory.VISUAL,
		order = 10,
		supportsToggle = true,
		keywordKeys = listOf(
			"fancyminecraft.feature.native_font.keywords",
		),
	)

	override var enabled: Boolean
		get() = HdFontConfig.enabled
		set(value) {
			HdFontConfig.enabled = value
		}

	override fun setEnabled(enabled: Boolean, host: FeatureHost?) {
		if (HdFontConfig.enabled == enabled) return
		HdFontConfig.enabled = enabled
		host?.saveConfig()
		host?.notify(
			meta.localizedTitle(),
			I18n.tr(
				if (enabled) "fancyminecraft.feature.native_font.toast.enabled"
				else "fancyminecraft.feature.native_font.toast.disabled",
			),
			if (enabled) ToastManager.ToastType.SUCCESS else ToastManager.ToastType.WARNING,
		)
	}

	override fun configCodec(): FeatureConfigCodec = NativeFontConfigCodec

	override fun onInitialize() {
		HdFontEngine.ensureInitialized()
	}

	override fun buildSettings(root: UiBuilder, host: FeatureHost) {
		val presets = HdFontEngine.presets()
		val files = HdFontEngine.fontFiles()

		// 1. 字体（接管开关与字体源）
		root.section(
			header = I18n.tr("fancyminecraft.feature.native_font.section.source"),
			footer = I18n.tr("fancyminecraft.feature.native_font.section.source_footer"),
		) {
			switch(
				label = I18n.tr("fancyminecraft.feature.native_font.enable"),
				description = I18n.tr("fancyminecraft.feature.native_font.enable_desc"),
				checked = enabled,
				onChanged = { on -> setEnabled(on, host) },
			)

			if (presets.isNotEmpty()) {
				val presetLabels = presets.map { it.resolvedDisplayName() }
				val presetKeywords = presets.map { "${it.resolvedDisplayName()} ${it.resolvedDescription()} ${it.id}" }
				val curPresetIdx = presets.indexOfFirst { it.id == HdFontConfig.selectedPresetId }.coerceAtLeast(0)
				dropdown(
					label = I18n.tr("fancyminecraft.feature.native_font.preset"),
					options = presetLabels,
					selectedIndex = curPresetIdx,
					searchable = presets.size > 6,
					searchPlaceholder = I18n.tr("fancyminecraft.feature.native_font.search_fonts"),
					optionSearchKeywords = presetKeywords,
					onChanged = { idx, label ->
						HdFontEngine.selectPreset(presets[idx].id)
						host.saveConfig()
						host.notify(meta.localizedTitle(), label, ToastManager.ToastType.ACCENT)
						host.requestRebuild()
					},
				)
			}

			val followLabel = I18n.tr("fancyminecraft.feature.native_font.follow_preset")
			val fileOptions = listOf(followLabel) + files.map { it.resolvedDisplayName() }
			val fileKeywords = listOf("$followLabel follow preset default") + files.map { it.searchKeywords() }
			val fontSearchHint = I18n.tr("fancyminecraft.feature.native_font.search_fonts")
			val curPrimaryIdx = if (HdFontConfig.primaryFontFile.isEmpty()) 0 else {
				(files.indexOfFirst { it.path.toString() == HdFontConfig.primaryFontFile } + 1).coerceAtLeast(0)
			}
			val curFallbackIdx = if (HdFontConfig.fallbackFontFile.isEmpty()) 0 else {
				(files.indexOfFirst { it.path.toString() == HdFontConfig.fallbackFontFile } + 1).coerceAtLeast(0)
			}

			dropdown(
				label = I18n.tr("fancyminecraft.feature.native_font.primary"),
				options = fileOptions,
				selectedIndex = curPrimaryIdx,
				searchable = true,
				searchPlaceholder = fontSearchHint,
				optionSearchKeywords = fileKeywords,
				onChanged = { idx, chosenLabel ->
					val path = if (idx == 0) "" else files[idx - 1].path.toString()
					HdFontEngine.setCustomPair(path, HdFontConfig.fallbackFontFile)
					host.saveConfig()
					host.notify(
						meta.localizedTitle(),
						if (idx == 0) I18n.tr("fancyminecraft.feature.native_font.toast.custom_pair") else chosenLabel,
						ToastManager.ToastType.INFO,
					)
				},
			)

			dropdown(
				label = I18n.tr("fancyminecraft.feature.native_font.fallback"),
				options = fileOptions,
				selectedIndex = curFallbackIdx,
				searchable = true,
				searchPlaceholder = fontSearchHint,
				optionSearchKeywords = fileKeywords,
				onChanged = { idx, chosenLabel ->
					val path = if (idx == 0) "" else files[idx - 1].path.toString()
					HdFontEngine.setCustomPair(HdFontConfig.primaryFontFile, path)
					host.saveConfig()
					host.notify(
						meta.localizedTitle(),
						if (idx == 0) I18n.tr("fancyminecraft.feature.native_font.toast.custom_pair") else chosenLabel,
						ToastManager.ToastType.INFO,
					)
				},
			)

			buttonRow {
				button(I18n.tr("fancyminecraft.feature.native_font.btn.open_folder"), variant = FancyButton.Variant.PLAIN) {
					val gameDir = runCatching { Minecraft.getInstance().gameDirectory.toPath() }.getOrNull()
					FontDiscovery.openCustomFontsFolder(gameDir)
					host.notify(
						I18n.tr("fancyminecraft.feature.native_font.toast.opened_folder"),
						"config/fancyminecraft/fonts",
						ToastManager.ToastType.INFO,
					)
				}
				button(I18n.tr("fancyminecraft.feature.native_font.btn.reset"), variant = FancyButton.Variant.PLAIN) {
					val defaults = NativeFontSettings(
						enabled = HdFontConfig.enabled,
						selectedPresetId = HdFontConfig.selectedPresetId,
						primaryFontFile = HdFontConfig.primaryFontFile,
						fallbackFontFile = HdFontConfig.fallbackFontFile,
					)
					defaults.applyToRuntime(reloadEngine = false)
					HdFontEngine.markAtlasDirty()
					host.saveConfig()
					host.requestRebuild()
					host.notify(
						I18n.tr("fancyminecraft.feature.native_font.toast.reset"),
						I18n.tr("fancyminecraft.feature.native_font.toast.reset_msg"),
						ToastManager.ToastType.SUCCESS,
					)
				}
				button(I18n.tr("fancyminecraft.feature.native_font.btn.rescan"), variant = FancyButton.Variant.FILLED) {
					val (newP, newF) = HdFontEngine.rescanFonts()
					host.saveConfig()
					host.notify(
						I18n.tr("fancyminecraft.feature.native_font.toast.scanned"),
						I18n.tr("fancyminecraft.feature.native_font.toast.scanned_msg", newP.size, newF.size),
						ToastManager.ToastType.SUCCESS,
					)
					host.requestRebuild()
				}
			}
		}

		// 2. 渲染（采样模式与网格微调）
		root.section(
			header = I18n.tr("fancyminecraft.feature.native_font.section.rendering"),
			footer = I18n.tr("fancyminecraft.feature.native_font.section.rendering_footer"),
		) {
			segmented(
				label = I18n.tr("fancyminecraft.feature.native_font.clarity"),
				options = listOf(
					I18n.tr("fancyminecraft.feature.native_font.clarity.subpixel"),
					I18n.tr("fancyminecraft.feature.native_font.clarity.mipmap"),
				),
				selectedIndex = HdFontConfig.clarityMode.ordinal,
				onChanged = { idx, _ ->
					HdFontConfig.clarityMode = ClarityMode.entries[idx]
					HdFontEngine.markAtlasDirty()
					host.saveConfig()
				},
			)

			segmented(
				label = I18n.tr("fancyminecraft.feature.native_font.hinting"),
				options = listOf(
					I18n.tr("fancyminecraft.feature.native_font.hinting.light"),
					I18n.tr("fancyminecraft.feature.native_font.hinting.normal"),
					I18n.tr("fancyminecraft.feature.native_font.hinting.none"),
				),
				selectedIndex = HdFontConfig.hintingMode.ordinal,
				onChanged = { idx, _ ->
					HdFontConfig.hintingMode = HintingMode.entries[idx]
					HdFontEngine.markAtlasDirty()
					host.saveConfig()
				},
			)

			switch(
				label = I18n.tr("fancyminecraft.feature.native_font.override_uniform"),
				description = I18n.tr("fancyminecraft.feature.native_font.override_uniform_desc"),
				checked = HdFontConfig.overrideUniform,
				onChanged = { on ->
					HdFontConfig.overrideUniform = on
					host.saveConfig()
				},
			)
		}

		// 3. 微调（字号 / Gamma / 锐化 / 基线）
		root.section(
			header = I18n.tr("fancyminecraft.feature.native_font.section.tuning"),
		) {
			slider(
				label = I18n.tr("fancyminecraft.feature.native_font.size_pt"),
				min = 7.5f,
				max = 11.5f,
				value = HdFontConfig.fontSizePt,
				step = 0.1f,
				format = { I18n.tr("fancyminecraft.feature.native_font.format.pt", String.format(Locale.ROOT, "%.1f", it)) },
				onChanged = { v ->
					HdFontConfig.fontSizePt = v
					HdFontEngine.markAtlasDirty()
					host.saveConfig()
				},
			)

			slider(
				label = I18n.tr("fancyminecraft.feature.native_font.gamma"),
				min = 0.55f,
				max = 1.50f,
				value = HdFontConfig.gamma,
				step = 0.05f,
				format = { String.format(Locale.ROOT, "%.2f", it) },
				onChanged = { v ->
					HdFontConfig.gamma = v
					HdFontEngine.markAtlasDirty()
					host.saveConfig()
				},
			)

			slider(
				label = I18n.tr("fancyminecraft.feature.native_font.sharpness"),
				min = 0f,
				max = 0.50f,
				value = HdFontConfig.sharpness,
				step = 0.05f,
				format = { "${(it * 100f).roundToInt()}%" },
				onChanged = { v ->
					HdFontConfig.sharpness = v
					HdFontEngine.markAtlasDirty()
					host.saveConfig()
				},
			)

			slider(
				label = I18n.tr("fancyminecraft.feature.native_font.baseline"),
				min = -1.5f,
				max = 1.5f,
				value = HdFontConfig.baselineShift,
				step = 0.05f,
				format = { I18n.tr("fancyminecraft.feature.native_font.format.px", String.format(Locale.ROOT, "%.2f", it)) },
				onChanged = { v ->
					HdFontConfig.baselineShift = v
					HdFontEngine.markAtlasDirty()
					host.saveConfig()
				},
			)
		}

		// 4. 预览（浅/深对比样张与实时引擎状态）
		root.section(
			header = I18n.tr("fancyminecraft.feature.native_font.section.preview"),
		) {
			control(FontPreviewPanel())
		}
	}
}
