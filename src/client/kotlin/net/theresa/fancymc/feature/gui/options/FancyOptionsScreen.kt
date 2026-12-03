package net.theresa.fancymc.feature.gui.options

import net.minecraft.client.Minecraft
import net.minecraft.client.Options
import net.minecraft.client.TextureFilteringMethod
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.CreditsAndAttributionScreen
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.packs.PackSelectionScreen
import net.minecraft.client.gui.screens.telemetry.TelemetryInfoScreen
import net.minecraft.client.input.CharacterEvent
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.resources.language.LanguageManager
import net.minecraft.network.chat.Component
import net.theresa.fancymc.animation.AnimatedFloat
import net.theresa.fancymc.animation.SpringFloat
import net.theresa.fancymc.components.ToastManager
import net.theresa.fancymc.config.FancyConfig
import net.theresa.fancymc.config.WindowMaterial
import net.theresa.fancymc.core.Rect
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiInput
import net.theresa.fancymc.feature.gui.shared.VanillaOptionBinder
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.layout.Column
import net.theresa.fancymc.layout.ScrollContainer
import net.theresa.fancymc.render.ColorUtil
import net.theresa.fancymc.theme.UiTokens
import net.theresa.fancymc.ui.FancyScreenBase
import net.theresa.fancymc.ui.GuiTakeoverRouter
import kotlin.math.abs

/**
 * 统一原版设置中心现代双栏毛玻璃屏幕。
 *
 * 将原版 12 个分散设置屏幕整合为一致的桌面双栏结构：
 * - 左侧 ~132px 精巧通透侧栏（[OptionsSidebar]）：10 大分区导航 + 底部「资源包」「FancyMinecraft」快捷入口；
 * - 右侧悬浮顶栏（[OptionsTopbar]）：返回按钮 + 当前分区标题 + 顶部全量跨分类实时搜索框（命中项原地可调）+ 按键页「全部重置」；
 * - 关闭/离开时自动持久化 [Options.save]，并精确触发原版全屏视频模式与 Mipmap / 各向异性 / 纹理过滤重载。
 */
class FancyOptionsScreen(
	parentScreen: Screen?,
	private val options: Options,
	initialTab: OptionsTab = OptionsTab.GENERAL,
	private val customLanguageManager: LanguageManager? = null,
) : FancyScreenBase(Component.translatable("options.title"), parentScreen) {

	private var activeTab: OptionsTab = initialTab
	private var pendingRebuild: Boolean = false
	private var searchQuery: String = ""
	private var lastSearchHitCount: Int = 0

	// 记录进入屏幕时的纹理参数，离开时仅在实际变更时触发纹理重载
	private var initialMipmaps: Int = options.mipmapLevels().get()
	private var initialAnisotropyBit: Int = options.maxAnisotropyBit().get()
	private var initialTextureFiltering: TextureFilteringMethod = options.textureFiltering().get()

	private var windowRect: Rect = Rect.EMPTY
	private var contentViewportRect: Rect = Rect.EMPTY

	private val pageSlideYSpring = SpringFloat.snappy(0f)
	private val topbarScrollAnim = AnimatedFloat(0f, 14f)

	private val tabScrolls = LinkedHashMap<OptionsTab, ScrollContainer>()
	private var globalSearchScroll: ScrollContainer? = null
	private var disposed: Boolean = false
	private var suppressNextCharTyped: Boolean = false
	private var optionsFlushed: Boolean = false

	private val sidebar = OptionsSidebar(
		onSelectTab = { tab -> switchTab(tab) },
		onOpenResourcePacks = { launchResourcePacksScreen() },
		onOpenFancyManager = { GuiTakeoverRouter.openManagerScreen(this) },
	)

	private val keyBindController = KeyBindCaptureController(options) {
		syncResetAllButtonState()
		requestRebuild()
	}

	private val topbar = OptionsTopbar(
		onBackClick = { onClose() },
		onResetAllKeysClick = {
			keyBindController.resetAll()
			toasts.push(
				VanillaOptionBinder.vanillaText("controls.keybinds.title"),
				I18n.tr("fancyminecraft.gui.options.keybinds.reset_all_done"),
				ToastManager.ToastType.SUCCESS,
				durationSeconds = 2.0f,
			)
		},
		onSearchChanged = { q ->
			if (q != searchQuery) {
				searchQuery = q
				keyBindController.cancelRecording()
				syncResetAllButtonState()
				rebuildGlobalSearch()
			}
		},
	)

	private val actionHost = object : OptionsActionHost {
		override val minecraft: Minecraft get() = this@FancyOptionsScreen.minecraft
		override val options: Options get() = this@FancyOptionsScreen.options
		override val languageManager: LanguageManager get() = customLanguageManager ?: this@FancyOptionsScreen.minecraft.languageManager
		override val keyBindController: KeyBindCaptureController get() = this@FancyOptionsScreen.keyBindController

		override fun selectTab(tab: OptionsTab) = switchTab(tab)
		override fun openResourcePacks() = launchResourcePacksScreen()
		override fun openCredits() = this@FancyOptionsScreen.minecraft.gui.setScreen(CreditsAndAttributionScreen(this@FancyOptionsScreen))
		override fun openTelemetry() = this@FancyOptionsScreen.minecraft.gui.setScreen(TelemetryInfoScreen(this@FancyOptionsScreen, this@FancyOptionsScreen.options))
		override fun openFancyManager() = GuiTakeoverRouter.openManagerScreen(this@FancyOptionsScreen)
		override fun requestRebuild() = this@FancyOptionsScreen.requestRebuild()
		override fun onLanguageApplied(code: String, displayName: String) {
			if (!this@FancyOptionsScreen.disposed) {
				this@FancyOptionsScreen.requestRebuild()
			}
		}
	}

	private fun requestRebuild() {
		pendingRebuild = true
	}

	override fun acceptMouseButton(button: Int): Boolean =
		if (keyBindController.isRecording) true
		else UiInput.isLeftButton(button) || UiInput.isRightButton(button) || UiInput.isBackButton(button)

	override fun onInitContent() {
		disposed = false
		optionsFlushed = false
		suppressNextCharTyped = false
		syncResetAllButtonState()
		onLayoutContent()
		rebuildAllNow()
	}

	override fun onLayoutContent() {
		val maxW = (width - 26f).coerceAtLeast(320f).coerceAtMost(660f)
		val maxH = (height - 22f).coerceAtLeast(220f).coerceAtMost(428f)
		windowRect = UiTokens.snapRectToPixels((width - maxW) * 0.5f, (height - maxH) * 0.5f, maxW, maxH)

		val sideW = (windowRect.width * 0.218f).coerceIn(116f, 136f)
		val sideRect = UiTokens.snapRectToPixels(windowRect.x, windowRect.y, sideW, windowRect.height)
		val topH = 34f
		sidebar.layout(sideRect, topH, activeTab)

		val rightX = sideRect.right
		val rightW = (windowRect.right - rightX).coerceAtLeast(180f)
		val topbarRect = UiTokens.snapRectToPixels(rightX, windowRect.y, rightW, topH)
		topbar.layout(topbarRect)
		contentViewportRect = Rect(rightX, windowRect.y, rightW, (windowRect.height - 2f).coerceAtLeast(48f))
		toasts.anchorBounds = Rect(rightX, topbarRect.bottom, rightW, (windowRect.height - topH).coerceAtLeast(48f))

		for (scroll in tabScrolls.values) {
			scroll.topInset(topbarRect.height)
			scroll.layout(contentViewportRect)
		}
		globalSearchScroll?.topInset(topbarRect.height)
		globalSearchScroll?.layout(contentViewportRect)
	}

	override fun onBeforeRenderContent(dt: Float, reducedMotion: Boolean) {
		if (pendingRebuild) {
			rebuildAllNow()
		}
	}

	private fun rebuildAllNow() {
		pendingRebuild = false
		topbar.refreshLocalizedLabels()
		val savedOffsets = HashMap<OptionsTab, Float>(tabScrolls.size)
		for ((tab, scroll) in tabScrolls) {
			savedOffsets[tab] = scroll.currentScrollOffset()
		}
		tabScrolls.clear()
		val currentScroll = getOrBuildTabScroll(activeTab)
		savedOffsets[activeTab]?.let { currentScroll.restoreScrollOffset(it) }
		syncResetAllButtonState()
		if (searchQuery.isNotBlank()) {
			rebuildGlobalSearch()
		}
	}

	private fun rebuildGlobalSearch() {
		val q = searchQuery.trim()
		if (q.isEmpty()) {
			globalSearchScroll = null
			lastSearchHitCount = 0
			refreshTabScrollKeepingOffset(activeTab)
			return
		}
		val col = Column(gap = 12f)
		lastSearchHitCount = OptionsGlobalSearch.buildResults(col, q, activeTab, actionHost)
		val scroll = ScrollContainer(col)
			.padding(UiTokens.PAGE_PAD_X, UiTokens.PAGE_PAD_Y)
			.topInset(topbar.bounds.height.takeIf { it > 0f } ?: 34f)
		if (!contentViewportRect.isEmpty) {
			scroll.layout(contentViewportRect)
		}
		globalSearchScroll = scroll
	}

	private fun refreshTabScrollKeepingOffset(tab: OptionsTab): ScrollContainer {
		val prevOffset = tabScrolls.remove(tab)?.currentScrollOffset() ?: 0f
		val fresh = getOrBuildTabScroll(tab)
		if (prevOffset > 0f) {
			fresh.restoreScrollOffset(prevOffset)
		}
		return fresh
	}

	private fun getOrBuildTabScroll(tab: OptionsTab): ScrollContainer =
		tabScrolls.getOrPut(tab) {
			val gap = if (tab == OptionsTab.LANGUAGE) 6f else 12f
			val col = Column(gap = gap)
			OptionsSectionBuilders.buildTab(col, tab, actionHost)
			val scroll = ScrollContainer(col)
				.padding(UiTokens.PAGE_PAD_X, UiTokens.PAGE_PAD_Y)
				.topInset(topbar.bounds.height.takeIf { it > 0f } ?: 34f)
			if (!contentViewportRect.isEmpty) {
				scroll.layout(contentViewportRect)
			}
			scroll
		}

	private fun activeScroll(): ScrollContainer =
		if (searchQuery.isNotBlank() && globalSearchScroll != null) globalSearchScroll!! else getOrBuildTabScroll(activeTab)

	private fun switchTab(target: OptionsTab) {
		keyBindController.cancelRecording()
		if (searchQuery.isNotEmpty()) {
			searchQuery = ""
			topbar.clearSearchSilently()
			globalSearchScroll = null
			lastSearchHitCount = 0
		}
		if (target == activeTab) {
			refreshTabScrollKeepingOffset(target)
			syncResetAllButtonState()
			return
		}
		val dir = if (target.ordinal > activeTab.ordinal) 1f else -1f
		activeTab = target
		overlays.dismissPopup(immediate = true)
		focusedNode = null
		sidebar.ensureTabVisible(target)
		pageSlideYSpring.snap(8f * dir)
		pageSlideYSpring.setTarget(0f)
		refreshTabScrollKeepingOffset(target)
		syncResetAllButtonState()
	}

	private fun syncResetAllButtonState() {
		topbar.syncResetAllState(
			visible = activeTab == OptionsTab.KEYBINDS && searchQuery.isBlank(),
			enabled = keyBindController.hasAnyNonDefault(),
		)
	}

	private fun launchResourcePacksScreen() {
		keyBindController.cancelRecording()
		val packScreen = PackSelectionScreen(
			minecraft.resourcePackRepository,
			{ repo ->
				options.updateResourcePacks(repo)
				minecraft.gui.setScreen(this)
			},
			minecraft.resourcePackDirectory,
			Component.translatable("resourcePack.title"),
		)
		minecraft.gui.setScreen(packScreen)
	}

	private fun flushVideoAndSaveOptions() {
		keyBindController.cancelRecording()
		runCatching { options.save() }
		runCatching { minecraft.window.changeFullscreenVideoMode() }

		val curMipmaps = options.mipmapLevels().get()
		val curAniso = options.maxAnisotropyBit().get()
		val curFiltering = options.textureFiltering().get()
		if (curMipmaps != initialMipmaps || curAniso != initialAnisotropyBit || curFiltering != initialTextureFiltering) {
			initialMipmaps = curMipmaps
			initialAnisotropyBit = curAniso
			initialTextureFiltering = curFiltering
			runCatching {
				minecraft.updateMaxMipLevel(curMipmaps)
				minecraft.delayTextureReload()
			}
		}
	}

	override fun onBeforeClose() {
		flushVideoAndSaveOptionsOnce()
	}

	override fun removed() {
		disposed = true
		flushVideoAndSaveOptionsOnce()
		super.removed()
	}

	private fun flushVideoAndSaveOptionsOnce() {
		if (optionsFlushed) return
		optionsFlushed = true
		flushVideoAndSaveOptions()
	}

	override fun onRenderContent(
		gui: GuiGraphicsExtractor,
		ctx: UiContext,
		openProgress: Float,
		alphaMul: Float,
		modalDepth: Float,
		partialTick: Float,
	) {
		val r = ctx.renderer
		val t = ctx.theme
		val dt = ctx.deltaSeconds
		val reduced = ctx.reducedMotion

		if (ColorUtil.alpha(t.backdrop) > 0) {
			r.drawRect(0f, 0f, width.toFloat(), height.toFloat(), ColorUtil.multiplyAlpha(t.backdrop, alphaMul))
		}

		val scale = (0.95f + 0.05f * openProgress) * (1f - modalDepth * 0.016f)
		val applyScale = abs(scale - 1f) > 0.001f
		r.pushPose()
		if (applyScale) {
			r.translate(windowRect.centerX, windowRect.centerY)
			r.scale(scale, scale)
			r.translate(-windowRect.centerX, -windowRect.centerY)
		}

		val wRad = t.windowRadius
		val isFrosted = FancyConfig.windowMaterial != WindowMaterial.SOLID && FancyConfig.blurEnabled && FancyConfig.blurStrength > 0
		val mainMat = if (FancyConfig.windowMaterial == WindowMaterial.MICA) 1 else 0
		val sideMat = if (FancyConfig.windowMaterial == WindowMaterial.MICA) 1 else 2

		r.drawElevationShadow(windowRect.x, windowRect.y, windowRect.width, windowRect.height, wRad, UiTokens.ELEVATION_WINDOW, ColorUtil.multiplyAlpha(t.shadow, alphaMul))
		if (isFrosted) {
			r.drawFrostedRect(windowRect.x, windowRect.y, windowRect.width, windowRect.height, wRad, t.windowBg, alphaMul, mainMat)
		} else {
			r.drawSquircleRect(windowRect.x, windowRect.y, windowRect.width, windowRect.height, wRad, ColorUtil.multiplyAlpha(t.windowBg, alphaMul))
		}

		sidebar.render(ctx, activeTab, searchQuery.isNotBlank(), alphaMul, isFrosted, sideMat)

		val scroll = activeScroll()
		val slideY = pageSlideYSpring.update(dt, reduced)
		val hasSlide = abs(slideY) > 0.05f
		if (hasSlide) {
			r.pushScissor(contentViewportRect)
			r.pushPose()
			r.translate(0f, slideY)
		}
		scroll.render(ctx)
		if (hasSlide) {
			r.popPose()
			r.popScissor()
		}

		topbarScrollAnim.setTarget((scroll.visualScrollOffset / 16f).coerceIn(0f, 1f))
		topbar.render(ctx, activeTab, searchQuery.isNotBlank(), lastSearchHitCount, alphaMul, topbarScrollAnim.update(dt, reduced).coerceIn(0f, 1f))

		r.drawSquircleBorder(
			windowRect.x,
			windowRect.y,
			windowRect.width,
			windowRect.height,
			wRad,
			UiTokens.BORDER_HAIRLINE,
			ColorUtil.multiplyAlpha(t.borderStrong, alphaMul * 0.72f),
		)
		r.popPose()
	}

	override fun onContentMouseClicked(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		if (keyBindController.handleRecordedMouseButton(button)) return true
		if (UiInput.isBackButton(button)) {
			onClose()
			return true
		}
		if (topbar.mouseClicked(ctx, mouseX, mouseY, button)) return true
		if (sidebar.mouseClicked(mouseX, mouseY, button)) return true
		return activeScroll().mouseClicked(ctx, mouseX, mouseY, button)
	}

	override fun onContentMouseReleased(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		var handled = false
		handled = topbar.mouseReleased(ctx, mouseX, mouseY, button) || handled
		handled = activeScroll().mouseReleased(ctx, mouseX, mouseY, button) || handled
		return handled
	}

	override fun onContentMouseDragged(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int, dx: Double, dy: Double): Boolean =
		activeScroll().mouseDragged(ctx, mouseX, mouseY, button, dx, dy)

	override fun onContentMouseScrolled(ctx: UiContext, mouseX: Double, mouseY: Double, hAmount: Double, vAmount: Double): Boolean {
		if (sidebar.mouseScrolled(mouseX, mouseY, vAmount)) return true
		return contentViewportRect.contains(mouseX, mouseY) &&
			activeScroll().mouseScrolled(ctx, mouseX, mouseY, hAmount, vAmount)
	}

	override fun onContentKeyPressed(ctx: UiContext, event: KeyEvent): Boolean {
		suppressNextCharTyped = false
		if (keyBindController.handleRecordedKey(event)) {
			// 吞掉 GLFW 同帧紧随发送的 charTyped，防止录制字符穿透写入顶部搜索框
			suppressNextCharTyped = true
			return true
		}
		if (topbar.keyPressed(ctx, event)) return true
		return activeScroll().keyPressed(ctx, event)
	}

	override fun onContentCharTyped(ctx: UiContext, event: CharacterEvent): Boolean {
		if (suppressNextCharTyped) {
			suppressNextCharTyped = false
			return true
		}
		if (keyBindController.isRecording) return true
		if (topbar.charTyped(ctx, event)) return true
		return activeScroll().charTyped(ctx, event)
	}
}
