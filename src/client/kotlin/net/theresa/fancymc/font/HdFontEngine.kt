package net.theresa.fancymc.font

import com.mojang.blaze3d.font.GlyphInfo
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.renderpearl.api.textures.GpuSampler
import com.mojang.renderpearl.api.textures.GpuTextureView
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap
import it.unimi.dsi.fastutil.ints.IntOpenHashSet
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GlyphSource
import net.minecraft.client.gui.font.TextRenderable
import net.minecraft.client.gui.font.glyphs.BakedGlyph
import net.minecraft.network.chat.Style
import net.minecraft.resources.Identifier
import net.minecraft.util.RandomSource
import net.theresa.fancymc.config.ClarityMode
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.render.FontWeight
import net.theresa.fancymc.render.TextStyle
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path
import java.util.Collections
import java.util.IdentityHashMap
import kotlin.math.roundToInt

/**
 * FancyMinecraft 4-Phase 水平亚像素 + 双极感知高清字体渲染核心引擎。
 *
 * - **[ClarityMode.SUBPIXEL_4X_1X]**：对 ASCII 与常见 Unicode 惰性烘焙 4 档水平亚像素相位（0 / 0.25 / 0.50 / 0.75 px），
 *   并按整数物理像素栅格放置，实现极高清晰度的同时保证主菜单/按钮等全游戏文字竖画粗细 100% 均匀；
 * - **[ClarityMode.MIPMAP_TRILINEAR]**：2048² 3 级原生硬件 Mipmap + 4x 各向异性三线性平滑滤波；
 * - **双轨自定义字体**：独立主字体 + CJK 回退链自由混排与热扫描。
 */
object HdFontEngine {
	private const val MAX_RASTER_SCALE = 6.0f
	private const val MIN_RASTER_SCALE = 2.0f
	/** 视觉磅值到 Minecraft 逻辑 EM 像素的光学换算系数：令 9.0~9.2pt 精准匹配原版 8px 黄金字面框，消除字框虚大。 */
	private const val PT_TO_LOGICAL_EM = 0.88f

	private var availablePresets: List<FontPreset> = emptyList()
	private var availableFontFiles: List<FontFileEntry> = emptyList()
	private var activePreset: FontPreset? = null
	private val faces = mutableListOf<HdFontFace>()
	private val atlasPages = mutableListOf<HdAtlasPage>()

	private val hdTextureSamplers: MutableMap<GpuTextureView, GpuSampler> =
		Collections.synchronizedMap(IdentityHashMap())

	/** L1 热点数组：128 个 ASCII × 4 相位 = 512 槽 O(1) 直查。 */
	private val asciiSubpixelCache = arrayOfNulls<BakedGlyph>(128 * 4)

	/** L2 全部 Unicode（含 CJK + 4 相位）高速无装箱缓存：key = (phase shl 22) or (cp & 0x3FFFFF)。 */
	private val unicodeSubpixelCache = Int2ObjectOpenHashMap<BakedGlyph>(2048)

	/** 多字号原生分级缓存：key = ((style.ordinal shl 2) or phase) shl 22 or (cp & 0x3FFFFF)。 */
	private val styledGlyphCache = Int2ObjectOpenHashMap<BakedGlyph>(1024)

	/** 缺字负缓存：当前字体链未收录码点直接短路。 */
	private val missingCache = IntOpenHashSet(256)

	/** 各样式真实字形光学垂直居中补偿缓存（atlas 重建或换字体时自动失效重算）。 */
	private val opticalCenterOffsets = FloatArray(TextStyle.entries.size) { Float.NaN }

	/** 供 §k 乱码随机抽字的 ASCII 池。 */
	private val randomAsciiPool = ArrayList<BakedGlyph>(96)

	private val alphaProcessor = GlyphAlphaProcessor(HdFontConfig.gamma, HdFontConfig.sharpness)

	@Volatile
	private var initialized = false

	@Volatile
	private var activeGuiScale = 0

	@Volatile
	private var activeEffectiveScale = 4.0f

	@Volatile
	private var activePixelSize = 36

	@Volatile
	private var defaultFallbackSource: GlyphSource? = null

	@Volatile
	private var loggedFallbackTextureWarning = false

	private val logger = LoggerFactory.getLogger("FancyMinecraft/HdFont")

	private var atlasGeneration = 0
	private var dirtyFaces = false
	private var dirtyAtlas = false

	private var cacheHits = 0L
	private var rasterizeCount = 0L
	private var totalRasterizeNanos = 0L

	/**
	 * 供 [FontPreparedTextBuilderMixin] 判断是否应激活 4-Phase 亚像素精确放置路径。
	 */
	fun isSubpixelActive(): Boolean =
		HdFontConfig.enabled && HdFontConfig.clarityMode == ClarityMode.SUBPIXEL_4X_1X && faces.isNotEmpty()

	@Synchronized
	fun ensureInitialized() {
		if (initialized) return
		HdTextPipeline.ensureRegistered()
		val gameDir = runCatching { Minecraft.getInstance().gameDirectory.toPath() }.getOrNull()
		availablePresets = FontDiscovery.discoverPresets(gameDir)
		availableFontFiles = FontDiscovery.discoverAllFontFiles(gameDir)
		val chosen = resolveChosenPreset()
		activePreset = chosen
		if (chosen != null && HdFontConfig.selectedPresetId.isEmpty()) {
			HdFontConfig.selectedPresetId = chosen.id
		}
		loadFacesFromConfigOrPreset(chosen)
		syncDisplayScaleLocked()
		dirtyAtlas = true
		initialized = true
	}

	@Synchronized
	fun rescanFonts(): Pair<List<FontPreset>, List<FontFileEntry>> {
		val gameDir = runCatching { Minecraft.getInstance().gameDirectory.toPath() }.getOrNull()
		availablePresets = FontDiscovery.discoverPresets(gameDir)
		availableFontFiles = FontDiscovery.discoverAllFontFiles(gameDir)
		val chosen = resolveChosenPreset()
		activePreset = chosen
		if (chosen != null && HdFontConfig.selectedPresetId.isEmpty()) {
			HdFontConfig.selectedPresetId = chosen.id
		}
		dirtyFaces = true
		dirtyAtlas = true
		return availablePresets to availableFontFiles
	}

	@Synchronized
	fun reloadFromConfig() {
		if (!initialized) {
			ensureInitialized()
			return
		}
		activePreset = resolveChosenPreset()
		dirtyFaces = true
		dirtyAtlas = true
	}

	fun presets(): List<FontPreset> {
		ensureInitialized()
		return availablePresets
	}

	fun fontFiles(): List<FontFileEntry> {
		ensureInitialized()
		return availableFontFiles
	}

	fun currentPreset(): FontPreset? {
		ensureInitialized()
		return activePreset
	}

	@Synchronized
	fun selectPreset(presetId: String) {
		ensureInitialized()
		val match = availablePresets.firstOrNull { it.id == presetId } ?: return
		HdFontConfig.selectedPresetId = match.id
		HdFontConfig.primaryFontFile = ""
		HdFontConfig.fallbackFontFile = ""
		activePreset = match
		dirtyFaces = true
		dirtyAtlas = true
	}

	@Synchronized
	fun setCustomPair(primaryFile: String, fallbackFile: String) {
		ensureInitialized()
		HdFontConfig.primaryFontFile = primaryFile
		HdFontConfig.fallbackFontFile = fallbackFile
		dirtyFaces = true
		dirtyAtlas = true
	}

	@Synchronized
	fun markAtlasDirty() {
		dirtyAtlas = true
	}

	fun getHdSampler(view: GpuTextureView?): GpuSampler? = if (view == null) null else hdTextureSamplers[view]

	fun wrapGlobalSource(fallback: GlyphSource, updateDefaultFallback: Boolean = true): GlyphSource {
		val raw = unwrapFallbackSource(fallback)
		if (updateDefaultFallback) {
			defaultFallbackSource = raw
			loggedFallbackTextureWarning = false
		}
		return HdGlobalGlyphSource(raw)
	}

	/** 从可能被高清引擎包装的 [GlyphSource] 中安全解包出底层原版回退源。 */
	fun unwrapFallbackSource(source: GlyphSource): GlyphSource =
		if (source is HdGlobalGlyphSource) source.original else source

	/** 在资源包重载或原版 `CachedFontProvider.invalidate()` 时立即清除旧回退源，防止触碰已关闭的 `FontSet`。 */
	fun invalidateDefaultFallbackSource() {
		defaultFallbackSource = null
	}

	fun getDefaultFallbackSource(): GlyphSource? = defaultFallbackSource

	/**
	 * 标准默认路径（相位于 0），供常规测量与缺省调用使用。
	 */
	fun getGlyph(codePoint: Int, fallback: GlyphSource): BakedGlyph {
		if (!HdFontConfig.enabled) return safeFallbackGlyph(codePoint, fallback)
		if (codePoint < 0x20 || codePoint in 0xE000..0xF8FF) return safeFallbackGlyph(codePoint, fallback)
		return tryGetSubpixelGlyph(codePoint, phase = 0) ?: safeFallbackGlyph(codePoint, fallback)
	}

	/**
	 * 为 [FontPreparedTextBuilderMixin] 与内部 UI 提供指定水平亚像素相位 (`0..3`) 的高清字形。
	 * 若字体链缺字或尚未就绪则返回 `null` 让调用方安全回退原版。
	 */
	fun tryGetSubpixelGlyph(codePoint: Int, phase: Int): BakedGlyph? {
		if (!HdFontConfig.enabled) return null
		if (codePoint < 0x20 || codePoint in 0xE000..0xF8FF) return null

		syncIfDirtyOnRenderThread()
		if (faces.isEmpty()) return null

		val clampedPhase = if (HdFontConfig.clarityMode == ClarityMode.SUBPIXEL_4X_1X) phase.coerceIn(0, 3) else 0
		if (codePoint in 0..127) {
			asciiSubpixelCache[asciiSlotIndex(codePoint, clampedPhase)]?.let {
				cacheHits++
				return it
			}
		}

		synchronized(this) {
			if (codePoint in 0..127) {
				asciiSubpixelCache[asciiSlotIndex(codePoint, clampedPhase)]?.let {
					cacheHits++
					return it
				}
			} else {
				unicodeSubpixelCache.get(subpixelKey(codePoint, clampedPhase))?.let {
					cacheHits++
					return it
				}
			}

			if (missingCache.contains(codePoint)) return null

			if (!RenderSystem.isOnRenderThread()) {
				val measured = rasterizeFromChain(codePoint, activePixelSize, 0, measureOnly = true)
				return if (measured != null) {
					EmptyHdGlyph(advanceFromMeasured(measured.advancePx, activeEffectiveScale))
				} else {
					null
				}
			}

			val t0 = System.nanoTime()
			val baked = bakeGlyphLocked(
				codePoint = codePoint,
				pixelSize = activePixelSize,
				effectiveScale = activeEffectiveScale,
				subpixelPhase = clampedPhase,
			)
			val elapsedNs = System.nanoTime() - t0
			if (baked != null) {
				rasterizeCount++
				totalRasterizeNanos += elapsedNs
				cacheSubpixelLocked(codePoint, clampedPhase, baked)
				return baked
			}

			missingCache.add(codePoint)
			return null
		}
	}

	/**
	 * 为 FancyMC UI 提供多字号原生清晰排版字形（支持 4-Phase 相位）。
	 */
	fun getStyledGlyph(codePoint: Int, style: TextStyle, phase: Int, fallback: GlyphSource): BakedGlyph {
		if (!HdFontConfig.enabled) return safeFallbackGlyph(codePoint, fallback)
		if (style == TextStyle.BODY) {
			return tryGetSubpixelGlyph(codePoint, phase) ?: safeFallbackGlyph(codePoint, fallback)
		}
		if (codePoint < 0x20 || codePoint in 0xE000..0xF8FF) return safeFallbackGlyph(codePoint, fallback)

		syncIfDirtyOnRenderThread()
		if (faces.isEmpty()) return safeFallbackGlyph(codePoint, fallback)

		val clampedPhase = if (HdFontConfig.clarityMode == ClarityMode.SUBPIXEL_4X_1X) phase.coerceIn(0, 3) else 0
		val cacheKey = styledSubpixelKey(style, clampedPhase, codePoint)

		synchronized(this) {
			styledGlyphCache.get(cacheKey)?.let {
				cacheHits++
				return it
			}
			if (missingCache.contains(codePoint)) return safeFallbackGlyph(codePoint, fallback)

			val targetPt = HdFontConfig.fontSizePt * (style.ptScale / TextStyle.BODY.ptScale)
			val guiScale = activeGuiScale.coerceAtLeast(1)
			val effScale = computeEffectiveScale(guiScale)
			val pxSize = computePixelSize(targetPt, effScale)

			if (!RenderSystem.isOnRenderThread()) {
				val measured = rasterizeFromChain(codePoint, pxSize, 0, measureOnly = true, weight = style.weight)
				return if (measured != null) {
					EmptyHdGlyph(advanceFromMeasured(measured.advancePx, effScale))
				} else {
					safeFallbackGlyph(codePoint, fallback)
				}
			}

			val t0 = System.nanoTime()
			val baked = bakeGlyphLocked(
				codePoint = codePoint,
				pixelSize = pxSize,
				effectiveScale = effScale,
				subpixelPhase = clampedPhase,
				styleBaselineOffset = style.baselineOffset,
				weight = style.weight,
			)
			val elapsedNs = System.nanoTime() - t0
			if (baked != null) {
				rasterizeCount++
				totalRasterizeNanos += elapsedNs
				styledGlyphCache.put(cacheKey, baked)
				return baked
			}

			missingCache.add(codePoint)
			return safeFallbackGlyph(codePoint, fallback)
		}
	}

	/**
	 * 基于当前字体链的真实 FreeType 字形度量（`'H'` + `'中'` 视觉墨水盒），
	 * 自动计算垂直光学居中修正偏移，使全站每一行文字与图标/色块严格共轴居中。
	 */
	fun getOpticalCenterOffsetY(style: TextStyle, expectedLineHeight: Float): Float {
		if (!HdFontConfig.enabled) return 0f
		syncIfDirtyOnRenderThread()
		if (faces.isEmpty()) return 0f
		val cached = opticalCenterOffsets[style.ordinal]
		if (!cached.isNaN()) return cached

		synchronized(this) {
			val again = opticalCenterOffsets[style.ordinal]
			if (!again.isNaN()) return again

			val guiScale = activeGuiScale.coerceAtLeast(1)
			val effScale = if (style == TextStyle.BODY) activeEffectiveScale else computeEffectiveScale(guiScale)
			val pxSize = if (style == TextStyle.BODY) {
				activePixelSize
			} else {
				computePixelSize(HdFontConfig.fontSizePt * (style.ptScale / TextStyle.BODY.ptScale), effScale)
			}
			val baseline = HdAtlasPage.snapBaselineToPixelGrid(HdFontConfig.baselineShift + style.baselineOffset, effScale)
			val invScale = 1f / effScale

			var midSum = 0f
			var samples = 0
			for (cp in intArrayOf('H'.code, '中'.code)) {
				val r = rasterizeFromChain(cp, pxSize, 0, measureOnly = false, weight = style.weight)
				if (r != null && r.height > 0) {
					val up = baseline - r.bearingTopPx * invScale
					val down = up + r.height * invScale
					midSum += (up + down) * 0.5f
					samples++
				}
			}
			val delta = if (samples > 0) {
				val inkMid = midSum / samples.toFloat()
				(expectedLineHeight * 0.5f - inkMid).coerceIn(-2.5f, 2.5f)
			} else {
				0f
			}
			opticalCenterOffsets[style.ordinal] = delta
			return delta
		}
	}

	@Synchronized
	fun onFontResourcesReloaded() {
		defaultFallbackSource = null
		loggedFallbackTextureWarning = false
		dirtyAtlas = true
	}

	@Synchronized
	fun shutdown() {
		defaultFallbackSource = null
		releaseAtlasPagesLocked()
		closeFacesLocked()
		clearGlyphCachesLocked()
		initialized = false
	}

	@Synchronized
	fun telemetry(): HdFontConfig.Telemetry {
		val pageCount = atlasPages.size
		val occ = if (pageCount == 0) 0f else atlasPages.sumOf { it.occupancyRatio.toDouble() }.toFloat() / pageCount
		val avgMicros = if (rasterizeCount == 0L) 0f else (totalRasterizeNanos.toDouble() / rasterizeCount.toDouble() / 1000.0).toFloat()
		val cachedCount = asciiSubpixelCache.count { it != null } + unicodeSubpixelCache.size + styledGlyphCache.size
		val mip = if (atlasPages.isNotEmpty()) atlasPages.first().mipLevels else if (HdFontConfig.clarityMode == ClarityMode.MIPMAP_TRILINEAR) 3 else 1

		val primaryName = if (HdFontConfig.primaryFontFile.isNotEmpty()) {
			Path.of(HdFontConfig.primaryFontFile).fileName.toString()
		} else {
			faces.firstOrNull()?.familyName ?: I18n.tr("fancyminecraft.feature.native_font.preview.fallback_vanilla")
		}
		val fallbackName = if (HdFontConfig.fallbackFontFile.isNotEmpty()) {
			Path.of(HdFontConfig.fallbackFontFile).fileName.toString()
		} else {
			faces.getOrNull(1)?.familyName ?: I18n.tr("fancyminecraft.feature.native_font.preview.fallback_auto_cjk")
		}

		return HdFontConfig.Telemetry(
			activeFontName = activePreset?.displayName ?: primaryName,
			activePrimaryName = primaryName,
			activeFallbackName = fallbackName,
			loadedFaceCount = faces.size,
			guiScale = activeGuiScale.coerceAtLeast(1),
			rasterPixelSize = activePixelSize,
			clarityMode = HdFontConfig.clarityMode,
			atlasPageCount = pageCount,
			atlasPageSize = HdAtlasPage.DEFAULT_ATLAS_SIZE,
			mipLevels = mip,
			averageOccupancy = occ,
			cachedGlyphCount = cachedCount,
			cacheHits = cacheHits,
			rasterizeCount = rasterizeCount,
			avgRasterizeMicros = avgMicros,
			missingFallbackCount = missingCache.size,
		)
	}

	private fun syncIfDirtyOnRenderThread() {
		if (!RenderSystem.isOnRenderThread()) return
		ensureInitialized()
		val currentScale = queryCurrentGuiScale()
		if (currentScale != activeGuiScale && currentScale > 0) {
			dirtyAtlas = true
		}
		if (!dirtyFaces && !dirtyAtlas) return

		synchronized(this) {
			if (dirtyFaces) {
				loadFacesFromConfigOrPreset(activePreset)
				dirtyFaces = false
				dirtyAtlas = true
			}
			if (dirtyAtlas) {
				rebuildAtlasLocked()
				dirtyAtlas = false
			}
		}
	}

	private fun resolveChosenPreset(): FontPreset? {
		if (availablePresets.isEmpty()) return null
		val id = HdFontConfig.selectedPresetId
		if (id.isNotEmpty()) {
			availablePresets.firstOrNull { it.id == id }?.let { return it }
		}
		return availablePresets.first()
	}

	private fun loadFacesFromConfigOrPreset(preset: FontPreset?) {
		closeFacesLocked()
		val chain = ArrayList<Path>()

		if (HdFontConfig.primaryFontFile.isNotEmpty()) {
			runCatching { Path.of(HdFontConfig.primaryFontFile) }.getOrNull()?.takeIf { Files.isRegularFile(it) }?.let { chain.add(it) }
		}
		if (HdFontConfig.fallbackFontFile.isNotEmpty()) {
			runCatching { Path.of(HdFontConfig.fallbackFontFile) }.getOrNull()?.takeIf { Files.isRegularFile(it) && it !in chain }?.let { chain.add(it) }
		}

		if (preset != null) {
			for (p in preset.fontFiles) {
				if (p !in chain) chain.add(p)
			}
		} else {
			for (p in FontDiscovery.buildCjkFallbackChainFromSystem()) {
				if (p !in chain) chain.add(p)
			}
		}

		for (path in chain) {
			HdFontFace.load(path)?.let { faces.add(it) }
		}
	}

	private fun closeFacesLocked() {
		for (f in faces) runCatching { f.close() }
		faces.clear()
	}

	private fun computeEffectiveScale(guiScale: Int): Float =
		if (HdFontConfig.clarityMode == ClarityMode.SUBPIXEL_4X_1X) {
			// 4-Phase 1:1 严格物理像素点对点光栅化
			guiScale.coerceIn(1, 6).toFloat()
		} else {
			(guiScale * HdFontConfig.supersample).coerceIn(MIN_RASTER_SCALE, MAX_RASTER_SCALE)
		}

	private fun computePixelSize(fontSizePt: Float, effectiveScale: Float): Int =
		(fontSizePt * PT_TO_LOGICAL_EM * effectiveScale).roundToInt().coerceIn(8, 128)

	private fun syncDisplayScaleLocked() {
		val scale = queryCurrentGuiScale().coerceAtLeast(1)
		activeGuiScale = scale
		activeEffectiveScale = computeEffectiveScale(scale)
		activePixelSize = computePixelSize(HdFontConfig.fontSizePt, activeEffectiveScale)
	}

	private fun rebuildAtlasLocked() {
		syncDisplayScaleLocked()
		alphaProcessor.rebuildLut(HdFontConfig.gamma, HdFontConfig.sharpness)
		releaseAtlasPagesLocked()
		clearGlyphCachesLocked()
		atlasGeneration++
		cacheHits = 0L
		rasterizeCount = 0L
		totalRasterizeNanos = 0L
		prewarmAsciiLocked()
	}

	private fun prewarmAsciiLocked() {
		if (faces.isEmpty()) return
		// 首帧仅需预热 Phase 0，其余 3 个亚像素相位在出现对应浮点偏移时惰性毫秒级按需填充
		for (cp in 32..126) {
			val baked = bakeGlyphLocked(cp, activePixelSize, activeEffectiveScale, subpixelPhase = 0)
			if (baked != null) {
				cacheSubpixelLocked(cp, 0, baked)
				if (cp in 33..126) randomAsciiPool.add(baked)
			}
		}
	}

	private fun bakeGlyphLocked(
		codePoint: Int,
		pixelSize: Int,
		effectiveScale: Float,
		subpixelPhase: Int,
		styleBaselineOffset: Float = 0f,
		weight: FontWeight = FontWeight.REGULAR,
	): BakedGlyph? {
		val raster = rasterizeFromChain(codePoint, pixelSize, subpixelPhase, measureOnly = false, weight = weight) ?: return null
		if (raster.width <= 0 || raster.height <= 0 || raster.bitmapBytes == null) {
			return EmptyHdGlyph(advanceFromMeasured(raster.advancePx, effectiveScale))
		}
		val shift = HdFontConfig.baselineShift + styleBaselineOffset
		val guiScale = activeGuiScale.coerceAtLeast(1)

		for (page in atlasPages) {
			page.uploadAndBake(raster, effectiveScale, guiScale, shift, alphaProcessor)?.let { return it }
		}
		val newPage = createAtlasPageLocked()
		return newPage.uploadAndBake(raster, effectiveScale, guiScale, shift, alphaProcessor)
	}

	private fun advanceFromMeasured(advancePx: Float, effectiveScale: Float): Float =
		(advancePx / effectiveScale).coerceAtLeast(0f)

	private fun rasterizeFromChain(
		codePoint: Int,
		pixelSize: Int,
		subpixelPhase: Int,
		measureOnly: Boolean,
		weight: FontWeight = FontWeight.REGULAR,
	): HdFontFace.RasterizedGlyph? {
		val hint = HdFontConfig.hintingMode
		for (i in faces.indices) {
			val res = faces[i].rasterize(codePoint, pixelSize, hint, subpixelPhase, measureOnly, weight)
			if (res != null) return res
		}
		return null
	}

	private fun createAtlasPageLocked(): HdAtlasPage {
		val id = Identifier.fromNamespaceAndPath("fancyminecraft", "hd_font/atlas_${atlasGeneration}_${atlasPages.size}")
		val page = HdAtlasPage(id, clarityMode = HdFontConfig.clarityMode)
		atlasPages.add(page)
		hdTextureSamplers[page.gpuTextureView] = page.gpuSampler
		return page
	}

	private fun releaseAtlasPagesLocked() {
		for (page in atlasPages) {
			runCatching {
				hdTextureSamplers.remove(page.gpuTextureView)
				page.release()
			}
		}
		atlasPages.clear()
		hdTextureSamplers.clear()
	}

	private fun clearGlyphCachesLocked() {
		asciiSubpixelCache.fill(null)
		unicodeSubpixelCache.clear()
		styledGlyphCache.clear()
		missingCache.clear()
		opticalCenterOffsets.fill(Float.NaN)
		randomAsciiPool.clear()
	}

	private fun cacheSubpixelLocked(codePoint: Int, phase: Int, baked: BakedGlyph) {
		if (codePoint in 0..127) {
			asciiSubpixelCache[asciiSlotIndex(codePoint, phase)] = baked
		} else {
			unicodeSubpixelCache.put(subpixelKey(codePoint, phase), baked)
		}
	}

	private fun queryCurrentGuiScale(): Int =
		runCatching { Minecraft.getInstance().window.guiScale }.getOrDefault(2).coerceAtLeast(1)

	fun asciiSlotIndex(codePoint: Int, phase: Int): Int =
		((codePoint and 0x7F) shl 2) or (phase and 0x3)

	fun subpixelKey(codePoint: Int, phase: Int): Int =
		((phase and 0x3) shl 22) or (codePoint and 0x3FFFFF)

	fun styledSubpixelKey(style: TextStyle, phase: Int, codePoint: Int): Int =
		(((style.ordinal shl 2) or (phase and 0x3)) shl 22) or (codePoint and 0x3FFFFF)

	/**
	 * 安全回退至原版 [GlyphSource]：防御极端资源重载窗口或外部纹理提前释放导致的 `IllegalStateException`，
	 * 绝不允许单个生僻 Unicode 字符烘焙失败拖垮客户端渲染线程。
	 */
	fun safeFallbackGlyph(codePoint: Int, fallback: GlyphSource): BakedGlyph =
		try {
			fallback.getGlyph(codePoint)
		} catch (e: IllegalStateException) {
			if (!loggedFallbackTextureWarning) {
				loggedFallbackTextureWarning = true
				logger.warn("原版回退字体纹理在重载边界尚未就绪（codePoint=U+{}），已降级为空白占位避免崩溃", Integer.toHexString(codePoint), e)
			}
			EmptyHdGlyph(6f)
		}

	private class HdGlobalGlyphSource(val original: GlyphSource) : GlyphSource {
		override fun getGlyph(codePoint: Int): BakedGlyph = getGlyph(codePoint, original)

		override fun getRandomGlyph(random: RandomSource, targetWidth: Int): BakedGlyph {
			if (HdFontConfig.enabled && randomAsciiPool.isNotEmpty()) {
				val pick = randomAsciiPool[random.nextInt(randomAsciiPool.size)]
				if (kotlin.math.abs(pick.info().getAdvance(false) - targetWidth) <= 3.0f) {
					return pick
				}
			}
			return try {
				original.getRandomGlyph(random, targetWidth)
			} catch (_: IllegalStateException) {
				EmptyHdGlyph(targetWidth.coerceAtLeast(4).toFloat())
			}
		}
	}

	private class EmptyHdGlyph(advance: Float) : BakedGlyph {
		private val info = GlyphInfo.simple(advance)
		override fun info(): GlyphInfo = info
		override fun createGlyph(
			x: Float, y: Float, color: Int, shadowColor: Int,
			style: Style, boldOffset: Float, shadowOffset: Float,
		): TextRenderable.Styled? = null
	}
}
