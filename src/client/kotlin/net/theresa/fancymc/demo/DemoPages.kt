package net.theresa.fancymc.demo

import net.minecraft.client.Minecraft
import net.theresa.fancymc.components.FancyAccentColorPicker
import net.theresa.fancymc.components.FancyActionSheet
import net.theresa.fancymc.components.FancyAlertDialog
import net.theresa.fancymc.components.FancyButton
import net.theresa.fancymc.components.FancyGroupedSection
import net.theresa.fancymc.components.FancyProgressBar
import net.theresa.fancymc.components.ToastManager
import net.theresa.fancymc.config.ClarityMode
import net.theresa.fancymc.config.FancyConfig
import net.theresa.fancymc.config.HintingMode
import net.theresa.fancymc.config.LanguageMode
import net.theresa.fancymc.config.WindowMaterial
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiNode
import net.theresa.fancymc.dsl.UiBuilder
import net.theresa.fancymc.font.FontDiscovery
import net.theresa.fancymc.font.HdFontConfig
import net.theresa.fancymc.font.HdFontEngine
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.layout.ContainerNode
import net.theresa.fancymc.layout.ScrollContainer
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.theme.ThemeManager
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 构建 6 个桌面级高密度系统设置分页（统一采用左标签 · 右控件表单骨架与紧凑自然宽度按钮）。
 */
object DemoPages {
	private data class AccentDef(val key: String, val i18nKey: String, val color: Int?)

	private val ACCENT_DEFS = listOf(
		AccentDef("auto", "accent.auto", null),
		AccentDef("blue", "accent.blue", 0xFF2563EB.toInt()),
		AccentDef("purple", "accent.purple", 0xFF8B5CF6.toInt()),
		AccentDef("pink", "accent.pink", 0xFFEC4899.toInt()),
		AccentDef("red", "accent.red", 0xFFEF4444.toInt()),
		AccentDef("orange", "accent.orange", 0xFFF59E0B.toInt()),
		AccentDef("yellow", "accent.yellow", 0xFFEAB308.toInt()),
		AccentDef("green", "accent.green", 0xFF10B981.toInt()),
		AccentDef("graphite", "accent.graphite", 0xFF64748B.toInt()),
	)

	fun buildAppearancePage(
		root: UiBuilder,
		ctxProvider: () -> UiContext,
		onRebuildPages: () -> Unit,
		onShowToast: (String, String, ToastManager.ToastType) -> Unit,
	) {
		val currentAccentKey = ACCENT_DEFS.firstOrNull { it.color == ThemeManager.accentOverride }?.key
			?: if (ThemeManager.accentOverride == 0) "auto" else "custom"

		root.section(
			header = I18n.tr("appearance.section_mode.header"),
			footer = I18n.tr("appearance.section_mode.footer"),
		) {
			appearancePicker(
				themes = ThemeManager.presets,
				selectedId = ThemeManager.target.id,
				onSelect = { chosen ->
					ThemeManager.setTheme(chosen)
					FancyConfig.syncFromRuntimeAndSave()
					onShowToast(
						I18n.tr("theme.switched_title"),
						I18n.tr("theme.switched_msg", I18n.tr("theme.${chosen.id}")),
						ToastManager.ToastType.ACCENT,
					)
				},
			)
		}

		root.section(
			header = I18n.tr("appearance.section_material.header"),
			footer = I18n.tr("appearance.section_material.footer"),
		) {
			segmented(
				label = I18n.tr("appearance.material_label"),
				options = listOf(
					I18n.tr("appearance.material.frosted"),
					I18n.tr("appearance.material.mica"),
					I18n.tr("appearance.material.solid"),
				),
				selectedIndex = FancyConfig.windowMaterial.ordinal,
				onChanged = { idx, _ ->
					FancyConfig.windowMaterial = WindowMaterial.entries[idx]
					FancyConfig.save()
				},
			)

			slider(
				label = I18n.tr("appearance.blur_radius"),
				min = 10f,
				max = 100f,
				value = FancyConfig.blurStrength.toFloat(),
				step = 1f,
				format = { "${it.roundToInt()}%" },
				onChanged = { v ->
					FancyConfig.blurStrength = v.roundToInt()
					FancyConfig.save()
				},
			)

			slider(
				label = I18n.tr("appearance.window_opacity"),
				min = 0.45f,
				max = 1.0f,
				value = ThemeManager.windowOpacity,
				step = 0.01f,
				format = { "${(it * 100f).roundToInt()}%" },
				onChanged = { v ->
					ThemeManager.setWindowOpacity(v)
					FancyConfig.syncFromRuntimeAndSave()
				},
			)
		}

		root.section(
			header = I18n.tr("appearance.section_accent.header"),
			footer = I18n.tr("appearance.section_accent.footer"),
		) {
			val options = ACCENT_DEFS.map {
				FancyAccentColorPicker.AccentOption(it.key, it.color, I18n.tr(it.i18nKey))
			}
			accentPicker(
				label = I18n.tr("appearance.accent_palette"),
				options = options,
				selectedKey = currentAccentKey,
				onSelect = { picked ->
					ThemeManager.setAccentOverride(picked.color ?: 0)
					FancyConfig.syncFromRuntimeAndSave()
				},
			)

			colorPicker(
				label = I18n.tr("appearance.accent_custom"),
				color = if (ThemeManager.accentOverride != 0) ThemeManager.accentOverride else ThemeManager.target.accent,
				onChanged = { argb ->
					ThemeManager.setAccentOverride(argb)
					FancyConfig.syncFromRuntimeAndSave()
				},
			)
		}

		root.section(
			header = I18n.tr("appearance.section_motion.header"),
		) {
			switch(
				label = I18n.tr("appearance.rubberband"),
				description = I18n.tr("appearance.rubberband_desc"),
				checked = FancyConfig.rubberBandScroll,
				onChanged = { on ->
					FancyConfig.rubberBandScroll = on
					FancyConfig.save()
				},
			)

			switch(
				label = I18n.tr("appearance.reduced_motion"),
				description = I18n.tr("appearance.reduced_motion_desc"),
				checked = DemoState.reducedMotion,
				onChanged = { on ->
					DemoState.reducedMotion = on
					FancyConfig.syncFromRuntimeAndSave()
				},
			)
		}
	}

	fun buildGeneralPage(
		root: UiBuilder,
		ctxProvider: () -> UiContext,
		onRebuildPages: () -> Unit,
		onShowToast: (String, String, ToastManager.ToastType) -> Unit,
	) {
		val langModes = LanguageMode.entries
		val langLabels = listOf(
			I18n.tr("general.lang_follow_mc"),
			I18n.tr("general.lang_zh_cn"),
			I18n.tr("general.lang_en_us"),
		)

		root.section(
			header = I18n.tr("general.section_lang.header"),
			footer = I18n.tr("general.section_lang.footer"),
		) {
			segmented(
				label = I18n.tr("general.lang_label"),
				options = langLabels,
				selectedIndex = FancyConfig.languageMode.ordinal,
				onChanged = { idx, _ ->
					FancyConfig.languageMode = langModes[idx]
					FancyConfig.save()
					onRebuildPages()
					val curName = if (I18n.isChinese()) "简体中文" else "English"
					onShowToast(
						I18n.tr("general.lang_toast_title"),
						I18n.tr("general.lang_toast_msg", curName),
						ToastManager.ToastType.SUCCESS,
					)
				},
			)

			navRow(
				title = I18n.tr("general.lang_effective_row"),
				value = if (I18n.isChinese()) "简体中文 (zh_cn)" else "English (en_us)",
			)
		}

		root.section(
			header = I18n.tr("general.section_perf.header"),
			footer = I18n.tr("general.section_perf.footer"),
		) {
			switch(
				label = I18n.tr("general.uncap_fps"),
				description = I18n.tr("general.uncap_fps_desc"),
				checked = FancyConfig.uncapMenuFps,
				onChanged = { on ->
					FancyConfig.uncapMenuFps = on
					FancyConfig.save()
				},
			)

			navRow(
				title = I18n.tr("general.hotkey_row"),
				value = I18n.tr("general.hotkey_detail"),
			)
		}

		root.section(
			header = I18n.tr("general.section_storage.header"),
		) {
			navRow(
				title = I18n.tr("general.config_path_row"),
				value = "config/fancyminecraft/settings.json",
			)

			buttonRow {
				button(I18n.tr("general.btn_reset_all"), variant = FancyButton.Variant.DESTRUCTIVE) {
					FancyAlertDialog(
						title = I18n.tr("general.reset_confirm_title"),
						message = I18n.tr("general.reset_confirm_msg"),
						confirmText = I18n.tr("dialog.confirm"),
						cancelText = I18n.tr("dialog.cancel"),
						destructive = true,
						onConfirm = {
							FancyConfig.resetAll()
							onRebuildPages()
							onShowToast(I18n.tr("general.reset_done_title"), I18n.tr("general.reset_done_msg"), ToastManager.ToastType.WARNING)
						},
					).show(ctxProvider())
				}
				button(I18n.tr("general.btn_save_now"), variant = FancyButton.Variant.FILLED) {
					FancyConfig.syncFromRuntimeAndSave()
					onShowToast(I18n.tr("general.saved_title"), I18n.tr("general.saved_msg"), ToastManager.ToastType.SUCCESS)
				}
			}
		}
	}

	fun buildFontStudioPage(
		root: UiBuilder,
		onRebuildPages: () -> Unit,
		onShowToast: (String, String, ToastManager.ToastType) -> Unit,
	) {
		val presets = HdFontEngine.presets()
		val files = HdFontEngine.fontFiles()

		root.section(
			header = I18n.tr("font.section_source.header"),
			footer = I18n.tr("font.section_source.footer"),
		) {
			switch(
				label = I18n.tr("font.enable_switch"),
				description = I18n.tr("font.enable_desc"),
				checked = HdFontConfig.enabled,
				onChanged = { on ->
					HdFontConfig.enabled = on
					FancyConfig.syncFromRuntimeAndSave()
					onShowToast(
						I18n.tr("nav.fonts"),
						I18n.tr(if (on) "font.toast.enabled" else "font.toast.disabled"),
						if (on) ToastManager.ToastType.SUCCESS else ToastManager.ToastType.WARNING,
					)
				},
			)

			if (presets.isNotEmpty()) {
				val presetLabels = presets.map { it.displayName }
				val curPresetIdx = presets.indexOfFirst { it.id == HdFontConfig.selectedPresetId }.coerceAtLeast(0)
				dropdown(
					label = I18n.tr("font.preset_dropdown"),
					options = presetLabels,
					selectedIndex = curPresetIdx,
					onChanged = { idx, label ->
						HdFontEngine.selectPreset(presets[idx].id)
						FancyConfig.syncFromRuntimeAndSave()
						onShowToast(I18n.tr("nav.fonts"), label, ToastManager.ToastType.ACCENT)
						onRebuildPages()
					},
				)
			}

			val fileOptions = listOf(I18n.tr("font.follow_preset")) + files.map { it.displayName }
			val curPrimaryIdx = if (HdFontConfig.primaryFontFile.isEmpty()) 0 else {
				(files.indexOfFirst { it.path.toString() == HdFontConfig.primaryFontFile } + 1).coerceAtLeast(0)
			}
			val curFallbackIdx = if (HdFontConfig.fallbackFontFile.isEmpty()) 0 else {
				(files.indexOfFirst { it.path.toString() == HdFontConfig.fallbackFontFile } + 1).coerceAtLeast(0)
			}

			dropdown(
				label = I18n.tr("font.primary_dropdown"),
				options = fileOptions,
				selectedIndex = curPrimaryIdx,
				onChanged = { idx, _ ->
					val path = if (idx == 0) "" else files[idx - 1].path.toString()
					HdFontEngine.setCustomPair(path, HdFontConfig.fallbackFontFile)
					FancyConfig.syncFromRuntimeAndSave()
					onShowToast(I18n.tr("nav.fonts"), I18n.tr("font.toast.custom_pair"), ToastManager.ToastType.INFO)
				},
			)

			dropdown(
				label = I18n.tr("font.fallback_dropdown"),
				options = fileOptions,
				selectedIndex = curFallbackIdx,
				onChanged = { idx, _ ->
					val path = if (idx == 0) "" else files[idx - 1].path.toString()
					HdFontEngine.setCustomPair(HdFontConfig.primaryFontFile, path)
					FancyConfig.syncFromRuntimeAndSave()
					onShowToast(I18n.tr("nav.fonts"), I18n.tr("font.toast.custom_pair"), ToastManager.ToastType.INFO)
				},
			)

			buttonRow {
				button(I18n.tr("font.btn_open_folder"), variant = FancyButton.Variant.PLAIN) {
					val gameDir = runCatching { Minecraft.getInstance().gameDirectory.toPath() }.getOrNull()
					FontDiscovery.openCustomFontsFolder(gameDir)
					onShowToast(I18n.tr("font.toast.opened_folder"), "config/fancyminecraft/fonts", ToastManager.ToastType.INFO)
				}
				button(I18n.tr("font.btn_reset_font"), variant = FancyButton.Variant.PLAIN) {
					HdFontConfig.clarityMode = ClarityMode.SUBPIXEL_4X_1X
					HdFontConfig.fontSizePt = 9.0f
					HdFontConfig.supersample = 2.0f
					HdFontConfig.gamma = 1.0f
					HdFontConfig.sharpness = 0.0f
					HdFontConfig.hintingMode = HintingMode.LIGHT
					HdFontConfig.baselineShift = 0.15f
					HdFontEngine.markAtlasDirty()
					FancyConfig.syncFromRuntimeAndSave()
					onRebuildPages()
					onShowToast(I18n.tr("font.toast.reset"), I18n.tr("font.toast.reset_msg"), ToastManager.ToastType.SUCCESS)
				}
				button(I18n.tr("font.btn_rescan"), variant = FancyButton.Variant.FILLED) {
					val (newP, newF) = HdFontEngine.rescanFonts()
					FancyConfig.syncFromRuntimeAndSave()
					onShowToast(
						I18n.tr("font.toast.scanned"),
						I18n.tr("font.toast.scanned_msg", newP.size, newF.size),
						ToastManager.ToastType.SUCCESS,
					)
					onRebuildPages()
				}
			}
		}

		root.section(
			header = I18n.tr("font.section_clarity.header"),
			footer = I18n.tr("font.section_clarity.footer"),
		) {
			segmented(
				label = I18n.tr("font.clarity_label"),
				options = listOf(I18n.tr("font.clarity.subpixel"), I18n.tr("font.clarity.mipmap")),
				selectedIndex = HdFontConfig.clarityMode.ordinal,
				onChanged = { idx, _ ->
					HdFontConfig.clarityMode = ClarityMode.entries[idx]
					HdFontEngine.markAtlasDirty()
					FancyConfig.syncFromRuntimeAndSave()
				},
			)

			segmented(
				label = I18n.tr("font.hint_label"),
				options = listOf(I18n.tr("font.hint.light"), I18n.tr("font.hint.normal"), I18n.tr("font.hint.none")),
				selectedIndex = HdFontConfig.hintingMode.ordinal,
				onChanged = { idx, _ ->
					HdFontConfig.hintingMode = HintingMode.entries[idx]
					HdFontEngine.markAtlasDirty()
					FancyConfig.syncFromRuntimeAndSave()
				},
			)

			switch(
				label = I18n.tr("font.override_uniform"),
				description = I18n.tr("font.override_uniform_desc"),
				checked = HdFontConfig.overrideUniform,
				onChanged = { on ->
					HdFontConfig.overrideUniform = on
					FancyConfig.syncFromRuntimeAndSave()
				},
			)
		}

		root.section(
			header = I18n.tr("font.section_optics.header"),
		) {
			slider(
				label = I18n.tr("font.size_pt"),
				min = 7.5f,
				max = 11.5f,
				value = HdFontConfig.fontSizePt,
				step = 0.1f,
				format = { "${String.format(Locale.ROOT, "%.1f", it)} pt" },
				onChanged = { v ->
					HdFontConfig.fontSizePt = v
					HdFontEngine.markAtlasDirty()
					FancyConfig.syncFromRuntimeAndSave()
				},
			)

			slider(
				label = I18n.tr("font.gamma"),
				min = 0.55f,
				max = 1.50f,
				value = HdFontConfig.gamma,
				step = 0.05f,
				format = { String.format(Locale.ROOT, "%.2f", it) },
				onChanged = { v ->
					HdFontConfig.gamma = v
					HdFontEngine.markAtlasDirty()
					FancyConfig.syncFromRuntimeAndSave()
				},
			)

			slider(
				label = I18n.tr("font.sharpness"),
				min = 0f,
				max = 0.50f,
				value = HdFontConfig.sharpness,
				step = 0.05f,
				format = { "${(it * 100f).roundToInt()}%" },
				onChanged = { v ->
					HdFontConfig.sharpness = v
					HdFontEngine.markAtlasDirty()
					FancyConfig.syncFromRuntimeAndSave()
				},
			)

			slider(
				label = I18n.tr("font.baseline"),
				min = -1.5f,
				max = 1.5f,
				value = HdFontConfig.baselineShift,
				step = 0.05f,
				format = { "${String.format(Locale.ROOT, "%.2f", it)} px" },
				onChanged = { v ->
					HdFontConfig.baselineShift = v
					HdFontEngine.markAtlasDirty()
					FancyConfig.syncFromRuntimeAndSave()
				},
			)
		}

		root.section(
			header = I18n.tr("font.section_lab.header"),
		) {
			control(FontStudioCanvas())
		}
	}

	fun buildGalleryPage(
		root: UiBuilder,
		ctxProvider: () -> UiContext,
		onRebuildPages: () -> Unit,
		onShowToast: (String, String, ToastManager.ToastType) -> Unit,
	) {
		root.section(
			header = I18n.tr("gallery.sec_switch.header"),
		) {
			switch(
				label = I18n.tr("gallery.sw_a"),
				description = I18n.tr("gallery.sw_a_desc"),
				checked = DemoState.gallerySwitchA,
				onChanged = { DemoState.gallerySwitchA = it },
			)
			switch(
				label = I18n.tr("gallery.sw_b"),
				checked = DemoState.gallerySwitchB,
				onChanged = { DemoState.gallerySwitchB = it },
			)
			segmented(
				label = I18n.tr("gallery.seg_label"),
				options = listOf(I18n.tr("gallery.seg_a"), I18n.tr("gallery.seg_b"), I18n.tr("gallery.seg_c")),
				selectedIndex = DemoState.gallerySegmentIndex,
				onChanged = { idx, _ -> DemoState.gallerySegmentIndex = idx },
			)
		}

		var linkedProgress: FancyProgressBar? = null
		root.section(
			header = I18n.tr("gallery.sec_slider.header"),
		) {
			slider(
				label = I18n.tr("gallery.slider_brightness"),
				min = 0f,
				max = 100f,
				value = DemoState.gallerySliderA,
				step = 1f,
				format = { "${it.roundToInt()}%" },
				onChanged = { v ->
					DemoState.gallerySliderA = v
					linkedProgress?.progress = v / 100f
				},
			)
			linkedProgress = progress(
				progress = DemoState.gallerySliderA / 100f,
				label = I18n.tr("gallery.progress_linked"),
			)
		}

		root.section(
			header = I18n.tr("gallery.sec_menu.header"),
		) {
			dropdown(
				label = I18n.tr("gallery.dropdown_label"),
				options = listOf("GPU Analytic Squircle", "Window Frosted Glass", "Mica Surface", "4-Phase HD Font"),
				selectedIndex = DemoState.galleryDropdownIndex,
				onChanged = { idx, txt ->
					DemoState.galleryDropdownIndex = idx
					onShowToast(I18n.tr("nav.gallery"), txt, ToastManager.ToastType.INFO)
				},
			)
			colorPicker(
				label = I18n.tr("gallery.colorpicker_label"),
				color = DemoState.galleryColor,
				onChanged = { DemoState.galleryColor = it },
			)
		}

		root.section(
			header = I18n.tr("gallery.sec_input.header"),
		) {
			textField(
				label = I18n.tr("gallery.input_label"),
				value = DemoState.galleryText,
				placeholder = I18n.tr("gallery.input_placeholder"),
				onChanged = { DemoState.galleryText = it },
			)
			buttonRow {
				button(I18n.tr("gallery.btn_danger"), variant = FancyButton.Variant.DESTRUCTIVE, tooltip = I18n.tr("gallery.tooltip_danger")) {
					onShowToast(I18n.tr("gallery.btn_danger"), I18n.tr("gallery.tooltip_danger"), ToastManager.ToastType.WARNING)
				}
				button(I18n.tr("gallery.btn_ghost"), variant = FancyButton.Variant.PLAIN) {
					FancyAlertDialog(
						title = I18n.tr("dialog.alert_title"),
						message = I18n.tr("dialog.alert_msg"),
						confirmText = I18n.tr("dialog.confirm"),
						cancelText = I18n.tr("dialog.cancel"),
					).show(ctxProvider())
				}
				button(I18n.tr("gallery.btn_open_sheet"), variant = FancyButton.Variant.PLAIN) {
					showThemeActionSheet(ctxProvider(), onRebuildPages, onShowToast)
				}
				button(I18n.tr("gallery.btn_secondary"), variant = FancyButton.Variant.TINTED, tooltip = I18n.tr("gallery.tooltip_secondary")) {
					onShowToast(I18n.tr("gallery.btn_secondary"), I18n.tr("gallery.tooltip_secondary"), ToastManager.ToastType.INFO)
				}
				button(I18n.tr("gallery.btn_primary"), variant = FancyButton.Variant.FILLED, tooltip = I18n.tr("gallery.tooltip_primary")) {
					onShowToast(I18n.tr("gallery.btn_primary"), I18n.tr("gallery.tooltip_primary"), ToastManager.ToastType.ACCENT)
				}
			}
		}

		root.section(
			header = I18n.tr("gallery.sec_spring.header"),
		) {
			control(RenderLabCanvas())
		}
	}

	fun buildHudPage(
		root: UiBuilder,
		onShowToast: (String, String, ToastManager.ToastType) -> Unit,
	) {
		val xSliderHolder = arrayOfNulls<net.theresa.fancymc.components.FancySlider>(1)
		val ySliderHolder = arrayOfNulls<net.theresa.fancymc.components.FancySlider>(1)

		root.section(
			header = I18n.tr("hud.sec_params.header"),
		) {
			switch(
				label = I18n.tr("hud.enable"),
				description = I18n.tr("hud.enable_desc"),
				checked = DemoState.hudEnabled,
				onChanged = { on ->
					DemoState.hudEnabled = on
					FancyConfig.syncFromRuntimeAndSave()
					onShowToast(
						I18n.tr("nav.hud"),
						I18n.tr(if (on) "hud.toast_on" else "hud.toast_off"),
						if (on) ToastManager.ToastType.SUCCESS else ToastManager.ToastType.INFO,
					)
				},
			)
			switch(
				label = I18n.tr("hud.show_coords"),
				checked = DemoState.hudShowCoords,
				onChanged = { on ->
					DemoState.hudShowCoords = on
					FancyConfig.syncFromRuntimeAndSave()
				},
			)
			textField(
				label = I18n.tr("hud.title_label"),
				value = DemoState.hudTitle,
				placeholder = I18n.tr("hud.title_placeholder"),
				onChanged = { txt ->
					DemoState.hudTitle = txt
					FancyConfig.syncFromRuntimeAndSave()
				},
			)
			xSliderHolder[0] = slider(
				label = I18n.tr("hud.pos_x"),
				min = 0f,
				max = 480f,
				value = DemoState.hudX,
				step = 1f,
				format = { "${it.roundToInt()} px" },
				onChanged = { v ->
					DemoState.hudX = v
					FancyConfig.syncFromRuntimeAndSave()
				},
			)
			ySliderHolder[0] = slider(
				label = I18n.tr("hud.pos_y"),
				min = 0f,
				max = 260f,
				value = DemoState.hudY,
				step = 1f,
				format = { "${it.roundToInt()} px" },
				onChanged = { v ->
					DemoState.hudY = v
					FancyConfig.syncFromRuntimeAndSave()
				},
			)
			slider(
				label = I18n.tr("hud.radius"),
				min = 0f,
				max = 14f,
				value = DemoState.hudRadius,
				step = 1f,
				format = { "${it.roundToInt()} px" },
				onChanged = { v ->
					DemoState.hudRadius = v
					FancyConfig.syncFromRuntimeAndSave()
				},
			)
			slider(
				label = I18n.tr("hud.opacity"),
				min = 0.25f,
				max = 1.0f,
				value = DemoState.hudOpacity,
				step = 0.02f,
				format = { "${(it * 100f).roundToInt()}%" },
				onChanged = { v ->
					DemoState.hudOpacity = v
					FancyConfig.syncFromRuntimeAndSave()
				},
			)
			slider(
				label = I18n.tr("hud.scale"),
				min = 0.70f,
				max = 1.40f,
				value = DemoState.hudScale,
				step = 0.05f,
				format = { "${String.format(Locale.ROOT, "%.2f", it)}x" },
				onChanged = { v ->
					DemoState.hudScale = v
					FancyConfig.syncFromRuntimeAndSave()
				},
			)
			colorPicker(
				label = I18n.tr("hud.accent"),
				color = DemoState.hudAccent,
				onChanged = { col ->
					DemoState.hudAccent = col
					FancyConfig.syncFromRuntimeAndSave()
				},
			)
		}

		root.section(
			header = I18n.tr("hud.sec_preview.header"),
			footer = I18n.tr("hud.sec_preview.footer"),
		) {
			control(
				HudPreviewCanvas {
					xSliderHolder[0]?.value = DemoState.hudX
					ySliderHolder[0]?.value = DemoState.hudY
					FancyConfig.syncFromRuntimeAndSave()
				},
			)
		}

		root.section(
			header = I18n.tr("hud.sec_notify.header"),
			footer = I18n.tr("hud.sec_notify.footer"),
		) {
			buttonRow {
				button(I18n.tr("hud.notify_warning"), variant = FancyButton.Variant.DESTRUCTIVE) {
					onShowToast(I18n.tr("hud.notify_warning_title"), I18n.tr("hud.notify_warning_msg"), ToastManager.ToastType.WARNING)
				}
				button(I18n.tr("hud.notify_info"), variant = FancyButton.Variant.PLAIN) {
					onShowToast(I18n.tr("hud.notify_info_title"), I18n.tr("hud.notify_info_msg"), ToastManager.ToastType.INFO)
				}
				button(I18n.tr("hud.notify_success"), variant = FancyButton.Variant.TINTED) {
					onShowToast(I18n.tr("hud.notify_success_title"), I18n.tr("hud.notify_success_msg"), ToastManager.ToastType.SUCCESS)
				}
				button(I18n.tr("hud.notify_accent"), variant = FancyButton.Variant.FILLED) {
					onShowToast(I18n.tr("general.banner_demo_title"), I18n.tr("general.banner_demo_msg"), ToastManager.ToastType.ACCENT)
				}
			}
		}
	}

	fun buildSearchEmptyCard(root: UiBuilder) {
		root.section(header = I18n.tr("gallery.empty_header")) {
			text(I18n.tr("gallery.empty_msg"), style = TextStyle.BODY, muted = true)
		}
	}

	fun showThemeActionSheet(
		ctx: UiContext,
		onRebuildPages: () -> Unit,
		onShowToast: (String, String, ToastManager.ToastType) -> Unit,
	) {
		val actions = ThemeManager.presets.map { preset ->
			FancyActionSheet.SheetAction(title = I18n.tr("theme.${preset.id}")) {
				ThemeManager.setTheme(preset)
				FancyConfig.syncFromRuntimeAndSave()
				onShowToast(
					I18n.tr("theme.switched_title"),
					I18n.tr("theme.switched_msg", I18n.tr("theme.${preset.id}")),
					ToastManager.ToastType.ACCENT,
				)
				onRebuildPages()
			}
		}

		FancyActionSheet(
			title = I18n.tr("dialog.sheet_title"),
			message = I18n.tr("dialog.sheet_msg"),
			actions = actions,
			cancelText = I18n.tr("dialog.cancel"),
		).show(ctx)
	}

	fun applySearchFilter(node: UiNode, query: String): Boolean {
		val q = query.trim().lowercase()
		if (node is ScrollContainer) {
			val inner = node.content
			val matched = inner?.let { applySearchFilter(it, q) } ?: false
			node.relayoutContent()
			return matched
		}
		if (q.isEmpty()) {
			node.visible = true
			if (node is ContainerNode) {
				for (child in node.children) applySearchFilter(child, q)
			}
			return true
		}
		if (node is FancyGroupedSection) {
			val sectionMatches = node.matchesFilter(q)
			if (sectionMatches) {
				node.visible = true
				val anyChildMatches = node.children.any { it.matchesFilter(q) }
				if (anyChildMatches) {
					for (child in node.children) child.visible = child.matchesFilter(q)
				} else {
					for (child in node.children) child.visible = true
				}
				return true
			}
			node.visible = false
			return false
		}
		if (node is ContainerNode) {
			var anyChildMatch = false
			for (child in node.children) {
				if (applySearchFilter(child, q)) anyChildMatch = true
			}
			val ownMatch = node.matchesFilter(q)
			node.visible = anyChildMatch || ownMatch
			return node.visible
		}
		val matched = node.matchesFilter(q)
		node.visible = matched
		return matched
	}
}
