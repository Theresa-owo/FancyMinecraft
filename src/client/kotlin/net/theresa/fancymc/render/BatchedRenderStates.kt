package net.theresa.fancymc.render

import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.blaze3d.vertex.VertexConsumer
import com.mojang.renderpearl.api.pipeline.RenderPipeline
import com.mojang.renderpearl.api.textures.FilterMode
import com.mojang.renderpearl.api.textures.GpuTextureView
import net.minecraft.client.gui.font.TextRenderable
import net.minecraft.client.gui.navigation.ScreenRectangle
import net.minecraft.client.gui.render.TextureSetup
import net.minecraft.client.renderer.RenderPipelines
import net.minecraft.client.renderer.state.gui.GuiElementRenderState
import net.theresa.fancymc.font.HdFontEngine
import org.joml.Matrix3x2fc
import org.joml.Matrix4f
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * 单 Quad 纯色/四角渐变渲染状态。
 */
class SolidQuadRenderState(
	private val pose: Matrix3x2fc,
	private val x0: Float, private val y0: Float,
	private val x1: Float, private val y1: Float,
	private val x2: Float, private val y2: Float,
	private val x3: Float, private val y3: Float,
	private val c0: Int, private val c1: Int,
	private val c2: Int, private val c3: Int,
	private val scissorArea: ScreenRectangle?,
) : GuiElementRenderState {

	constructor(
		pose: Matrix3x2fc,
		x: Float, y: Float, w: Float, h: Float,
		topLeft: Int, topRight: Int, bottomRight: Int, bottomLeft: Int,
		scissorArea: ScreenRectangle?,
	) : this(
		pose, x, y, x, y + h, x + w, y + h, x + w, y,
		topLeft, bottomLeft, bottomRight, topRight, scissorArea,
	)

	private val computedBounds: ScreenRectangle? = computeRectBounds(
		pose, scissorArea, minOf(x0, x1, x2, x3), minOf(y0, y1, y2, y3), maxOf(x0, x1, x2, x3), maxOf(y0, y1, y2, y3),
	)

	override fun buildVertices(vertices: VertexConsumer) {
		vertices.addVertexWith2DPose(pose, x0, y0).setColor(c0)
		vertices.addVertexWith2DPose(pose, x1, y1).setColor(c1)
		vertices.addVertexWith2DPose(pose, x2, y2).setColor(c2)
		vertices.addVertexWith2DPose(pose, x3, y3).setColor(c3)
	}

	override fun pipeline(): RenderPipeline = RenderPipelines.GUI
	override fun textureSetup(): TextureSetup = TextureSetup.noTexture()
	override fun scissorArea(): ScreenRectangle? = scissorArea
	override fun bounds(): ScreenRectangle? = computedBounds
}

/**
 * 单 Quad 解析式 GPU SDF 渲染状态（4 顶点合批实现 Retina 级自然超椭圆填充、绝对等宽描边与高斯软阴影）。
 *
 * @param mode `0` = 超椭圆实心填充，`1` = 超椭圆描边，`2` = 标准圆角填充，`3` = 标准圆角描边，`4` = 高斯柔光阴影。
 */
class SdfShapeRenderState(
	private val pose: Matrix3x2fc,
	private val x: Float,
	private val y: Float,
	private val w: Float,
	private val h: Float,
	private val radius: Float,
	private val paramValue: Float,
	private val mode: Int,
	private val argb: Int,
	private val scissorArea: ScreenRectangle?,
) : GuiElementRenderState {

	private val computedBounds: ScreenRectangle? = computeRectBounds(pose, scissorArea, x, y, x + w, y + h)

	override fun buildVertices(vertices: VertexConsumer) {
		val packedParam = (paramValue * 100f).roundToInt().coerceIn(0, 32000)
		val packedMode = mode.coerceIn(0, 16)
		emitSdfQuad(vertices, pose, x, y, w, h, argb, packedParam, packedMode, radius)
	}

	override fun pipeline(): RenderPipeline = UiShaders.GUI_SDF_SHAPE
	override fun textureSetup(): TextureSetup = TextureSetup.noTexture()
	override fun scissorArea(): ScreenRectangle? = scissorArea
	override fun bounds(): ScreenRectangle? = computedBounds
}

/**
 * 单 Quad 窗体局部高斯毛玻璃 / 云母表面渲染状态。
 *
 * 采样离屏 4-Pass 真高斯模糊纹理 `fancyminecraft:backdrop` 并按解析超椭圆 SDF 精确裁切，
 * 窗体外部游戏世界保持 100% 原始清晰。
 */
class FrostedSurfaceRenderState(
	private val textureSetup: TextureSetup,
	private val pose: Matrix3x2fc,
	private val x: Float,
	private val y: Float,
	private val w: Float,
	private val h: Float,
	private val radius: Float,
	private val tintArgb: Int,
	private val masterAlpha: Float,
	private val materialMode: Int,
	private val scissorArea: ScreenRectangle?,
) : GuiElementRenderState {

	private val computedBounds: ScreenRectangle? = computeRectBounds(pose, scissorArea, x, y, x + w, y + h)

	override fun buildVertices(vertices: VertexConsumer) {
		val packedAlpha = (masterAlpha.coerceIn(0f, 1f) * 100f).roundToInt().coerceIn(0, 100)
		val packedMode = materialMode.coerceIn(0, 4)
		emitSdfQuad(vertices, pose, x, y, w, h, tintArgb, packedAlpha, packedMode, radius)
	}

	override fun pipeline(): RenderPipeline = UiShaders.GUI_FROSTED_SURFACE
	override fun textureSetup(): TextureSetup = textureSetup
	override fun scissorArea(): ScreenRectangle? = scissorArea
	override fun bounds(): ScreenRectangle? = computedBounds
}

/**
 * 单 Quad Mega-Atlas 图块渲染状态（20 枚解析 SDF 矢量图标、圆形、圆环、径向阴影与彩虹自动色环）。
 */
class TexturedQuadRenderState(
	private val textureSetup: TextureSetup,
	private val pose: Matrix3x2fc,
	private val x0: Float, private val y0: Float,
	private val x1: Float, private val y1: Float,
	private val u0: Float, private val v0: Float,
	private val u1: Float, private val v1: Float,
	private val color: Int,
	private val scissorArea: ScreenRectangle?,
) : GuiElementRenderState {

	private val computedBounds: ScreenRectangle? = computeRectBounds(pose, scissorArea, x0, y0, x1, y1)

	override fun buildVertices(vertices: VertexConsumer) {
		vertices.addVertexWith2DPose(pose, x0, y0).setUv(u0, v0).setColor(color)
		vertices.addVertexWith2DPose(pose, x0, y1).setUv(u0, v1).setColor(color)
		vertices.addVertexWith2DPose(pose, x1, y1).setUv(u1, v1).setColor(color)
		vertices.addVertexWith2DPose(pose, x1, y0).setUv(u1, v0).setColor(color)
	}

	override fun pipeline(): RenderPipeline = RenderPipelines.GUI_TEXTURED
	override fun textureSetup(): TextureSetup = textureSetup
	override fun scissorArea(): ScreenRectangle? = scissorArea
	override fun bounds(): ScreenRectangle? = computedBounds
}

/**
 * 整行同图集页的多字号合批文字 RenderState。
 */
class StyledStringRenderState(
	private val pose: Matrix3x2fc,
	private val pipeline: RenderPipeline,
	private val textureView: GpuTextureView,
	private val glyphs: List<TextRenderable.Styled>,
	private val minX: Float,
	private val minY: Float,
	private val maxX: Float,
	private val maxY: Float,
	private val scissorArea: ScreenRectangle?,
) : GuiElementRenderState {

	private val computedBounds: ScreenRectangle? = computeRectBounds(pose, scissorArea, minX, minY, maxX, maxY)

	override fun buildVertices(vertices: VertexConsumer) {
		val mat = Matrix4f().mul(pose)
		for (i in glyphs.indices) {
			glyphs[i].render(mat, vertices, 15728880, true)
		}
	}

	override fun pipeline(): RenderPipeline = pipeline

	override fun textureSetup(): TextureSetup {
		val hdSampler = HdFontEngine.getHdSampler(textureView)
			?: RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST)
		return TextureSetup.singleTextureWithLightmap(textureView, hdSampler)
	}

	override fun scissorArea(): ScreenRectangle? = scissorArea
	override fun bounds(): ScreenRectangle? = computedBounds
}

private fun emitSdfQuad(
	vertices: VertexConsumer,
	pose: Matrix3x2fc,
	x: Float,
	y: Float,
	w: Float,
	h: Float,
	color: Int,
	uv1x: Int,
	uv1y: Int,
	radius: Float,
) {
	vertices.addVertexWith2DPose(pose, x, y).setColor(color).setUv(0f, 0f).setUv1(uv1x, uv1y).setUv3(w, h).setLineWidth(radius)
	vertices.addVertexWith2DPose(pose, x, y + h).setColor(color).setUv(0f, h).setUv1(uv1x, uv1y).setUv3(w, h).setLineWidth(radius)
	vertices.addVertexWith2DPose(pose, x + w, y + h).setColor(color).setUv(w, h).setUv1(uv1x, uv1y).setUv3(w, h).setLineWidth(radius)
	vertices.addVertexWith2DPose(pose, x + w, y).setColor(color).setUv(w, 0f).setUv1(uv1x, uv1y).setUv3(w, h).setLineWidth(radius)
}

internal fun computeRectBounds(
	pose: Matrix3x2fc,
	scissorArea: ScreenRectangle?,
	minX: Float,
	minY: Float,
	maxX: Float,
	maxY: Float,
): ScreenRectangle? {
	val x0 = floor(minX).toInt()
	val y0 = floor(minY).toInt()
	val x1 = ceil(maxX).toInt()
	val y1 = ceil(maxY).toInt()
	if (x1 <= x0 || y1 <= y0) return null
	val raw = ScreenRectangle(x0, y0, x1 - x0, y1 - y0).transformMaxBounds(pose)
	return if (scissorArea != null) scissorArea.intersection(raw) else raw
}
