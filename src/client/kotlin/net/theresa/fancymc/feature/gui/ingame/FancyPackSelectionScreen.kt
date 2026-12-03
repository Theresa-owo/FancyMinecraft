package net.theresa.fancymc.feature.gui.ingame

import com.mojang.blaze3d.Blaze3D
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.NoticeWithLinkScreen
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.packs.PackSelectionModel
import net.minecraft.network.chat.CommonComponents
import net.minecraft.network.chat.Component
import net.minecraft.server.packs.repository.PackRepository
import net.theresa.fancymc.components.FancyAlertDialog
import net.theresa.fancymc.components.FancyButton
import net.theresa.fancymc.components.ToastManager
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiNode
import net.theresa.fancymc.dsl.TextNode
import net.theresa.fancymc.feature.gui.shared.FancyWindowScreen
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.layout.Column
import net.theresa.fancymc.layout.Row
import net.theresa.fancymc.layout.ScrollContainer
import net.theresa.fancymc.mixin.accessor.PackSelectionScreenAccessor
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.render.UiIcon
import java.nio.file.Path
import java.util.Locale
import java.util.function.Consumer

/**
 * 双栏毛玻璃资源包 / 数据包管理界面。
 *
 * - 重建绑定到本屏幕刷新回调与独立图标加载器的 [PackSelectionModel]，彻底规避原版未初始化界面引用 NPE；
 * - 左栏「可用」+ 右栏「已选」双独立 [ScrollContainer]，共享顶栏实时搜索；
 * - 支持拖入 `.zip`/目录直接校验拷贝至 `packDir` 并即时刷新，且 `removed()` 自动释放目录监听器与动态纹理。
 */
class FancyPackSelectionScreen(
	title: Component,
	private val repository: PackRepository,
	private val output: Consumer<PackRepository>,
	private val packDir: Path,
	private val fallbackParent: Screen?,
) : FancyWindowScreen(title, null) {

	override val maxWindowWidth: Float = 636f
	override val maxWindowHeight: Float = 408f
	override val showSearchField: Boolean = true
	override val searchPlaceholder: String
		get() = Component.translatable("gui.packSelection.search").string

	override fun useExitAnimation(): Boolean = false

	private val iconLoader = PackIconLoader()
	private var watcher: PackDirectoryWatcher? = null
	private var ticksToReload: Int = 0
	private var model: PackSelectionModel? = null
	private var currentGui: GuiGraphicsExtractor? = null
	private var committed: Boolean = false

	private var availableScroll: ScrollContainer? = null
	private var selectedScroll: ScrollContainer? = null
	private var savedAvailableScrollOffset: Float = 0f
	private var savedSelectedScrollOffset: Float = 0f

	private fun ensureModel(): PackSelectionModel {
		model?.let { return it }
		val created = PackSelectionModel(
			{ _ -> requestRebuild() },
			{ pack -> iconLoader.getOrLoad(minecraft.textureManager, pack) },
			repository,
			output,
		)
		model = created
		return created
	}

	override fun headerSubtitle(): String =
		Component.translatable("pack.dropInfo").string

	override fun onInitContent() {
		committed = false
		if (watcher == null) {
			watcher = PackDirectoryWatcher.create(packDir)
		}
		ensureModel().findNewPacks()
		super.onInitContent()
	}

	override fun tick() {
		super.tick()
		val w = watcher
		if (w != null && runCatching { w.pollChanged() }.getOrDefault(false)) {
			ticksToReload = 20
		}
		if (ticksToReload > 0) {
			ticksToReload--
			if (ticksToReload == 0) {
				reloadPacks(showToast = false)
			}
		}
	}

	private fun reloadPacks(showToast: Boolean) {
		ticksToReload = 0
		iconLoader.releaseAll(minecraft.textureManager)
		ensureModel().findNewPacks()
		requestRebuild()
		if (showToast) {
			toasts.push(
				title.string,
				I18n.tr("fancyminecraft.gui.ingame.packs.reloaded"),
				ToastManager.ToastType.INFO,
			)
		}
	}

	private fun matchesQuery(entry: PackSelectionModel.Entry, queryLower: String): Boolean {
		if (queryLower.isEmpty()) return true
		return entry.id.lowercase(Locale.ROOT).contains(queryLower) ||
			entry.title.string.lowercase(Locale.ROOT).contains(queryLower) ||
			entry.description.string.lowercase(Locale.ROOT).contains(queryLower)
	}

	private fun selectWithCompatibilityCheck(entry: PackSelectionModel.Entry) {
		if (!entry.canSelect()) return
		if (entry.compatibility.isCompatible()) {
			entry.select()
			return
		}
		FancyAlertDialog(
			title = Component.translatable("pack.incompatible.confirm.title").string,
			message = entry.compatibility.confirmation.string,
			confirmText = CommonComponents.GUI_YES.string,
			cancelText = CommonComponents.GUI_NO.string,
			onConfirm = { entry.select() },
		).show(createInteractionContext(), owner = "pack_incompat_${entry.id}")
	}

	override fun createCustomContentNode(): UiNode {
		availableScroll?.let { savedAvailableScrollOffset = it.currentScrollOffset() }
		selectedScroll?.let { savedSelectedScrollOffset = it.currentScrollOffset() }

		val m = ensureModel()
		val queryLower = searchQuery.trim().lowercase(Locale.ROOT)
		val availableEntries = m.unselected.filter { matchesQuery(it, queryLower) }.toList()
		val selectedEntries = m.selected.filter { matchesQuery(it, queryLower) }.toList()

		val leftCol = Column(gap = 5f)
		if (availableEntries.isEmpty()) {
			leftCol.addChild(TextNode(I18n.tr("fancyminecraft.gui.ingame.packs.empty_available"), TextStyle.CAPTION, muted = true))
		} else {
			for (entry in availableEntries) {
				leftCol.addChild(
					PackEntryRow(
						entry = entry,
						isSelectedSide = false,
						guiProvider = { currentGui },
						onTransfer = { selectWithCompatibilityCheck(entry) },
					),
				)
			}
		}

		val rightCol = Column(gap = 5f)
		if (selectedEntries.isEmpty()) {
			rightCol.addChild(TextNode(I18n.tr("fancyminecraft.gui.ingame.packs.empty_selected"), TextStyle.CAPTION, muted = true))
		} else {
			for (entry in selectedEntries) {
				rightCol.addChild(
					PackEntryRow(
						entry = entry,
						isSelectedSide = true,
						guiProvider = { currentGui },
						onTransfer = { if (entry.canUnselect()) entry.unselect() },
						onMoveUp = { if (entry.canMoveUp()) entry.moveUp() },
						onMoveDown = { if (entry.canMoveDown()) entry.moveDown() },
					),
				)
			}
		}

		val leftScroll = ScrollContainer(leftCol).padding(8f, 6f)
		val rightScroll = ScrollContainer(rightCol).padding(8f, 6f)
		availableScroll = leftScroll
		selectedScroll = rightScroll

		return Row(gap = 10f, padX = 12f, padY = 8f, align = Row.Alignment.STRETCH).apply {
			addWeighted(PackColumnPane(Component.translatable("pack.available.title").string, availableEntries.size, leftScroll), 1f)
			addWeighted(PackColumnPane(Component.translatable("pack.selected.title").string, selectedEntries.size, rightScroll), 1f)
		}
	}

	override fun onLayoutContent() {
		super.onLayoutContent()
		availableScroll?.restoreScrollOffset(savedAvailableScrollOffset)
		selectedScroll?.restoreScrollOffset(savedSelectedScrollOffset)
	}

	override fun buildFooter(left: MutableList<UiNode>, right: MutableList<UiNode>) {
		left += FancyButton(
			text = Component.translatable("pack.openFolder").string,
			variant = FancyButton.Variant.PLAIN,
			leadingIcon = UiIcon.FOLDER,
		) {
			Blaze3D.openPath(packDir)
		}.apply {
			tooltip = Component.translatable("pack.folderInfo").string
		}

		left += FancyButton(
			text = I18n.tr("fancyminecraft.gui.ingame.packs.refresh"),
			variant = FancyButton.Variant.PLAIN,
			leadingIcon = UiIcon.REFRESH,
		) {
			reloadPacks(showToast = true)
		}

		val hasSelected = ensureModel().selected.findAny().isPresent
		right += FancyButton(
			text = CommonComponents.GUI_DONE.string,
			variant = FancyButton.Variant.FILLED,
		) {
			onClose()
		}.apply {
			enabled = hasSelected
		}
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

	override fun onFilesDrop(paths: List<Path>) {
		if (paths.isEmpty()) return
		val names = paths.mapNotNull { it.fileName?.toString() }.joinToString(", ")
		FancyAlertDialog(
			title = Component.translatable("pack.dropConfirm").string,
			message = names,
			confirmText = CommonComponents.GUI_YES.string,
			cancelText = CommonComponents.GUI_NO.string,
			onConfirm = { handleConfirmedDrop(paths) },
		).show(createInteractionContext(), owner = "pack_drop_confirm")
	}

	private fun handleConfirmedDrop(paths: List<Path>) {
		val result = PackDropValidator(minecraft.directoryValidator()).validate(paths)
		if (result.symlinkIssues.isNotEmpty()) {
			minecraft.gui.setScreen(NoticeWithLinkScreen.createPackSymlinkWarningScreen { minecraft.gui.setScreen(this) })
			return
		}
		if (result.validPacks.isNotEmpty()) {
			PackSelectionScreenAccessor.`fancymc$invokeCopyPacks`(minecraft, result.validPacks, packDir)
			reloadPacks(showToast = false)
			toasts.push(
				title.string,
				I18n.tr("fancyminecraft.gui.ingame.packs.drop_imported", result.validPacks.size),
				ToastManager.ToastType.SUCCESS,
			)
		}
		if (result.rejectedPaths.isNotEmpty()) {
			val badNames = result.rejectedPaths.mapNotNull { it.fileName?.toString() }.joinToString(", ")
			toasts.push(
				Component.translatable("pack.dropRejected.title").string,
				Component.translatable("pack.dropRejected.message", badNames).string,
				ToastManager.ToastType.WARNING,
			)
		}
	}

	override fun onClose() {
		if (committed) return
		committed = true
		closeResources()
		ensureModel().commit()
		if (minecraft.gui.screen() === this) {
			minecraft.gui.setScreen(fallbackParent)
		}
	}

	override fun removed() {
		closeResources()
		super.removed()
	}

	private fun closeResources() {
		watcher?.close()
		watcher = null
		runCatching { iconLoader.releaseAll(minecraft.textureManager) }
	}
}
