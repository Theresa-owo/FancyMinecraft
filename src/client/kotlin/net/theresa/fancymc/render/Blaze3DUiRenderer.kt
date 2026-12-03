package net.theresa.fancymc.render

import com.mojang.renderpearl.api.pipeline.RenderPipeline
import com.mojang.renderpearl.api.textures.GpuTextureView
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GlyphSource
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.font.TextRenderable
import net.minecraft.client.gui.navigation.ScreenRectangle
import net.minecraft.client.renderer.state.gui.GuiElementRenderState
import net.minecraft.network.chat.FontDescription
import net.minecraft.network.chat.Style
import net.theresa.fancymc.config.ClarityMode
import net.theresa.fancymc.core.Rect
import net.theresa.fancymc.font.HdFontConfig
import net.theresa.fancymc.config.FancyConfig
import net.theresa.fancymc.config.WindowMaterial
import net.theresa.fancymc.font.HdFontEngine
import net.theresa.fancymc.mixin.accessor.FontAccessor
import org.joml.Matrix3x2f
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.round

/**
 * 基于 Minecraft 26.3 Blaze3D 的解析式 GPU SDF + 窗体局部毛玻璃/云母 + Mega-Atlas 2D 渲染器。
 *
 * - 所有圆角/超椭圆填充、绝对等宽描边与高斯投影全部由 4 顶点 [SdfShapeRenderState] 在片元实时解析求值，
 *   任何尺寸、任何半径下均呈现绝对自然丝滑的连续曲率圆角（零 9-Slice 拉伸畸变）；
 * - 窗体、侧栏、弹出浮窗与通知条支持 [drawFrostedRect] 实时屏幕空间采样离屏真高斯模糊纹理；
 * - 文本统一采用 4-Phase 整物理像素直出合批渲染，彻底消除矩阵小数平移导致的发糊。
 */
class Blaze3DUiRenderer(
	private val graphics: GuiGraphicsExtractor,
	private val font: Font,
) : UiRenderer {

	init {
		UiShaders.ensureRegistered()
		UiMegaAtlas.ensureInitialized()
	}

	override fun drawRect(x: Float, y: Float, w: Float, h: Float, argb: Int) {
		if (w <= 0f || h <= 0f || ColorUtil.alpha(argb) == 0 || isScissorEmpty()) return
		submitElement(SolidQuadRenderState(currentPose(), x, y, w, h, argb, argb, argb, argb, currentScissor()))
	}

	override fun drawGradientRect(
		x: Float,
		y: Float,
		w: Float,
		h: Float,
		topLeft: Int,
		topRight: Int,
		bottomRight: Int,
		bottomLeft: Int,
	) {
		if (w <= 0f || h <= 0f || isScissorEmpty()) return
		if (ColorUtil.alpha(topLeft) == 0 && ColorUtil.alpha(topRight) == 0 &&
			ColorUtil.alpha(bottomRight) == 0 && ColorUtil.alpha(bottomLeft) == 0
		) {
			return
		}
		submitElement(SolidQuadRenderState(currentPose(), x, y, w, h, topLeft, topRight, bottomRight, bottomLeft, currentScissor()))
	}

	override fun drawRoundedRect(x: Float, y: Float, w: Float, h: Float, radius: Float, argb: Int) {
		if (w <= 0f || h <= 0f || ColorUtil.alpha(argb) == 0 || isScissorEmpty()) return
		val r = radius.coerceIn(0f, minOf(w, h) * 0.5f)
		if (r <= 0.25f) {
			drawRect(x, y, w, h, argb)
			return
		}
		submitElement(SdfShapeRenderState(currentPose(), x, y, w, h, r, 0f, mode = 2, argb = argb, scissorArea = currentScissor()))
	}

	override fun drawSquircleRect(x: Float, y: Float, w: Float, h: Float, radius: Float, argb: Int) {
		if (w <= 0f || h <= 0f || ColorUtil.alpha(argb) == 0 || isScissorEmpty()) return
		val r = radius.coerceIn(0f, minOf(w, h) * 0.5f)
		if (r <= 0.25f) {
			drawRect(x, y, w, h, argb)
			return
		}
		submitElement(SdfShapeRenderState(currentPose(), x, y, w, h, r, 0f, mode = 0, argb = argb, scissorArea = currentScissor()))
	}

	override fun drawRoundedBorder(x: Float, y: Float, w: Float, h: Float, radius: Float, thickness: Float, argb: Int) {
		if (w <= 0f || h <= 0f || thickness <= 0f || ColorUtil.alpha(argb) == 0 || isScissorEmpty()) return
		val r = radius.coerceIn(0f, minOf(w, h) * 0.5f)
		submitElement(SdfShapeRenderState(currentPose(), x, y, w, h, r, thickness, mode = 3, argb = argb, scissorArea = currentScissor()))
	}

	override fun drawSquircleBorder(x: Float, y: Float, w: Float, h: Float, radius: Float, thickness: Float, argb: Int) {
		if (w <= 0f || h <= 0f || thickness <= 0f || ColorUtil.alpha(argb) == 0 || isScissorEmpty()) return
		val r = radius.coerceIn(0f, minOf(w, h) * 0.5f)
		submitElement(SdfShapeRenderState(currentPose(), x, y, w, h, r, thickness, mode = 1, argb = argb, scissorArea = currentScissor()))
	}

	override fun drawLitSquircleBorder(x: Float, y: Float, w: Float, h: Float, radius: Float, thickness: Float, argb: Int) {
		if (w <= 0f || h <= 0f || thickness <= 0f || ColorUtil.alpha(argb) == 0 || isScissorEmpty()) return
		val r = radius.coerceIn(0f, minOf(w, h) * 0.5f)
		submitElement(SdfShapeRenderState(currentPose(), x, y, w, h, r, thickness, mode = 5, argb = argb, scissorArea = currentScissor()))
	}

	override fun drawFrostedRect(
		x: Float,
		y: Float,
		w: Float,
		h: Float,
		radius: Float,
		tintArgb: Int,
		masterAlpha: Float,
		materialMode: Int,
	) {
		if (w <= 0f || h <= 0f || masterAlpha <= 0.01f || isScissorEmpty()) return
		val frostedReady = BackdropBlurManager.isBackdropExpectedActive()
		val setup = if (frostedReady) BackdropBlurManager.textureSetupOrNull() else null
		if (setup == null) {
			drawSquircleRect(x, y, w, h, radius, ColorUtil.multiplyAlpha(tintArgb, masterAlpha))
			return
		}
		val r = radius.coerceIn(0f, minOf(w, h) * 0.5f)
		submitElement(
			FrostedSurfaceRenderState(
				textureSetup = setup,
				pose = currentPose(),
				x = x,
				y = y,
				w = w,
				h = h,
				radius = r,
				tintArgb = tintArgb,
				masterAlpha = masterAlpha,
				materialMode = materialMode,
				scissorArea = currentScissor(),
			)
		)
	}

	override fun drawHairline(x: Float, y: Float, w: Float, h: Float, argb: Int) =
		drawRect(x, y, w, h, argb)

	override fun drawShadow(x: Float, y: Float, w: Float, h: Float, radius: Float, spread: Float, argb: Int) {
		if (w <= 0f || h <= 0f || spread <= 0.25f || ColorUtil.alpha(argb) == 0 || isScissorEmpty()) return
		val blur = spread.coerceAtLeast(0.8f)
		submitElement(
			SdfShapeRenderState(
				pose = currentPose(),
				x = x - blur,
				y = y - blur,
				w = w + blur * 2f,
				h = h + blur * 2f,
				radius = radius.coerceIn(0f, minOf(w, h) * 0.5f),
				paramValue = blur,
				mode = 4,
				argb = argb,
				scissorArea = currentScissor(),
			)
		)
	}

	override fun drawElevationShadow(x: Float, y: Float, w: Float, h: Float, radius: Float, elevation: Float, argb: Int) {
		if (w <= 0f || h <= 0f || elevation <= 0.25f || ColorUtil.alpha(argb) == 0 || isScissorEmpty()) return
		val baseAlpha = ColorUtil.alpha(argb)
		// 广域漫射柔阴影 + 紧贴底部接触阴影（均为 GPU 解析高斯衰减，零方框边界）
		val ambSpread = (elevation * 1.15f).coerceAtLeast(2f)
		val ambCol = ColorUtil.withAlpha(argb, (baseAlpha * 0.65f).toInt().coerceIn(0, 255))
		drawShadow(x, y + elevation * 0.28f, w, h, radius, ambSpread, ambCol)

		val conSpread = (elevation * 0.36f).coerceAtLeast(1.6f)
		val conCol = ColorUtil.withAlpha(argb, (baseAlpha * 0.48f).toInt().coerceIn(0, 255))
		drawShadow(x, y + elevation * 0.08f, w, h, radius, conSpread, conCol)
	}

	override fun drawCircle(cx: Float, cy: Float, radius: Float, argb: Int) {
		if (radius <= 0f || ColorUtil.alpha(argb) == 0 || isScissorEmpty()) return
		val d = radius * 2f
		submitElement(SdfShapeRenderState(currentPose(), cx - radius, cy - radius, d, d, radius, 0f, mode = 2, argb = argb, scissorArea = currentScissor()))
	}

	override fun drawRing(cx: Float, cy: Float, radius: Float, argb: Int) {
		if (radius <= 0f || ColorUtil.alpha(argb) == 0 || isScissorEmpty()) return
		val d = radius * 2f
		submitElement(SdfShapeRenderState(currentPose(), cx - radius, cy - radius, d, d, radius, 0.9f, mode = 3, argb = argb, scissorArea = currentScissor()))
	}

	override fun drawCircleShadow(cx: Float, cy: Float, radius: Float, argb: Int) =
		drawAtlasSprite(UiMegaAtlasLayout.CIRCLE_SHADOW, cx, cy, radius, argb)

	override fun drawMulticolorRing(cx: Float, cy: Float, radius: Float, argb: Int) =
		drawAtlasSprite(UiMegaAtlasLayout.MULTICOLOR_RING, cx, cy, radius + 0.35f, argb)

	override fun drawIcon(icon: UiIcon, cx: Float, cy: Float, size: Float, argb: Int) {
		if (size <= 0f || ColorUtil.alpha(argb) == 0 || isScissorEmpty()) return
		val reg = UiMegaAtlasLayout.ICON_REGIONS[icon] ?: return
		val half = size * 0.5f
		submitElement(
			TexturedQuadRenderState(
				UiMegaAtlas.textureSetup(), currentPose(),
				cx - half, cy - half, cx + half, cy + half,
				reg.u0, reg.v0, reg.u1, reg.v1, argb, currentScissor(),
			)
		)
	}

	private fun drawAtlasSprite(reg: UiMegaAtlasLayout.Region, cx: Float, cy: Float, r: Float, argb: Int) {
		if (r <= 0f || ColorUtil.alpha(argb) == 0 || isScissorEmpty()) return
		submitElement(
			TexturedQuadRenderState(
				UiMegaAtlas.textureSetup(), currentPose(),
				cx - r, cy - r, cx + r, cy + r,
				reg.u0, reg.v0, reg.u1, reg.v1, argb, currentScissor(),
			)
		)
	}

	/**
	 * 实时通过 [Font] 的 [Font.Provider] 查询当前最新存活的默认原版回退源（自动解包代理层），
	 * 彻底杜绝资源包重载或语言切换后仍引用已关闭旧 `FontSet` 导致 `Texture does not exist` 崩溃。
	 */
	private fun resolveLiveFallbackSource(): GlyphSource? {
		val live = runCatching {
			val provider = ((font as Any) as FontAccessor).`fancymc$getProvider`()
			HdFontEngine.unwrapFallbackSource(provider.glyphs(FontDescription.DEFAULT))
		}.getOrNull()
		return live ?: HdFontEngine.getDefaultFallbackSource()
	}

	override fun drawText(text: String, x: Float, y: Float, argb: Int, shadow: Boolean) {
		if (text.isEmpty() || ColorUtil.alpha(argb) <= 3 || isScissorEmpty()) return
		if (HdFontConfig.enabled && resolveLiveFallbackSource() != null && !text.contains('§')) {
			drawStyledTextInternal(text, x, y, TextStyle.BODY, argb, shadow)
			return
		}

		val gScale = Minecraft.getInstance().window.guiScale.coerceAtLeast(1).toFloat()
		val snappedX = if (HdFontConfig.enabled && HdFontConfig.clarityMode == ClarityMode.SUBPIXEL_4X_1X) round(x * gScale) / gScale else x
		val snappedY = if (HdFontConfig.enabled && HdFontConfig.clarityMode == ClarityMode.SUBPIXEL_4X_1X) round(y * gScale) / gScale else y
		val ix = floor(snappedX).toInt()
		val iy = floor(snappedY).toInt()
		val fracX = snappedX - ix
		val fracY = snappedY - iy
		if (abs(fracX) > 0.002f || abs(fracY) > 0.002f) {
			graphics.pose().pushMatrix()
			graphics.pose().translate(fracX, fracY)
			graphics.text(font, text, ix, iy, argb, shadow)
			graphics.pose().popMatrix()
		} else {
			graphics.text(font, text, ix, iy, argb, shadow)
		}
	}

	override fun drawCenteredText(text: String, centerX: Float, y: Float, argb: Int, shadow: Boolean) {
		if (text.isEmpty()) return
		drawText(text, centerX - textWidth(text) * 0.5f, y, argb, shadow)
	}

	override fun textWidth(text: String): Float = font.width(text).toFloat()

	override fun lineHeight(): Float = font.lineHeight.toFloat()

	override fun drawStyledText(text: String, x: Float, y: Float, style: TextStyle, argb: Int, shadow: Boolean) {
		if (text.isEmpty() || ColorUtil.alpha(argb) <= 3 || isScissorEmpty()) return
		if (style == TextStyle.BODY && text.contains('§')) {
			drawText(text, x, y, argb, shadow)
			return
		}
		drawStyledTextInternal(text, x, y, style, argb, shadow)
	}

	private fun drawStyledTextInternal(text: String, x: Float, y: Float, style: TextStyle, argb: Int, shadow: Boolean) {
		val fallback = resolveLiveFallbackSource()
		if (!HdFontConfig.enabled || fallback == null) {
			if (style == TextStyle.BODY) {
				graphics.text(font, text, floor(x).toInt(), floor(y).toInt(), argb, shadow)
				return
			}
			val ratio = style.ptScale / TextStyle.BODY.ptScale
			pushPose()
			translate(x, y)
			scale(ratio, ratio)
			graphics.text(font, text, 0, 0, argb, shadow)
			popPose()
			return
		}

		val subpixelEnabled = HdFontConfig.clarityMode == ClarityMode.SUBPIXEL_4X_1X
		val gScale = Minecraft.getInstance().window.guiScale.coerceAtLeast(1).toFloat()
		var cursorX = x
		val opticalDeltaY = HdFontEngine.getOpticalCenterOffsetY(style, styledLineHeight(style))
		val baseY = if (subpixelEnabled) round((y + opticalDeltaY) * gScale) / gScale else (y + opticalDeltaY)
		val shadowColor = if (shadow) {
			ColorUtil.argb(
				ColorUtil.alpha(argb),
				ColorUtil.red(argb) shr 2,
				ColorUtil.green(argb) shr 2,
				ColorUtil.blue(argb) shr 2,
			)
		} else {
			0
		}

		val pose = currentPose()
		val scissor = currentScissor()

		var batchPipeline: RenderPipeline? = null
		var batchView: GpuTextureView? = null
		val batchList = ArrayList<TextRenderable.Styled>(text.length)
		var bMinX = Float.POSITIVE_INFINITY
		var bMinY = Float.POSITIVE_INFINITY
		var bMaxX = Float.NEGATIVE_INFINITY
		var bMaxY = Float.NEGATIVE_INFINITY

		fun flushBatch() {
			val p = batchPipeline
			val v = batchView
			if (p != null && v != null && batchList.isNotEmpty() && bMaxX > bMinX && bMaxY > bMinY) {
				submitElement(
					StyledStringRenderState(
						pose = pose,
						pipeline = p,
						textureView = v,
						glyphs = ArrayList(batchList),
						minX = bMinX,
						minY = bMinY,
						maxX = bMaxX,
						maxY = bMaxY,
						scissorArea = scissor,
					)
				)
			}
			batchList.clear()
			batchPipeline = null
			batchView = null
			bMinX = Float.POSITIVE_INFINITY
			bMinY = Float.POSITIVE_INFINITY
			bMaxX = Float.NEGATIVE_INFINITY
			bMaxY = Float.NEGATIVE_INFINITY
		}

		var idx = 0
		val len = text.length
		while (idx < len) {
			val cp = Character.codePointAt(text, idx)
			idx += Character.charCount(cp)

			val physX = cursorX * gScale
			val snappedPhys = floor(physX + 0.125f)
			val frac = physX - snappedPhys
			val phase = if (subpixelEnabled) ((frac * 4f + 0.5f).toInt().coerceIn(0, 3)) else 0
			val drawX = if (subpixelEnabled) snappedPhys / gScale else cursorX

			val baked = HdFontEngine.getStyledGlyph(cp, style, phase, fallback)
			val info = baked.info()
			val advance = info.getAdvance(false)

			if (!Character.isWhitespace(cp)) {
				val shadowOffset = if (shadow) info.shadowOffset else 0f
				val renderable = baked.createGlyph(drawX, baseY, argb, shadowColor, Style.EMPTY, 0f, shadowOffset)
				if (renderable != null) {
					val rPipeline = renderable.guiPipeline()
					val rView = renderable.textureView()
					if (batchPipeline != null && (batchPipeline !== rPipeline || batchView !== rView)) {
						flushBatch()
					}
					batchPipeline = rPipeline
					batchView = rView
					batchList.add(renderable)
					bMinX = minOf(bMinX, renderable.left())
					bMinY = minOf(bMinY, renderable.top())
					bMaxX = maxOf(bMaxX, renderable.right())
					bMaxY = maxOf(bMaxY, renderable.bottom())
				}
			}
			cursorX += advance
		}
		flushBatch()
	}

	override fun drawCenteredStyledText(text: String, centerX: Float, y: Float, style: TextStyle, argb: Int, shadow: Boolean) {
		if (text.isEmpty()) return
		drawStyledText(text, centerX - styledTextWidth(text, style) * 0.5f, y, style, argb, shadow)
	}

	override fun styledTextWidth(text: String, style: TextStyle): Float {
		if (text.isEmpty()) return 0f
		val fallback = resolveLiveFallbackSource()
		if (!HdFontConfig.enabled || fallback == null || (style == TextStyle.BODY && text.contains('§'))) {
			return if (style == TextStyle.BODY) {
				textWidth(text)
			} else {
				textWidth(text) * (style.ptScale / TextStyle.BODY.ptScale)
			}
		}
		var w = 0f
		var idx = 0
		val len = text.length
		while (idx < len) {
			val cp = Character.codePointAt(text, idx)
			idx += Character.charCount(cp)
			w += HdFontEngine.getStyledGlyph(cp, style, 0, fallback).info().getAdvance(false)
		}
		return w
	}

	override fun styledLineHeight(style: TextStyle): Float =
		lineHeight() * (style.ptScale / TextStyle.BODY.ptScale)

	override fun pushScissor(rect: Rect) {
		val x0 = floor(rect.x).toInt()
		val y0 = floor(rect.y).toInt()
		val x1 = ceil(rect.right).toInt().coerceAtLeast(x0)
		val y1 = ceil(rect.bottom).toInt().coerceAtLeast(y0)
		graphics.enableScissor(x0, y0, x1, y1)
	}

	override fun popScissor() {
		graphics.disableScissor()
	}

	override fun pushPose() {
		graphics.pose().pushMatrix()
	}

	override fun translate(dx: Float, dy: Float) {
		graphics.pose().translate(dx, dy)
	}

	override fun scale(sx: Float, sy: Float) {
		graphics.pose().scale(sx, sy)
	}

	override fun popPose() {
		graphics.pose().popMatrix()
	}

	private fun submitElement(element: GuiElementRenderState) {
		val s = element.scissorArea()
		if (s != null && isRectCulled(s)) return
		val b = element.bounds() ?: return
		if (b.width <= 0 || b.height <= 0) return
		graphics.guiRenderState.addGuiElement(element)
	}

	private fun isScissorEmpty(): Boolean {
		val s = graphics.scissorStack.peek() ?: return false
		return isRectCulled(s)
	}

	private fun isRectCulled(rect: ScreenRectangle): Boolean {
		if (rect.width <= 0 || rect.height <= 0) return true
		val window = Minecraft.getInstance().window
		val scale = window.guiScale
		val pxLeft = maxOf(0, rect.left() * scale)
		val pxTop = maxOf(0, rect.top() * scale)
		val pxRight = minOf(rect.right() * scale, window.width)
		val pxBottom = minOf(rect.bottom() * scale, window.height)
		return pxRight <= pxLeft || pxBottom <= pxTop
	}

	private fun currentPose(): Matrix3x2f = Matrix3x2f(graphics.pose())

	private fun currentScissor(): ScreenRectangle? = graphics.scissorStack.peek()
}
