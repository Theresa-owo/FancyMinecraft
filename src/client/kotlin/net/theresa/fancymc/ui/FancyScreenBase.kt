package net.theresa.fancymc.ui

import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.CharacterEvent
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.Component
import net.theresa.fancymc.animation.SpringFloat
import net.theresa.fancymc.components.ToastManager
import net.theresa.fancymc.config.FancyConfig
import net.theresa.fancymc.config.WindowMaterial
import net.theresa.fancymc.core.OverlayManager
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiInput
import net.theresa.fancymc.core.UiNode
import net.theresa.fancymc.render.BackdropBlurManager
import net.theresa.fancymc.render.Blaze3DUiRenderer
import net.theresa.fancymc.render.ScreenBlurProvider
import net.theresa.fancymc.theme.ThemeManager

/**
 * FancyMinecraft 原生界面接管与自研屏幕统一基类。
 *
 * 向下共享全部通用屏幕壳基础设施：
 * - [OverlayManager] 弹出浮窗、操作面板与确认框托管；
 * - [ToastManager.global] 全局悬浮毛玻璃通知队列；
 * - [BackdropBlurManager] 4-Pass 离屏局部真高斯毛玻璃/云母材质自动挂载与卸载（窗外全景/3D 世界始终 100% 锐利）；
 * - 双向进退场物理弹簧 [openSpring]、模态景深缩放 [modalDepthSpring] 与 `reducedMotion` 完整响应；
 * - 统一 SDL 3 鼠标键位校验与事件优先路由（`Toast → Overlay → 子类控件`）。
 */
abstract class FancyScreenBase(
	title: Component,
	protected val parentScreen: Screen? = null,
) : Screen(title), ScreenBlurProvider {

	protected val overlays = OverlayManager()
	protected val toasts = ToastManager.global
	protected var focusedNode: UiNode? = null

	protected val openSpring = SpringFloat.snappy(0.05f).apply { setTarget(1f) }
	protected val modalDepthSpring = SpringFloat.smooth(0f)

	protected var closing: Boolean = false
		private set
	private var beforeCloseDispatched: Boolean = false
	private var blurActive: Boolean = false
	private var latestBlurTarget: Int = 68
	private var lastFrameNanos: Long = System.nanoTime()

	/** 控制该屏幕关闭时是否播放退场动画（标题屏幕等根页面通常直接切换不退场）。 */
	protected open fun useExitAnimation(): Boolean = true

	/** 控制该屏幕处于菜单背景时是否绘制原版旋转 3D 全景。 */
	protected open fun renderPanoramaWhenOutOfLevel(): Boolean = true

	/** 控制哪些鼠标按键会被路由至 [onContentMouseClicked]（默认仅左键，管理页可扩展右键与侧键）。 */
	protected open fun acceptMouseButton(button: Int): Boolean = UiInput.isLeftButton(button)

	/** 每帧渲染前钩子（位于主题更新之后、内容绘制之前，适合执行延迟页面重建等逻辑）。 */
	protected open fun onBeforeRenderContent(dt: Float, reducedMotion: Boolean) {}

	override fun isBlurOverrideActive(): Boolean = blurActive && FancyConfig.blurEnabled

	override fun getDynamicBlurStrength(): Int =
		if (isBlurOverrideActive()) latestBlurTarget.coerceIn(0, 100) else 0

	override fun init() {
		super.init()
		blurActive = true
		closing = false
		beforeCloseDispatched = false
		latestBlurTarget = if (FancyConfig.blurEnabled) FancyConfig.blurStrength else 0
		BackdropBlurManager.attachScreenBlurProvider(this)

		if (FancyConfig.reducedMotion) {
			openSpring.snap(1f)
		} else {
			openSpring.snap(0.88f)
			openSpring.setTarget(1f)
		}
		lastFrameNanos = System.nanoTime()
		onInitContent()
	}

	override fun resize(width: Int, height: Int) {
		// 仅更新逻辑尺寸并重新排布，绝不调用 super.resize() 重入 init()/onInitContent() 以防重复建线程/重置状态
		this.width = width
		this.height = height
		onLayoutContent()
	}

	private fun dispatchBeforeCloseOnce() {
		if (beforeCloseDispatched) return
		beforeCloseDispatched = true
		onBeforeClose()
	}

	override fun onClose() {
		if (!shouldCloseOnEsc() && parentScreen == null) return
		if (FancyConfig.reducedMotion || !useExitAnimation()) {
			finishCloseImmediately()
			return
		}
		if (!closing) {
			closing = true
			overlays.dismissPopup()
			openSpring.setTarget(0f)
			dispatchBeforeCloseOnce()
		}
	}

	protected fun finishCloseImmediately() {
		closing = true
		blurActive = false
		BackdropBlurManager.detachScreenBlurProvider(this)
		overlays.dismissPopup(immediate = true)
		dispatchBeforeCloseOnce()
		minecraft.gui.setScreen(parentScreen)
	}

	override fun removed() {
		blurActive = false
		BackdropBlurManager.detachScreenBlurProvider(this)
		toasts.anchorBounds = null
		overlays.dismissPopup(immediate = true)
		super.removed()
	}

	protected fun createInteractionContext(): UiContext = UiContext(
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

	private fun stepDeltaSeconds(): Float {
		val now = System.nanoTime()
		val dt = ((now - lastFrameNanos) / 1_000_000_000.0).toFloat().coerceIn(0.001f, 0.05f)
		lastFrameNanos = now
		return dt
	}

	override fun extractBackground(gui: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, partialTick: Float) {
		latestBlurTarget = if (FancyConfig.blurEnabled) FancyConfig.blurStrength else 0
		blurActive = true
		if (minecraft.level == null && renderPanoramaWhenOutOfLevel()) {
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
		onBeforeRenderContent(dt, reduced)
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

		modalDepthSpring.setTarget(if (overlays.hasActivePopup) 1f else 0f)
		val modalDepth = modalDepthSpring.update(dt, reduced).coerceIn(0f, 1f)
		val alphaMul = openP.coerceIn(0f, 1f)

		onRenderContent(gui, ctx, openP, alphaMul, modalDepth, partialTick)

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
		if (!acceptMouseButton(button)) return super.mouseClicked(event, isDoubleClick)

		if (onContentMouseClicked(ctx, mouseX, mouseY, button)) {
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
		val handled = onContentMouseReleased(ctx, mouseX, mouseY, button)
		focusedNode = ctx.focusedNode
		return handled || super.mouseReleased(event)
	}

	override fun mouseDragged(event: MouseButtonEvent, dx: Double, dy: Double): Boolean {
		val mouseX = event.x
		val mouseY = event.y
		val button = event.button()
		val ctx = createInteractionContext()
		if (overlays.mouseDragged(ctx, mouseX, mouseY, button, dx, dy)) return true
		if (onContentMouseDragged(ctx, mouseX, mouseY, button, dx, dy)) return true
		return super.mouseDragged(event, dx, dy)
	}

	override fun mouseScrolled(mouseX: Double, mouseY: Double, hAmount: Double, vAmount: Double): Boolean {
		val ctx = createInteractionContext()
		if (overlays.mouseScrolled(ctx, mouseX, mouseY, hAmount, vAmount)) return true
		if (onContentMouseScrolled(ctx, mouseX, mouseY, hAmount, vAmount)) return true
		return super.mouseScrolled(mouseX, mouseY, hAmount, vAmount)
	}

	override fun keyPressed(event: KeyEvent): Boolean {
		if (closing) return true
		val ctx = createInteractionContext()
		if (overlays.keyPressed(ctx, event)) {
			focusedNode = ctx.focusedNode
			return true
		}
		if (onContentKeyPressed(ctx, event)) {
			focusedNode = ctx.focusedNode
			return true
		}
		if (event.isEscape && shouldCloseOnEsc()) {
			onClose()
			return true
		}
		return super.keyPressed(event)
	}

	override fun charTyped(event: CharacterEvent): Boolean {
		if (closing) return true
		val ctx = createInteractionContext()
		if (overlays.charTyped(ctx, event)) return true
		if (onContentCharTyped(ctx, event)) {
			focusedNode = ctx.focusedNode
			return true
		}
		return super.charTyped(event)
	}

	protected abstract fun onInitContent()
	protected abstract fun onLayoutContent()
	protected abstract fun onRenderContent(
		gui: GuiGraphicsExtractor,
		ctx: UiContext,
		openProgress: Float,
		alphaMul: Float,
		modalDepth: Float,
		partialTick: Float,
	)

	protected open fun onBeforeClose() {}
	protected open fun onContentMouseClicked(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean = false
	protected open fun onContentMouseReleased(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean = false
	protected open fun onContentMouseDragged(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int, dx: Double, dy: Double): Boolean = false
	protected open fun onContentMouseScrolled(ctx: UiContext, mouseX: Double, mouseY: Double, hAmount: Double, vAmount: Double): Boolean = false
	protected open fun onContentKeyPressed(ctx: UiContext, event: KeyEvent): Boolean = false
	protected open fun onContentCharTyped(ctx: UiContext, event: CharacterEvent): Boolean = false
}
