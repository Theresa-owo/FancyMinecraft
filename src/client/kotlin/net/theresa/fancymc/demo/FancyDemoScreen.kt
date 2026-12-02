package net.theresa.fancymc.demo

import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.CharacterEvent
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.Component
import net.theresa.fancymc.animation.AnimatedFloat
import net.theresa.fancymc.animation.SpringFloat
import net.theresa.fancymc.components.FancyBadge
import net.theresa.fancymc.components.FancyButton
import net.theresa.fancymc.components.FancyTextField
import net.theresa.fancymc.components.ToastManager
import net.theresa.fancymc.config.FancyConfig
import net.theresa.fancymc.config.WindowMaterial
import net.theresa.fancymc.core.OverlayManager
import net.theresa.fancymc.core.Rect
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiInput
import net.theresa.fancymc.core.UiNode
import net.theresa.fancymc.dsl.UiBuilder
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.layout.Column
import net.theresa.fancymc.layout.ContainerNode
import net.theresa.fancymc.layout.ScrollContainer
import net.theresa.fancymc.render.BackdropBlurManager
import net.theresa.fancymc.render.Blaze3DUiRenderer
import net.theresa.fancymc.render.ColorUtil
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.render.UiIcon
import net.theresa.fancymc.theme.ThemeManager
import net.theresa.fancymc.theme.UiTokens
import kotlin.math.abs

/**
 * FancyMinecraft 现代高密度桌面设置双栏工作台。
 *
 * - **窗体局部高斯毛玻璃 / 云母材质**：窗外世界与全景 100% 锐利清晰，仅主窗体、通透侧栏、浮窗与通知条呈现流动毛玻璃或云母质感；
 * - **GPU 解析式超椭圆圆角**：全部圆角、斜向定向微光描边与多层投影均由片元解析求值，彻底零锯齿与拉伸变形；
 * - **统一设计令牌驱动**：窗体骨架、间距网格、单色线面图标与控件交互五态全部消费 [UiTokens] 与 [net.theresa.fancymc.theme.UiTheme]；
 * - **全链路灵动动画**：双向窗体开合退场动画、分页切换滑动淡入、侧栏逐行悬停过渡与滑行选中胶囊。
 */
class FancyDemoScreen(
	private val parentScreen: Screen? = null,
) : Screen(Component.literal(I18n.tr("app.settings_title"))) {
	private enum class NavPage(
		val labelKey: String,
		val icon: UiIcon,
	) {
		APPEARANCE("nav.appearance", UiIcon.APPEARANCE),
		GENERAL("nav.general", UiIcon.SETTINGS),
		FONTS("nav.fonts", UiIcon.FONT),
		GALLERY("nav.gallery", UiIcon.COMPONENTS),
		SPEC("nav.spec", UiIcon.RULER),
		HUD("nav.hud", UiIcon.WIDGET),
	}

	private val overlays = OverlayManager()
	private val toasts = ToastManager.global
	private var focusedNode: UiNode? = null

	private var currentPage = NavPage.APPEARANCE
	private var lastFps = 60

	private val openSpring = SpringFloat.snappy(0.05f).apply { setTarget(1f) }
	private val navIndicatorSpring = SpringFloat.interactive(0f)
	private val pageSlideSpring = SpringFloat.snappy(0f)
	private val pageFadeSpring = SpringFloat.snappy(1f)
	private val modalDepthSpring = SpringFloat.smooth(0f)
	private val topbarScrollAnim = AnimatedFloat(0f, 14f)
	private val navHoverAnims = Array(NavPage.entries.size) { AnimatedFloat(0f, UiTokens.HOVER_SPEED) }

	private var closing = false

	private var windowRect = Rect.EMPTY
	private var sidebarRect = Rect.EMPTY
	private var topbarRect = Rect.EMPTY
	private var contentViewportRect = Rect.EMPTY
	private var searchBoxRect = Rect.EMPTY
	private var profileRowRect = Rect.EMPTY
	private var footerRowRect = Rect.EMPTY
	private var showSidebarFooter = true
	private val navRowRects = Array(NavPage.entries.size) { Rect.EMPTY }

	private lateinit var searchField: FancyTextField
	private lateinit var fpsBadge: FancyBadge
	private lateinit var themeToggleBtn: FancyButton
	private lateinit var closeBtn: FancyButton

	private val pageScrolls = LinkedHashMap<NavPage, ScrollContainer>()
	private var emptySearchScroll: ScrollContainer? = null
	private var pagesDirty = false

	private var lastFrameNanos = System.nanoTime()

	override fun init() {
		super.init()
		activeScreen = this
		blurReleaseActive = true
		closing = false
		openSpring.snap(0.88f)
		openSpring.setTarget(1f)
		latestBlurTarget = if (FancyConfig.blurEnabled) FancyConfig.blurStrength else 0
		lastFrameNanos = System.nanoTime()

		if (!this::searchField.isInitialized) {
			searchField = FancyTextField(
				value = "",
				placeholder = I18n.tr("app.search_placeholder"),
				showSearchIcon = true,
				onChanged = { q -> applySearch(q) },
			)
		}
		searchField.placeholder = I18n.tr("app.search_placeholder")

		fpsBadge = FancyBadge(
			text = "60 FPS",
			customColor = ThemeManager.current.success,
			filled = false,
			toolbarStyle = true,
			showStatusDot = true,
		)
		themeToggleBtn = FancyButton(
			text = I18n.tr("theme.short.${ThemeManager.target.id}"),
			variant = FancyButton.Variant.PLAIN,
			leadingIcon = UiIcon.APPEARANCE,
			onClick = {
				DemoPages.showThemeActionSheet(
					ctx = createInteractionContext(),
					onRebuildPages = { scheduleRebuildPages() },
					onShowToast = { title, msg, type -> toasts.push(title, msg, type) },
				)
			},
		).apply {
			tooltip = I18n.tr("app.tooltip_theme")
		}
		closeBtn = FancyButton(
			text = "",
			variant = FancyButton.Variant.PLAIN,
			leadingIcon = UiIcon.CLOSE_X,
			hoverDanger = true,
			onClick = { onClose() },
		)

		rebuildAllPages()
		computeWindowGeometry()
		layoutAll()
	}

	override fun resize(width: Int, height: Int) {
		super.resize(width, height)
		computeWindowGeometry()
		layoutAll()
	}

	override fun onClose() {
		if (DemoState.reducedMotion) {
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
		blurReleaseActive = false
		overlays.dismissPopup(immediate = true)
		FancyConfig.syncFromRuntimeAndSave()
		if (activeScreen === this) activeScreen = null
		minecraft.gui.setScreen(parentScreen)
	}

	override fun removed() {
		if (activeScreen === this) activeScreen = null
		blurReleaseActive = false
		toasts.anchorBounds = null
		overlays.dismissPopup(immediate = true)
		super.removed()
	}

	private fun scheduleRebuildPages() {
		pagesDirty = true
	}

	private fun rebuildAllPages() {
		pagesDirty = false
		val savedOffsets = HashMap<NavPage, Float>(pageScrolls.size)
		for ((k, sc) in pageScrolls) savedOffsets[k] = sc.currentScrollOffset()
		pageScrolls.clear()

		val ctxProvider: () -> UiContext = { createInteractionContext() }
		val onRebuild: () -> Unit = { scheduleRebuildPages() }
		val onToast: (String, String, ToastManager.ToastType) -> Unit = { t, m, type -> toasts.push(t, m, type) }

		for (page in NavPage.entries) {
			val col = Column(gap = UiTokens.SECTION_GAP)
			val builder = UiBuilder(col)
			when (page) {
				NavPage.APPEARANCE -> DemoPages.buildAppearancePage(builder, ctxProvider, onRebuild, onToast)
				NavPage.GENERAL -> DemoPages.buildGeneralPage(builder, ctxProvider, onRebuild, onToast)
				NavPage.FONTS -> DemoPages.buildFontStudioPage(builder, onRebuild, onToast)
				NavPage.GALLERY -> DemoPages.buildGalleryPage(builder, ctxProvider, onRebuild, onToast)
				NavPage.SPEC -> UiSpecPage.build(builder, onToast)
				NavPage.HUD -> DemoPages.buildHudPage(builder, onToast)
			}
			val scroll = ScrollContainer(col)
				.padding(UiTokens.PAGE_PAD_X, UiTokens.PAGE_PAD_Y)
				.topInset(topbarRect.height.takeIf { it > 0f } ?: UiTokens.TOPBAR_H)
			if (!contentViewportRect.isEmpty) {
				scroll.layout(contentViewportRect)
				savedOffsets[page]?.let { scroll.restoreScrollOffset(it) }
			}
			pageScrolls[page] = scroll
		}

		val emptyCol = Column(gap = UiTokens.SECTION_GAP)
		DemoPages.buildSearchEmptyCard(UiBuilder(emptyCol))
		emptySearchScroll = ScrollContainer(emptyCol)
			.padding(UiTokens.PAGE_PAD_X, UiTokens.PAGE_PAD_Y)
			.topInset(topbarRect.height.takeIf { it > 0f } ?: UiTokens.TOPBAR_H)

		searchField.placeholder = I18n.tr("app.search_placeholder")
		themeToggleBtn.text = I18n.tr("theme.short.${ThemeManager.target.id}")
		themeToggleBtn.tooltip = I18n.tr("app.tooltip_theme")

		applySearch(searchField.value)
	}

	private fun applySearch(query: String) {
		val cur = pageScrolls[currentPage] ?: return
		DemoPages.applySearchFilter(cur, query)
	}

	private fun activeScroll(): ScrollContainer {
		val scroll = pageScrolls[currentPage] ?: emptySearchScroll!!
		if (searchField.value.isBlank()) return scroll
		val inner = scroll.content as? ContainerNode
		val anyVisible = inner?.children?.any { it.visible } ?: true
		return if (anyVisible) scroll else emptySearchScroll ?: scroll
	}

	private fun computeWindowGeometry() {
		val maxW = (width - 28f).coerceAtLeast(340f)
		val maxH = (height - 26f).coerceAtLeast(260f)
		val rawWinW = maxW.coerceAtMost(UiTokens.WINDOW_MAX_W)
		val rawWinH = maxH.coerceAtMost(UiTokens.WINDOW_MAX_H)
		val snappedWin = UiTokens.snapRectToPixels((width - rawWinW) * 0.5f, (height - rawWinH) * 0.5f, rawWinW, rawWinH)
		val wx = snappedWin.x
		val wy = snappedWin.y
		val winW = snappedWin.width
		val winH = snappedWin.height

		val rawSideW = (winW * 0.238f).coerceIn(UiTokens.SIDEBAR_MIN_W, UiTokens.SIDEBAR_MAX_W)
		val sideRectSnapped = UiTokens.snapRectToPixels(wx, wy, rawSideW, winH)
		val sideW = sideRectSnapped.width
		val topH = UiTokens.TOPBAR_H
		val sidePad = UiTokens.SIDEBAR_PAD
		val sideInnerW = sideW - sidePad * 2f

		windowRect = snappedWin
		sidebarRect = sideRectSnapped
		topbarRect = UiTokens.snapRectToPixels(wx + sideW, wy, winW - sideW, topH)
		// 内容视口向上延展至窗体顶边使滚动内容滑入毛玻璃顶栏背后，底部预留 2px 安全内缩避免触碰底边圆角描边
		contentViewportRect = Rect(wx + sideW, wy, winW - sideW, (winH - 2f).coerceAtLeast(48f))
		toasts.anchorBounds = Rect(wx + sideW, topbarRect.bottom, winW - sideW, (winH - topbarRect.height).coerceAtLeast(48f))

		// 左侧边栏自适应垂直骨架：在高分屏舒展排布，在矮屏/高 GUI 缩放下自动紧凑收拢并在必要时隐藏脚注，数学上杜绝导航项与脚注重叠
		searchBoxRect = UiTokens.snapRectToPixels(wx + sidePad, wy + 34f, sideInnerW, UiTokens.CONTROL_H)
		val compactHeight = winH < 312f
		val profileH = if (compactHeight) 26f else 30f
		val profileY = searchBoxRect.bottom + (if (compactHeight) 4f else 6f)
		profileRowRect = Rect(wx + sidePad, profileY, sideInnerW, profileH)

		val navStartY = profileRowRect.bottom + (if (compactHeight) 5f else 6f)
		val navCount = NavPage.entries.size
		val footH = 24f
		val footTopLimit = wy + winH - sidePad - footH - 8f
		val availWithFooter = footTopLimit - navStartY
		val availWithoutFooter = (wy + winH - sidePad - 4f) - navStartY

		// 优先保留底部脚注：先平滑压缩行高 (26 -> 21) 与行距 (3 -> 2)；仅在极矮窗口才自动隐藏脚注确保零重叠
		var navGap = if (compactHeight) 2f else 3f
		var navH = ((availWithFooter - (navCount - 1) * navGap) / navCount.toFloat()).coerceAtMost(26f)
		if (navH >= 20.5f) {
			showSidebarFooter = true
			navH = navH.coerceIn(20.5f, 26f)
		} else {
			showSidebarFooter = false
			navGap = 2f
			navH = ((availWithoutFooter - (navCount - 1) * navGap) / navCount.toFloat()).coerceIn(19f, 25f)
		}
		footerRowRect = Rect(wx + sidePad, wy + winH - sidePad - footH, sideInnerW, footH)
		for (i in 0 until navCount) {
			navRowRects[i] = UiTokens.snapRectToPixels(wx + sidePad, navStartY + i * (navH + navGap), sideInnerW, navH)
		}
	}

	private fun layoutTopbarControls() {
		// 顶栏右侧三枚控件统一 20px 等高、6px 圆角、6px 间距；关闭按钮严格为 20×20 等边圆角正方形
		val btnH = UiTokens.CONTROL_H
		val btnY = topbarRect.y + (topbarRect.height - btnH) * 0.5f
		val gap = 6f
		val closeSize = UiTokens.CONTROL_H
		val closeRect = UiTokens.snapRectToPixels(topbarRect.right - UiTokens.WINDOW_CORNER_PAD - closeSize, btnY, closeSize, closeSize)
		closeBtn.layout(closeRect)

		val themeW = themeToggleBtn.measureNaturalWidth().coerceIn(46f, 92f)
		val themeRect = UiTokens.snapRectToPixels(closeRect.x - gap - themeW, btnY, themeW, btnH)
		themeToggleBtn.layout(themeRect)

		val badgeW = fpsBadge.measureNaturalWidth().coerceIn(66f, 96f)
		val badgeRect = UiTokens.snapRectToPixels(themeRect.x - gap - badgeW, btnY, badgeW, btnH)
		fpsBadge.layout(badgeRect)
	}

	private fun layoutAll() {
		searchField.layout(searchBoxRect)
		layoutTopbarControls()

		for (scroll in pageScrolls.values) {
			scroll.topInset(topbarRect.height)
			scroll.layout(contentViewportRect)
		}
		emptySearchScroll?.topInset(topbarRect.height)
		emptySearchScroll?.layout(contentViewportRect)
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
		reducedMotion = DemoState.reducedMotion,
		pointerAllowed = !overlays.hasActivePopup && !closing,
		focusedNode = focusedNode,
	)

	override fun extractBackground(gui: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, partialTick: Float) {
		latestBlurTarget = if (FancyConfig.blurEnabled) FancyConfig.blurStrength else 0
		blurReleaseActive = true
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
		val reduced = DemoState.reducedMotion

		ThemeManager.update(dt, reduced)
		if (pagesDirty) {
			rebuildAllPages()
			computeWindowGeometry()
			layoutAll()
		}

		val openP = openSpring.update(dt, reduced).coerceIn(0f, 1.06f)
		if (closing && openP <= 0.06f) {
			finishCloseImmediately()
			return
		}
		latestBlurTarget = if (FancyConfig.blurEnabled) FancyConfig.blurStrength else 0
		blurReleaseActive = true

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

		lastFps = minecraft.fps
		val desiredFpsText = I18n.tr("app.fps_badge", lastFps)
		var topbarNeedsLayout = false
		if (fpsBadge.text.length != desiredFpsText.length) topbarNeedsLayout = true
		fpsBadge.text = desiredFpsText
		fpsBadge.customColor = if (lastFps >= 120) ThemeManager.current.success else ThemeManager.current.accent
		val desiredThemeText = I18n.tr("theme.short.${ThemeManager.target.id}")
		if (themeToggleBtn.text != desiredThemeText) {
			themeToggleBtn.text = desiredThemeText
			topbarNeedsLayout = true
		}
		if (topbarNeedsLayout) {
			layoutTopbarControls()
		}

		val t = ctx.theme
		val alphaMul = openP.coerceIn(0f, 1f)

		modalDepthSpring.setTarget(if (overlays.hasActivePopup) 1f else 0f)
		val modalDepth = modalDepthSpring.update(dt, reduced).coerceIn(0f, 1f)
		val scale = (0.94f + 0.06f * openP) * (1f - modalDepth * 0.016f)

		if (ColorUtil.alpha(t.backdrop) > 0) {
			renderer.drawRect(0f, 0f, width.toFloat(), height.toFloat(), ColorUtil.multiplyAlpha(t.backdrop, alphaMul))
		}

		val applyScale = abs(scale - 1f) > 0.001f
		renderer.pushPose()
		if (applyScale) {
			renderer.translate(windowRect.centerX, windowRect.centerY)
			renderer.scale(scale, scale)
			renderer.translate(-windowRect.centerX, -windowRect.centerY)
		}

		val wRad = t.windowRadius
		val isFrosted = FancyConfig.windowMaterial != WindowMaterial.SOLID && FancyConfig.blurEnabled && FancyConfig.blurStrength > 0
		val mainMatMode = if (FancyConfig.windowMaterial == WindowMaterial.MICA) 1 else 0
		val sideMatMode = if (FancyConfig.windowMaterial == WindowMaterial.MICA) 1 else 2

		// 1. 窗体解析式柔光双层外投影
		renderer.drawElevationShadow(
			windowRect.x,
			windowRect.y,
			windowRect.width,
			windowRect.height,
			wRad,
			UiTokens.ELEVATION_WINDOW,
			ColorUtil.multiplyAlpha(t.shadow, alphaMul),
		)

		// 2. 主窗体底板（局部真高斯毛玻璃 / 云母材质 / 纯色扁平）
		if (isFrosted) {
			renderer.drawFrostedRect(windowRect.x, windowRect.y, windowRect.width, windowRect.height, wRad, t.windowBg, alphaMul, mainMatMode)
		} else {
			renderer.drawSquircleRect(windowRect.x, windowRect.y, windowRect.width, windowRect.height, wRad, ColorUtil.multiplyAlpha(t.windowBg, alphaMul))
		}

		// 3. 左侧通透玻璃侧栏
		renderSidebar(ctx, alphaMul, isFrosted, sideMatMode)

		// 4. 右侧可滚动内容区（先于顶栏绘制，向下滚动时内容自然滑入毛玻璃顶栏下方）
		val activeContent = activeScroll()
		val pageFade = pageFadeSpring.update(dt, reduced).coerceIn(0f, 1f)
		val pageSlideY = pageSlideSpring.update(dt, reduced)
		if (pageFade > 0.02f) {
			if (activeContent.bounds != contentViewportRect) {
				activeContent.topInset(topbarRect.height)
				activeContent.layout(contentViewportRect)
			}
			val hasSlide = abs(pageSlideY) > 0.05f
			if (hasSlide) {
				renderer.pushScissor(contentViewportRect)
				renderer.pushPose()
				renderer.translate(0f, pageSlideY)
			}
			activeContent.render(ctx)
			if (hasSlide) {
				renderer.popPose()
				renderer.popScissor()
			}
		}

		// 5. 悬浮毛玻璃顶栏（随滚动深度动态激活遮挡模糊、柔和羽化渐隐带与微光分隔线）
		val rawScrollDepth = (activeContent.visualScrollOffset / 16f).coerceIn(0f, 1f)
		topbarScrollAnim.setTarget(rawScrollDepth)
		val scrollP = topbarScrollAnim.update(dt, reduced).coerceIn(0f, 1f)
		renderTopbar(ctx, alphaMul, isFrosted, mainMatMode, scrollP)

		// 6. 窗体克制细腻外轮廓描边（纯净收边，彻底杜绝边缘白光发光现象）
		renderer.drawSquircleBorder(
			windowRect.x,
			windowRect.y,
			windowRect.width,
			windowRect.height,
			wRad,
			UiTokens.BORDER_HAIRLINE,
			ColorUtil.multiplyAlpha(t.borderStrong, alphaMul * 0.72f),
		)

		renderer.popPose()

		// 7. 顶层毛玻璃弹出浮窗与右上角平滑通知队列
		focusedNode = ctx.focusedNode
		overlays.render(ctx)
		toasts.render(ctx)
	}

	private fun renderSidebar(ctx: UiContext, alphaMul: Float, isFrosted: Boolean, sideMatMode: Int) {
		val r = ctx.renderer
		val t = ctx.theme
		val wRad = t.windowRadius

		r.pushScissor(sidebarRect)
		if (isFrosted) {
			r.drawFrostedRect(sidebarRect.x, sidebarRect.y, sidebarRect.width + wRad, sidebarRect.height, wRad, t.sidebarBg, alphaMul, sideMatMode)
		} else {
			r.drawSquircleRect(sidebarRect.x, sidebarRect.y, sidebarRect.width + wRad, sidebarRect.height, wRad, ColorUtil.multiplyAlpha(t.sidebarBg, alphaMul))
		}
		r.popScissor()

		r.drawHairline(sidebarRect.right, sidebarRect.y + 1f, 1f, sidebarRect.height - 2f, ColorUtil.multiplyAlpha(t.separator, alphaMul * 0.9f))

		val sidePad = UiTokens.SIDEBAR_PAD
		val sideInnerW = sidebarRect.width - sidePad * 2f
		val boxX = sidebarRect.x + sidePad
		// 全侧栏唯一双铅垂基准轴：所有模块图标圆心严格共线 +12.5f，所有模块文字左缘严格共线 +24.5f
		val axisIconCx = boxX + 12.5f
		val axisTextX = boxX + 24.5f
		// 侧栏所有内块距窗边 6px + controlRadius(6) = windowRadius(12) 绝对同心
		val sideItemRad = t.controlRadius

		// 1. 左上角标头：与右侧顶栏中心线绝对水平齐平，共享双纵轴
		val headerCy = windowRect.y + UiTokens.TOPBAR_H * 0.5f
		r.drawIcon(UiIcon.SPARKLE, axisIconCx, headerCy, 11.5f, ColorUtil.multiplyAlpha(t.accent, alphaMul))
		val titleText = I18n.tr("app.settings_title")
		r.drawStyledText(
			ctx.ellipsize(titleText, sidebarRect.right - axisTextX - sidePad),
			axisTextX,
			headerCy - r.styledLineHeight(TextStyle.HEADLINE) * 0.5f,
			TextStyle.HEADLINE,
			ColorUtil.multiplyAlpha(t.textPrimary, alphaMul),
		)

		// 2. 紧凑搜索框（y = 36, h = 20，内部放大镜与占位字同样精确落在 axisIconCx / axisTextX）
		searchField.render(ctx)

		// 3. 轻量紧凑用户资料横条（去除厚重白底大卡片框，把视觉焦点让渡给核心导航菜单）
		val idRect = profileRowRect
		val userName = runCatching { minecraft.user.name }.getOrDefault("Player")
		val initial = userName.firstOrNull()?.uppercaseChar()?.toString() ?: "P"
		val avR = if (idRect.height < 28f) 6.8f else 7.6f
		val avCy = idRect.centerY
		r.drawCircle(axisIconCx, avCy, avR, ColorUtil.multiplyAlpha(t.accent, alphaMul))
		r.drawCenteredStyledText(initial, axisIconCx, avCy - r.styledLineHeight(TextStyle.CAPTION) * 0.5f, TextStyle.CAPTION, ColorUtil.multiplyAlpha(0xFFFFFFFF.toInt(), alphaMul))

		val infoW = (idRect.right - axisTextX - 6f).coerceAtLeast(24f)
		val nameH = r.styledLineHeight(TextStyle.BODY_MEDIUM)
		val subH = r.styledLineHeight(TextStyle.CAPTION)
		val infoGap = if (idRect.height < 28f) 1.0f else 1.5f
		val infoTop = idRect.y + (idRect.height - (nameH + infoGap + subH)) * 0.5f
		r.drawStyledText(ctx.ellipsize(userName, infoW), axisTextX, infoTop, TextStyle.BODY_MEDIUM, ColorUtil.multiplyAlpha(t.textPrimary, alphaMul))
		r.drawStyledText(ctx.ellipsize(I18n.tr("app.profile_subtitle"), infoW), axisTextX, infoTop + nameH + infoGap, TextStyle.CAPTION, ColorUtil.multiplyAlpha(t.textSecondary, alphaMul))
		r.drawHairline(boxX + 4f, idRect.bottom + 2.5f, sideInnerW - 8f, 1f, ColorUtil.multiplyAlpha(t.separator, alphaMul * 0.65f))

		// 4. 侧栏高对比选中胶囊：饱满强调色表面 + 统一微投影 + 高对比前景色，任何背景明暗下均清晰醒目
		val targetIdx = currentPage.ordinal.toFloat()
		navIndicatorSpring.setTarget(targetIdx)
		val smoothIdx = navIndicatorSpring.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, (NavPage.entries.size - 1).toFloat())
		val rowStep = (navRowRects.getOrNull(1)?.y ?: navRowRects[0].y) - navRowRects[0].y
		val indY = navRowRects[0].y + smoothIdx * rowStep
		val selSettled = abs(smoothIdx - targetIdx) < 0.01f
		val selPillBg = ColorUtil.withAlpha(t.accent, if (t.lightTheme) 236 else 224)
		val selPillBorder = ColorUtil.withAlpha(ColorUtil.mix(t.accent, 0xFFFFFFFF.toInt(), 0.18f), if (t.lightTheme) 190 else 160)
		val selFg = ColorUtil.bestForeground(t.accent)
		UiTokens.drawControlSurface(
			r = r,
			x = navRowRects[0].x,
			y = indY,
			w = navRowRects[0].width,
			h = navRowRects[0].height,
			radius = sideItemRad,
			fillArgb = ColorUtil.multiplyAlpha(selPillBg, alphaMul),
			borderArgb = ColorUtil.multiplyAlpha(selPillBorder, alphaMul),
			thickness = UiTokens.BORDER_HAIRLINE,
			litBorder = true,
			elevated = true,
			theme = t,
			shadowAlphaMul = alphaMul,
			snapPixels = selSettled,
		)

		for ((i, page) in NavPage.entries.withIndex()) {
			val rr = navRowRects[i]
			val isSel = page == currentPage
			val isHover = !isSel && ctx.pointerAllowed && rr.contains(ctx.mouseX, ctx.mouseY)
			navHoverAnims[i].setTarget(if (isHover) 1f else 0f)
			val hp = navHoverAnims[i].update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)
			if (hp > 0.02f) {
				r.drawSquircleRect(rr.x, rr.y, rr.width, rr.height, sideItemRad, ColorUtil.multiplyAlpha(t.cardHoverBg, alphaMul * hp * 0.75f))
			}

			val iconCol = if (isSel) selFg else ColorUtil.mix(t.textSecondary, t.textPrimary, 0.35f + 0.65f * hp)
			r.drawIcon(page.icon, axisIconCx, rr.centerY, UiTokens.ICON_MD, ColorUtil.multiplyAlpha(iconCol, alphaMul))

			val fg = if (isSel) {
				selFg
			} else {
				ColorUtil.mix(t.textSecondary, t.textPrimary, 0.82f + 0.18f * hp)
			}
			val navStyle = if (isSel) TextStyle.BODY_MEDIUM else TextStyle.BODY
			val lineH = r.styledLineHeight(navStyle)
			r.drawStyledText(
				ctx.ellipsize(I18n.tr(page.labelKey), rr.right - axisTextX - 6f),
				axisTextX,
				rr.y + (rr.height - lineH) * 0.5f,
				navStyle,
				ColorUtil.multiplyAlpha(fg, alphaMul),
			)
		}

		// 5. 底部克制无框轻量状态脚注（仅当视口高度充裕时绘制，绝不与第 6 个导航项重叠）
		if (showSidebarFooter) {
			val footRect = footerRowRect
			r.drawHairline(boxX + 4f, footRect.y - 3f, sideInnerW - 8f, 1f, ColorUtil.multiplyAlpha(t.separator, alphaMul * 0.55f))
			val fSubH = r.styledLineHeight(TextStyle.CAPTION)
			val fGap = 1.8f
			val fTop = footRect.y + (footRect.height - (fSubH * 2f + fGap)) * 0.5f
			val footTextW = (footRect.right - axisTextX - 4f).coerceAtLeast(24f)
			r.drawCircle(axisIconCx, footRect.centerY, 2.5f, ColorUtil.multiplyAlpha(t.success, alphaMul))
			r.drawStyledText(ctx.ellipsize(I18n.tr("app.footer_status"), footTextW), axisTextX, fTop, TextStyle.CAPTION, ColorUtil.multiplyAlpha(t.textSecondary, alphaMul))
			r.drawStyledText(ctx.ellipsize(I18n.tr("app.footer_hotkey"), footTextW), axisTextX, fTop + fSubH + fGap, TextStyle.CAPTION, ColorUtil.multiplyAlpha(t.textMuted, alphaMul))
		}
	}

	private fun renderTopbar(ctx: UiContext, alphaMul: Float, isFrosted: Boolean, mainMatMode: Int, scrollP: Float) {
		val r = ctx.renderer
		val t = ctx.theme
		val wRad = t.windowRadius

		// 向下滚动后：
		// 1) 顶栏内部仅使用与主窗体同半径的超椭圆 SDF 叠加微弱表面色温（严禁直角矩形，100% 保护右上角 12px 连续圆角）；
		// 2) 顶栏正下方仅裁剪露出解析式高斯环境微投影（指数平滑衰减，无浑浊线性雾条）。
		if (scrollP > 0.01f) {
			r.pushScissor(topbarRect)
			val surfaceTintAlpha = ((if (t.lightTheme) 96 else 84) * scrollP * alphaMul).toInt()
			if (surfaceTintAlpha > 1) {
				r.drawSquircleRect(
					topbarRect.x - wRad,
					topbarRect.y,
					topbarRect.width + wRad,
					topbarRect.height + wRad,
					wRad,
					ColorUtil.withAlpha(t.topbarBg, surfaceTintAlpha),
				)
			}
			r.popScissor()

			val shadowAlpha = ((if (t.lightTheme) 15 else 38) * scrollP * alphaMul).toInt()
			if (shadowAlpha > 1) {
				r.pushScissor(Rect(topbarRect.x, topbarRect.bottom, (topbarRect.width - 1f).coerceAtLeast(1f), 7f))
				r.drawShadow(
					topbarRect.x - 10f,
					topbarRect.y + 0.8f,
					topbarRect.width + 20f,
					topbarRect.height,
					0f,
					5.2f,
					ColorUtil.withAlpha(t.shadow, shadowAlpha),
				)
				r.popScissor()
			}
		}

		// 列表在最顶部时淡隐顶栏底部分隔线以保持面板浑然一体，向下滚动时平滑显现分隔边界
		val sepAlpha = alphaMul * (0.06f + 0.86f * scrollP)
		if (sepAlpha > 0.02f) {
			r.drawHairline(topbarRect.x, topbarRect.bottom, topbarRect.width - 1f, 1f, ColorUtil.multiplyAlpha(t.separator, sepAlpha))
		}

		val titleText = I18n.tr(currentPage.labelKey)
		val maxTitleW = (fpsBadge.bounds.x - topbarRect.x - 22f).coerceAtLeast(48f)
		val titleLineH = r.styledLineHeight(TextStyle.HEADLINE)
		r.drawStyledText(
			ctx.ellipsize(titleText, maxTitleW),
			topbarRect.x + UiTokens.PAGE_PAD_X,
			topbarRect.y + (topbarRect.height - titleLineH) * 0.5f,
			TextStyle.HEADLINE,
			ColorUtil.multiplyAlpha(t.textPrimary, alphaMul),
		)

		fpsBadge.alphaMultiplier = alphaMul
		themeToggleBtn.alphaMultiplier = alphaMul
		closeBtn.alphaMultiplier = alphaMul

		fpsBadge.render(ctx)
		themeToggleBtn.render(ctx)
		closeBtn.render(ctx)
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

		if (!UiInput.isLeftButton(button)) return super.mouseClicked(event, isDoubleClick)

		if (closeBtn.mouseClicked(ctx, mouseX, mouseY, button)) {
			focusedNode = ctx.focusedNode
			return true
		}
		if (themeToggleBtn.mouseClicked(ctx, mouseX, mouseY, button)) {
			focusedNode = ctx.focusedNode
			return true
		}
		// 点击悬浮顶栏其余空白区域直接吸收，绝不误点滚入顶栏玻璃背后的设置控件
		if (topbarRect.contains(mouseX, mouseY)) {
			ctx.clearFocus()
			focusedNode = null
			return true
		}
		if (searchField.mouseClicked(ctx, mouseX, mouseY, button)) {
			focusedNode = ctx.focusedNode
			return true
		}

		for ((i, page) in NavPage.entries.withIndex()) {
			if (navRowRects[i].contains(mouseX, mouseY)) {
				if (page != currentPage) {
					val goingDown = page.ordinal > currentPage.ordinal
					currentPage = page
					pageFadeSpring.snap(0.20f)
					pageFadeSpring.setTarget(1f)
					pageSlideSpring.snap(if (goingDown) 9f else -9f)
					pageSlideSpring.setTarget(0f)
					applySearch(searchField.value)
					layoutAll()
				}
				return true
			}
		}

		if (activeScroll().mouseClicked(ctx, mouseX, mouseY, button)) {
			focusedNode = ctx.focusedNode
			return true
		}

		ctx.clearFocus()
		focusedNode = null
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
		handled = closeBtn.mouseReleased(ctx, mouseX, mouseY, button) || handled
		handled = themeToggleBtn.mouseReleased(ctx, mouseX, mouseY, button) || handled
		handled = searchField.mouseReleased(ctx, mouseX, mouseY, button) || handled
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
		if (contentViewportRect.contains(mouseX, mouseY) && activeScroll().mouseScrolled(ctx, mouseX, mouseY, hAmount, vAmount)) {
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
		if (themeToggleBtn.keyPressed(ctx, event)) {
			focusedNode = ctx.focusedNode
			return true
		}
		if (searchField.keyPressed(ctx, event)) {
			focusedNode = ctx.focusedNode
			return true
		}
		if (activeScroll().keyPressed(ctx, event)) {
			focusedNode = ctx.focusedNode
			return true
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
		if (searchField.charTyped(ctx, event)) {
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

	companion object {
		@Volatile
		private var activeScreen: FancyDemoScreen? = null

		@Volatile
		private var blurReleaseActive: Boolean = false

		@Volatile
		private var latestBlurTarget: Int = 68

		@JvmStatic
		fun isBlurOverrideActive(): Boolean =
			activeScreen != null && blurReleaseActive && FancyConfig.blurEnabled

		@JvmStatic
		fun getDynamicBlurStrength(): Int =
			if (isBlurOverrideActive()) latestBlurTarget.coerceIn(0, 100) else 0
	}
}
