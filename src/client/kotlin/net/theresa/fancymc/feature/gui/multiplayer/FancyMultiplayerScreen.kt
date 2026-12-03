package net.theresa.fancymc.feature.gui.multiplayer

import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.multiplayer.ServerData
import net.minecraft.client.server.LanServer
import net.minecraft.network.chat.Component
import net.theresa.fancymc.components.FancyButton
import net.theresa.fancymc.components.FancyPopoverMenu
import net.theresa.fancymc.components.FancyTextField
import net.theresa.fancymc.core.Rect
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiNode
import net.theresa.fancymc.dsl.UiBuilder
import net.theresa.fancymc.feature.gui.shared.FancySelectableRow
import net.theresa.fancymc.feature.gui.shared.FancyWindowScreen
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.render.UiIcon
import net.theresa.fancymc.theme.ThemeManager

/**
 * 接管原版 `JoinMultiplayerScreen` 的现代化毛玻璃多人联机窗口。
 *
 * 完整协同 [MultiplayerSessionController] 驱动原版服务器列表、异步 Ping 探测与局域网发现：
 * - 顶栏实时搜索按名称、地址与 MOTD 过滤；
 * - 列表项呈现服务器名、单行 MOTD、地址及 3 格色阶延迟徽章与在线人数；
 * - 局域网世界独立分组展示；
 * - 支持双击加入、右键 [FancyPopoverMenu]（加入 / 编辑 / 上移 / 下移 / 删除）与键盘快捷操作；
 * - 在 [removed] 中经由控制器释放全部 pinger 连接并中断局域网探测线程，杜绝资源泄漏。
 */
class FancyMultiplayerScreen(
	lastScreen: Screen?,
) : FancyWindowScreen(Component.translatable("multiplayer.title"), lastScreen) {

	private sealed interface Selection {
		data class Saved(val index: Int) : Selection
		data class Lan(val address: String) : Selection
	}

	private data class SavedRowBinding(
		val index: Int,
		val server: ServerData,
		val row: FancySelectableRow,
	)

	private data class LanRowBinding(
		val lan: LanServer,
		val row: FancySelectableRow,
	)

	override val maxWindowWidth: Float = 620f
	override val maxWindowHeight: Float = 412f
	override val showSearchField: Boolean = true
	override val searchPlaceholder: String
		get() = I18n.tr("fancyminecraft.gui.multiplayer.search_placeholder")

	private var controllerOrNull: MultiplayerSessionController? = null
	private val controller: MultiplayerSessionController
		get() = controllerOrNull ?: MultiplayerSessionController(
			minecraft = minecraft,
			onPingUpdated = { syncVisibleSavedRows() },
			onLanUpdated = { requestRebuild() },
		).also { controllerOrNull = it }

	private var selection: Selection? = null
	private var lastCompactLeft: Boolean = false
	private val savedRowBindings = ArrayList<SavedRowBinding>()
	private val lanRowBindings = ArrayList<LanRowBinding>()

	private var editButton: FancyButton? = null
	private var deleteButton: FancyButton? = null
	private var joinButton: FancyButton? = null

	override fun headerTitle(): String = Component.translatable("multiplayer.title").string

	override fun headerSubtitle(): String = I18n.tr(
		"fancyminecraft.gui.multiplayer.subtitle_summary",
		controller.savedCount,
		controller.lanServers.size,
	)

	override fun onInitContent() {
		lastCompactLeft = width < 490
		controller.ensureLoadedAndStartLan()
		super.onInitContent()
		controller.scheduleInitialPings()
	}

	override fun onLayoutContent() {
		super.onLayoutContent()
		val compactNow = width < 490
		if (compactNow != lastCompactLeft) {
			lastCompactLeft = compactNow
			requestRebuild()
		}
	}

	override fun tick() {
		super.tick()
		controllerOrNull?.tick()
	}

	override fun removed() {
		controllerOrNull?.dispose()
		super.removed()
	}

	override fun buildBody(root: UiBuilder) {
		savedRowBindings.clear()
		lanRowBindings.clear()

		val hideAddr = minecraft.options.hideServerAddress
		val savedCount = controller.savedCount
		val filteredSaved = ServerListHelper.filterServers(
			controller.buildSavedFilterItems(hideAddr),
			searchQuery,
		)
		val filteredLan = ServerListHelper.filterServers(
			controller.buildLanFilterItems(hideAddr),
			searchQuery,
		)
		val hasQuery = searchQuery.isNotBlank()

		// 1. 已保存服务器分组
		if (!hasQuery || filteredSaved.isNotEmpty()) {
			root.add(
				ServerSectionHeaderNode(
					title = I18n.tr("fancyminecraft.gui.multiplayer.section_saved"),
					trailingText = if (hasQuery) "${filteredSaved.size} / $savedCount" else "$savedCount",
				),
			)
			if (filteredSaved.isEmpty()) {
				root.section {
					text(I18n.tr("fancyminecraft.gui.multiplayer.empty_title"), TextStyle.BODY_MEDIUM)
					text(I18n.tr("fancyminecraft.gui.multiplayer.empty_hint"), TextStyle.CAPTION, muted = true)
				}
			} else {
				for (item in filteredSaved) {
					val server = controller.savedServerAt(item.index) ?: continue
					val sel = Selection.Saved(item.index)
					val row = ServerRowRenderer.createSavedServerRow(
						server = server,
						selected = selection == sel,
						hideAddress = hideAddr,
						onSelect = { applySelection(sel) },
						onDoubleClick = { controller.connect(this, server) },
						onRightClick = { ctx, mx, my -> showSavedServerMenu(ctx, mx, my, item.index, server) },
					)
					savedRowBindings.add(SavedRowBinding(item.index, server, row))
					root.add(row)
				}
			}
		}

		// 2. 局域网世界独立分组
		if (!hasQuery || filteredLan.isNotEmpty()) {
			root.spacer(height = 4f)
			root.add(
				ServerSectionHeaderNode(
					title = Component.translatable("lanServer.title").string,
					trailingText = Component.translatable("lanServer.scanning").string,
					showPulseDot = true,
				),
			)
			if (filteredLan.isEmpty()) {
				root.section {
					text(Component.translatable("lanServer.scanning").string, TextStyle.CAPTION, muted = true)
				}
			} else {
				val theme = ThemeManager.current
				val lanList = controller.lanServers
				for (item in filteredLan) {
					val lan = lanList.getOrNull(item.index) ?: continue
					val sel = Selection.Lan(lan.address)
					val row = ServerRowRenderer.createLanServerRow(
						lan = lan,
						selected = selection == sel,
						hideAddress = hideAddr,
						theme = theme,
						onSelect = { applySelection(sel) },
						onDoubleClick = { controller.connectLan(this, lan) },
						onRightClick = { ctx, mx, my -> showLanServerMenu(ctx, mx, my, lan) },
					)
					lanRowBindings.add(LanRowBinding(lan, row))
					root.add(row)
				}
			}
		}

		// 3. 搜索无结果提示
		if (hasQuery && filteredSaved.isEmpty() && filteredLan.isEmpty()) {
			root.section {
				text(
					I18n.tr("fancyminecraft.gui.multiplayer.empty_search", searchQuery.trim()),
					TextStyle.BODY,
					muted = true,
				)
			}
		}
	}

	override fun buildFooter(left: MutableList<UiNode>, right: MutableList<UiNode>) {
		val compactLeft = width < 490
		val editLabel = Component.translatable("selectServer.edit").string
		val deleteLabel = Component.translatable("selectServer.delete").string
		val refreshLabel = Component.translatable("selectServer.refresh").string

		val edit = FancyButton(
			text = if (compactLeft) "" else editLabel,
			variant = FancyButton.Variant.PLAIN,
			leadingIcon = UiIcon.EDIT,
		) {
			selectedSavedServer()?.let { controller.openEditServer(this, it) }
		}.apply { tooltip = editLabel }

		val delete = FancyButton(
			text = if (compactLeft) "" else deleteLabel,
			variant = FancyButton.Variant.DESTRUCTIVE,
			leadingIcon = UiIcon.TRASH,
		) {
			selectedSavedServer()?.let { openDeleteDialog(it) }
		}.apply { tooltip = deleteLabel }

		val refresh = FancyButton(
			text = if (compactLeft) "" else refreshLabel,
			variant = FancyButton.Variant.PLAIN,
			leadingIcon = UiIcon.REFRESH,
		) {
			refreshServerList()
		}.apply { tooltip = refreshLabel }

		val direct = FancyButton(
			text = Component.translatable("selectServer.direct").string,
			variant = FancyButton.Variant.PLAIN,
			leadingIcon = UiIcon.SIGNAL,
		) {
			controller.openDirectJoin(this)
		}

		val add = FancyButton(
			text = Component.translatable("selectServer.add").string,
			variant = FancyButton.Variant.TINTED,
			leadingIcon = UiIcon.PLUS,
		) {
			controller.openAddServer(this) { newIdx -> selection = Selection.Saved(newIdx) }
		}

		val join = FancyButton(
			text = Component.translatable("selectServer.select").string,
			variant = FancyButton.Variant.FILLED,
			leadingIcon = UiIcon.PLAY,
		) {
			joinSelectedServer()
		}

		editButton = edit
		deleteButton = delete
		joinButton = join

		left.add(edit)
		left.add(delete)
		left.add(refresh)
		right.add(direct)
		right.add(add)
		right.add(join)

		updateFooterButtonStates()
	}

	override fun onContentKeyPressed(ctx: UiContext, event: KeyEvent): Boolean {
		if (super.onContentKeyPressed(ctx, event)) return true
		if (event.key() == InputConstants.KEY_F5 || event.keycode() == InputConstants.KEYCODE_F5) {
			refreshServerList()
			return true
		}
		if (focusedNode is FancyTextField) return false

		if (event.hasShiftDown() && searchQuery.isBlank()) {
			val savedSel = selection as? Selection.Saved
			if (savedSel != null) {
				if (event.isUp || event.key() == InputConstants.KEY_UP) {
					moveSavedServer(savedSel.index, -1)
					return true
				}
				if (event.isDown || event.key() == InputConstants.KEY_DOWN) {
					moveSavedServer(savedSel.index, 1)
					return true
				}
			}
		}

		if (event.isUp || event.key() == InputConstants.KEY_UP) {
			stepVisibleSelection(-1)
			return true
		}
		if (event.isDown || event.key() == InputConstants.KEY_DOWN) {
			stepVisibleSelection(1)
			return true
		}
		if (event.isConfirmation && selection != null) {
			joinSelectedServer()
			return true
		}
		if (event.key() == InputConstants.KEY_DELETE || event.keycode() == InputConstants.KEYCODE_DELETE) {
			selectedSavedServer()?.let {
				openDeleteDialog(it)
				return true
			}
		}
		return false
	}

	private fun applySelection(next: Selection?) {
		selection = next
		for (binding in savedRowBindings) {
			binding.row.selected = next == Selection.Saved(binding.index)
		}
		for (binding in lanRowBindings) {
			binding.row.selected = next == Selection.Lan(binding.lan.address)
		}
		updateFooterButtonStates()
	}

	private fun stepVisibleSelection(delta: Int) {
		val visible = buildList<Selection> {
			for (b in savedRowBindings) add(Selection.Saved(b.index))
			for (b in lanRowBindings) add(Selection.Lan(b.lan.address))
		}
		if (visible.isEmpty()) return
		val current = visible.indexOf(selection)
		val target = if (current < 0) {
			if (delta > 0) 0 else visible.lastIndex
		} else {
			(current + delta).coerceIn(0, visible.lastIndex)
		}
		applySelection(visible[target])
	}

	private fun updateFooterButtonStates() {
		val savedSelected = selectedSavedServer() != null
		val lanSelected = selectedLanServer() != null
		editButton?.enabled = savedSelected
		deleteButton?.enabled = savedSelected
		joinButton?.enabled = savedSelected || lanSelected
	}

	private fun selectedSavedServer(): ServerData? {
		val savedSel = selection as? Selection.Saved ?: return null
		// 仅允许操作当前搜索结果中可见的条目，杜绝过滤隐藏后的幽灵误删
		return savedRowBindings.firstOrNull { it.index == savedSel.index }?.server
	}

	private fun selectedLanServer(): LanServer? {
		val lanSel = selection as? Selection.Lan ?: return null
		return lanRowBindings.firstOrNull { it.lan.address == lanSel.address }?.lan
	}

	private fun showSavedServerMenu(ctx: UiContext, mouseX: Double, mouseY: Double, index: Int, server: ServerData) {
		val total = controller.savedCount
		val allowReorder = searchQuery.isBlank()
		FancyPopoverMenu(
			entries = listOf(
				FancyPopoverMenu.MenuItem(
					label = Component.translatable("selectServer.select").string,
					icon = UiIcon.PLAY,
					onClick = { controller.connect(this, server) },
				),
				FancyPopoverMenu.MenuItem(
					label = Component.translatable("selectServer.edit").string,
					icon = UiIcon.EDIT,
					onClick = { controller.openEditServer(this, server) },
				),
				FancyPopoverMenu.Separator,
				FancyPopoverMenu.MenuItem(
					label = I18n.tr("fancyminecraft.gui.multiplayer.move_up"),
					icon = UiIcon.CHEVRON_UP_DOWN,
					enabled = allowReorder && ServerListHelper.canMoveUp(index, total),
					onClick = { moveSavedServer(index, -1) },
				),
				FancyPopoverMenu.MenuItem(
					label = I18n.tr("fancyminecraft.gui.multiplayer.move_down"),
					icon = UiIcon.CHEVRON_UP_DOWN,
					enabled = allowReorder && ServerListHelper.canMoveDown(index, total),
					onClick = { moveSavedServer(index, 1) },
				),
				FancyPopoverMenu.Separator,
				FancyPopoverMenu.MenuItem(
					label = Component.translatable("selectServer.delete").string,
					icon = UiIcon.TRASH,
					destructive = true,
					onClick = { openDeleteDialog(server) },
				),
			),
			anchor = Rect(mouseX.toFloat(), mouseY.toFloat(), 1f, 1f),
			placement = FancyPopoverMenu.Placement.BELOW_LEFT,
		).show(ctx, owner = server)
	}

	private fun showLanServerMenu(ctx: UiContext, mouseX: Double, mouseY: Double, lan: LanServer) {
		FancyPopoverMenu(
			entries = listOf(
				FancyPopoverMenu.MenuItem(
					label = Component.translatable("selectServer.select").string,
					icon = UiIcon.PLAY,
					onClick = { controller.connectLan(this, lan) },
				),
			),
			anchor = Rect(mouseX.toFloat(), mouseY.toFloat(), 1f, 1f),
			placement = FancyPopoverMenu.Placement.BELOW_LEFT,
		).show(ctx, owner = lan)
	}

	private fun moveSavedServer(index: Int, delta: Int) {
		val target = controller.moveSavedServer(index, delta) ?: return
		selection = Selection.Saved(target)
		requestRebuild()
	}

	private fun openDeleteDialog(server: ServerData) {
		controller.openDeleteConfirm(this, server) { nextIdx ->
			selection = if (nextIdx >= 0) Selection.Saved(nextIdx) else null
		}
	}

	private fun refreshServerList() {
		controller.resetAndReload()
		val savedSel = selection as? Selection.Saved
		if (savedSel != null && savedSel.index !in 0 until controller.savedCount) {
			selection = null
		} else if (selection is Selection.Lan) {
			selection = null
		}
		rebuildAllNow()
		controller.scheduleInitialPings()
	}

	private fun joinSelectedServer() {
		selectedSavedServer()?.let {
			controller.connect(this, it)
			return
		}
		selectedLanServer()?.let {
			controller.connectLan(this, it)
		}
	}

	private fun syncVisibleSavedRows() {
		val hideAddr = minecraft.options.hideServerAddress
		for (binding in savedRowBindings) {
			ServerRowRenderer.syncSavedServerRow(binding.row, binding.server, hideAddr)
		}
	}
}
