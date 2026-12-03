package net.theresa.fancymc.feature.gui.worlds

import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import net.minecraft.util.Util
import net.minecraft.world.level.storage.LevelStorageException
import net.minecraft.world.level.storage.LevelSummary
import net.theresa.fancymc.components.FancyButton
import net.theresa.fancymc.components.FancyPopoverMenu
import net.theresa.fancymc.core.Rect
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiNode
import net.theresa.fancymc.dsl.UiBuilder
import net.theresa.fancymc.feature.gui.shared.FancySelectableRow
import net.theresa.fancymc.feature.gui.shared.FancyWindowScreen
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.layout.Row
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.render.UiIcon
import net.theresa.fancymc.theme.ThemeManager
import net.theresa.fancymc.theme.UiTheme
import org.slf4j.LoggerFactory
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletionException

/**
 * 原版单人世界选择界面（[net.minecraft.client.gui.screens.worldselection.SelectWorldScreen]）的毛玻璃窗体接管。
 *
 * 具备异步存档扫描与实时搜索过滤、世界缩略图安全缓存与回收、
 * 双击进入、右键上下文气泡菜单以及完整的编辑/重建/删除/新建原版流程。
 */
class FancySelectWorldScreen(
	lastScreen: Screen? = null,
) : FancyWindowScreen(Component.translatable("selectWorld.title"), lastScreen) {

	override val maxWindowWidth: Float = 600f
	override val maxWindowHeight: Float = 400f
	override val showSearchField: Boolean = true
	override val searchPlaceholder: String
		get() = Component.translatable("gui.selectWorld.search").string
			.ifBlank { I18n.tr("fancyminecraft.app.search_placeholder") }
	override val bodyGap: Float = 6f

	private var loading: Boolean = true
	private var loadError: String? = null
	private var loadGeneration: Int = 0
	private var disposed: Boolean = false
	private var allWorlds: List<LevelSummary> = emptyList()
	private var filteredWorlds: List<LevelSummary> = emptyList()
	private var selectedLevelId: String? = null

	private val iconCache = WorldIconCache()
	private val rowsById = HashMap<String, FancySelectableRow>()
	private var activeGui: GuiGraphicsExtractor? = null

	private var editBtn: FancyButton? = null
	private var recreateBtn: FancyButton? = null
	private var deleteBtn: FancyButton? = null
	private var playBtn: FancyButton? = null

	override fun onInitContent() {
		disposed = false
		super.onInitContent()
		startAsyncLoad()
	}

	override fun headerSubtitle(): String = when {
		loading -> I18n.tr("fancyminecraft.gui.worlds.loading")
		loadError != null -> I18n.tr("fancyminecraft.gui.worlds.load_error")
		searchQuery.isNotBlank() -> I18n.tr("fancyminecraft.gui.worlds.count_filtered", filteredWorlds.size, allWorlds.size)
		else -> I18n.tr("fancyminecraft.gui.worlds.count", allWorlds.size)
	}

	override fun buildHeaderTrailing(nodes: MutableList<UiNode>) {
		val refreshBtn = FancyButton("", FancyButton.Variant.PLAIN, leadingIcon = UiIcon.REFRESH) {
			startAsyncLoad()
		}.apply {
			tooltip = I18n.tr("fancyminecraft.gui.worlds.refresh")
			enabled = !loading
		}
		nodes.add(refreshBtn)
	}

	override fun buildBody(root: UiBuilder) {
		rowsById.clear()

		if (loading) {
			root.section {
				text(I18n.tr("fancyminecraft.gui.worlds.loading"), style = TextStyle.BODY_MEDIUM)
				text(Component.translatable("selectWorld.data_read").string, style = TextStyle.CAPTION, muted = true)
			}
			return
		}

		val err = loadError
		if (err != null) {
			root.section(header = I18n.tr("fancyminecraft.gui.worlds.load_error")) {
				text(err, style = TextStyle.BODY, muted = true, color = ThemeManager.current.danger)
				buttonRow(align = Row.Alignment.END) {
					button(I18n.tr("fancyminecraft.gui.worlds.retry"), FancyButton.Variant.TINTED) {
						startAsyncLoad()
					}
				}
			}
			return
		}

		filteredWorlds = computeFilteredWorlds()
		if (filteredWorlds.isEmpty()) {
			buildEmptyState(root)
			return
		}

		val theme = ThemeManager.current
		for (summary in filteredWorlds) {
			val badge = resolveBadge(summary, theme)
			val tex = iconCache[summary.levelId]
			val row = FancySelectableRow(
				title = summary.levelName.ifBlank { summary.levelId },
				subtitle = WorldListHelper.formatWorldSubtitle(summary.levelId, summary.lastPlayed),
				metaText = summary.info.string,
				badgeText = badge?.first,
				badgeColor = badge?.second,
				selected = summary.levelId == selectedLevelId,
				leadingIcon = resolveFallbackIcon(summary),
				rowHeight = 46f,
				customLeadingDrawer = tex?.let { iconCache.createDrawer(it) { activeGui } },
				onSelect = { selectWorld(summary.levelId) },
				onDoubleClick = { WorldSelectionActions.joinWorld(minecraft, summary, parentScreen) },
				onRightClick = { ctx, mx, my -> showWorldContextMenu(summary, ctx, mx, my) },
			)
			rowsById[summary.levelId] = row
			root.add(row)
		}
	}

	private fun buildEmptyState(root: UiBuilder) {
		if (allWorlds.isEmpty()) {
			root.section(header = I18n.tr("fancyminecraft.gui.worlds.empty_title")) {
				text(I18n.tr("fancyminecraft.gui.worlds.empty_desc"), style = TextStyle.BODY, muted = true)
			}
		} else {
			root.section(header = I18n.tr("fancyminecraft.gui.worlds.search_empty_title")) {
				text(
					I18n.tr("fancyminecraft.gui.worlds.search_empty_desc", searchQuery.trim()),
					style = TextStyle.BODY,
					muted = true,
				)
			}
		}
	}

	override fun buildFooter(left: MutableList<UiNode>, right: MutableList<UiNode>) {
		val edit = FancyButton(
			text = Component.translatable("selectWorld.edit").string,
			variant = FancyButton.Variant.PLAIN,
			leadingIcon = UiIcon.EDIT,
		) {
			selectedSummary()?.let { WorldSelectionActions.editWorld(minecraft, it, parentScreen) }
		}
		val recreate = FancyButton(
			text = Component.translatable("selectWorld.recreate").string,
			variant = FancyButton.Variant.PLAIN,
			leadingIcon = UiIcon.COPY,
		) {
			selectedSummary()?.let { WorldSelectionActions.recreateWorld(minecraft, it, parentScreen) }
		}
		val delete = FancyButton(
			text = Component.translatable("selectWorld.delete").string,
			variant = FancyButton.Variant.DESTRUCTIVE,
			leadingIcon = UiIcon.TRASH,
		) {
			selectedSummary()?.let { WorldSelectionActions.confirmDeleteWorld(minecraft, it, parentScreen) }
		}
		editBtn = edit
		recreateBtn = recreate
		deleteBtn = delete
		left.add(edit)
		left.add(recreate)
		left.add(delete)

		val createBtn = FancyButton(
			text = Component.translatable("selectWorld.create").string,
			variant = FancyButton.Variant.TINTED,
			leadingIcon = UiIcon.PLUS,
		) {
			WorldSelectionActions.openCreateWorld(minecraft, parentScreen)
		}
		val play = FancyButton(
			text = LevelSummary.PLAY_WORLD.string,
			variant = FancyButton.Variant.FILLED,
			leadingIcon = UiIcon.PLAY,
		) {
			selectedSummary()?.let { WorldSelectionActions.joinWorld(minecraft, it, parentScreen) }
		}
		playBtn = play
		right.add(createBtn)
		right.add(play)

		syncFooterButtons(relayout = false)
	}

	override fun onRenderContent(
		gui: GuiGraphicsExtractor,
		ctx: UiContext,
		openProgress: Float,
		alphaMul: Float,
		modalDepth: Float,
		partialTick: Float,
	) {
		activeGui = gui
		try {
			super.onRenderContent(gui, ctx, openProgress, alphaMul, modalDepth, partialTick)
		} finally {
			activeGui = null
		}
	}

	private fun startAsyncLoad() {
		val gen = ++loadGeneration
		loading = true
		loadError = null
		requestRebuild()

		CompletableFuture.supplyAsync({
			val candidates = minecraft.levelSource.findLevelCandidates()
			if (candidates.isEmpty()) {
				CompletableFuture.completedFuture(emptyList<LevelSummary>())
			} else {
				minecraft.levelSource.loadLevelSummaries(candidates)
			}
		}, Util.backgroundExecutor())
			.thenCompose { it }
			.whenCompleteAsync({ summaries, error ->
				if (disposed || gen != loadGeneration) return@whenCompleteAsync
				loading = false
				if (error != null) {
					LOGGER.error("异步读取单人世界列表失败", error)
					val cause = (error as? CompletionException)?.cause ?: error
					loadError = (cause as? LevelStorageException)?.messageComponent?.string
						?: cause.message
						?: I18n.tr("fancyminecraft.gui.worlds.load_error")
					allWorlds = emptyList()
					filteredWorlds = emptyList()
					selectedLevelId = null
					iconCache.clear()
				} else {
					val sorted = (summaries ?: emptyList()).sortedWith(
						compareByDescending<LevelSummary> { it.lastPlayed }.thenBy { it.levelId },
					)
					allWorlds = sorted
					if (selectedLevelId != null && sorted.none { it.levelId == selectedLevelId }) {
						selectedLevelId = null
					}
					iconCache.rebuild(minecraft, sorted)
				}
				requestRebuild()
			}, minecraft)
	}

	private fun computeFilteredWorlds(): List<LevelSummary> {
		if (searchQuery.isBlank()) return allWorlds
		return allWorlds.filter { summary ->
			val modeText = if (summary !is LevelSummary.SymlinkLevelSummary && summary !is LevelSummary.CorruptedLevelSummary) {
				runCatching { summary.gameMode.longDisplayName.string }.getOrDefault("")
			} else {
				""
			}
			val item = WorldListHelper.WorldSearchItem(
				levelId = summary.levelId,
				levelName = summary.levelName,
				lastPlayed = summary.lastPlayed,
				gameModeText = modeText,
				infoText = summary.info.string,
			)
			WorldListHelper.matchesQuery(item, searchQuery)
		}
	}

	private fun selectedSummary(): LevelSummary? =
		selectedLevelId?.let { id -> filteredWorlds.firstOrNull { it.levelId == id } }

	private fun selectWorld(levelId: String) {
		if (selectedLevelId == levelId) return
		selectedLevelId = levelId
		for ((id, row) in rowsById) {
			row.selected = id == levelId
		}
		syncFooterButtons(relayout = true)
	}

	private fun syncFooterButtons(relayout: Boolean) {
		val sel = selectedSummary()
		editBtn?.enabled = sel != null && sel.canEdit()
		recreateBtn?.enabled = sel != null && sel.canRecreate()
		deleteBtn?.enabled = sel != null && sel.canDelete()
		playBtn?.let { btn ->
			val nextText = sel?.primaryActionMessage()?.string ?: LevelSummary.PLAY_WORLD.string
			val textChanged = btn.text != nextText
			btn.text = nextText
			btn.enabled = sel != null && sel.primaryActionActive()
			if (relayout && textChanged) {
				onLayoutContent()
			}
		}
	}

	private fun showWorldContextMenu(summary: LevelSummary, ctx: UiContext, mouseX: Double, mouseY: Double) {
		val entries = listOf(
			FancyPopoverMenu.MenuItem(
				label = summary.primaryActionMessage().string,
				icon = UiIcon.PLAY,
				enabled = summary.primaryActionActive(),
			) { WorldSelectionActions.joinWorld(minecraft, summary, parentScreen) },
			FancyPopoverMenu.MenuItem(
				label = Component.translatable("selectWorld.edit").string,
				icon = UiIcon.EDIT,
				enabled = summary.canEdit(),
			) { WorldSelectionActions.editWorld(minecraft, summary, parentScreen) },
			FancyPopoverMenu.MenuItem(
				label = Component.translatable("selectWorld.recreate").string,
				icon = UiIcon.COPY,
				enabled = summary.canRecreate(),
			) { WorldSelectionActions.recreateWorld(minecraft, summary, parentScreen) },
			FancyPopoverMenu.Separator,
			FancyPopoverMenu.MenuItem(
				label = Component.translatable("selectWorld.delete").string,
				icon = UiIcon.TRASH,
				destructive = true,
				enabled = summary.canDelete(),
			) { WorldSelectionActions.confirmDeleteWorld(minecraft, summary, parentScreen) },
		)
		FancyPopoverMenu(
			entries = entries,
			anchor = Rect(mouseX.toFloat(), mouseY.toFloat(), 1f, 1f),
			placement = FancyPopoverMenu.Placement.BELOW_LEFT,
			minWidth = 128f,
			maxWidth = 188f,
		).show(ctx, owner = "world_ctx_${summary.levelId}")
	}

	private fun resolveFallbackIcon(summary: LevelSummary): UiIcon = when {
		summary is LevelSummary.SymlinkLevelSummary || summary is LevelSummary.CorruptedLevelSummary -> UiIcon.ALERT
		summary.isLocked -> UiIcon.LOCK
		else -> UiIcon.GLOBE
	}

	private fun resolveBadge(summary: LevelSummary, theme: UiTheme): Pair<String, Int>? = when {
		summary is LevelSummary.CorruptedLevelSummary ->
			Component.translatable("recover_world.button").string to theme.danger
		summary is LevelSummary.SymlinkLevelSummary ->
			Component.translatable("symlink_warning.title").string to theme.warning
		summary.isLocked ->
			I18n.tr("fancyminecraft.gui.worlds.badge_locked") to theme.danger
		summary.requiresManualConversion() || runCatching { !summary.isCompatible }.getOrDefault(false) ->
			I18n.tr("fancyminecraft.gui.worlds.badge_incompatible") to theme.danger
		summary.requiresFileFixing() ->
			I18n.tr("fancyminecraft.gui.worlds.badge_upgrade") to theme.warning
		runCatching { summary.isHardcore }.getOrDefault(false) ->
			Component.translatable("gameMode.hardcore").string to theme.danger
		summary.isExperimental ->
			Component.translatable("selectWorld.experimental").string to theme.warning
		else -> null
	}

	override fun removed() {
		disposed = true
		loadGeneration++
		iconCache.close()
		super.removed()
	}

	companion object {
		private val LOGGER = LoggerFactory.getLogger("FancyMinecraft/SelectWorld")
	}
}
