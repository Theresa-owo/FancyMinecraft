package net.theresa.fancymc.feature.gui.worlds

import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen
import net.minecraft.client.gui.screens.worldselection.WorldCreationGameRulesScreen
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState
import net.minecraft.network.chat.CommonComponents
import net.minecraft.network.chat.Component
import net.minecraft.world.Difficulty
import net.minecraft.world.flag.FeatureFlags
import net.theresa.fancymc.components.FancyButton
import net.theresa.fancymc.components.FancySegmentedControl
import net.theresa.fancymc.core.UiNode
import net.theresa.fancymc.dsl.UiBuilder
import net.theresa.fancymc.feature.gui.shared.FancyWindowScreen
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.mixin.accessor.CreateWorldScreenAccessor
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.render.UiIcon
import net.theresa.fancymc.theme.ThemeManager
import java.util.WeakHashMap

/**
 * 原版创建新世界界面（[CreateWorldScreen]）的毛玻璃窗体接管。
 *
 * 完整托管原版 [CreateWorldScreen] 实例及其 [WorldCreationUiState] 状态机，
 * 通过 [CreateWorldScreenAccessor] 复用原版创建、数据包、实验性内容与临时目录清理逻辑，
 * 零重写复杂注册表加载链路。
 */
class FancyCreateWorldScreen(
	private val delegate: CreateWorldScreen,
) : FancyWindowScreen(Component.translatable("selectWorld.create"), parentScreen = null) {

	override val maxWindowWidth: Float = 528f
	override val maxWindowHeight: Float = 384f

	private val accessor: CreateWorldScreenAccessor
		get() = (delegate as Any) as CreateWorldScreenAccessor

	private val uiState: WorldCreationUiState
		get() = accessor.`fancymc$getUiState`()

	private var activeTabIndex: Int = lastTabByDelegate[delegate] ?: TAB_GAME
	private var closedExplicitly: Boolean = false

	/** 创建世界与取消均由原版回调直接接管屏幕跳转，无需退场延迟。 */
	override fun useExitAnimation(): Boolean = false

	override fun headerSubtitle(): String =
		Component.translatable("selectWorld.targetFolder", uiState.targetFolder).string

	override fun onInitContent() {
		// 同步一次原版状态机，确保目标目录与 WorldOptions 与初始配置一致
		uiState.onChanged()
		super.onInitContent()
	}

	override fun buildBody(root: UiBuilder) {
		val tabTitles = listOf(
			Component.translatable("createWorld.tab.game.title").string,
			Component.translatable("createWorld.tab.world.title").string,
			Component.translatable("createWorld.tab.more.title").string,
		)
		root.add(
			FancySegmentedControl(
				options = tabTitles,
				selectedIndex = activeTabIndex,
				onChanged = { idx, _ ->
					if (idx != activeTabIndex) {
						activeTabIndex = idx
						lastTabByDelegate[delegate] = idx
						requestRebuild()
					}
				},
			),
		)

		when (activeTabIndex) {
			TAB_GAME -> buildGameTab(root)
			TAB_WORLD -> buildWorldTab(root)
			else -> buildMoreTab(root)
		}
	}

	private fun buildGameTab(root: UiBuilder) {
		val state = uiState
		val isDebug = state.isDebug
		val isHardcore = state.isHardcore

		root.section(
			header = Component.translatable("createWorld.tab.game.title").string,
			footer = if (isDebug) I18n.tr("fancyminecraft.gui.worlds.debug_mode_hint") else state.gameMode.info.string,
		) {
			val nameField = textField(
				value = state.name,
				label = Component.translatable("selectWorld.enterName").string,
				onChanged = { next -> state.name = next },
			)
			nameField.onSubmit = { createWorldNow() }

			val modes = SELECTABLE_GAME_MODES
			val currentModeIdx = modes.indexOf(state.gameMode).coerceAtLeast(0)
			val modeControl = segmented(
				options = modes.map { it.displayName.string },
				selectedIndex = currentModeIdx,
				label = Component.translatable("selectWorld.gameMode").string,
				onChanged = { idx, _ ->
					val target = modes.getOrNull(idx) ?: return@segmented
					state.gameMode = target
					requestRebuild()
				},
			)
			modeControl.enabled = !isDebug

			val difficulties = Difficulty.entries
			val diffIdx = difficulties.indexOf(state.difficulty).coerceAtLeast(0)
			val diffDropdown = dropdown(
				label = Component.translatable("options.difficulty").string,
				options = difficulties.map { it.displayName.string },
				selectedIndex = diffIdx,
				onChanged = { idx, _ ->
					val target = difficulties.getOrNull(idx) ?: return@dropdown
					state.difficulty = target
					requestRebuild()
				},
			)
			diffDropdown.enabled = !isHardcore && !isDebug

			val commandsSwitch = switch(
				label = Component.translatable("selectWorld.allowCommands").string,
				checked = state.isAllowCommands,
				description = Component.translatable("selectWorld.allowCommands.info").string,
				onChanged = { allow -> state.setAllowCommands(allow) },
			)
			commandsSwitch.enabled = !isHardcore && !isDebug
		}

		// 难度详细说明柔和展示
		val diffInfo = state.difficulty.info.string
		if (diffInfo.isNotBlank()) {
			root.section {
				text(diffInfo, style = TextStyle.CAPTION, muted = true)
			}
		}
	}

	private fun buildWorldTab(root: UiBuilder) {
		val state = uiState
		val presets = collectPresetOptions(state)
		val currentEntry = state.worldType
		val selectedPresetIdx = presets.indexOf(currentEntry).coerceAtLeast(0)
		val presetEditor = state.presetEditor
		val canCustomize = !state.isDebug && presetEditor != null

		root.section(
			header = Component.translatable("createWorld.tab.world.title").string,
			footer = if (currentEntry.isAmplified) {
				Component.translatable("generator.minecraft.amplified.info").string
			} else {
				null
			},
		) {
			val typeDropdown = dropdown(
				label = Component.translatable("selectWorld.mapType").string,
				options = presets.map { it.describePreset().string },
				selectedIndex = selectedPresetIdx,
				onChanged = { idx, _ ->
					val chosen = presets.getOrNull(idx) ?: return@dropdown
					state.worldType = chosen
					requestRebuild()
				},
			)
			typeDropdown.enabled = currentEntry.preset() != null

			if (canCustomize) {
				navRow(
					title = Component.translatable("selectWorld.customizeType").string,
					value = currentEntry.describePreset().string,
					icon = UiIcon.SLIDERS,
				) {
					openPresetEditor()
				}
			}

			val seedField = textField(
				value = state.seed,
				placeholder = Component.translatable("selectWorld.seedInfo").string,
				label = Component.translatable("selectWorld.enterSeed").string,
				onChanged = { next -> state.seed = next },
			)
			seedField.enabled = !state.isDebug

			val structuresSwitch = switch(
				label = Component.translatable("selectWorld.mapFeatures").string,
				checked = state.isGenerateStructures,
				description = Component.translatable("selectWorld.mapFeatures.info").string,
				onChanged = { on -> state.setGenerateStructures(on) },
			)
			structuresSwitch.enabled = !state.isDebug

			val bonusChestSwitch = switch(
				label = Component.translatable("selectWorld.bonusItems").string,
				checked = state.isBonusChest,
				onChanged = { on -> state.setBonusChest(on) },
			)
			bonusChestSwitch.enabled = !state.isHardcore && !state.isDebug
		}
	}

	private fun buildMoreTab(root: UiBuilder) {
		val state = uiState
		val dataConfig = state.settings.dataConfiguration()
		val experimentalOn = FeatureFlags.isExperimental(dataConfig.enabledFeatures())
		val enabledPackCount = dataConfig.dataPacks().enabled.size

		root.section(header = Component.translatable("createWorld.tab.more.title").string) {
			navRow(
				title = Component.translatable("selectWorld.gameRules").string,
				icon = UiIcon.SLIDERS,
			) {
				openGameRulesScreen()
			}
			navRow(
				title = Component.translatable("selectWorld.experiments").string,
				value = I18n.tr(if (experimentalOn) "fancyminecraft.common.on" else "fancyminecraft.common.off"),
				icon = UiIcon.SPARKLE,
				iconBg = ThemeManager.current.warning,
			) {
				lastTabByDelegate[delegate] = TAB_MORE
				accessor.`fancymc$invokeOpenExperimentsScreen`(state.settings.dataConfiguration())
			}
			navRow(
				title = Component.translatable("selectWorld.dataPacks").string,
				value = I18n.tr("fancyminecraft.gui.worlds.datapacks_count", enabledPackCount),
				icon = UiIcon.PACKAGE,
			) {
				lastTabByDelegate[delegate] = TAB_MORE
				accessor.`fancymc$invokeOpenDataPackSelectionScreen`(state.settings.dataConfiguration())
			}
		}
	}

	override fun buildFooter(left: MutableList<UiNode>, right: MutableList<UiNode>) {
		right.add(
			FancyButton(
				text = CommonComponents.GUI_CANCEL.string,
				variant = FancyButton.Variant.PLAIN,
			) {
				cancelAndClose()
			},
		)
		right.add(
			FancyButton(
				text = Component.translatable("selectWorld.create").string,
				variant = FancyButton.Variant.FILLED,
				leadingIcon = UiIcon.PLUS,
			) {
				createWorldNow()
			},
		)
	}

	private fun collectPresetOptions(state: WorldCreationUiState): List<WorldCreationUiState.WorldTypeEntry> {
		val result = ArrayList<WorldCreationUiState.WorldTypeEntry>()
		for (entry in state.normalPresetList) {
			if (entry !in result) result.add(entry)
		}
		for (entry in state.altPresetList) {
			if (entry !in result) result.add(entry)
		}
		val current = state.worldType
		if (current !in result) {
			result.add(0, current)
		}
		return result
	}

	private fun openPresetEditor() {
		val editor = uiState.presetEditor ?: return
		lastTabByDelegate[delegate] = TAB_WORLD
		minecraft.gui.setScreen(editor.createEditScreen(delegate, uiState.settings))
	}

	private fun openGameRulesScreen() {
		lastTabByDelegate[delegate] = TAB_MORE
		val enabledFeatures = uiState.settings.dataConfiguration().enabledFeatures()
		val copiedRules = uiState.gameRules.copy(enabledFeatures)
		minecraft.gui.setScreen(
			WorldCreationGameRulesScreen(copiedRules) { optionalRules ->
				minecraft.gui.setScreen(delegate)
				optionalRules.ifPresent { uiState.gameRules = it }
			},
		)
	}

	private fun createWorldNow() {
		uiState.onChanged()
		lastTabByDelegate.remove(delegate)
		accessor.`fancymc$invokeOnCreate`()
	}

	private fun cancelAndClose() {
		if (closedExplicitly) return
		closedExplicitly = true
		lastTabByDelegate.remove(delegate)
		accessor.`fancymc$invokeRemoveTempDataPackDir`()
		accessor.`fancymc$getOnClose`().run()
	}

	override fun onClose() {
		cancelAndClose()
	}

	companion object {
		private const val TAB_GAME = 0
		private const val TAB_WORLD = 1
		private const val TAB_MORE = 2

		private val SELECTABLE_GAME_MODES = listOf(
			WorldCreationUiState.SelectedGameMode.SURVIVAL,
			WorldCreationUiState.SelectedGameMode.HARDCORE,
			WorldCreationUiState.SelectedGameMode.CREATIVE,
		)

		/** 记忆各原版 [CreateWorldScreen] 实例的最后所在分段，进出数据包/规则/预设编辑页后无缝回到原页。 */
		private val lastTabByDelegate = WeakHashMap<CreateWorldScreen, Int>()
	}
}
