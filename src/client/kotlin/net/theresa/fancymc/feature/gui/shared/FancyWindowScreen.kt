package net.theresa.fancymc.feature.gui.shared

import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.CharacterEvent
import net.minecraft.client.input.KeyEvent
import net.minecraft.network.chat.Component
import net.theresa.fancymc.components.FancyButton
import net.theresa.fancymc.components.FancyTextField
import net.theresa.fancymc.core.Rect
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiInput
import net.theresa.fancymc.core.UiNode
import net.theresa.fancymc.dsl.UiBuilder
import net.theresa.fancymc.layout.Column
import net.theresa.fancymc.layout.ScrollContainer
import net.theresa.fancymc.render.ColorUtil
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.render.UiIcon
import net.theresa.fancymc.theme.UiTokens
import net.theresa.fancymc.ui.FancyScreenBase
import kotlin.math.abs

/**
 * 原版全量 GUI 接管通用毛玻璃窗体屏幕底座。
 *
 * 为世界选择、创建/编辑世界、多人服务器列表、资源包管理、统计、致谢等全屏窗口界面提供一致的：
 * - 自适应窗口几何（兼容 `854×480 @ 3x` 矮屏至 4K 高分屏，零溢出零重叠）；
 * - 顶栏（返回图标钮 + 标题/副标题 + 可选实时搜索框 + 顶栏附加控件）；
 * - 主体内容区（默认内置 [ScrollContainer] 承载 [buildBody]，也可覆写 [createCustomContentNode] 挂载双栏布局）；
 * - 底部动作条（自动按自然宽度左右分布动作按钮，带发丝线分隔）；
 * - 统一进退场弹簧、模态景深缩放、焦点与键鼠分发。
 */
abstract class FancyWindowScreen(
	title: Component,
	parentScreen: Screen? = null,
) : FancyScreenBase(title, parentScreen) {

	protected open val maxWindowWidth: Float = 560f
	protected open val maxWindowHeight: Float = 380f
	protected open val minWindowWidth: Float = 300f
	protected open val minWindowHeight: Float = 200f
	protected open val showBackButton: Boolean = true
	protected open val showSearchField: Boolean = false
	protected open val searchPlaceholder: String = ""
	protected open val bodyGap: Float = 8f

	protected var windowRect: Rect = Rect.EMPTY
		private set
	protected var headerRect: Rect = Rect.EMPTY
		private set
	protected var bodyRect: Rect = Rect.EMPTY
		private set
	protected var footerRect: Rect = Rect.EMPTY
		private set

	protected var searchQuery: String = ""
		private set

	private var backButton: FancyButton? = null
	private var searchField: FancyTextField? = null
	private val headerTrailingNodes = ArrayList<UiNode>()
	private var contentNode: UiNode? = null
	private var bodyScroll: ScrollContainer? = null
	private val footerLeftNodes = ArrayList<UiNode>()
	private val footerRightNodes = ArrayList<UiNode>()
	private var pendingRebuild: Boolean = false
	private var savedScrollOffset: Float = 0f

	/** 动态主标题（默认取 Screen.title）。 */
	protected open fun headerTitle(): String = title.string

	/** 可选顶栏副标题（紧跟主标题右侧或下方，如世界数量、服务器数）。 */
	protected open fun headerSubtitle(): String? = null

	/** 构建顶栏右侧附加控件（位于搜索框右侧或顶栏最右端）。 */
	protected open fun buildHeaderTrailing(nodes: MutableList<UiNode>) {}

	/** 构建默认滚动主体内容（若覆写了 [createCustomContentNode] 则不会调用）。 */
	protected open fun buildBody(root: UiBuilder) {}

	/** 可选覆写：返回自定义主内容节点（例如双栏资源包列表、双栏设置中心），替代默认单列滚动区。 */
	protected open fun createCustomContentNode(): UiNode? = null

	/** 构建底部动作条左右两侧按钮；若两侧均为空则自动隐藏底栏释放高度。 */
	protected open fun buildFooter(left: MutableList<UiNode>, right: MutableList<UiNode>) {}

	/** 顶部搜索框文本变化时触发（默认触发内容重建）。 */
	protected open fun onSearchQueryChanged(query: String) {
		requestRebuild()
	}

	/** 标记在下一帧渲染前安全重建窗体内容与底栏（避免在事件回调栈中途篡改节点树）。 */
	protected fun requestRebuild() {
		pendingRebuild = true
	}

	override fun acceptMouseButton(button: Int): Boolean =
		UiInput.isLeftButton(button) || UiInput.isRightButton(button) || button == InputConstants.MOUSE_BUTTON_4

	override fun onInitContent() {
		backButton = if (showBackButton) {
			FancyButton("", FancyButton.Variant.PLAIN, leadingIcon = UiIcon.ARROW_LEFT) {
				onClose()
			}
		} else {
			null
		}
		searchField = if (showSearchField) {
			FancyTextField(
				value = searchQuery,
				placeholder = searchPlaceholder,
				showSearchIcon = true,
				onChanged = { q ->
					if (q != searchQuery) {
						searchQuery = q
						onSearchQueryChanged(q)
					}
				},
			)
		} else {
			null
		}
		rebuildAllNow()
	}

	protected fun rebuildAllNow() {
		pendingRebuild = false
		bodyScroll?.let { savedScrollOffset = it.currentScrollOffset() }

		headerTrailingNodes.clear()
		buildHeaderTrailing(headerTrailingNodes)

		val custom = createCustomContentNode()
		if (custom != null) {
			contentNode = custom
			bodyScroll = null
		} else {
			val col = Column(gap = bodyGap)
			buildBody(UiBuilder(col))
			val scroll = ScrollContainer(col).padding(14f, 10f)
			bodyScroll = scroll
			contentNode = scroll
		}

		footerLeftNodes.clear()
		footerRightNodes.clear()
		buildFooter(footerLeftNodes, footerRightNodes)
		onLayoutContent()
		bodyScroll?.restoreScrollOffset(savedScrollOffset)
	}

	override fun onBeforeRenderContent(dt: Float, reducedMotion: Boolean) {
		if (pendingRebuild) {
			rebuildAllNow()
		}
	}

	override fun onLayoutContent() {
		val marginX = if (width < 460) 10f else 22f
		val marginY = if (height < 280) 10f else 20f
		val winW = (width - marginX * 2f).coerceIn(minWindowWidth.coerceAtMost(width - 12f), maxWindowWidth)
		val winH = (height - marginY * 2f).coerceIn(minWindowHeight.coerceAtMost(height - 12f), maxWindowHeight)
		val winX = (width - winW) * 0.5f
		val winY = (height - winH) * 0.5f
		windowRect = UiTokens.snapRectToPixels(winX, winY, winW, winH)
		toasts.anchorBounds = windowRect

		val headerH = if (height < 280) 32f else 38f
		val hasFooter = footerLeftNodes.isNotEmpty() || footerRightNodes.isNotEmpty()
		val footerH = if (hasFooter) (if (height < 280) 32f else 36f) else 0f

		headerRect = Rect(windowRect.x, windowRect.y, windowRect.width, headerH)
		footerRect = if (hasFooter) Rect(windowRect.x, windowRect.bottom - footerH, windowRect.width, footerH) else Rect.EMPTY
		bodyRect = Rect(windowRect.x, headerRect.bottom, windowRect.width, (windowRect.height - headerH - footerH).coerceAtLeast(32f))

		// 1. 布局顶栏控件
		val ctrlH = UiTokens.CONTROL_H
		val topCtrlY = headerRect.y + (headerRect.height - ctrlH) * 0.5f
		backButton?.layout(Rect(headerRect.x + 10f, topCtrlY, ctrlH, ctrlH))

		var rightCursor = headerRect.right - 12f
		for (node in headerTrailingNodes.asReversed()) {
			val nw = measureInlineNodeWidth(node)
			rightCursor -= nw
			node.layout(Rect(rightCursor, topCtrlY, nw, ctrlH))
			rightCursor -= 6f
		}
		searchField?.let { sf ->
			val sw = (headerRect.width * 0.30f).coerceIn(108f, 168f)
			rightCursor -= sw
			sf.layout(Rect(rightCursor, topCtrlY, sw, ctrlH))
		}

		// 2. 布局主内容区
		contentNode?.layout(bodyRect)

		// 3. 布局底栏左右按钮
		if (hasFooter) {
			val btnY = footerRect.y + (footerRect.height - ctrlH) * 0.5f
			var lx = footerRect.x + 14f
			for (node in footerLeftNodes) {
				val nw = measureInlineNodeWidth(node)
				node.layout(Rect(lx, btnY, nw, ctrlH))
				lx += nw + 6f
			}
			var rx = footerRect.right - 14f
			for (node in footerRightNodes.asReversed()) {
				val nw = measureInlineNodeWidth(node)
				rx -= nw
				node.layout(Rect(rx, btnY, nw, ctrlH))
				rx -= 6f
			}
		}
	}

	private fun measureInlineNodeWidth(node: UiNode): Float =
		node.measureNaturalWidth() ?: 76f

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
		val scale = (0.955f + 0.045f * openProgress) * (1f - modalDepth * 0.018f)
		val applyScale = abs(scale - 1f) > 0.001f

		r.pushPose()
		if (applyScale) {
			r.translate(windowRect.centerX, windowRect.centerY)
			r.scale(scale, scale)
			r.translate(-windowRect.centerX, -windowRect.centerY)
		}

		UiTokens.drawFrostedPanel(
			r = r,
			x = windowRect.x,
			y = windowRect.y,
			w = windowRect.width,
			h = windowRect.height,
			radius = t.windowRadius,
			theme = t,
			alphaMul = alphaMul,
			density = 1f,
			elevation = UiTokens.ELEVATION_WINDOW,
			snapPixels = !applyScale,
		)

		// 顶栏标题、副标题与控件
		backButton?.render(ctx)
		val titleStartX = if (backButton != null) headerRect.x + 36f else headerRect.x + 14f
		val titleRightLimit = when {
			searchField != null -> searchField!!.bounds.x - 10f
			headerTrailingNodes.isNotEmpty() -> headerTrailingNodes.first().bounds.x - 10f
			else -> headerRect.right - 14f
		}
		val availTitleW = (titleRightLimit - titleStartX).coerceAtLeast(48f)
		val titleText = headerTitle()
		val sub = headerSubtitle()
		val headH = r.styledLineHeight(TextStyle.HEADLINE)
		val headScale = TextStyle.BODY.ptScale / TextStyle.HEADLINE.ptScale
		if (sub.isNullOrEmpty()) {
			val ty = headerRect.y + (headerRect.height - headH) * 0.5f
			r.drawStyledText(ctx.ellipsize(titleText, availTitleW * headScale), titleStartX, ty, TextStyle.HEADLINE, ColorUtil.multiplyAlpha(t.textPrimary, alphaMul))
		} else {
			val capH = r.styledLineHeight(TextStyle.CAPTION)
			val blockH = headH + capH + 1.5f
			val topY = headerRect.y + (headerRect.height - blockH) * 0.5f
			r.drawStyledText(ctx.ellipsize(titleText, availTitleW * headScale), titleStartX, topY, TextStyle.HEADLINE, ColorUtil.multiplyAlpha(t.textPrimary, alphaMul))
			r.drawStyledText(ctx.ellipsize(sub, availTitleW), titleStartX, topY + headH + 1.5f, TextStyle.CAPTION, ColorUtil.multiplyAlpha(t.textSecondary, alphaMul))
		}
		searchField?.render(ctx)
		for (node in headerTrailingNodes) node.render(ctx)

		// 顶栏底部分隔发丝线
		r.drawHairline(
			windowRect.x + 10f,
			headerRect.bottom,
			windowRect.width - 20f,
			1f,
			ColorUtil.multiplyAlpha(t.separator, alphaMul * 0.85f),
		)

		// 主内容区
		contentNode?.render(ctx)

		// 底栏与顶部分隔发丝线
		if (footerRect.height > 0f) {
			r.drawHairline(
				windowRect.x + 10f,
				footerRect.y,
				windowRect.width - 20f,
				1f,
				ColorUtil.multiplyAlpha(t.separator, alphaMul * 0.85f),
			)
			for (node in footerLeftNodes) node.render(ctx)
			for (node in footerRightNodes) node.render(ctx)
		}

		onRenderOverlayForeground(gui, ctx, alphaMul)
		r.popPose()
	}

	/** 可选前景绘制钩子（在窗口 Pose 内部最后绘制，便于叠加自定义状态徽章）。 */
	protected open fun onRenderOverlayForeground(gui: GuiGraphicsExtractor, ctx: UiContext, alphaMul: Float) {}

	private fun allInteractiveRoots(): List<UiNode> {
		val list = ArrayList<UiNode>(8)
		backButton?.let { list.add(it) }
		searchField?.let { list.add(it) }
		list.addAll(headerTrailingNodes)
		list.addAll(footerLeftNodes)
		list.addAll(footerRightNodes)
		contentNode?.let { list.add(it) }
		return list
	}

	override fun onContentMouseClicked(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		if (button == InputConstants.MOUSE_BUTTON_4 && showBackButton) {
			onClose()
			return true
		}
		for (node in allInteractiveRoots()) {
			if (node.mouseClicked(ctx, mouseX, mouseY, button)) return true
		}
		return false
	}

	override fun onContentMouseReleased(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		for (node in allInteractiveRoots()) {
			if (node.mouseReleased(ctx, mouseX, mouseY, button)) return true
		}
		return false
	}

	override fun onContentMouseDragged(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int, dx: Double, dy: Double): Boolean {
		for (node in allInteractiveRoots()) {
			if (node.mouseDragged(ctx, mouseX, mouseY, button, dx, dy)) return true
		}
		return false
	}

	override fun onContentMouseScrolled(ctx: UiContext, mouseX: Double, mouseY: Double, hAmount: Double, vAmount: Double): Boolean {
		for (node in allInteractiveRoots()) {
			if (node.mouseScrolled(ctx, mouseX, mouseY, hAmount, vAmount)) return true
		}
		return false
	}

	override fun onContentKeyPressed(ctx: UiContext, event: KeyEvent): Boolean {
		for (node in allInteractiveRoots()) {
			if (node.keyPressed(ctx, event)) return true
		}
		return false
	}

	override fun onContentCharTyped(ctx: UiContext, event: CharacterEvent): Boolean {
		for (node in allInteractiveRoots()) {
			if (node.charTyped(ctx, event)) return true
		}
		return false
	}
}
