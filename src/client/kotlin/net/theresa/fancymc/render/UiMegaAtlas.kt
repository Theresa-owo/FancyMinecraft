package net.theresa.fancymc.render

import com.mojang.blaze3d.platform.NativeImage
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.renderpearl.api.textures.FilterMode
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.render.TextureSetup
import net.minecraft.client.renderer.texture.DynamicTexture
import net.minecraft.resources.Identifier
import java.util.EnumMap
import java.util.function.Supplier
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * [UiMegaAtlas] 纯数学区域索引表（完全脱离 GPU 环境，可在单元测试中校验各槽位零重叠与边界合法性）。
 *
 * 全 UI 系统（9-Slice 圆角/超椭圆填充、闭环超椭圆空心描边、软阴影、圆形径向阴影、彩虹强调环与解析 SDF 图标）
 * 共用同一张 `1024×1024` 2 的幂次方纹理（预留 `14×9 = 126` 枚图标槽位），彻底消除多纹理断批 DrawCall 切换。
 */
object UiMegaAtlasLayout {
	const val ATLAS_W = 1024
	const val ATLAS_H = 1024

	const val SQUIRCLE_TEX_SIZE = 160
	const val SQUIRCLE_RADIUS_PX = 40
	const val SQUIRCLE_SLICE_PX = 64

	const val ROUNDED_TEX_SIZE = 128
	const val ROUNDED_CORNER_PX = 48

	const val SHADOW_TEX_SIZE = 160
	const val SHADOW_SLICE_PX = 64

	const val CIRCLE_TEX_SIZE = 128
	const val RADIAL_SIZE = 96
	const val ICON_SIZE = 64
	const val ICON_STRIDE = 72
	const val ICON_COLS = 14
	const val ICON_ROWS = 9
	const val ICON_START_Y = 320
	const val MAX_ICON_SLOTS = ICON_COLS * ICON_ROWS

	data class Region(val px: Int, val py: Int, val w: Int, val h: Int) {
		val u0: Float get() = px.toFloat() / ATLAS_W
		val v0: Float get() = py.toFloat() / ATLAS_H
		val u1: Float get() = (px + w).toFloat() / ATLAS_W
		val v1: Float get() = (py + h).toFloat() / ATLAS_H
		val uvSpanU: Float get() = w.toFloat() / ATLAS_W
		val uvSpanV: Float get() = h.toFloat() / ATLAS_H
	}

	val SQUIRCLE_FILLED = Region(4, 4, 160, 160)
	val SQUIRCLE_BORDER = Region(172, 4, 160, 160)
	val SOFT_SHADOW = Region(340, 4, 160, 160)
	val ROUNDED_FILLED = Region(508, 4, 128, 128)
	val ROUNDED_BORDER = Region(644, 4, 128, 128)
	val CIRCLE = Region(780, 4, 128, 128)

	val RING = Region(4, 176, 128, 128)
	val CIRCLE_SHADOW = Region(140, 176, 96, 96)
	val MULTICOLOR_RING = Region(244, 176, 96, 96)

	fun iconRegionForSlot(slotIndex: Int): Region {
		require(slotIndex in 0 until MAX_ICON_SLOTS) { "图标槽位索引越界: $slotIndex / $MAX_ICON_SLOTS" }
		val col = slotIndex % ICON_COLS
		val row = slotIndex / ICON_COLS
		return Region(4 + col * ICON_STRIDE, ICON_START_Y + row * ICON_STRIDE, ICON_SIZE, ICON_SIZE)
	}

	val ICON_REGIONS: Map<UiIcon, Region> = EnumMap<UiIcon, Region>(UiIcon::class.java).apply {
		for ((idx, icon) in UiIcon.entries.withIndex()) {
			put(icon, iconRegionForSlot(idx))
		}
	}

	fun allRegions(): List<Region> = listOf(
		SQUIRCLE_FILLED,
		SQUIRCLE_BORDER,
		SOFT_SHADOW,
		ROUNDED_FILLED,
		ROUNDED_BORDER,
		CIRCLE,
		RING,
		CIRCLE_SHADOW,
		MULTICOLOR_RING,
	) + ICON_REGIONS.values
}

/**
 * 运行期 `1024×1024` 4x SSAA UI 统一纹理图集烘焙器与单实例 [TextureSetup] 缓存。
 */
object UiMegaAtlas {
	private var initialized = false
	private lateinit var atlasSetup: TextureSetup

	fun ensureInitialized() {
		if (initialized) return
		val img = NativeImage(UiMegaAtlasLayout.ATLAS_W, UiMegaAtlasLayout.ATLAS_H, false)
		// 全局默认清为透明纯白，防止双线性过滤边缘产生黑边
		for (y in 0 until UiMegaAtlasLayout.ATLAS_H) {
			for (x in 0 until UiMegaAtlasLayout.ATLAS_W) {
				img.setPixel(x, y, 0x00FFFFFF)
			}
		}

		// 1) 超椭圆填充（60% Corner Smoothing）
		bakeMaskRegion(img, UiMegaAtlasLayout.SQUIRCLE_FILLED, superSample = true) { x, y ->
			val half = UiMegaAtlasLayout.SQUIRCLE_TEX_SIZE * 0.5f - 1.25f
			val d = SquircleMath.squircleBoxSdf(x, y, half, half, UiMegaAtlasLayout.SQUIRCLE_RADIUS_PX - 0.5f)
			smoothStep(0.70f, -0.70f, d)
		}

		// 2) 空心闭环超椭圆 SDF 描边（取代 132-Quad 梯形拼接，零缺角、零接缝、性能提升百倍）
		bakeMaskRegion(img, UiMegaAtlasLayout.SQUIRCLE_BORDER, superSample = true) { x, y ->
			val half = UiMegaAtlasLayout.SQUIRCLE_TEX_SIZE * 0.5f - 1.25f
			val d = SquircleMath.squircleBoxSdf(x, y, half, half, UiMegaAtlasLayout.SQUIRCLE_RADIUS_PX - 0.5f)
			val strokeHalf = 1.8f
			val ringDist = abs(d + strokeHalf) - strokeHalf
			smoothStep(0.75f, -0.75f, ringDist)
		}

		// 3) 标准圆角填充
		bakeMaskRegion(img, UiMegaAtlasLayout.ROUNDED_FILLED, superSample = true) { x, y ->
			val half = UiMegaAtlasLayout.ROUNDED_TEX_SIZE * 0.5f - 1.0f
			val d = SquircleMath.roundedBoxSdf(x, y, half, half, UiMegaAtlasLayout.ROUNDED_CORNER_PX - 0.75f)
			smoothStep(0.70f, -0.70f, d)
		}

		// 4) 空心闭环圆角描边
		bakeMaskRegion(img, UiMegaAtlasLayout.ROUNDED_BORDER, superSample = true) { x, y ->
			val half = UiMegaAtlasLayout.ROUNDED_TEX_SIZE * 0.5f - 1.0f
			val d = SquircleMath.roundedBoxSdf(x, y, half, half, UiMegaAtlasLayout.ROUNDED_CORNER_PX - 0.75f)
			val strokeHalf = 1.6f
			val ringDist = abs(d + strokeHalf) - strokeHalf
			smoothStep(0.75f, -0.75f, ringDist)
		}

		// 5) 柔和 9-Slice 投影遮罩
		bakeMaskRegion(img, UiMegaAtlasLayout.SOFT_SHADOW, superSample = false) { x, y ->
			val spread = 42f
			val coreHalf = UiMegaAtlasLayout.SHADOW_TEX_SIZE * 0.5f - spread
			val d = SquircleMath.squircleBoxSdf(x, y, coreHalf, coreHalf, 16f)
			when {
				d <= 0f -> 1f
				d >= spread -> 0f
				else -> {
					val t = d / spread
					val gauss = exp(-4.0f * t * t)
					val fadeOut = 1f - smoothStep(0.65f, 1f, t)
					(gauss * fadeOut).coerceIn(0f, 1f)
				}
			}
		}

		// 6) 正圆 & 圆环
		bakeMaskRegion(img, UiMegaAtlasLayout.CIRCLE, superSample = true) { x, y ->
			val rad = UiMegaAtlasLayout.CIRCLE_TEX_SIZE * 0.5f - 1.5f
			smoothStep(0.70f, -0.70f, hypot(x, y) - rad)
		}
		bakeMaskRegion(img, UiMegaAtlasLayout.RING, superSample = true) { x, y ->
			val ringRad = UiMegaAtlasLayout.CIRCLE_TEX_SIZE * 0.5f - 14f
			val d = abs(hypot(x, y) - ringRad) - 8.2f
			smoothStep(0.70f, -0.70f, d)
		}

		// 7) 专用于 UISwitch / Slider 小圆球的径向高斯圆形软阴影（绝不形成方形脏斑）
		bakeMaskRegion(img, UiMegaAtlasLayout.CIRCLE_SHADOW, superSample = false) { x, y ->
			val half = UiMegaAtlasLayout.RADIAL_SIZE * 0.5f - 2f
			val r = hypot(x, y)
			val core = half * 0.52f
			when {
				r <= core -> 1f
				r >= half -> 0f
				else -> {
					val t = (r - core) / (half - core)
					(exp(-3.6f * t * t) * (1f - smoothStep(0.68f, 1f, t))).coerceIn(0f, 1f)
				}
			}
		}

		// 8) 苹果连续锥形彩虹渐变自动强调色圆盘（4x SSAA）
		bakeRgbaRegion(img, UiMegaAtlasLayout.MULTICOLOR_RING, superSample = true) { x, y ->
			val radius = UiMegaAtlasLayout.RADIAL_SIZE * 0.5f - 2.0f
			val d = hypot(x, y) - radius
			val alpha = smoothStep(0.70f, -0.70f, d)
			var angle = atan2(y.toDouble(), x.toDouble()) / (2.0 * PI)
			if (angle < 0.0) angle += 1.0
			val rgb = ColorUtil.hsbToArgb(angle.toFloat(), 0.78f, 0.96f, 1f)
			// 即便在边界抗锯齿透明像素区也保持最近边缘彩度以防双线性黑边
			ColorUtil.withAlpha(rgb, (alpha * 255f).roundToInt())
		}

		// 9) 全量已枚举的 4x SSAA SDF 矢量图标（仅烘焙当前注册的图标，预留 126 槽扩展空间）
		for ((icon, reg) in UiMegaAtlasLayout.ICON_REGIONS) {
			val invHalf = 1f / (reg.w * 0.5f - 2.0f)
			val aaHalf = 1.25f * invHalf
			bakeMaskRegion(img, reg, superSample = true) { x, y ->
				val d = UiIcons.sampleSignedDistance(icon, x * invHalf, y * invHalf)
				smoothStep(aaHalf, -aaHalf, d)
			}
		}

		val tex = MegaAtlasTexture("fancyminecraft_ui_mega_atlas", img)
		Minecraft.getInstance().textureManager.register(
			Identifier.fromNamespaceAndPath("fancyminecraft", "ui/mega_atlas"),
			tex,
		)
		atlasSetup = TextureSetup.singleTexture(tex.textureView, tex.sampler)
		initialized = true
	}

	fun textureSetup(): TextureSetup {
		ensureInitialized()
		return atlasSetup
	}

	private inline fun bakeMaskRegion(
		img: NativeImage,
		reg: UiMegaAtlasLayout.Region,
		superSample: Boolean,
		alphaAt: (Float, Float) -> Float,
	) {
		val halfW = reg.w * 0.5f
		val halfH = reg.h * 0.5f
		for (ly in 0 until reg.h) {
			for (lx in 0 until reg.w) {
				val alpha = if (superSample) {
					var sum = 0f
					for (sy in 0 until 4) {
						for (sx in 0 until 4) {
							sum += alphaAt(lx + (sx + 0.5f) * 0.25f - halfW, ly + (sy + 0.5f) * 0.25f - halfH)
						}
					}
					sum / 16f
				} else {
					alphaAt(lx + 0.5f - halfW, ly + 0.5f - halfH)
				}
				val a = (alpha.coerceIn(0f, 1f) * 255f).roundToInt()
				img.setPixel(reg.px + lx, reg.py + ly, (a shl 24) or 0x00FFFFFF)
			}
		}
	}

	private inline fun bakeRgbaRegion(
		img: NativeImage,
		reg: UiMegaAtlasLayout.Region,
		superSample: Boolean,
		argbAt: (Float, Float) -> Int,
	) {
		val halfW = reg.w * 0.5f
		val halfH = reg.h * 0.5f
		for (ly in 0 until reg.h) {
			for (lx in 0 until reg.w) {
				val color = if (superSample) {
					var aSum = 0f
					var rSum = 0f
					var gSum = 0f
					var bSum = 0f
					for (sy in 0 until 4) {
						for (sx in 0 until 4) {
							val c = argbAt(lx + (sx + 0.5f) * 0.25f - halfW, ly + (sy + 0.5f) * 0.25f - halfH)
							aSum += ColorUtil.alpha(c)
							rSum += ColorUtil.red(c)
							gSum += ColorUtil.green(c)
							bSum += ColorUtil.blue(c)
						}
					}
					ColorUtil.argb(
						(aSum / 16f).roundToInt(),
						(rSum / 16f).roundToInt(),
						(gSum / 16f).roundToInt(),
						(bSum / 16f).roundToInt(),
					)
				} else {
					argbAt(lx + 0.5f - halfW, ly + 0.5f - halfH)
				}
				img.setPixel(reg.px + lx, reg.py + ly, color)
			}
		}
	}

	private fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
		val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
		return t * t * (3f - 2f * t)
	}

	private class MegaAtlasTexture(name: String, image: NativeImage) :
		DynamicTexture(Supplier { name }, image) {
		init {
			this.sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR)
		}
	}
}
