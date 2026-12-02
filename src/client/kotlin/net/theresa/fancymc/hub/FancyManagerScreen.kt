package net.theresa.fancymc.hub

import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.CharacterEvent
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.Component
import net.theresa.fancymc.animation.AnimatedFloat
import net.theresa.fancymc.animation.SpringFloat
import net.theresa.fancymc.components.ToastManager
import net.theresa.fancymc.config.FancyConfig
import net.theresa.fancymc.config.WindowMaterial
import net.theresa.fancymc.core.OverlayManager
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiInput
import net.theresa.fancymc.core.UiNode
import net.theresa.fancymc.dsl.UiBuilder
import net.theresa.fancymc.feature.FeatureHost
import net.theresa.fancymc.feature.FeatureRegistry
import net.theresa.fancymc.hub.personalization.PersonalizationRegistry
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.layout.Column
import net.theresa.fancymc.layout.ScrollContainer
import net.theresa.fancymc.render.BackdropBlurManager
import net.theresa.fancymc.render.Blaze3DUiRenderer
import net.theresa.fancymc.render.ColorUtil
import net.theresa.fancymc.render.ScreenBlurProvider
import net.theresa.fancymc.theme.ThemeManager
import net.theresa.fancymc.theme.UiTokens
import kotlin.math.abs

/**
 * FancyMinecraft 解耦式多级功能管理系统主页面。
 *
 * 仅承担顶层窗口容器壳、导航栈动效、模糊源生命周期与事件分发职责，完全不硬编码任何具体游戏功能：
 * - 左侧栏收敛为一级领域导航（[HubSidebar]）；
 * - 顶栏支持返回按钮与可点击多级面包屑（[HubTopbar]）；
 * - 主内容区依托不可变 [HubNavStack] 支持无限深度 `FeaturePage` 钻取、水平 Push/Pop 过渡与鼠标侧键/键盘返回。
 */
class FancyManagerScreen @JvmOverloads constructor(
	private val parentScreen: Screen? = null,
	initialRoute: HubRoute = HubRoute.Overview,
) : Screen(Component.literal(I18n.tr("fancyminecraft.app.title"))), ScreenBlurProvider {

	private val overlays = OverlayManager()
	private val toasts = ToastManager.global
	private var focusedNode: UiNode? = null

	private var navStack: HubNavStack = HubNavStack.initial(initialRoute)
	private var layout: HubLayout = HubLayout.EMPTY
	private var blurActive: Boolean = false
	private var latestBlurTarget: Int = 68
	private var closing: Boolean = false
	private var pagesDirty: Boolean = false
	private var lastFrameNanos: Long = System.nanoTime()

	private val openSpring = SpringFloat.snappy(0.05f).apply { setTarget(1f) }
	private val pageSlideXSpring = SpringFloat.snappy(0f)
	private val pageSlideYSpring = SpringFloat.snappy(0f)
	private val pageFadeSpring = SpringFloat.snappy(1f)
	private val modalDepthSpring = SpringFloat.smooth(0f)
	private val topbarScrollAnim = AnimatedFloat(0f, 14f)

	private val pageScrolls = LinkedHashMap<HubRoute, ScrollContainer>()
	private var globalSearchScroll: ScrollContainer? = null
	private var lastGlobalSearchQuery: String = ""

	private val currentRoute: HubRoute get() = navStack.current

	private val featureHost = object : FeatureHost {
		override fun interactionContext(): UiContext = createInteractionContext()

		override fun notify(title: String, message: String, type: ToastManager.ToastType) {
			toasts.push(title, message, type)
		}

		override fun requestRebuild() {
			pagesDirty = true
		}

		override fun saveConfig() {
			FancyConfig.syncFromRuntimeAndSave()
		}

		override fun navigateToFeature(featureId: String) {
			if (FeatureRegistry.findById(featureId) == null) return
			val fromGlobalSearch = globalSearchScroll != null
			if (fromGlobalSearch) clearSearchBox()
			applyNavTransition(
				next = navStack.navigateToFeature(featureId, useCategoryRoot = fromGlobalSearch),
				transition = NavTransition.PUSH,
			)
		}

		override fun navigateToFeaturePage(featureId: String, pagePath: List<String>) {
			if (FeatureRegistry.findById(featureId) == null) return
			val fromGlobalSearch = globalSearchScroll != null
			if (fromGlobalSearch) clearSearchBox()
			applyNavTransition(
				next = navStack.navigateToFeature(featureId, pagePath, useCategoryRoot = true),
				transition = NavTransition.PUSH,
			)
		}

		override fun pushSubPage(pageId: String) {
			val cur = currentRoute as? HubRoute.FeatureDetail ?: return
			val feature = FeatureRegistry.findById(cur.featureId) ?: return
			val nextPath = cur.pagePath + pageId
			if (feature.resolveSubPage(nextPath) == null) return
			applyNavTransition(
				next = navStack.push(HubRoute.FeatureDetail(cur.featureId, nextPath)),
				transition = NavTransition.PUSH,
			)
		}

		override fun popPage() {
			if (!navStack.canPop) return
			applyNavTransition(navStack.pop(), NavTransition.POP)
		}

		override fun popToRoot() {
			if (!navStack.canPop) return
			applyNavTransition(navStack.popToRoot(), NavTransition.POP)
		}

		override fun navigateToPersonalization() {
			if (globalSearchScroll != null) clearSearchBox()
			selectSidebarRoot(HubRoute.Personalization)
		}
	}

	private enum class NavTransition {
		ROOT_DOWN,
		ROOT_UP,
		PUSH,
		POP,
	}

	private val sidebar = HubSidebar(
		onSearchChanged = { q -> applySearch(q) },
		onSelectRoot = { rootRoute -> selectSidebarRoot(rootRoute) },
	)

	private val topbar = HubTopbar(
		onThemeClick = { anchor -> PersonalizationRegistry.showThemePopover(featureHost, anchor) },
		onCloseClick = { onClose() },
		onBackClick = { featureHost.popPage() },
		onBreadcrumbClick = { idx -> popToBreadcrumb(idx) },
	)

	override fun isBlurOverrideActive(): Boolean = blurActive && FancyConfig.blurEnabled

	override fun getDynamicBlurStrength(): Int =
		if (isBlurOverrideActive()) latestBlurTarget.coerceIn(0, 100) else 0

	override fun init() {
		super.init()
		blurActive = true
		closing = false
		latestBlurTarget = if (FancyConfig.blurEnabled) FancyConfig.blurStrength else 0
		BackdropBlurManager.attachScreenBlurProvider(this)

		openSpring.snap(0.88f)
		openSpring.setTarget(1f)
		lastFrameNanos = System.nanoTime()

		// 校验初始导航栈有效性，若目标功能已被注销则优雅回退至总览页
		val cur = navStack.current
		if (cur is HubRoute.FeatureDetail && FeatureRegistry.findById(cur.featureId) == null) {
			navStack = HubNavStack.initial(HubRoute.Overview)
		}
		sidebar.setActiveRoot(navStack.sidebarRoute())

		rebuildAllPages()
		recomputeLayout()
	}

	override fun resize(width: Int, height: Int) {
		super.resize(width, height)
		recomputeLayout()
	}

	override fun onClose() {
		if (FancyConfig.reducedMotion) {
			finishCloseImmediately()
			return
		}
		if (!closing) {
			closing = true
			overlays.dismissPopup()
			openSpring.setTarget(0f)
			FancyConfig.syncFromRuntimeAndSave()
		}
	}

	private fun finishCloseImmediately() {
		closing = true
		blurActive = false
		BackdropBlurManager.detachScreenBlurProvider(this)
		overlays.dismissPopup(immediate = true)
		FancyConfig.syncFromRuntimeAndSave()
		minecraft.gui.setScreen(parentScreen)
	}

	override fun removed() {
		blurActive = false
		BackdropBlurManager.detachScreenBlurProvider(this)
		toasts.anchorBounds = null
		overlays.dismissPopup(immediate = true)
		super.removed()
	}

	private fun rootOrder(route: HubRoute): Int = when (route) {
		HubRoute.Overview -> 0
		is HubRoute.Category -> 10 + route.category.order
		HubRoute.Personalization -> 10_000
		is HubRoute.FeatureDetail -> {
			val cat = FeatureRegistry.findById(route.featureId)?.meta?.category
			if (cat != null) 10 + cat.order else 1
		}
	}

	private fun selectSidebarRoot(targetRoot: HubRoute) {
		val currentRoot = navStack.sidebarRoute()
		if (targetRoot == currentRoot) {
			if (navStack.canPop) {
				applyNavTransition(navStack.popToRoot(), NavTransition.POP)
			}
			return
		}
		val transition = if (rootOrder(targetRoot) > rootOrder(currentRoot)) {
			NavTransition.ROOT_DOWN
		} else {
			NavTransition.ROOT_UP
		}
		applyNavTransition(navStack.switchRoot(targetRoot), transition)
	}

	private fun popToBreadcrumb(index: Int) {
		val next = navStack.popToIndex(index)
		if (next == navStack) return
		applyNavTransition(next, NavTransition.POP)
	}

	private fun applyNavTransition(next: HubNavStack, transition: NavTransition) {
		if (next == navStack) return
		navStack = next
		sidebar.setActiveRoot(navStack.sidebarRoute())
		overlays.dismissPopup(immediate = true)
		focusedNode = null

		pageFadeSpring.snap(0.24f)
		pageFadeSpring.setTarget(1f)
		when (transition) {
			NavTransition.ROOT_DOWN -> {
				pageSlideXSpring.snap(0f)
				pageSlideYSpring.snap(9f)
				pageSlideYSpring.setTarget(0f)
			}
			NavTransition.ROOT_UP -> {
				pageSlideXSpring.snap(0f)
				pageSlideYSpring.snap(-9f)
				pageSlideYSpring.setTarget(0f)
			}
			NavTransition.PUSH -> {
				pageSlideYSpring.snap(0f)
				pageSlideXSpring.snap(18f)
				pageSlideXSpring.setTarget(0f)
			}
			NavTransition.POP -> {
				pageSlideYSpring.snap(0f)
				pageSlideXSpring.snap(-18f)
				pageSlideXSpring.setTarget(0f)
			}
		}

		getOrBuildPage(currentRoute)
		applySearch(sidebar.searchField.value)
		layoutPages()
	}

	private fun clearSearchBox() {
		if (sidebar.searchField.value.isNotEmpty()) {
			sidebar.searchField.value = ""
		}
		globalSearchScroll = null
		lastGlobalSearchQuery = ""
	}

	private fun buildScrollForRoute(route: HubRoute): ScrollContainer {
		val col = Column(gap = UiTokens.SECTION_GAP)
		val builder = UiBuilder(col)
		when (route) {
			HubRoute.Overview -> OverviewPage.build(builder, featureHost)
			is HubRoute.Category -> OverviewPage.buildCategory(builder, route.category, featureHost)
			HubRoute.Personalization -> PersonalizationRegistry.buildAll(builder, featureHost)
			is HubRoute.FeatureDetail -> {
				val feature = FeatureRegistry.findById(route.featureId)
				if (feature != null) {
					if (route.pagePath.isEmpty()) {
						feature.buildSettings(builder, featureHost)
					} else {
						val page = feature.resolveSubPage(route.pagePath)
						if (page != null) {
							page.buildContent(builder, featureHost)
						} else {
							feature.buildSettings(builder, featureHost)
						}
					}
				}
			}
		}
		val topInset = layout.topbarRect.height.takeIf { it > 0f } ?: UiTokens.TOPBAR_H
		val scroll = ScrollContainer(col)
			.padding(UiTokens.PAGE_PAD_X, UiTokens.PAGE_PAD_Y)
			.topInset(topInset)
		if (!layout.contentViewportRect.isEmpty) {
			scroll.layout(layout.contentViewportRect)
		}
		return scroll
	}

	private fun getOrBuildPage(route: HubRoute): ScrollContainer =
		pageScrolls.getOrPut(route) { buildScrollForRoute(route) }

	private fun rebuildAllPages() {
		pagesDirty = false
		val savedOffsets = HashMap<HubRoute, Float>(pageScrolls.size)
		for ((route, scroll) in pageScrolls) {
			savedOffsets[route] = scroll.currentScrollOffset()
		}
		val routesToBuild = LinkedHashSet<HubRoute>()
		routesToBuild.add(HubRoute.Overview)
		for (cat in FeatureRegistry.activeCategories()) {
			routesToBuild.add(HubRoute.Category(cat))
		}
		routesToBuild.add(HubRoute.Personalization)
		routesToBuild.addAll(navStack.entries)
		routesToBuild.addAll(savedOffsets.keys)

		pageScrolls.clear()
		for (route in routesToBuild) {
			val scroll = buildScrollForRoute(route)
			savedOffsets[route]?.let {
				if (!layout.contentViewportRect.isEmpty) {
					scroll.restoreScrollOffset(it)
				}
			}
			pageScrolls[route] = scroll
		}

		sidebar.refreshLocalizedLabels()
		topbar.refreshLocalizedLabels()
		lastGlobalSearchQuery = ""
		applySearch(sidebar.searchField.value)
	}

	private fun applySearch(query: String) {
		val cur = getOrBuildPage(currentRoute)
		val hasLocalHit = HubSearchEngine.filterPage(cur, query)
		val trimmed = query.trim()
		if (trimmed.isEmpty()) {
			globalSearchScroll = null
			lastGlobalSearchQuery = ""
			return
		}
		val isGridRoot = currentRoute == HubRoute.Overview || currentRoute is HubRoute.Category
		if (isGridRoot || !hasLocalHit) {
			if (lastGlobalSearchQuery != trimmed || globalSearchScroll == null) {
				val matches = HubSearchEngine.searchGlobal(trimmed)
				val col = Column(gap = UiTokens.SECTION_GAP)
				HubSearchEngine.buildGlobalResultsPage(UiBuilder(col), trimmed, matches, featureHost)
				val scroll = ScrollContainer(col)
					.padding(UiTokens.PAGE_PAD_X, UiTokens.PAGE_PAD_Y)
					.topInset(layout.topbarRect.height.takeIf { it > 0f } ?: UiTokens.TOPBAR_H)
				if (!layout.contentViewportRect.isEmpty) {
					scroll.layout(layout.contentViewportRect)
				}
				globalSearchScroll = scroll
				lastGlobalSearchQuery = trimmed
			}
		} else {
			globalSearchScroll = null
			lastGlobalSearchQuery = ""
		}
	}

	private fun activeScroll(): ScrollContainer {
		val query = sidebar.searchField.value.trim()
		if (query.isNotEmpty() && globalSearchScroll != null) {
			return globalSearchScroll!!
		}
		return getOrBuildPage(currentRoute)
	}

	private fun recomputeLayout() {
		layout = HubLayout.compute(width, height)
		toasts.anchorBounds = layout.toastAnchorRect
		sidebar.updateLayout(layout)
		topbar.layout(layout.topbarRect)
		layoutPages()
	}

	private fun layoutPages() {
		if (layout.contentViewportRect.isEmpty) return
		for (scroll in pageScrolls.values) {
			scroll.topInset(layout.topbarRect.height)
			scroll.layout(layout.contentViewportRect)
		}
		globalSearchScroll?.topInset(layout.topbarRect.height)
		globalSearchScroll?.layout(layout.contentViewportRect)
	}

	private fun stepDeltaSeconds(): Float {
		val now = System.nanoTime()
		val dt = ((now - lastFrameNanos) / 1_000_000_000.0).toFloat().coerceIn(0.001f, 0.05f)
		lastFrameNanos = now
		return dt
	}

	private fun createInteractionContext(): UiContext = UiContext(
		rendererOrNull = null,
		theme = ThemeManager.current,
		overlays = overlays,
		toasts = toasts,
		deltaSeconds = 0.016f,
		mouseX = minecraft.mouseHandler.xpos() * width / minecraft.window.screenWidth.coerceAtLeast(1),
		mouseY = minecraft.mouseHandler.ypos() * height / minecraft.window.screenHeight.coerceAtLeast(1),
		screenWidth = width,
		screenHeight = height,
		reducedMotion = FancyConfig.reducedMotion,
		pointerAllowed = !overlays.hasActivePopup && !closing,
		focusedNode = focusedNode,
	)

	override fun extractBackground(gui: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, partialTick: Float) {
		latestBlurTarget = if (FancyConfig.blurEnabled) FancyConfig.blurStrength else 0
		blurActive = true
		if (minecraft.level == null) {
			extractPanorama(gui, partialTick)
		}
		if (FancyConfig.windowMaterial != WindowMaterial.SOLID && FancyConfig.blurEnabled && latestBlurTarget > 0) {
			BackdropBlurManager.ensureTargetForMain(minecraft.window.width, minecraft.window.height)
			extractBlurredBackground(gui)
		}
	}

	override fun extractRenderState(gui: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, partialTick: Float) {
		val dt = stepDeltaSeconds()
		val reduced = FancyConfig.reducedMotion

		ThemeManager.update(dt, reduced)
		if (pagesDirty) {
			rebuildAllPages()
			recomputeLayout()
		}

		val openP = openSpring.update(dt, reduced).coerceIn(0f, 1.06f)
		if (closing && openP <= 0.06f) {
			finishCloseImmediately()
			return
		}
		latestBlurTarget = if (FancyConfig.blurEnabled) FancyConfig.blurStrength else 0
		blurActive = true

		val renderer = Blaze3DUiRenderer(gui, minecraft.font)
		val ctx = UiContext(
			rendererOrNull = renderer,
			theme = ThemeManager.current,
			overlays = overlays,
			toasts = toasts,
			deltaSeconds = dt,
			mouseX = mouseX.toDouble(),
			mouseY = mouseY.toDouble(),
			screenWidth = width,
			screenHeight = height,
			reducedMotion = reduced,
			pointerAllowed = !overlays.hasActivePopup && !closing,
			focusedNode = focusedNode,
		)
		overlays.beginFrame()
		topbar.updateMetrics(minecraft.fps)

		val t = ctx.theme
		val alphaMul = openP.coerceIn(0f, 1f)
		modalDepthSpring.setTarget(if (overlays.hasActivePopup) 1f else 0f)
		val modalDepth = modalDepthSpring.update(dt, reduced).coerceIn(0f, 1f)
		val scale = (0.94f + 0.06f * openP) * (1f - modalDepth * 0.016f)

		if (ColorUtil.alpha(t.backdrop) > 0) {
			renderer.drawRect(0f, 0f, width.toFloat(), height.toFloat(), ColorUtil.multiplyAlpha(t.backdrop, alphaMul))
		}

		val winRect = layout.windowRect
		val applyScale = abs(scale - 1f) > 0.001f
		renderer.pushPose()
		if (applyScale) {
			renderer.translate(winRect.centerX, winRect.centerY)
			renderer.scale(scale, scale)
			renderer.translate(-winRect.centerX, -winRect.centerY)
		}

		val wRad = t.windowRadius
		val isFrosted = FancyConfig.windowMaterial != WindowMaterial.SOLID && FancyConfig.blurEnabled && FancyConfig.blurStrength > 0
		val mainMatMode = if (FancyConfig.windowMaterial == WindowMaterial.MICA) 1 else 0
		val sideMatMode = if (FancyConfig.windowMaterial == WindowMaterial.MICA) 1 else 2

		// 1. 窗体解析式柔光双层外投影
		renderer.drawElevationShadow(
			winRect.x,
			winRect.y,
			winRect.width,
			winRect.height,
			wRad,
			UiTokens.ELEVATION_WINDOW,
			ColorUtil.multiplyAlpha(t.shadow, alphaMul),
		)

		// 2. 主窗体底板（毛玻璃 / 云母 / 纯色）
		if (isFrosted) {
			renderer.drawFrostedRect(winRect.x, winRect.y, winRect.width, winRect.height, wRad, t.windowBg, alphaMul, mainMatMode)
		} else {
			renderer.drawSquircleRect(winRect.x, winRect.y, winRect.width, winRect.height, wRad, ColorUtil.multiplyAlpha(t.windowBg, alphaMul))
		}

		// 3. 左侧一级领域收敛导航栏
		val userName = runCatching { minecraft.user.name }.getOrNull()?.takeIf { it.isNotBlank() }
			?: I18n.tr("fancyminecraft.app.default_player")
		sidebar.render(ctx, userName, alphaMul, isFrosted, sideMatMode)

		// 4. 右侧可滚动内容区（支持垂直同级切换与水平 Push/Pop 钻取动效）
		val activeContent = activeScroll()
		val pageFade = pageFadeSpring.update(dt, reduced).coerceIn(0f, 1f)
		val pageSlideX = pageSlideXSpring.update(dt, reduced)
		val pageSlideY = pageSlideYSpring.update(dt, reduced)
		if (pageFade > 0.02f) {
			if (activeContent.bounds != layout.contentViewportRect) {
				activeContent.topInset(layout.topbarRect.height)
				activeContent.layout(layout.contentViewportRect)
			}
			val hasSlide = abs(pageSlideX) > 0.05f || abs(pageSlideY) > 0.05f
			if (hasSlide) {
				renderer.pushScissor(layout.contentViewportRect)
				renderer.pushPose()
				renderer.translate(pageSlideX, pageSlideY)
			}
			activeContent.render(ctx)
			if (hasSlide) {
				renderer.popPose()
				renderer.popScissor()
			}
		}

		// 5. 悬浮毛玻璃动态面包屑顶栏
		val rawScrollDepth = (activeContent.visualScrollOffset / 16f).coerceIn(0f, 1f)
		topbarScrollAnim.setTarget(rawScrollDepth)
		val scrollP = topbarScrollAnim.update(dt, reduced).coerceIn(0f, 1f)
		topbar.render(ctx, navStack.breadcrumbs(), alphaMul, scrollP)

		// 6. 窗体克制细腻外轮廓描边
		renderer.drawSquircleBorder(
			winRect.x,
			winRect.y,
			winRect.width,
			winRect.height,
			wRad,
			UiTokens.BORDER_HAIRLINE,
			ColorUtil.multiplyAlpha(t.borderStrong, alphaMul * 0.72f),
		)

		renderer.popPose()

		// 7. 顶层毛玻璃浮窗与右上角通知队列
		focusedNode = ctx.focusedNode
		overlays.render(ctx)
		toasts.render(ctx)
	}

	override fun mouseClicked(event: MouseButtonEvent, isDoubleClick: Boolean): Boolean {
		if (closing) return true
		val mouseX = event.x
		val mouseY = event.y
		val button = event.button()
		val ctx = createInteractionContext()

		if (toasts.mouseClicked(mouseX, mouseY, button)) return true

		if (overlays.hasActivePopup) {
			val handled = overlays.mouseClicked(ctx, mouseX, mouseY, button)
			focusedNode = ctx.focusedNode
			return handled
		}

		// 支持鼠标侧键 Back 快速返回上一级页面
		if (UiInput.isBackButton(button) && navStack.canPop) {
			featureHost.popPage()
			return true
		}

		if (!UiInput.isLeftButton(button) && !UiInput.isRightButton(button)) {
			return super.mouseClicked(event, isDoubleClick)
		}

		if (UiInput.isLeftButton(button) && topbar.mouseClicked(ctx, mouseX, mouseY, button)) {
			focusedNode = ctx.focusedNode
			return true
		}

		if (UiInput.isLeftButton(button) && sidebar.mouseClicked(ctx, mouseX, mouseY, button)) {
			focusedNode = ctx.focusedNode
			return true
		}

		if (activeScroll().mouseClicked(ctx, mouseX, mouseY, button)) {
			focusedNode = ctx.focusedNode
			return true
		}

		if (UiInput.isLeftButton(button)) {
			ctx.clearFocus()
			focusedNode = null
		}
		return true
	}

	override fun mouseReleased(event: MouseButtonEvent): Boolean {
		val mouseX = event.x
		val mouseY = event.y
		val button = event.button()
		val ctx = createInteractionContext()

		if (overlays.mouseReleased(ctx, mouseX, mouseY, button)) {
			focusedNode = ctx.focusedNode
			return true
		}

		var handled = false
		handled = topbar.mouseReleased(ctx, mouseX, mouseY, button) || handled
		handled = sidebar.mouseReleased(ctx, mouseX, mouseY, button) || handled
		handled = activeScroll().mouseReleased(ctx, mouseX, mouseY, button) || handled
		focusedNode = ctx.focusedNode
		return handled || super.mouseReleased(event)
	}

	override fun mouseDragged(event: MouseButtonEvent, dx: Double, dy: Double): Boolean {
		val mouseX = event.x
		val mouseY = event.y
		val button = event.button()
		val ctx = createInteractionContext()

		if (overlays.mouseDragged(ctx, mouseX, mouseY, button, dx, dy)) return true
		if (activeScroll().mouseDragged(ctx, mouseX, mouseY, button, dx, dy)) return true
		return super.mouseDragged(event, dx, dy)
	}

	override fun mouseScrolled(mouseX: Double, mouseY: Double, hAmount: Double, vAmount: Double): Boolean {
		val ctx = createInteractionContext()
		if (overlays.mouseScrolled(ctx, mouseX, mouseY, hAmount, vAmount)) return true
		if (sidebar.mouseScrolled(mouseX, mouseY, vAmount)) return true
		if (layout.contentViewportRect.contains(mouseX, mouseY) && activeScroll().mouseScrolled(ctx, mouseX, mouseY, hAmount, vAmount)) {
			return true
		}
		return super.mouseScrolled(mouseX, mouseY, hAmount, vAmount)
	}

	override fun keyPressed(event: KeyEvent): Boolean {
		val ctx = createInteractionContext()
		if (overlays.keyPressed(ctx, event)) {
			focusedNode = ctx.focusedNode
			return true
		}
		if (topbar.keyPressed(ctx, event)) {
			focusedNode = ctx.focusedNode
			return true
		}
		if (sidebar.keyPressed(ctx, event)) {
			focusedNode = ctx.focusedNode
			return true
		}
		if (activeScroll().keyPressed(ctx, event)) {
			focusedNode = ctx.focusedNode
			return true
		}
		// 非输入焦点下支持 Alt + Left / Backspace 快捷返回上一层
		if (focusedNode == null && navStack.canPop) {
			val isAltLeft = event.hasAltDown() && (event.isLeft || event.key() == InputConstants.KEY_LEFT)
			val isBackspace = event.key() == InputConstants.KEY_BACKSPACE
			if (isAltLeft || isBackspace) {
				featureHost.popPage()
				return true
			}
		}
		if (event.isEscape) {
			onClose()
			return true
		}
		return super.keyPressed(event)
	}

	override fun charTyped(event: CharacterEvent): Boolean {
		val ctx = createInteractionContext()
		if (overlays.charTyped(ctx, event)) return true
		if (sidebar.charTyped(ctx, event)) {
			focusedNode = ctx.focusedNode
			return true
		}
		if (activeScroll().charTyped(ctx, event)) {
			focusedNode = ctx.focusedNode
			return true
		}
		return super.charTyped(event)
	}

	override fun isPauseScreen(): Boolean = false
}
