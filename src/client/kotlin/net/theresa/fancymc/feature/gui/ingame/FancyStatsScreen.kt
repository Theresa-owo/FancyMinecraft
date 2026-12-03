package net.theresa.fancymc.feature.gui.ingame

import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.CommonComponents
import net.minecraft.network.chat.Component
import net.minecraft.network.protocol.game.ServerboundClientCommandPacket
import net.minecraft.stats.StatsCounter
import net.minecraft.world.item.ItemStack
import net.theresa.fancymc.components.FancyButton
import net.theresa.fancymc.components.FancySegmentedControl
import net.theresa.fancymc.core.Rect
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiNode
import net.theresa.fancymc.dsl.TextNode
import net.theresa.fancymc.feature.gui.shared.FancySelectableRow
import net.theresa.fancymc.feature.gui.shared.FancyWindowScreen
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.layout.Column
import net.theresa.fancymc.layout.ContainerNode
import net.theresa.fancymc.layout.Row
import net.theresa.fancymc.layout.ScrollContainer
import net.theresa.fancymc.render.ColorUtil
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.render.UiIcon
import net.theresa.fancymc.theme.UiTokens
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 游戏内统计信息界面。
 *
 * - 顶部吸顶 [FancySegmentedControl] 在「常规 / 物品 / 生物」间瞬时切换，联动顶栏实时搜索与降序排列；
 * - 打开时向服务端发送 [ServerboundClientCommandPacket.Action.REQUEST_STATS]，并在 `tick()` 中自动感知数据更新；
 * - 底层注册表采集与指纹比对由 [StatsDataCollector] 独立承载。
 */
class FancyStatsScreen(
	lastScreen: Screen?,
	private val stats: StatsCounter,
) : FancyWindowScreen(Component.translatable("gui.stats"), lastScreen) {

	private enum class StatTab {
		GENERAL,
		ITEMS,
		MOBS,
	}

	override val maxWindowWidth: Float = 604f
	override val maxWindowHeight: Float = 402f
	override val showSearchField: Boolean = true
	override val searchPlaceholder: String
		get() = I18n.tr("fancyminecraft.app.search_placeholder")

	private var activeTab: StatTab = StatTab.GENERAL
	private var sortDescending: Boolean = true
	private var hideZeroGeneral: Boolean = false
	private var currentGui: GuiGraphicsExtractor? = null
	private var listScroll: ScrollContainer? = null
	private var savedListScrollOffset: Float = 0f

	private var tickCounter: Int = 0
	private var snapshot: StatsDataCollector.Snapshot = StatsDataCollector.Snapshot.EMPTY

	override fun headerSubtitle(): String = when (activeTab) {
		StatTab.GENERAL -> I18n.tr(
			"fancyminecraft.gui.ingame.stats.count_general",
			snapshot.general.count { it.rawValue > 0 },
			snapshot.general.size,
		)
		StatTab.ITEMS -> I18n.tr("fancyminecraft.gui.ingame.stats.count_items", snapshot.items.size)
		StatTab.MOBS -> I18n.tr("fancyminecraft.gui.ingame.stats.count_mobs", snapshot.mobs.size)
	}

	override fun onInitContent() {
		tickCounter = 0
		requestServerStats()
		snapshot = StatsDataCollector.collect(stats)
		super.onInitContent()
	}

	private fun requestServerStats() {
		minecraft.connection?.send(ServerboundClientCommandPacket(ServerboundClientCommandPacket.Action.REQUEST_STATS))
	}

	override fun tick() {
		super.tick()
		tickCounter++
		val shouldPoll = (tickCounter <= 60 && tickCounter % 2 == 0) || tickCounter % 20 == 0
		if (shouldPoll && StatsDataCollector.computeFingerprint(stats) != snapshot.fingerprint) {
			snapshot = StatsDataCollector.collect(stats)
			requestRebuild()
		}
	}

	override fun createCustomContentNode(): UiNode {
		listScroll?.let { savedListScrollOffset = it.currentScrollOffset() }

		val segmented = FancySegmentedControl(
			options = listOf(
				Component.translatable("stat.generalButton").string,
				Component.translatable("stat.itemsButton").string,
				Component.translatable("stat.mobsButton").string,
			),
			selectedIndex = activeTab.ordinal,
		) { idx, _ ->
			val next = StatTab.entries.getOrNull(idx) ?: StatTab.GENERAL
			if (next != activeTab) {
				activeTab = next
				savedListScrollOffset = 0f
				requestRebuild()
			}
		}

		val sortKey = if (sortDescending) "fancyminecraft.gui.ingame.stats.sort_desc" else "fancyminecraft.gui.ingame.stats.sort_name"
		val sortBtn = FancyButton(text = I18n.tr(sortKey), variant = FancyButton.Variant.PLAIN) {
			sortDescending = !sortDescending
			savedListScrollOffset = 0f
			requestRebuild()
		}

		val filterZeroBtn = if (activeTab == StatTab.GENERAL) {
			val filterKey = if (hideZeroGeneral) "fancyminecraft.gui.ingame.stats.show_all" else "fancyminecraft.gui.ingame.stats.non_zero_only"
			FancyButton(
				text = I18n.tr(filterKey),
				variant = if (hideZeroGeneral) FancyButton.Variant.TINTED else FancyButton.Variant.PLAIN,
			) {
				hideZeroGeneral = !hideZeroGeneral
				savedListScrollOffset = 0f
				requestRebuild()
			}
		} else {
			null
		}

		val listCol = Column(gap = 5f)
		populateActiveTabList(listCol)
		val scroll = ScrollContainer(listCol).padding(12f, 8f)
		listScroll = scroll

		return StatsContentPane(segmented, sortBtn, filterZeroBtn, scroll)
	}

	private fun populateActiveTabList(col: Column) {
		val q = searchQuery.trim().lowercase(Locale.ROOT)
		when (activeTab) {
			StatTab.GENERAL -> {
				val filtered = snapshot.general
					.filter { (!hideZeroGeneral || it.rawValue > 0) && (q.isEmpty() || it.label.lowercase(Locale.ROOT).contains(q)) }
					.let { list ->
						if (sortDescending) list.sortedWith(compareByDescending<StatsDataCollector.GeneralEntry> { it.rawValue }.thenBy { it.label })
						else list.sortedBy { it.label }
					}
				if (filtered.isEmpty()) {
					col.addChild(TextNode(Component.translatable("gui.stats.none_found").string, TextStyle.BODY, muted = true))
					return
				}
				for (entry in filtered) {
					col.addChild(
						FancySelectableRow(
							title = entry.label,
							badgeText = entry.formattedValue,
							badgeColor = if (entry.rawValue > 0) null else 0xFF64748B.toInt(),
							rowHeight = 32f,
						),
					)
				}
			}

			StatTab.ITEMS -> {
				val filtered = snapshot.items
					.filter { q.isEmpty() || it.name.lowercase(Locale.ROOT).contains(q) || it.summary.lowercase(Locale.ROOT).contains(q) }
					.let { list ->
						if (sortDescending) list.sortedWith(compareByDescending<StatsDataCollector.ItemEntry> { it.total }.thenBy { it.name })
						else list.sortedBy { it.name }
					}
				if (filtered.isEmpty()) {
					col.addChild(TextNode(Component.translatable("gui.stats.none_found").string, TextStyle.BODY, muted = true))
					return
				}
				for (entry in filtered) {
					val stack = ItemStack(entry.item)
					col.addChild(
						FancySelectableRow(
							title = entry.name,
							subtitle = entry.summary,
							badgeText = entry.total.toString(),
							rowHeight = 40f,
							customLeadingDrawer = { ctx, rect ->
								val slotBg = if (ctx.theme.lightTheme) ColorUtil.withAlpha(0xFF0F172A.toInt(), 12) else ColorUtil.withAlpha(0xFFFFFFFF.toInt(), 14)
								ctx.renderer.drawSquircleRect(rect.x, rect.y, rect.width, rect.height, 6f, slotBg)
								currentGui?.fakeItem(stack, (rect.centerX - 8f).roundToInt(), (rect.centerY - 8f).roundToInt())
							},
						),
					)
				}
			}

			StatTab.MOBS -> {
				val filtered = snapshot.mobs
					.filter { q.isEmpty() || it.name.lowercase(Locale.ROOT).contains(q) }
					.let { list ->
						if (sortDescending) list.sortedWith(compareByDescending<StatsDataCollector.MobEntry> { it.killed }.thenByDescending { it.killedBy }.thenBy { it.name })
						else list.sortedBy { it.name }
					}
				if (filtered.isEmpty()) {
					col.addChild(TextNode(Component.translatable("gui.stats.none_found").string, TextStyle.BODY, muted = true))
					return
				}
				for (entry in filtered) {
					col.addChild(
						FancySelectableRow(
							title = entry.name,
							subtitle = entry.subtitle,
							badgeText = I18n.tr("fancyminecraft.gui.ingame.stats.mob_badge", entry.killed, entry.killedBy),
							leadingIcon = UiIcon.SHIELD,
							rowHeight = 42f,
						),
					)
				}
			}
		}
	}

	override fun onLayoutContent() {
		super.onLayoutContent()
		listScroll?.restoreScrollOffset(savedListScrollOffset)
	}

	override fun buildFooter(left: MutableList<UiNode>, right: MutableList<UiNode>) {
		left += FancyButton(
			text = I18n.tr("fancyminecraft.gui.ingame.packs.refresh"),
			variant = FancyButton.Variant.PLAIN,
			leadingIcon = UiIcon.REFRESH,
		) {
			requestServerStats()
			snapshot = StatsDataCollector.collect(stats)
			requestRebuild()
		}
		right += FancyButton(CommonComponents.GUI_DONE.string, FancyButton.Variant.FILLED) { onClose() }
	}

	override fun onRenderContent(
		gui: GuiGraphicsExtractor,
		ctx: UiContext,
		openProgress: Float,
		alphaMul: Float,
		modalDepth: Float,
		partialTick: Float,
	) {
		currentGui = gui
		try {
			super.onRenderContent(gui, ctx, openProgress, alphaMul, modalDepth, partialTick)
		} finally {
			currentGui = null
		}
	}

	/** 顶部吸顶分段标签条 + 排序栏 + 下方滚动列表容器。 */
	private class StatsContentPane(
		private val segmented: FancySegmentedControl,
		private val sortBtn: FancyButton,
		private val extraBtn: FancyButton?,
		private val scroll: ScrollContainer,
	) : ContainerNode() {
		private val toolbarH = 34f
		private val controlsRow = Row(gap = 6f, align = Row.Alignment.END).apply {
			if (extraBtn != null) addChild(extraBtn)
			addChild(sortBtn)
		}

		init {
			addChild(segmented)
			addChild(controlsRow)
			addChild(scroll)
		}

		override fun measureHeight(availableWidth: Float): Float = 200f

		override fun layout(bounds: Rect) {
			super.layout(bounds)
			val ctrlH = UiTokens.CONTROL_H
			val topY = bounds.y + (toolbarH - ctrlH) * 0.5f
			val segW = (bounds.width * 0.46f).coerceIn(148f, 230f)
			segmented.layout(Rect(bounds.x + 12f, topY, segW, ctrlH))
			val rightX = bounds.x + 12f + segW + 8f
			controlsRow.layout(Rect(rightX, topY, (bounds.right - 12f - rightX).coerceAtLeast(60f), ctrlH))
			scroll.layout(Rect(bounds.x, bounds.y + toolbarH, bounds.width, (bounds.height - toolbarH).coerceAtLeast(32f)))
		}

		override fun onRender(ctx: UiContext) {
			segmented.render(ctx)
			controlsRow.render(ctx)
			ctx.renderer.drawHairline(
				bounds.x + 10f,
				bounds.y + toolbarH,
				bounds.width - 20f,
				1f,
				ColorUtil.multiplyAlpha(ctx.theme.separator, 0.72f),
			)
			scroll.render(ctx)
		}
	}
}
