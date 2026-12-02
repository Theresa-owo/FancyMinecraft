package net.theresa.fancymc.font

import com.mojang.blaze3d.font.GlyphInfo
import com.mojang.blaze3d.platform.NativeImage
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.renderpearl.api.GpuFormat
import com.mojang.renderpearl.api.textures.AddressMode
import com.mojang.renderpearl.api.textures.FilterMode
import com.mojang.renderpearl.api.textures.GpuSampler
import com.mojang.renderpearl.api.textures.GpuTextureView
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.font.GlyphRenderTypes
import net.minecraft.client.gui.font.glyphs.BakedSheetGlyph
import net.minecraft.client.renderer.rendertype.RenderTypes
import net.minecraft.client.renderer.texture.AbstractTexture
import net.minecraft.resources.Identifier
import net.theresa.fancymc.config.ClarityMode
import java.util.OptionalDouble
import java.util.function.Supplier
import kotlin.math.round

/**
 * 自研 `2048×2048` `R8_UNORM` 高清字形 GPU 动态图集页。
 *
 * - **[ClarityMode.SUBPIXEL_4X_1X]**：1:1 物理像素尺寸配 4-Phase 亚像素相位，绑定 `FilterMode.NEAREST` 零二次模糊直出，
 *   配合自定义 [HdTextPipeline.GUI_HD_TEXT] 双极感知着色器呈现全系统最锐利且最匀称的汉字/英文排版；
 * - **[ClarityMode.MIPMAP_TRILINEAR]**：分配 3 级原生 GPU Mipmap（4px 整数对齐）与 4x 各向异性三线性采样器。
 */
class HdAtlasPage(
	val textureId: Identifier,
	val clarityMode: ClarityMode = ClarityMode.SUBPIXEL_4X_1X,
	val atlasSize: Int = DEFAULT_ATLAS_SIZE,
) : AbstractTexture() {

	val mipLevels: Int = if (clarityMode == ClarityMode.MIPMAP_TRILINEAR) MIP_LEVELS_TRILINEAR else 1
	private val alignUnit: Int = if (mipLevels > 1) 4 else 1
	private val glyphPad: Int = if (mipLevels > 1) 4 else 1

	private val packer = SkylineAtlasPacker(atlasSize, atlasSize)
	private val renderTypes = GlyphRenderTypes(
		RenderTypes.textGrayscale(textureId),
		RenderTypes.textGrayscaleSeeThrough(textureId),
		RenderTypes.textGrayscalePolygonOffset(textureId),
		HdTextPipeline.GUI_HD_TEXT,
	)
	private var ownedSampler: GpuSampler? = null

	private var level0Scratch = ByteArray(160 * 160)
	private var mipScratchA = ByteArray(80 * 80)
	private var mipScratchB = ByteArray(40 * 40)

	init {
		HdTextPipeline.ensureRegistered()
		val device = RenderSystem.getDevice()
		val gpuTex = device.createTexture(
			Supplier { textureId.toString() },
			7,
			GpuFormat.R8_UNORM,
			atlasSize,
			atlasSize,
			1,
			mipLevels,
		)
		this.texture = gpuTex

		val activeSampler = if (mipLevels > 1) {
			device.createSampler(
				AddressMode.CLAMP_TO_EDGE,
				AddressMode.CLAMP_TO_EDGE,
				FilterMode.LINEAR,
				FilterMode.LINEAR,
				4,
				OptionalDouble.empty(),
			).also { ownedSampler = it }
		} else {
			// 1:1 亚像素直出：物理网格点对点一一对应，禁止硬件二次线性插值糊边
			RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST)
		}
		this.sampler = activeSampler
		this.textureView = device.createTextureView(gpuTex)

		Minecraft.getInstance().textureManager.register(textureId, this)
	}

	val gpuTextureView: GpuTextureView
		get() = checkNotNull(this.textureView) { "HdAtlasPage GPU TextureView 尚未初始化" }

	val gpuSampler: GpuSampler
		get() = checkNotNull(this.sampler) { "HdAtlasPage GpuSampler 尚未初始化" }

	val allocatedCount: Int get() = packer.allocatedCount

	val occupancyRatio: Float get() = packer.occupancyRatio

	fun uploadAndBake(
		glyph: HdFontFace.RasterizedGlyph,
		effectiveScale: Float,
		guiScale: Int,
		baselineShift: Float,
		processor: GlyphAlphaProcessor,
	): BakedSheetGlyph? {
		val rawBytes = glyph.bitmapBytes ?: return null
		val bw = glyph.width
		val bh = glyph.height
		val paddedW = alignUp(bw + glyphPad * 2, alignUnit)
		val paddedH = alignUp(bh + glyphPad * 2, alignUnit)

		val slot = packer.allocate(paddedW, paddedH) ?: return null
		val gpuTex = this.texture ?: return null

		val l0Size = paddedW * paddedH
		if (level0Scratch.size < l0Size) {
			level0Scratch = ByteArray(l0Size * 2)
		}
		processor.processToPaddedBuffer(
			src = rawBytes,
			srcWidth = bw,
			srcHeight = bh,
			srcPitch = glyph.pitch,
			dst = level0Scratch,
			pad = glyphPad,
			dstWidth = paddedW,
			dstHeight = paddedH,
		)

		val encoder = RenderSystem.getDevice().createCommandEncoder()
		uploadMipRegion(encoder, gpuTex, level0Scratch, paddedW, paddedH, mipLevel = 0, dstX = slot.x, dstY = slot.y)

		if (mipLevels >= 2) {
			val l1Need = (paddedW / 2) * (paddedH / 2)
			if (mipScratchA.size < l1Need) mipScratchA = ByteArray(l1Need * 2)
			val (w1, h1) = processor.downsampleMipmap2x(level0Scratch, paddedW, paddedH, mipScratchA)
			uploadMipRegion(encoder, gpuTex, mipScratchA, w1, h1, mipLevel = 1, dstX = slot.x / 2, dstY = slot.y / 2)

			if (mipLevels >= 3) {
				val l2Need = (w1 / 2) * (h1 / 2)
				if (mipScratchB.size < l2Need) mipScratchB = ByteArray(l2Need * 2)
				val (w2, h2) = processor.downsampleMipmap2x(mipScratchA, w1, h1, mipScratchB)
				uploadMipRegion(encoder, gpuTex, mipScratchB, w2, h2, mipLevel = 2, dstX = slot.x / 4, dstY = slot.y / 4)
			}
		}

		val invSize = 1f / atlasSize.toFloat()
		val u0 = (slot.x + glyphPad).toFloat() * invSize
		val u1 = (slot.x + glyphPad + bw).toFloat() * invSize
		val v0 = (slot.y + glyphPad).toFloat() * invSize
		val v1 = (slot.y + glyphPad + bh).toFloat() * invSize

		val invScale = 1f / effectiveScale
		val left = glyph.bearingLeftPx * invScale
		// 将视觉基线严格量化到整数物理像素网格，避免 7.15 * guiScale = 21.45px 落入 NEAREST 半像素死区导致横画发虚
		val baseline = snapBaselineToPixelGrid(baselineShift, effectiveScale)
		val up = baseline - glyph.bearingTopPx * invScale
		val right = left + bw * invScale
		val down = up + bh * invScale
		val advance = (glyph.advancePx * invScale).coerceAtLeast(0f)

		// 阴影偏移采用紧贴笔画右下缘的整物理像素步长（1px@1080p/2K, 2px@4K），杜绝前景字与背景影脱节产生空心重影感
		val gScale = guiScale.coerceAtLeast(1).toFloat()
		val shadowOffset = (round(0.48f * gScale).coerceAtLeast(1f)) / gScale
		val boldOffset = (round(0.50f * gScale).coerceAtLeast(1f)) / gScale

		return BakedSheetGlyph(
			HdGlyphInfo(advance, boldOffset, shadowOffset),
			renderTypes,
			gpuTextureView,
			u0,
			u1,
			v0,
			v1,
			left,
			right,
			up,
			down,
		)
	}

	private fun uploadMipRegion(
		encoder: com.mojang.renderpearl.api.commands.CommandEncoder,
		gpuTex: com.mojang.renderpearl.api.textures.GpuTexture,
		data: ByteArray,
		w: Int,
		h: Int,
		mipLevel: Int,
		dstX: Int,
		dstY: Int,
	) {
		NativeImage(NativeImage.Format.LUMINANCE, w, h, false).use { uploadImg ->
			val pixelBytes = uploadImg.pixelBytes
			pixelBytes.position(0)
			pixelBytes.put(data, 0, w * h)
			pixelBytes.rewind()
			encoder.writeToTexture(gpuTex, uploadImg, mipLevel, 0, dstX, dstY)
		}
	}

	fun release() {
		Minecraft.getInstance().textureManager.release(textureId)
		ownedSampler?.let {
			runCatching { it.close() }
			ownedSampler = null
		}
		close()
	}

	private fun alignUp(value: Int, align: Int): Int =
		if (align <= 1) value else ((value + align - 1) / align) * align

	private class HdGlyphInfo(
		private val advance: Float,
		private val boldOffset: Float,
		private val shadowOffset: Float,
	) : GlyphInfo {
		override fun getAdvance(): Float = advance
		override fun getBoldOffset(): Float = boldOffset
		override fun getShadowOffset(): Float = shadowOffset
	}

	companion object {
		const val DEFAULT_ATLAS_SIZE = 2048
		const val MIP_LEVELS_TRILINEAR = 3

		/** 将基准视觉基线严格量化到当前物理缩放比例的整像素栅格上（6.85 逻辑像素匹配原版 8px 字面中心）。 */
		fun snapBaselineToPixelGrid(baselineShift: Float, effectiveScale: Float): Float {
			val safeScale = effectiveScale.coerceAtLeast(1f)
			return round((6.85f + baselineShift) * safeScale) / safeScale
		}
	}
}
