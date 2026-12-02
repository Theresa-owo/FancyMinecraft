package net.theresa.fancymc.layout

import net.minecraft.client.input.CharacterEvent
import net.minecraft.client.input.KeyEvent
import net.theresa.fancymc.animation.AnimatedFloat
import net.theresa.fancymc.animation.SpringFloat
import net.theresa.fancymc.config.FancyConfig
import net.theresa.fancymc.core.Rect
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiInput
import net.theresa.fancymc.core.UiNode
import net.theresa.fancymc.render.ColorUtil
import kotlin.math.abs
import kotlin.math.sign

/**
 * 现代桌面视口滚动容器：
 * - 内容视口严格裁剪至悬浮顶栏下沿（[topInset]），杜绝滚动卡片穿入顶栏文字背后或溢出窗体右上圆角；
 * - 悬浮胶囊滚动条位于右侧留白外沿，保证左右卡片边距 100% 对称；
 * - 支持 SDL 3 左键拖拽、物理弹簧惯性与可选橡皮筋回弹。
 */
class ScrollContainer(content: UiNode? = null) : UiNode() {
	var content: UiNode? = content
		private set

	private var paddingX = 16f
	private var paddingY = 11f
	private var topContentInset = 0f
	private var contentHeight = 0f
	private var targetScroll = 0f

	private val scrollSpring = SpringFloat.smooth(0f)
	private val overscrollSpring = SpringFloat.bouncy(0f)
	private val scrollbarHover = AnimatedFloat(0f, 14f)
	private val scrollbarVisibility = AnimatedFloat(0f, 9f)
	private var scrollActivityTimer = 0f

	private var draggingScrollbar = false
	private var dragOffsetY = 0f
	private var lastThumbRect = Rect.EMPTY
	private var lastTrackRect = Rect.EMPTY

	/** 当前平滑插值后的视觉滚动偏移量（供顶栏动态毛玻璃与柔雾强度使用）。 */
	val visualScrollOffset: Float
		get() = (scrollSpring.current + rubberBandOffset(overscrollSpring.current, bounds.height)).coerceAtLeast(0f)

	fun setContent(newContent: UiNode?): ScrollContainer = apply {
		content = newContent
		targetScroll = 0f
		scrollSpring.snap(0f)
		overscrollSpring.snap(0f)
		relayoutContent()
	}

	fun padding(padX: Float, padY: Float): ScrollContainer = apply {
		paddingX = padX.coerceAtLeast(0f)
		paddingY = padY.coerceAtLeast(0f)
		relayoutContent()
	}

	/**
	 * 设置顶部悬浮顶栏高度：内容起始于顶栏下方，滚动裁剪与点击命中均严格限定在顶栏底线之下。
	 */
	fun topInset(inset: Float): ScrollContainer = apply {
		topContentInset = inset.coerceAtLeast(0f)
		relayoutContent()
	}

	fun currentScrollOffset(): Float = targetScroll

	fun restoreScrollOffset(offset: Float) {
		targetScroll = offset.coerceAtLeast(0f)
		scrollSpring.snap(targetScroll)
		overscrollSpring.snap(0f)
		relayoutContent()
	}

	fun relayoutContent() {
		val node = content
		if (bounds.isEmpty || node == null) {
			contentHeight = 0f
			lastThumbRect = Rect.EMPTY
			lastTrackRect = Rect.EMPTY
			return
		}
		val contentW = (bounds.width - paddingX * 2f).coerceAtLeast(0f)
		val innerH = node.measureHeight(contentW)
		contentHeight = topContentInset + innerH + paddingY * 2f

		val max = maxScroll()
		targetScroll = targetScroll.coerceIn(0f, max)
		if (scrollSpring.current > max) {
			scrollSpring.snap(max)
		}
		val visualScroll = scrollSpring.current + rubberBandOffset(overscrollSpring.current, bounds.height)
		val y = bounds.y + topContentInset + paddingY - visualScroll
		node.layout(Rect(bounds.x + paddingX, y, contentW, innerH.coerceAtLeast(0f)))
		updateScrollbarGeometry()
	}

	override fun layout(bounds: Rect) {
		super.layout(bounds)
		relayoutContent()
	}

	private fun isInInteractiveViewport(mouseX: Double, mouseY: Double): Boolean =
		bounds.contains(mouseX, mouseY) && mouseY >= bounds.y + topContentInset

	override fun onRender(ctx: UiContext) {
		if (bounds.isEmpty) return

		scrollSpring.setTarget(targetScroll)
		overscrollSpring.setTarget(0f)
		val prevScroll = scrollSpring.current
		val prevOver = overscrollSpring.current
		val currScroll = scrollSpring.update(ctx.deltaSeconds, ctx.reducedMotion)
		val currOver = overscrollSpring.update(ctx.deltaSeconds, ctx.reducedMotion)

		if (abs(currScroll - prevScroll) > 0.03f || abs(currOver - prevOver) > 0.03f) {
			relayoutContent()
		} else {
			updateScrollbarGeometry()
		}

		if (scrollActivityTimer > 0f) {
			scrollActivityTimer = (scrollActivityTimer - ctx.deltaSeconds).coerceAtLeast(0f)
		}

		val r = ctx.renderer
		val t = ctx.theme

		content?.let { node ->
			// 裁剪严格起于悬浮顶栏下沿（bounds.y + topContentInset），彻底杜绝滚动卡片穿入顶栏文字背后或溢出窗口右上圆角
			val insideViewport = ctx.pointerAllowed && isInInteractiveViewport(ctx.mouseX, ctx.mouseY)
			val childCtx = ctx.withPointerAllowed(insideViewport)
			val clipH = (bounds.height - topContentInset).coerceAtLeast(0f)
			if (clipH > 0.5f) {
				r.pushScissor(Rect(bounds.x, bounds.y + topContentInset, bounds.width, clipH))
				node.render(childCtx)
				r.popScissor()
			}
		}

		if (maxScroll() > 1f && !lastTrackRect.isEmpty) {
			val hitZone = lastTrackRect.expand(4f, 0f)
			val nearRightEdge = ctx.pointerAllowed && bounds.contains(ctx.mouseX, ctx.mouseY) && ctx.mouseX >= bounds.right - 15.0
			val onTrack = ctx.pointerAllowed && (draggingScrollbar || hitZone.contains(ctx.mouseX, ctx.mouseY))
			scrollbarHover.setTarget(if (onTrack) 1f else 0f)
			val hover = scrollbarHover.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)

			// 静止且鼠标不在右侧感应带时平滑淡隐滚动条，保证内容区左右 16px 边距 100% 视觉对称
			val activeScroll = draggingScrollbar || nearRightEdge || scrollActivityTimer > 0f || !scrollSpring.isSettled
			scrollbarVisibility.setTarget(if (activeScroll) 1f else 0f)
			val visAlpha = scrollbarVisibility.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)
			if (visAlpha > 0.02f) {
				val barWidth = 4.2f + hover * 2.2f
				val barX = bounds.right - barWidth - 3.0f
				if (hover > 0.03f) {
					val railW = barWidth + 2.0f
					val railX = barX - 1.0f
					r.drawRoundedRect(
						railX,
						lastTrackRect.y,
						railW,
						lastTrackRect.height,
						railW * 0.5f,
						ColorUtil.withAlpha(t.textMuted, (22 * hover * visAlpha).toInt()),
					)
				}
				val thumbColor = ColorUtil.lerp(
					ColorUtil.withAlpha(t.textMuted, 138),
					ColorUtil.withAlpha(t.textSecondary, 220),
					maxOf(hover, if (draggingScrollbar) 1f else 0f),
				)
				r.drawRoundedRect(barX, lastThumbRect.y, barWidth, lastThumbRect.height, barWidth * 0.5f, ColorUtil.multiplyAlpha(thumbColor, visAlpha))
			}
		}
	}

	override fun mouseClicked(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		if (!visible || !enabled || !isInInteractiveViewport(mouseX, mouseY)) return false

		if (UiInput.isLeftButton(button) && maxScroll() > 1f && !lastTrackRect.isEmpty) {
			if (lastThumbRect.expand(5f, 3f).contains(mouseX, mouseY)) {
				draggingScrollbar = true
				dragOffsetY = mouseY.toFloat() - lastThumbRect.y
				scrollActivityTimer = 1.0f
				return true
			}
			if (lastTrackRect.expand(5f, 0f).contains(mouseX, mouseY)) {
				draggingScrollbar = true
				dragOffsetY = lastThumbRect.height * 0.5f
				scrollActivityTimer = 1.0f
				applyScrollbarDrag(mouseY.toFloat())
				return true
			}
		}

		return content?.mouseClicked(ctx, mouseX, mouseY, button) == true
	}

	override fun mouseReleased(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		val wasDragging = draggingScrollbar
		draggingScrollbar = false
		val childHandled = content?.mouseReleased(ctx, mouseX, mouseY, button) == true
		return super.mouseReleased(ctx, mouseX, mouseY, button) || wasDragging || childHandled
	}

	override fun mouseDragged(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int, dx: Double, dy: Double): Boolean {
		if (draggingScrollbar) {
			applyScrollbarDrag(mouseY.toFloat())
			return true
		}
		return content?.mouseDragged(ctx, mouseX, mouseY, button, dx, dy) == true
	}

	override fun mouseScrolled(ctx: UiContext, mouseX: Double, mouseY: Double, hAmount: Double, vAmount: Double): Boolean {
		if (!visible || !enabled || !bounds.contains(mouseX, mouseY)) return false
		if (content?.mouseScrolled(ctx, mouseX, mouseY, hAmount, vAmount) == true) return true
		val delta = -vAmount.toFloat() * 34f
		val max = maxScroll()
		scrollActivityTimer = 0.9f

		if (max > 0f) {
			val rawNext = targetScroll + delta
			when {
				rawNext < 0f -> {
					targetScroll = 0f
					if (FancyConfig.rubberBandScroll) {
						overscrollSpring.addVelocity((rawNext * 6.5f).coerceIn(-220f, 0f))
					}
				}
				rawNext > max -> {
					targetScroll = max
					if (FancyConfig.rubberBandScroll) {
						overscrollSpring.addVelocity(((rawNext - max) * 6.5f).coerceIn(0f, 220f))
					}
				}
				else -> targetScroll = rawNext
			}
			return true
		} else if (FancyConfig.rubberBandScroll && abs(delta) > 0.1f) {
			overscrollSpring.addVelocity((delta * 4.5f).coerceIn(-160f, 160f))
			return true
		}
		return false
	}

	override fun keyPressed(ctx: UiContext, event: KeyEvent): Boolean =
		content?.keyPressed(ctx, event) == true

	override fun charTyped(ctx: UiContext, event: CharacterEvent): Boolean =
		content?.charTyped(ctx, event) == true

	private fun applyScrollbarDrag(mouseY: Float) {
		val max = maxScroll()
		if (max <= 0f || lastTrackRect.height <= lastThumbRect.height) return
		val thumbTravel = lastTrackRect.height - lastThumbRect.height
		val localY = (mouseY - dragOffsetY - lastTrackRect.y).coerceIn(0f, thumbTravel)
		targetScroll = (localY / thumbTravel) * max
		scrollSpring.snap(targetScroll)
		overscrollSpring.snap(0f)
		relayoutContent()
	}

	private fun updateScrollbarGeometry() {
		val max = maxScroll()
		if (max <= 1f || contentHeight <= 0f) {
			lastTrackRect = Rect.EMPTY
			lastThumbRect = Rect.EMPTY
			return
		}
		val topStart = bounds.y + topContentInset + 6f
		val trackH = (bounds.bottom - 8f - topStart).coerceAtLeast(20f)
		val trackW = 10f
		val trackX = bounds.right - trackW - 2f
		lastTrackRect = Rect(trackX, topStart, trackW, trackH)

		val visibleH = (bounds.height - topContentInset).coerceAtLeast(32f)
		val scrollableTotalH = (contentHeight - topContentInset).coerceAtLeast(visibleH)
		val ratio = (visibleH / scrollableTotalH).coerceIn(0.18f, 0.62f)
		val overCompression = (abs(overscrollSpring.current) * 0.25f).coerceAtMost(trackH * 0.25f)
		val thumbH = (trackH * ratio - overCompression).coerceAtLeast(24f)
		val travel = (trackH - thumbH).coerceAtLeast(0f)
		val progress = (scrollSpring.current / max).coerceIn(0f, 1f)
		val thumbY = topStart + progress * travel
		lastThumbRect = Rect(trackX, thumbY, trackW, thumbH)
	}

	private fun maxScroll(): Float = (contentHeight - bounds.height).coerceAtLeast(0f)

	companion object {
		fun rubberBandOffset(overscroll: Float, dimension: Float, constant: Float = 0.55f): Float {
			if (dimension <= 1f || abs(overscroll) < 1e-4f) return 0f
			val d = dimension.coerceAtLeast(32f)
			val absX = abs(overscroll)
			val displacement = (constant * absX * d) / (d + constant * absX)
			return sign(overscroll) * displacement
		}
	}
}
