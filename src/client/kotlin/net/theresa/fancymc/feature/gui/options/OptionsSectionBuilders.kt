package net.theresa.fancymc.feature.gui.options

import net.minecraft.client.GraphicsPreset
import net.minecraft.client.Minecraft
import net.minecraft.client.OptionInstance
import net.minecraft.client.Options
import net.minecraft.client.resources.language.LanguageManager
import net.minecraft.sounds.SoundSource
import net.minecraft.world.entity.player.PlayerModelPart
import net.theresa.fancymc.components.FancySwitch
import net.theresa.fancymc.core.UiNode
import net.theresa.fancymc.dsl.SectionBuilder
import net.theresa.fancymc.dsl.UiBuilder
import net.theresa.fancymc.feature.gui.shared.VanillaOptionBinder
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.layout.Column
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.render.UiIcon
import net.theresa.fancymc.theme.ThemeManager

/**
 * 统一设置中心左侧 10 大分区定义。
 */
enum class OptionsTab(
	val icon: UiIcon,
	val sidebarLabelKey: String,
	private val vanillaHeaderKey: String,
) {
	GENERAL(UiIcon.SETTINGS, "fancyminecraft.gui.options.tab.general", "options.title"),
	VIDEO(UiIcon.MONITOR, "fancyminecraft.gui.options.tab.video", "options.videoTitle"),
	SOUND(UiIcon.VOLUME, "fancyminecraft.gui.options.tab.sound", "options.sounds.title"),
	CONTROLS(UiIcon.SLIDERS, "fancyminecraft.gui.options.tab.controls", "controls.title"),
	KEYBINDS(UiIcon.KEYBOARD, "fancyminecraft.gui.options.tab.keybinds", "controls.keybinds.title"),
	LANGUAGE(UiIcon.LANGUAGE, "fancyminecraft.gui.options.tab.language", "options.language.title"),
	SKIN(UiIcon.USER, "fancyminecraft.gui.options.tab.skin", "options.skinCustomisation.title"),
	CHAT(UiIcon.CHAT, "fancyminecraft.gui.options.tab.chat", "options.chat.title"),
	ACCESSIBILITY(UiIcon.ACCESSIBILITY, "fancyminecraft.gui.options.tab.accessibility", "options.accessibility.title"),
	ONLINE(UiIcon.GLOBE, "fancyminecraft.gui.options.tab.online", "options.online.title");

	fun sidebarLabel(): String = I18n.tr(sidebarLabelKey)

	fun headerTitle(): String = VanillaOptionBinder.vanillaText(vanillaHeaderKey)
}

/**
 * 分区构建器与主屏幕之间的解耦动作宿主契约。
 */
interface OptionsActionHost {
	val minecraft: Minecraft
	val options: Options
	val languageManager: LanguageManager
	val keyBindController: KeyBindCaptureController

	fun selectTab(tab: OptionsTab)
	fun openResourcePacks()
	fun openCredits()
	fun openTelemetry()
	fun openFancyManager()
	fun requestRebuild()
	fun onLanguageApplied(code: String, displayName: String)
}

/**
 * 统一设置中心 10 个分区的设置卡片构建器与选项规格清单。
 */
object OptionsSectionBuilders {
	internal data class BoundOptionSpec<T : Any>(
		val option: OptionInstance<T>,
		val onAfterChange: ((T) -> Unit)? = null,
	)

	fun stripEllipsis(raw: String): String =
		raw.trim().removeSuffix("...").removeSuffix("…").trim()

	/** 按目标分区构建对应主内容区节点树。 */
	fun buildTab(target: Column, tab: OptionsTab, host: OptionsActionHost) {
		val root = UiBuilder(target)
		when (tab) {
			OptionsTab.GENERAL -> buildGeneralTab(root, host)
			OptionsTab.VIDEO -> buildVideoTab(root, host)
			OptionsTab.SOUND -> buildSoundTab(root, host)
			OptionsTab.CONTROLS -> buildControlsTab(root, host)
			OptionsTab.KEYBINDS -> buildKeyBindsTab(target, host)
			OptionsTab.LANGUAGE -> buildLanguageTab(target, host)
			OptionsTab.SKIN -> buildSkinTab(root, host)
			OptionsTab.CHAT -> buildChatTab(root, host)
			OptionsTab.ACCESSIBILITY -> buildAccessibilityTab(root, host)
			OptionsTab.ONLINE -> buildOnlineTab(root, host)
		}
	}

	internal fun searchableTabBuckets(opts: Options, host: OptionsActionHost): List<Pair<OptionsTab, List<BoundOptionSpec<*>>>> = listOf(
		OptionsTab.GENERAL to listOf(BoundOptionSpec(opts.fov())),
		OptionsTab.VIDEO to (
			videoWindowSpecs(opts) +
				videoPerformanceSpecs(opts, host) +
				videoChunkSpecs(opts, host) +
				videoEnvironmentSpecs(opts, host) +
				videoDetailSpecs(opts, host) +
				videoTextureSpecs(opts, host) +
				videoPreferenceSpecs(opts)
			),
		OptionsTab.SOUND to (soundMasterSpecs(opts) + soundChannelSpecs(opts) + soundMusicSpecs(opts)),
		OptionsTab.CONTROLS to (mouseSpecs(opts) + controlsSpecs(opts)),
		OptionsTab.CHAT to (chatGeneralSpecs(opts) + chatOpacitySpecs(opts) + chatDimensionSpecs(opts) + chatSafetySpecs(opts)),
		OptionsTab.ACCESSIBILITY to (fontSpecs(opts) + accessibilityAssistSpecs(opts) + accessibilityScaleSpecs(opts) + accessibilityEffectSpecs(opts)),
		OptionsTab.ONLINE to onlineSpecs(opts),
	)

	internal fun <T : Any> createBoundNode(spec: BoundOptionSpec<T>, opts: Options): UiNode =
		VanillaOptionBinder.createNode(spec.option, opts, compactCell = false, onAfterChange = spec.onAfterChange)

	internal fun createSkinPartSwitch(part: PlayerModelPart, opts: Options): FancySwitch =
		FancySwitch(
			label = part.getName().string,
			checked = opts.isModelPartEnabled(part),
			onChanged = { on ->
				opts.setModelPart(part, on)
				opts.broadcastOptions()
				opts.save()
			},
		).apply {
			searchKeywords = "${part.getName().string} ${part.id}"
		}

	private fun buildGeneralTab(root: UiBuilder, host: OptionsActionHost) {
		val opts = host.options
		val accent = ThemeManager.current.accent
		root.section(header = I18n.tr("fancyminecraft.gui.options.section.general_quick"), compact = true) {
			VanillaOptionBinder.bindInto(this, opts.fov(), opts)
			VanillaOptionBinder.bindInto(this, opts.renderDistance(), opts)
			VanillaOptionBinder.bindInto(this, opts.framerateLimit(), opts)
			VanillaOptionBinder.bindInto(this, opts.getSoundSourceOptionInstance(SoundSource.MASTER), opts)
		}

		root.section(header = I18n.tr("fancyminecraft.gui.options.section.general_shortcuts"), compact = true) {
			navRow(stripEllipsis(VanillaOptionBinder.vanillaText("options.resourcepack")), icon = UiIcon.PACKAGE, iconBg = accent) {
				host.openResourcePacks()
			}
			navRow(stripEllipsis(VanillaOptionBinder.vanillaText("options.credits_and_attribution")), icon = UiIcon.INFO, iconBg = accent) {
				host.openCredits()
			}
			if (host.minecraft.allowsTelemetry()) {
				navRow(stripEllipsis(VanillaOptionBinder.vanillaText("options.telemetry")), icon = UiIcon.SIGNAL, iconBg = accent) {
					host.openTelemetry()
				}
			}
			navRow(I18n.tr("fancyminecraft.app.title"), icon = UiIcon.SPARKLE, iconBg = accent) {
				host.openFancyManager()
			}
		}

		root.section(header = I18n.tr("fancyminecraft.gui.options.section.general_categories"), compact = true) {
			for (tab in OptionsTab.entries) {
				if (tab == OptionsTab.GENERAL) continue
				navRow(title = tab.headerTitle(), icon = tab.icon, iconBg = accent) { host.selectTab(tab) }
			}
		}
	}

	private fun buildVideoTab(root: UiBuilder, host: OptionsActionHost) {
		val opts = host.options
		val restartFooter = if (opts.isRestartRequiredToApplyVideoSettings()) {
			VanillaOptionBinder.vanillaText("options.restartRequired")
		} else {
			null
		}
		// 现代桌面系统设置细粒度语义分组：每组控制在 4~6 项，单列舒展、呼吸从容
		root.section(header = I18n.tr("fancyminecraft.gui.options.section.video_window"), compact = true) {
			bindList(this, videoWindowSpecs(opts), opts)
		}
		root.section(header = I18n.tr("fancyminecraft.gui.options.section.video_performance"), footer = restartFooter, compact = true) {
			bindList(this, videoPerformanceSpecs(opts, host), opts)
		}
		root.section(header = I18n.tr("fancyminecraft.gui.options.section.video_chunks"), compact = true) {
			bindList(this, videoChunkSpecs(opts, host), opts)
		}
		root.section(header = I18n.tr("fancyminecraft.gui.options.section.video_environment"), compact = true) {
			bindList(this, videoEnvironmentSpecs(opts, host), opts)
		}
		root.section(header = I18n.tr("fancyminecraft.gui.options.section.video_details"), compact = true) {
			bindList(this, videoDetailSpecs(opts, host), opts)
		}
		root.section(header = I18n.tr("fancyminecraft.gui.options.section.video_textures"), compact = true) {
			bindList(this, videoTextureSpecs(opts, host), opts)
		}
		root.section(header = VanillaOptionBinder.vanillaText("options.video.preferences.header"), compact = true) {
			bindList(this, videoPreferenceSpecs(opts), opts)
		}
	}

	private fun buildSoundTab(root: UiBuilder, host: OptionsActionHost) {
		val opts = host.options
		root.section(header = I18n.tr("fancyminecraft.gui.options.section.sound_master"), compact = true) {
			bindList(this, soundMasterSpecs(opts), opts)
		}
		root.section(header = I18n.tr("fancyminecraft.gui.options.section.sound_channels"), compact = true) {
			bindList(this, soundChannelSpecs(opts), opts)
		}
		root.section(header = I18n.tr("fancyminecraft.gui.options.section.sound_music"), compact = true) {
			bindList(this, soundMusicSpecs(opts), opts)
		}
	}

	private fun buildControlsTab(root: UiBuilder, host: OptionsActionHost) {
		val opts = host.options
		root.section(header = VanillaOptionBinder.vanillaText("options.mouse_settings.title"), compact = true) {
			bindList(this, mouseSpecs(opts), opts)
		}
		root.section(header = VanillaOptionBinder.vanillaText("controls.title"), compact = true) {
			bindList(this, controlsSpecs(opts), opts)
			navRow(
				title = VanillaOptionBinder.vanillaText("controls.keybinds.title"),
				icon = UiIcon.KEYBOARD,
				iconBg = ThemeManager.current.accent,
			) { host.selectTab(OptionsTab.KEYBINDS) }
		}
	}

	private fun buildKeyBindsTab(target: Column, host: OptionsActionHost) {
		val root = UiBuilder(target)
		val controller = host.keyBindController
		controller.refreshConflicts()
		val recording = controller.recordingMapping
		if (recording != null) {
			root.text(
				text = I18n.tr("fancyminecraft.gui.options.keybinds.recording_hint", VanillaOptionBinder.vanillaText(recording.name)),
				style = TextStyle.CAPTION,
				color = ThemeManager.current.accent,
			)
		} else if (controller.conflicts.totalConflictingBindings > 0) {
			root.text(
				text = I18n.tr("fancyminecraft.gui.options.keybinds.conflict_summary", controller.conflicts.totalConflictingBindings),
				style = TextStyle.CAPTION,
				color = ThemeManager.current.danger,
			)
		}
		FancyKeyBindsPanel.populateInto(target, host.options, controller)
	}

	private fun buildLanguageTab(target: Column, host: OptionsActionHost) {
		FancyLanguagePanel.populateInto(
			target = target,
			minecraft = host.minecraft,
			options = host.options,
			languageManager = host.languageManager,
			onLanguageApplied = { code, name -> host.onLanguageApplied(code, name) },
		)
	}

	private fun buildSkinTab(root: UiBuilder, host: OptionsActionHost) {
		val opts = host.options
		root.section(header = I18n.tr("fancyminecraft.gui.options.section.skin_parts"), compact = true) {
			for (part in PlayerModelPart.entries) {
				control(createSkinPartSwitch(part, opts))
			}
		}
		root.section(header = I18n.tr("fancyminecraft.gui.options.section.skin_hand"), compact = true) {
			VanillaOptionBinder.bindInto(this, opts.mainHand(), opts) { opts.broadcastOptions() }
		}
	}

	private fun buildChatTab(root: UiBuilder, host: OptionsActionHost) {
		val opts = host.options
		root.section(header = I18n.tr("fancyminecraft.gui.options.section.chat_general"), compact = true) {
			bindList(this, chatGeneralSpecs(opts), opts)
		}
		root.section(header = I18n.tr("fancyminecraft.gui.options.section.chat_layout"), compact = true) {
			bindList(this, chatOpacitySpecs(opts), opts)
		}
		root.section(header = I18n.tr("fancyminecraft.gui.options.section.chat_dimensions"), compact = true) {
			bindList(this, chatDimensionSpecs(opts), opts)
		}
		root.section(header = I18n.tr("fancyminecraft.gui.options.section.chat_safety"), compact = true) {
			bindList(this, chatSafetySpecs(opts), opts)
		}
	}

	private fun buildAccessibilityTab(root: UiBuilder, host: OptionsActionHost) {
		val opts = host.options
		root.section(header = VanillaOptionBinder.vanillaText("options.font.title"), compact = true) {
			bindList(this, fontSpecs(opts), opts)
		}
		root.section(header = I18n.tr("fancyminecraft.gui.options.section.accessibility_assist"), compact = true) {
			bindList(this, accessibilityAssistSpecs(opts), opts)
		}
		root.section(header = I18n.tr("fancyminecraft.gui.options.section.accessibility_comfort"), compact = true) {
			bindList(this, accessibilityScaleSpecs(opts), opts)
		}
		root.section(header = I18n.tr("fancyminecraft.gui.options.section.accessibility_effects"), compact = true) {
			bindList(this, accessibilityEffectSpecs(opts), opts)
		}
	}

	private fun buildOnlineTab(root: UiBuilder, host: OptionsActionHost) {
		val opts = host.options
		root.section(header = VanillaOptionBinder.vanillaText("options.online.title"), compact = true) {
			VanillaOptionBinder.bindInto(this, opts.allowServerListing(), opts)
			VanillaOptionBinder.bindInto(this, opts.realmsNotifications(), opts)
			VanillaOptionBinder.bindInto(this, opts.sharePresence(), opts)
			VanillaOptionBinder.bindInto(this, opts.inGameNotification(), opts)
		}
	}

	private fun bindList(section: SectionBuilder, specs: List<BoundOptionSpec<*>>, opts: Options) {
		for (spec in specs) {
			section.control(createBoundNode(spec, opts))
		}
	}

	private fun <T : Any> qualitySpec(option: OptionInstance<T>, opts: Options, host: OptionsActionHost): BoundOptionSpec<T> {
		val wasPreset = opts.graphicsPreset().get()
		return BoundOptionSpec(option) {
			if (wasPreset != GraphicsPreset.CUSTOM && opts.graphicsPreset().get() == GraphicsPreset.CUSTOM) {
				host.requestRebuild()
			}
		}
	}

	private fun videoWindowSpecs(opts: Options): List<BoundOptionSpec<*>> = listOf(
		BoundOptionSpec(opts.fullscreen()),
		BoundOptionSpec(opts.exclusiveFullscreen()),
		BoundOptionSpec(opts.guiScale()),
		BoundOptionSpec(opts.gamma()),
	)

	private fun videoPerformanceSpecs(opts: Options, host: OptionsActionHost): List<BoundOptionSpec<*>> = listOf(
		BoundOptionSpec(opts.enableVsync()),
		BoundOptionSpec(opts.framerateLimit()),
		BoundOptionSpec(opts.inactivityFpsLimit()),
		BoundOptionSpec(opts.preferredGraphicsBackend()) { host.requestRebuild() },
	)

	private fun videoChunkSpecs(opts: Options, host: OptionsActionHost): List<BoundOptionSpec<*>> = listOf(
		BoundOptionSpec(opts.graphicsPreset()) { host.requestRebuild() },
		qualitySpec(opts.renderDistance(), opts, host),
		qualitySpec(opts.simulationDistance(), opts, host),
		qualitySpec(opts.prioritizeChunkUpdates(), opts, host),
	)

	private fun videoEnvironmentSpecs(opts: Options, host: OptionsActionHost): List<BoundOptionSpec<*>> = listOf(
		qualitySpec(opts.ambientOcclusion(), opts, host),
		qualitySpec(opts.biomeBlendRadius(), opts, host),
		qualitySpec(opts.cloudStatus(), opts, host),
		qualitySpec(opts.cloudRange(), opts, host),
		qualitySpec(opts.weatherRadius(), opts, host),
		qualitySpec(opts.particles(), opts, host),
	)

	private fun videoDetailSpecs(opts: Options, host: OptionsActionHost): List<BoundOptionSpec<*>> = listOf(
		qualitySpec(opts.cutoutLeaves(), opts, host),
		qualitySpec(opts.improvedTransparency(), opts, host),
		qualitySpec(opts.entityShadows(), opts, host),
		qualitySpec(opts.entityDistanceScaling(), opts, host),
	)

	private fun videoTextureSpecs(opts: Options, host: OptionsActionHost): List<BoundOptionSpec<*>> = listOf(
		qualitySpec(opts.mipmapLevels(), opts, host),
		qualitySpec(opts.textureFiltering(), opts, host),
		qualitySpec(opts.maxAnisotropyBit(), opts, host),
		qualitySpec(opts.menuBackgroundBlurriness(), opts, host),
	)

	private fun videoPreferenceSpecs(opts: Options): List<BoundOptionSpec<*>> = listOf(
		BoundOptionSpec(opts.attackIndicator()),
		BoundOptionSpec(opts.vignette()),
		BoundOptionSpec(opts.chunkSectionFadeInTime()),
		BoundOptionSpec(opts.showAutosaveIndicator()),
		BoundOptionSpec(opts.bobView()),
	)

	private fun soundMasterSpecs(opts: Options): List<BoundOptionSpec<*>> = listOf(
		BoundOptionSpec(opts.getSoundSourceOptionInstance(SoundSource.MASTER)),
		BoundOptionSpec(opts.soundDevice()),
		BoundOptionSpec(opts.directionalAudio()),
		BoundOptionSpec(opts.showSubtitles()),
	)

	private fun soundChannelSpecs(opts: Options): List<BoundOptionSpec<*>> =
		SoundSource.entries.filter { it != SoundSource.MASTER }.map { BoundOptionSpec(opts.getSoundSourceOptionInstance(it)) }

	private fun soundMusicSpecs(opts: Options): List<BoundOptionSpec<*>> = listOf(
		BoundOptionSpec(opts.musicFrequency()),
		BoundOptionSpec(opts.musicToast()),
	)

	private fun mouseSpecs(opts: Options): List<BoundOptionSpec<*>> = listOf(
		BoundOptionSpec(opts.sensitivity()),
		BoundOptionSpec(opts.mouseWheelSensitivity()),
		BoundOptionSpec(opts.discreteMouseScroll()),
		BoundOptionSpec(opts.invertMouseX()),
		BoundOptionSpec(opts.invertMouseY()),
		BoundOptionSpec(opts.allowCursorChanges()),
	)

	private fun controlsSpecs(opts: Options): List<BoundOptionSpec<*>> = listOf(
		BoundOptionSpec(opts.toggleCrouch()),
		BoundOptionSpec(opts.toggleSprint()),
		BoundOptionSpec(opts.toggleAttack()),
		BoundOptionSpec(opts.toggleUse()),
		BoundOptionSpec(opts.autoJump()),
		BoundOptionSpec(opts.sprintWindow()),
		BoundOptionSpec(opts.quitShortcuts()),
		BoundOptionSpec(opts.operatorItemsTab()),
	)

	private fun chatGeneralSpecs(opts: Options): List<BoundOptionSpec<*>> = listOf(
		BoundOptionSpec(opts.chatVisibility()),
		BoundOptionSpec(opts.chatColors()),
		BoundOptionSpec(opts.chatLinks()),
		BoundOptionSpec(opts.chatLinksPrompt()),
		BoundOptionSpec(opts.autoSuggestions()),
		BoundOptionSpec(opts.saveChatDrafts()),
	)

	private fun chatOpacitySpecs(opts: Options): List<BoundOptionSpec<*>> = listOf(
		BoundOptionSpec(opts.chatOpacity()),
		BoundOptionSpec(opts.textBackgroundOpacity()),
		BoundOptionSpec(opts.chatScale()),
		BoundOptionSpec(opts.chatLineSpacing()),
	)

	private fun chatDimensionSpecs(opts: Options): List<BoundOptionSpec<*>> = listOf(
		BoundOptionSpec(opts.chatWidth()),
		BoundOptionSpec(opts.chatHeightFocused()),
		BoundOptionSpec(opts.chatHeightUnfocused()),
		BoundOptionSpec(opts.chatDelay()),
	)

	private fun chatSafetySpecs(opts: Options): List<BoundOptionSpec<*>> = listOf(
		BoundOptionSpec(opts.onlyShowSecureChat()),
		BoundOptionSpec(opts.hideMatchedNames()),
		BoundOptionSpec(opts.reducedDebugInfo()),
		BoundOptionSpec(opts.narrator()),
	)

	private fun fontSpecs(opts: Options): List<BoundOptionSpec<*>> = listOf(
		BoundOptionSpec(opts.forceUnicodeFont()),
		BoundOptionSpec(opts.japaneseGlyphVariants()),
	)

	private fun accessibilityAssistSpecs(opts: Options): List<BoundOptionSpec<*>> = listOf(
		BoundOptionSpec(opts.narrator()),
		BoundOptionSpec(opts.narratorHotkey()),
		BoundOptionSpec(opts.showSubtitles()),
		BoundOptionSpec(opts.highContrast()),
		BoundOptionSpec(opts.highContrastBlockOutline()),
		BoundOptionSpec(opts.backgroundForChatOnly()),
		BoundOptionSpec(opts.notificationDisplayTime()),
	)

	private fun accessibilityScaleSpecs(opts: Options): List<BoundOptionSpec<*>> = listOf(
		BoundOptionSpec(opts.bobView()),
		BoundOptionSpec(opts.screenEffectScale()),
		BoundOptionSpec(opts.fovEffectScale()),
		BoundOptionSpec(opts.darknessEffectScale()),
		BoundOptionSpec(opts.damageTiltStrength()),
		BoundOptionSpec(opts.rotateWithMinecart()),
	)

	private fun accessibilityEffectSpecs(opts: Options): List<BoundOptionSpec<*>> = listOf(
		BoundOptionSpec(opts.glintSpeed()),
		BoundOptionSpec(opts.glintStrength()),
		BoundOptionSpec(opts.hideLightningFlash()),
		BoundOptionSpec(opts.darkMojangStudiosBackground()),
		BoundOptionSpec(opts.panoramaSpeed()),
		BoundOptionSpec(opts.hideSplashTexts()),
	)

	private fun onlineSpecs(opts: Options): List<BoundOptionSpec<*>> = listOf(
		BoundOptionSpec(opts.allowServerListing()),
		BoundOptionSpec(opts.realmsNotifications()),
		BoundOptionSpec(opts.sharePresence()),
		BoundOptionSpec(opts.inGameNotification()),
	)
}
