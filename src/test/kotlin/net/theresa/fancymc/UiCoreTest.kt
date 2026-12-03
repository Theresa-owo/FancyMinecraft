package net.theresa.fancymc

import com.google.gson.Gson
import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.client.Minecraft
import net.theresa.fancymc.animation.AnimatedColor
import net.theresa.fancymc.animation.AnimatedFloat
import net.theresa.fancymc.animation.Easing
import net.theresa.fancymc.animation.SpringFloat
import net.theresa.fancymc.components.FancyAccentColorPicker
import net.theresa.fancymc.components.FancyButton
import net.theresa.fancymc.components.FancyCard
import net.theresa.fancymc.components.FancyColorPicker
import net.theresa.fancymc.components.FancyDropdown
import net.theresa.fancymc.components.FancyGroupedSection
import net.theresa.fancymc.components.FancyPopoverMenu
import net.theresa.fancymc.components.FancySegmentedControl
import net.theresa.fancymc.components.FancySlider
import net.theresa.fancymc.components.FancySwitch
import net.theresa.fancymc.components.FancyTextField
import net.theresa.fancymc.components.ToastManager
import net.theresa.fancymc.config.ClarityMode
import net.theresa.fancymc.config.FancyConfig
import net.theresa.fancymc.config.LanguageMode
import net.theresa.fancymc.config.WindowMaterial
import net.theresa.fancymc.core.OverlayManager
import net.theresa.fancymc.core.Rect
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiInput
import net.theresa.fancymc.core.UiNode
import net.theresa.fancymc.dsl.UiBuilder
import net.theresa.fancymc.feature.FancyFeature
import net.theresa.fancymc.feature.FeatureBootstrap
import net.theresa.fancymc.feature.FeatureCategory
import net.theresa.fancymc.feature.FeatureHost
import net.theresa.fancymc.feature.FeatureHudLayer
import net.theresa.fancymc.feature.FeatureMeta
import net.theresa.fancymc.feature.FeatureRegistry
import net.theresa.fancymc.feature.font.NativeFontConfigCodec
import net.theresa.fancymc.feature.font.NativeFontFeature
import net.theresa.fancymc.feature.font.NativeFontSettings
import net.theresa.fancymc.feature.gui.TitleScreenLayout
import net.theresa.fancymc.feature.gui.VanillaGuiConfig
import net.theresa.fancymc.feature.gui.VanillaGuiFeature
import net.theresa.fancymc.feature.gui.VanillaGuiSettings
import net.theresa.fancymc.ui.GuiTakeoverRouter
import net.theresa.fancymc.ui.ScreenAdapter
import net.theresa.fancymc.font.FontDiscovery
import net.theresa.fancymc.font.FontNameReader
import net.theresa.fancymc.font.GlyphAlphaProcessor
import net.theresa.fancymc.font.HdAtlasPage
import net.theresa.fancymc.font.HdFontConfig
import net.theresa.fancymc.font.HdFontEngine
import net.theresa.fancymc.font.SkylineAtlasPacker
import net.theresa.fancymc.hub.FeatureCategoryGrid
import net.theresa.fancymc.hub.FramelessFeatureTile
import net.theresa.fancymc.hub.HubLayout
import net.theresa.fancymc.hub.HubNavStack
import net.theresa.fancymc.hub.HubRoute
import net.theresa.fancymc.hub.HubSearchEngine
import net.theresa.fancymc.hub.OverviewPage
import net.theresa.fancymc.hub.personalization.PersonalizationRegistry
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.layout.Column
import net.theresa.fancymc.layout.ContainerNode
import net.theresa.fancymc.layout.Row
import net.theresa.fancymc.layout.ScrollContainer
import net.theresa.fancymc.render.BackdropBlurManager
import net.theresa.fancymc.render.ColorUtil
import net.theresa.fancymc.render.ScreenBlurProvider
import net.theresa.fancymc.render.SquircleMath
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.render.UiIcon
import net.theresa.fancymc.render.UiIcons
import net.theresa.fancymc.render.UiMegaAtlasLayout
import net.theresa.fancymc.render.UiRenderer
import net.theresa.fancymc.theme.ThemeManager
import net.theresa.fancymc.theme.UiTheme
import net.theresa.fancymc.theme.UiTokens
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.nio.file.Files
import java.nio.file.Paths

/**
 * FancyMinecraft 核心交互、GPU 解析几何数学、解耦管理系统、插件化子功能、
 * 模块化配置、内嵌双语国际化、4-Phase 字体与设计规范回归测试集。
 */
class UiCoreTest {
	private fun testContext(renderer: UiRenderer? = null): UiContext = UiContext(
		rendererOrNull = renderer,
		theme = UiTheme.DARK,
		overlays = OverlayManager(),
		toasts = ToastManager(),
		deltaSeconds = 0.016f,
		mouseX = 0.0,
		mouseY = 0.0,
		screenWidth = 800,
		screenHeight = 600,
		reducedMotion = false,
		pointerAllowed = true,
		focusedNode = null,
	)

	private fun testFeatureHost(
		ctx: UiContext,
		onNotify: (String, String, ToastManager.ToastType) -> Unit = { _, _, _ -> },
		onRebuild: () -> Unit = {},
		onSave: () -> Unit = {},
		onNavigateFeature: (String) -> Unit = {},
		onNavigatePersonalization: () -> Unit = {},
	): FeatureHost = object : FeatureHost {
		override fun interactionContext(): UiContext = ctx
		override fun notify(title: String, message: String, type: ToastManager.ToastType) = onNotify(title, message, type)
		override fun requestRebuild() = onRebuild()
		override fun saveConfig() = onSave()
		override fun navigateToFeature(featureId: String) = onNavigateFeature(featureId)
		override fun navigateToPersonalization() = onNavigatePersonalization()
	}

	private fun recordingRenderer(
		recordedTexts: MutableList<String> = mutableListOf(),
		onShape: () -> Unit = {},
		onFrosted: () -> Unit = {},
	): UiRenderer = object : UiRenderer {
		override fun drawRect(x: Float, y: Float, w: Float, h: Float, argb: Int) { onShape() }
		override fun drawGradientRect(x: Float, y: Float, w: Float, h: Float, topLeft: Int, topRight: Int, bottomRight: Int, bottomLeft: Int) { onShape() }
		override fun drawRoundedRect(x: Float, y: Float, w: Float, h: Float, radius: Float, argb: Int) { onShape() }
		override fun drawRoundedBorder(x: Float, y: Float, w: Float, h: Float, radius: Float, thickness: Float, argb: Int) { onShape() }
		override fun drawFrostedRect(x: Float, y: Float, w: Float, h: Float, radius: Float, tintArgb: Int, masterAlpha: Float, materialMode: Int) { onFrosted() }
		override fun drawShadow(x: Float, y: Float, w: Float, h: Float, radius: Float, spread: Float, argb: Int) { onShape() }
		override fun drawCircle(cx: Float, cy: Float, radius: Float, argb: Int) { onShape() }
		override fun drawRing(cx: Float, cy: Float, radius: Float, argb: Int) { onShape() }
		override fun drawText(text: String, x: Float, y: Float, argb: Int, shadow: Boolean) { recordedTexts += text }
		override fun drawCenteredText(text: String, centerX: Float, y: Float, argb: Int, shadow: Boolean) { recordedTexts += text }
		override fun textWidth(text: String): Float = text.length * 6f
		override fun lineHeight(): Float = 9f
		override fun pushScissor(rect: Rect) {}
		override fun popScissor() {}
		override fun pushPose() {}
		override fun translate(dx: Float, dy: Float) {}
		override fun scale(sx: Float, sy: Float) {}
		override fun popPose() {}
	}

	@Test
	fun sdl3MouseButtonsWorkStrictly() {
		assertEquals(InputConstants.MOUSE_BUTTON_LEFT, UiInput.LEFT_BUTTON)
		assertEquals(1, UiInput.LEFT_BUTTON)
		assertTrue(UiInput.isLeftButton(1))
		assertFalse(UiInput.isLeftButton(0))
		assertTrue(UiInput.isRightButton(InputConstants.MOUSE_BUTTON_RIGHT))
		assertEquals(3, UiInput.RIGHT_BUTTON)
	}

	@Test
	fun megaAtlasLayoutHasNoOverlapsAndSufficientPadding() {
		val regions = UiMegaAtlasLayout.allRegions()
		assertTrue(regions.size >= 28)

		for (reg in regions) {
			assertTrue(reg.px >= 0 && reg.py >= 0)
			assertTrue(reg.w > 0 && reg.h > 0)
			assertTrue(reg.px + reg.w <= UiMegaAtlasLayout.ATLAS_W)
			assertTrue(reg.py + reg.h <= UiMegaAtlasLayout.ATLAS_H)
		}

		for (i in regions.indices) {
			val a = regions[i]
			for (j in i + 1 until regions.size) {
				val b = regions[j]
				val sepX = (a.px + a.w <= b.px - 4) || (b.px + b.w <= a.px - 4)
				val sepY = (a.py + a.h <= b.py - 4) || (b.py + b.h <= a.py - 4)
				assertTrue(sepX || sepY, "Atlas regions $a and $b overlap or lack 4px guard")
			}
		}
	}

	@Test
	fun allSdfIconsEvaluateFiniteDistances() {
		assertEquals(43, UiIcon.entries.size)
		for (icon in UiIcon.entries) {
			assertTrue(UiIcons.sampleSignedDistance(icon, 0f, 0f).isFinite())
			assertTrue(UiIcons.sampleSignedDistance(icon, 0.9f, 0.9f).isFinite())
		}
	}

	@Test
	fun fontSubpixelAndStyledKeysAreUniqueAcrossAllPhases() {
		val asciiSlots = HashSet<Int>()
		for (cp in 32..126) {
			for (phase in 0..3) {
				val slot = HdFontEngine.asciiSlotIndex(cp, phase)
				assertTrue(slot in 0 until 512)
				assertTrue(asciiSlots.add(slot))
			}
		}

		val unicodeKeys = HashSet<Int>()
		for (cp in listOf(0x4E2D, 0x6587, 0x661F, 0x8FB0, 0x2605, 0x0041)) {
			for (phase in 0..3) {
				assertTrue(unicodeKeys.add(HdFontEngine.subpixelKey(cp, phase)))
			}
		}

		val styledKeys = HashSet<Int>()
		for (style in TextStyle.entries) {
			for (phase in 0..3) {
				for (cp in listOf(65, 66, 0x4E2D)) {
					assertTrue(styledKeys.add(HdFontEngine.styledSubpixelKey(style, phase, cp)))
				}
			}
		}
	}

	@Test
	fun glyphAlphaProcessorPaddingSharpenAndMipmap() {
		val proc = GlyphAlphaProcessor(gamma = 0.9f, sharpness = 0.35f)
		val w = 4
		val h = 4
		val src = ByteArray(w * h) { if (it == 5 || it == 6 || it == 9 || it == 10) 200.toByte() else 0 }
		val pad = 4
		val dstW = w + pad * 2
		val dstH = h + pad * 2
		val dst = ByteArray(dstW * dstH)

		proc.processToPaddedBuffer(src, w, h, w, dst, pad = pad, dstWidth = dstW, dstHeight = dstH)
		for (x in 0 until dstW) {
			assertEquals(0, dst[x].toInt() and 0xFF)
			assertEquals(0, dst[(dstH - 1) * dstW + x].toInt() and 0xFF)
		}
		assertTrue((dst[5 * dstW + 5].toInt() and 0xFF) > 0)

		val mip = ByteArray((dstW / 2) * (dstH / 2))
		val (mw, mh) = proc.downsampleMipmap2x(dst, dstW, dstH, mip)
		assertEquals(dstW / 2, mw)
		assertEquals(dstH / 2, mh)

		val (down, dw, dh) = proc.downsampleSupersampled2x(dst, dstW, dstH, dstW)
		assertEquals(dstW / 2, dw)
		assertEquals(dstH / 2, dh)
		assertEquals(dw * dh, down.size)
	}

	@Test
	fun skylinePackerAllocatesTightSlotsWithoutOverlap() {
		val packer = SkylineAtlasPacker(256, 256)
		val allocated = mutableListOf<SkylineAtlasPacker.Slot>()
		for (i in 0 until 24) {
			val slot = packer.allocate(24 + (i % 4) * 8, 28 + (i % 3) * 6)
			assertNotNull(slot)
			allocated += slot!!
		}
		assertEquals(24, packer.allocatedCount)
		assertTrue(packer.occupancyRatio > 0f && packer.occupancyRatio <= 1f)
		for (i in allocated.indices) {
			val a = allocated[i]
			for (j in i + 1 until allocated.size) {
				val b = allocated[j]
				assertTrue(a.x + a.width <= b.x || b.x + b.width <= a.x || a.y + a.height <= b.y || b.y + b.height <= a.y)
			}
		}
		assertNull(packer.allocate(512, 64))
	}

	@Test
	fun configV2AndLegacyV1MigrationPreserveSystemAndNativeFontSettings() {
		val gson = Gson()
		val v2Sample = FancyConfig.Data(
			schemaVersion = FancyConfig.CURRENT_SCHEMA_VERSION,
			system = FancyConfig.SystemData(
				themeId = "legacy_dark_elevated",
				accentOverride = 0xFFFF2D55.toInt(),
				windowMaterial = WindowMaterial.MICA,
				blurStrength = 145,
				windowOpacity = 0.1f,
				languageMode = LanguageMode.EN_US,
			),
			features = linkedMapOf(
				NativeFontFeature.ID to gson.toJsonTree(
					NativeFontSettings(
						clarityMode = ClarityMode.SUBPIXEL_4X_1X,
						fontSizePt = 18.0f,
						gamma = 0.2f,
						sharpness = 2.0f,
					),
				),
			),
		)
		val restoredV2 = FancyConfig.fromJson(FancyConfig.toJson(v2Sample))
		assertEquals(FancyConfig.CURRENT_SCHEMA_VERSION, restoredV2.schemaVersion)
		assertEquals("fancy_midnight", restoredV2.system.themeId)
		assertEquals(WindowMaterial.MICA, restoredV2.system.windowMaterial)
		assertEquals(100, restoredV2.system.blurStrength)
		assertEquals(0.45f, restoredV2.system.windowOpacity, 1e-4f)
		assertEquals(LanguageMode.EN_US, restoredV2.system.languageMode)

		val decodedFont = gson.fromJson(restoredV2.features[NativeFontFeature.ID], NativeFontSettings::class.java).sanitize()
		assertEquals(ClarityMode.SUBPIXEL_4X_1X, decodedFont.clarityMode)
		assertEquals(11.5f, decodedFont.fontSizePt, 1e-4f)
		assertEquals(0.55f, decodedFont.gamma, 1e-4f)
		assertEquals(0.50f, decodedFont.sharpness, 1e-4f)

		// 验证旧版扁平 v1 settings.json 自动迁移至 system + features.native_font 并丢弃已废弃 hud* 字段
		val legacyV1Json = """
			{
			  "themeId": "fancy_light",
			  "windowMaterial": "FROSTED",
			  "blurStrength": 80,
			  "windowOpacity": 0.78,
			  "languageMode": "ZH_CN",
			  "fontEnabled": false,
			  "fontSizePt": 10.5,
			  "gamma": 1.15,
			  "hudEnabled": true,
			  "hudTitle": "OldDemoHud"
			}
		""".trimIndent()
		val migrated = FancyConfig.fromJson(legacyV1Json)
		assertEquals(FancyConfig.CURRENT_SCHEMA_VERSION, migrated.schemaVersion)
		assertEquals("fancy_light", migrated.system.themeId)
		assertEquals(80, migrated.system.blurStrength)
		assertEquals(LanguageMode.ZH_CN, migrated.system.languageMode)
		assertTrue(migrated.features.containsKey(NativeFontFeature.ID))
		assertFalse(migrated.features.containsKey("hud"))

		val migratedFont = gson.fromJson(migrated.features[NativeFontFeature.ID], NativeFontSettings::class.java).sanitize()
		assertFalse(migratedFont.enabled)
		assertEquals(10.5f, migratedFont.fontSizePt, 1e-4f)
		assertEquals(1.15f, migratedFont.gamma, 1e-4f)

		// 编解码器重置不会破坏运行时默认参数
		val prevEnabled = HdFontConfig.enabled
		try {
			NativeFontConfigCodec.resetToDefaults()
			assertTrue(HdFontConfig.enabled)
			assertEquals(9.0f, HdFontConfig.fontSizePt, 1e-4f)
		} finally {
			HdFontConfig.enabled = prevEnabled
		}
	}

	@Test
	fun bundledI18nTablesAreCompleteConsistentAndSwitchCleanly() {
		val zh = I18n.table("zh_cn")
		val en = I18n.table("en_us")
		assertTrue(zh.size >= 100, "内嵌 zh_cn.json 应完整加载: ${zh.size}")
		assertEquals(zh.keys, en.keys, "zh_cn.json 与 en_us.json 键集合必须 100% 完全一致")

		val placeholderRegex = Regex("%(?:\\d+\\$)?[\\-+# 0,(]*(?:\\d+)?(?:\\.\\d+)?[a-zA-Z%]")
		for ((key, zhVal) in zh) {
			val enVal = en.getValue(key)
			assertTrue(zhVal.isNotBlank(), "中文翻译不能为空: $key")
			assertTrue(enVal.isNotBlank(), "英文翻译不能为空: $key")
			val zhPlaceholders = placeholderRegex.findAll(zhVal).map { it.value }.toList()
			val enPlaceholders = placeholderRegex.findAll(enVal).map { it.value }.toList()
			assertEquals(zhPlaceholders, enPlaceholders, "中英文占位符签名必须匹配: $key")
		}

		// 静态扫描客户端源码中的所有翻译键，确保无任何死键或漏翻键
		val srcRoot = Paths.get("src/client")
		if (Files.exists(srcRoot)) {
			val keyLiteralRegex = Regex("\"(fancyminecraft\\.[a-z0-9_.-]+|key\\.(?:category\\.)?fancyminecraft\\.[a-z0-9_.-]+)\"")
			val referencedKeys = LinkedHashSet<String>()
			Files.walk(srcRoot).use { stream ->
				stream.filter { Files.isRegularFile(it) }.forEach { path ->
					val name = path.fileName.toString()
					if (name.endsWith(".kt") || name.endsWith(".java")) {
						val content = Files.readString(path)
						for (m in keyLiteralRegex.findAll(content)) {
							referencedKeys.add(m.groupValues[1])
						}
					}
				}
			}
			assertTrue(referencedKeys.isNotEmpty())
			for (k in referencedKeys) {
				assertTrue(zh.containsKey(k), "zh_cn.json 缺少源码引用的翻译键: $k")
				assertTrue(en.containsKey(k), "en_us.json 缺少源码引用的翻译键: $k")
			}
		}

		val prev = FancyConfig.languageMode
		try {
			FancyConfig.languageMode = LanguageMode.ZH_CN
			assertTrue(I18n.isChinese())
			assertEquals("总览", I18n.tr("fancyminecraft.nav.overview"))
			assertEquals("个性化", I18n.tr("fancyminecraft.nav.personalization"))
			assertEquals("字体", I18n.tr("fancyminecraft.feature.native_font.title"))
			assertEquals("144 FPS", I18n.tr("fancyminecraft.app.fps_badge", 144))

			FancyConfig.languageMode = LanguageMode.EN_US
			assertFalse(I18n.isChinese())
			assertEquals("Overview", I18n.tr("fancyminecraft.nav.overview"))
			assertEquals("Personalization", I18n.tr("fancyminecraft.nav.personalization"))
			assertEquals("Fonts", I18n.tr("fancyminecraft.feature.native_font.title"))
			assertEquals("unknown.key.test", I18n.tr("unknown.key.test"))
		} finally {
			FancyConfig.languageMode = prev
		}
	}

	@Test
	fun fancyDropdownHandlesWideTriggerAndLongScrollableOptionsSafely() {
		var pickedIdx = -1
		val options = (1..50).map { "System Font Option #$it" }
		val dropdown = FancyDropdown(
			label = "主字体",
			options = options,
			selectedIndex = 0,
			onChanged = { idx, _ -> pickedIdx = idx },
		)
		// 宽表单行触发 trig.width = 240f（曾因 coerceIn(240f, 232f) 空区间抛出 IllegalArgumentException）
		dropdown.layout(Rect(20f, 80f, 440f, UiTokens.CONTROL_H))
		val ctx = testContext(recordingRenderer())
		assertTrue(dropdown.mouseClicked(ctx, 350.0, 90.0, UiInput.LEFT_BUTTON))
		assertTrue(ctx.overlays.hasActivePopup, "宽触发器 + 50 项超长下拉菜单必须无异常展开")

		// 渲染、滚动并点击菜单内某一项
		repeat(10) { ctx.overlays.render(ctx) }
		assertTrue(ctx.overlays.mouseScrolled(ctx, 350.0, 150.0, 0.0, -4.0), "超长下拉菜单应支持滚轮平滑滚动")
		assertTrue(ctx.overlays.mouseClicked(ctx, 350.0, 140.0, UiInput.LEFT_BUTTON))
		assertTrue(pickedIdx > 0, "滚动后点击下拉选项应命中下方条目: $pickedIdx")
		assertFalse(ctx.overlays.hasActivePopup)
	}

	@Test
	fun interactiveClickAndTextFieldAreSafeWithoutRenderer() {
		val ctx = testContext()
		val tf = FancyTextField(value = "Fancy Desktop")
		tf.layout(Rect(20f, 20f, 200f, 19f))

		assertFalse(tf.mouseClicked(ctx, 80.0, 30.0, 0))
		assertTrue(tf.mouseClicked(ctx, 80.0, 30.0, UiInput.LEFT_BUTTON))
		assertTrue(ctx.isFocused(tf))
		assertTrue(ctx.measureTextWidth("Hello 世界") > 0f)

		var toggled = false
		val sw = FancySwitch(label = "Toggle", checked = false) { toggled = it }
		sw.layout(Rect(20f, 60f, 240f, 22f))
		assertFalse(sw.mouseClicked(ctx, 100.0, 70.0, 0))
		assertTrue(sw.mouseClicked(ctx, 100.0, 70.0, UiInput.LEFT_BUTTON))
		assertTrue(sw.mouseReleased(ctx, 100.0, 70.0, UiInput.LEFT_BUTTON))
		assertTrue(toggled)
		assertTrue(sw.checked)
	}

	@Test
	fun groupedSectionCachesWrappedFooterAndBuildsLayout() {
		val section = FancyGroupedSection(
			header = "Header",
			footer = "这是一段会自动换行并在宽度不变时命中缓存的长说明文字，用于测试布局与零每帧分配。",
		)
		section.addControlRow(FancySwitch(label = "Item 1"))
		section.addControlRow(FancyButton(text = "Action"))
		val hNarrow = section.measureHeight(180f)
		val hWide = section.measureHeight(420f)
		assertTrue(hNarrow > hWide)
		section.layout(Rect(0f, 0f, 260f, hNarrow))
		assertEquals(260f, section.bounds.width, 1e-4f)
	}

	@Test
	fun animationsMathColorsAndLayoutsConvergeCorrectly() {
		val spring = SpringFloat.interactive(0f).apply { setTarget(100f) }
		repeat(120) { spring.update(1f / 60f, reducedMotion = false) }
		assertTrue(spring.current in 98f..102f)

		val anim = AnimatedFloat(0f, 10f).apply { setTarget(1f) }
		anim.update(0.05f, reducedMotion = true)
		assertEquals(1f, anim.value, 1e-4f)

		assertEquals(0f, Easing.CUBIC_OUT(0f), 1e-5f)
		assertEquals(1f, Easing.CUBIC_OUT(1f), 1e-5f)

		val animCol = AnimatedColor(0xFF000000.toInt()).apply { setTarget(0xFFFFFFFF.toInt()) }
		assertNotEquals(0xFF000000.toInt(), animCol.update(1f / 60f, reducedMotion = false))

		assertEquals(0xFFFFFFFF.toInt(), ColorUtil.bestForeground(0xFF000000.toInt()))
		assertEquals(0xFF000000.toInt(), ColorUtil.bestForeground(0xFFFFFFFF.toInt()))
		assertTrue(SquircleMath.squircleBoxSdf(0f, 0f, 20f, 20f, 8f) < 0f)
		assertTrue(SquircleMath.squircleBoxSdf(20f, 20f, 20f, 20f, 8f) > 0f)
		assertTrue(ScrollContainer.rubberBandOffset(50f, 300f) in 10f..50f)

		val col = Column(gap = 6f)
		UiBuilder(col).apply {
			row(gap = 8f) {
				button("A")
				button("B")
			}
			grid(columns = 2) {
				button("C")
				button("D")
			}
		}
		assertTrue(col.measureHeight(300f) > 40f)
	}

	@Test
	fun backdropBlurManagerIsDecoupledViaScreenBlurProvider() {
		assertFalse(BackdropBlurManager.isScreenBlurOverrideActive())
		assertEquals(0, BackdropBlurManager.screenDynamicBlurStrength())

		val prevMat = FancyConfig.windowMaterial
		val stub = object : ScreenBlurProvider {
			override fun isBlurOverrideActive(): Boolean = true
			override fun getDynamicBlurStrength(): Int = 76
		}
		try {
			FancyConfig.windowMaterial = WindowMaterial.FROSTED
			BackdropBlurManager.attachScreenBlurProvider(stub)
			assertTrue(BackdropBlurManager.isScreenBlurOverrideActive())
			assertEquals(76, BackdropBlurManager.screenDynamicBlurStrength())
		} finally {
			BackdropBlurManager.detachScreenBlurProvider(stub)
			FancyConfig.windowMaterial = prevMat
		}
		assertFalse(BackdropBlurManager.isScreenBlurOverrideActive())
	}

	@Test
	fun featureRegistryAndHubPagesDecouplingWorkWithoutSideEffects() {
		FeatureBootstrap.ensureRegistered()
		assertNotNull(FeatureRegistry.findById(NativeFontFeature.ID))

		val ctx = testContext(recordingRenderer())
		var toastCount = 0
		var rebuildCount = 0
		var navigatedFeature: String? = null
		val host = testFeatureHost(
			ctx = ctx,
			onNotify = { _, _, _ -> toastCount++ },
			onRebuild = { rebuildCount++ },
			onNavigateFeature = { navigatedFeature = it },
		)

		val overviewCol = Column(gap = UiTokens.SECTION_GAP)
		OverviewPage.build(UiBuilder(overviewCol), host)

		val fontCol = Column(gap = UiTokens.SECTION_GAP)
		NativeFontFeature.buildSettings(UiBuilder(fontCol), host)

		val personalizationCol = Column(gap = UiTokens.SECTION_GAP)
		PersonalizationRegistry.buildAll(UiBuilder(personalizationCol), host)

		// 构建所有页面必须 0 副作用
		assertEquals(0, toastCount)
		assertEquals(0, rebuildCount)
		assertFalse(ctx.overlays.hasActivePopup)
		assertEquals(4, fontCol.children.size, "字体详情页应包含 4 个结构化分组（字体/渲染/微调/预览）")
		assertEquals(7, personalizationCol.children.size, "个性化页面应由 7 个独立解耦分段装配而成")

		// 验证无框悬浮图标阵渲染、左键单击进入详情与右键单击快捷切换
		val firstGrid = overviewCol.children.first() as FeatureCategoryGrid
		val gridContainer = firstGrid.children.last() as ContainerNode
		val firstTile = gridContainer.children.first() as FramelessFeatureTile
		firstGrid.layout(Rect(0f, 0f, 440f, firstGrid.measureHeight(440f)))
		firstGrid.render(ctx)
		assertTrue(firstTile.mouseClicked(ctx, firstTile.bounds.centerX.toDouble(), firstTile.bounds.y + 24.0, UiInput.LEFT_BUTTON))
		assertTrue(firstTile.mouseReleased(ctx, firstTile.bounds.centerX.toDouble(), firstTile.bounds.y + 24.0, UiInput.LEFT_BUTTON))
		assertEquals(NativeFontFeature.ID, navigatedFeature)

		// 动态插件扩展性验证：注册一个临时新功能，无需改任何管理页面代码即自动进入总览与 HUD 图层
		val dummyHud = object : FeatureHudLayer {
			override val id: String = "test_dummy_hud"
			override fun isVisible(mc: Minecraft): Boolean = true
			override fun render(mc: Minecraft, renderer: UiRenderer, theme: UiTheme, deltaSeconds: Float) {}
		}
		val dummyFeature = object : FancyFeature {
			override val meta = FeatureMeta(
				id = "test_dummy_feature",
				titleKey = "fancyminecraft.category.hud",
				summaryKey = "fancyminecraft.category.hud",
				icon = UiIcon.WIDGET,
				category = FeatureCategory.HUD,
				order = 99,
			)
			override var enabled: Boolean = true
			override fun setEnabled(enabled: Boolean, host: FeatureHost?) { this.enabled = enabled }
			override fun hudLayer(): FeatureHudLayer = dummyHud
			override fun buildSettings(root: UiBuilder, host: FeatureHost) {
				root.section(header = "Dummy") { switch(label = "Enabled", checked = enabled) }
			}
		}
		try {
			FeatureRegistry.register(dummyFeature)
			val expandedOverview = Column(gap = UiTokens.SECTION_GAP)
			OverviewPage.build(UiBuilder(expandedOverview), host)
			assertTrue(expandedOverview.children.size >= 2, "新增不同分类子功能后总览页应自动增列新分类分组")
			assertTrue(FeatureRegistry.activeHudLayers().any { it.id == dummyHud.id })
		} finally {
			FeatureRegistry.unregister(dummyFeature.meta.id)
		}
		assertFalse(FeatureRegistry.activeHudLayers().any { it.id == dummyHud.id })
	}

	@Test
	fun vanillaGuiFeatureRouterAndTitleScreenLayoutWorkAcrossAllResolutions() {
		FeatureBootstrap.ensureRegistered()
		assertNotNull(FeatureRegistry.findById(VanillaGuiFeature.ID))

		val ctx = testContext(recordingRenderer())
		var toastCount = 0
		val host = testFeatureHost(ctx, onNotify = { _, _, _ -> toastCount++ })

		// 1. 界面子功能详情页零副作用构建 2 个分组，且总览网格自动呈现字体 + 界面双磁贴
		val guiCol = Column(gap = UiTokens.SECTION_GAP)
		VanillaGuiFeature.buildSettings(UiBuilder(guiCol), host)
		assertEquals(0, toastCount)
		assertEquals(2, guiCol.children.size, "界面接管详情页应包含 2 个结构化分组（界面总控 / 标题屏幕）")

		val overviewCol = Column(gap = UiTokens.SECTION_GAP)
		OverviewPage.build(UiBuilder(overviewCol), host)
		val visualGrid = overviewCol.children.first() as FeatureCategoryGrid
		val tiles = (visualGrid.children.last() as ContainerNode).children
		assertTrue(tiles.size >= 2, "总览网格应自动包含字体与界面两枚无框图标单元: ${tiles.size}")

		// 2. 配置编解码往返一致
		val gson = Gson()
		val prevSnapshot = VanillaGuiConfig.snapshot()
		try {
			val custom = VanillaGuiSettings(
				enabled = true,
				replaceTitleScreen = false,
				titleShowVanillaLogo = false,
				titleShowSplash = false,
				titleShowRealms = false,
				titleShowFpsBadge = false,
			)
			VanillaGuiConfig.decodeAndApply(gson.toJsonTree(custom), gson)
			assertFalse(VanillaGuiFeature.shouldReplaceTitleScreen())
			assertFalse(VanillaGuiConfig.titleShowVanillaLogo)
			assertFalse(VanillaGuiConfig.titleShowRealms)

			VanillaGuiConfig.resetToDefaults()
			assertTrue(VanillaGuiFeature.shouldReplaceTitleScreen())
			assertTrue(VanillaGuiConfig.titleShowVanillaLogo)
			assertTrue(VanillaGuiConfig.titleShowRealms)
		} finally {
			VanillaGuiConfig.apply(prevSnapshot)
		}

		// 3. 路由网关支持总开关透传、Bypass 绕过与适配器匹配
		val dummyAdapter = object : ScreenAdapter {
			override val id: String = "test_adapter"
			override fun matches(screen: net.minecraft.client.gui.screens.Screen): Boolean = false
			override fun createReplacement(original: net.minecraft.client.gui.screens.Screen): net.minecraft.client.gui.screens.Screen = original
		}
		try {
			GuiTakeoverRouter.register(dummyAdapter)
			assertTrue(GuiTakeoverRouter.registeredAdapters().any { it.id == dummyAdapter.id })
			assertNull(GuiTakeoverRouter.intercept(null))
			assertEquals("bypass_ok", GuiTakeoverRouter.runBypassed { "bypass_ok" })
		} finally {
			GuiTakeoverRouter.unregister(dummyAdapter.id)
		}

		// 4. 开放式全景标题屏幕布局在常规屏与矮屏下零重叠、右侧敞开全景、底部 Dock 5 枚等边按钮严格齐平
		for ((w, h) in listOf(1600 to 900, 1280 to 720, 854 to 480, 640 to 360, 480 to 290)) {
			for (showLogo in listOf(true, false)) {
				for (showRealms in listOf(true, false)) {
					val tl = TitleScreenLayout.compute(w, h, showLogo, showRealms)
					assertEquals(if (showRealms) 3 else 2, tl.primaryRects.size)
					assertTrue(tl.scrimWidth <= w * 0.60f + 1f, "左侧羽化层不应遮盖右侧主体全景")
					assertTrue(tl.primaryRects.first().right < w * 0.56f, "左侧开放式导航应释放右侧全景空间")
					for (i in 0 until tl.primaryRects.lastIndex) {
						assertTrue(tl.primaryRects[i].bottom <= tl.primaryRects[i + 1].y + 0.5f)
					}
					assertTrue(tl.primaryRects.last().bottom <= tl.dividerY + 0.5f)
					assertTrue(tl.dividerY <= tl.optionsRect.y + 0.5f)
					assertTrue(tl.optionsRect.bottom <= tl.managerRect.y + 0.5f)
					assertTrue(tl.managerRect.bottom <= tl.dockRect.y + 0.5f, "左侧导航不得与底部悬浮 Dock 重叠")
					assertTrue(tl.dockRect.x >= 0f && tl.dockRect.right <= w + 1f)
					assertTrue(tl.dockRect.bottom <= h + 1f)
					for (btn in listOf(tl.languageRect, tl.accessibilityRect, tl.themeRect, tl.dockManagerRect, tl.quitRect)) {
						assertEquals(btn.width, btn.height, 0.5f, "Dock 图标按钮必须为等边正方形")
					}
					assertTrue(tl.languageRect.right <= tl.accessibilityRect.x + 0.5f)
					assertTrue(tl.accessibilityRect.right <= tl.themeRect.x + 0.5f)
					assertTrue(tl.themeRect.right <= tl.dockManagerRect.x + 0.5f)
					assertTrue(tl.dockManagerRect.right <= tl.dockSeparatorX + 0.5f)
					assertTrue(tl.dockSeparatorX <= tl.quitRect.x + 0.5f)
					assertTrue(tl.quitRect.right <= tl.dockRect.right + 0.5f)
				}
			}
		}
	}

	@Test
	fun hubLayoutMaintainsNonOverlappingGeometryAcrossStandardAndCompactScreens() {
		for ((w, h) in listOf(1600 to 900, 1280 to 720, 854 to 480, 640 to 360, 480 to 290)) {
			val layout = HubLayout.compute(w, h)
			assertTrue(layout.windowRect.width <= UiTokens.WINDOW_MAX_W + 1f)
			assertTrue(layout.windowRect.height <= UiTokens.WINDOW_MAX_H + 1f)
			assertTrue(layout.sidebarRect.width in (UiTokens.SIDEBAR_MIN_W - 1f)..(UiTokens.SIDEBAR_MAX_W + 1f))
			assertEquals(UiTokens.TOPBAR_H, layout.topbarRect.height, 1f)
			assertTrue(layout.searchBoxRect.bottom <= layout.profileRowRect.y + 0.5f)
			assertTrue(layout.profileRowRect.bottom <= layout.overviewRowRect.y + 0.5f)
			assertTrue(layout.overviewRowRect.bottom <= layout.featuresViewportRect.y + 0.5f)
			assertTrue(layout.featuresViewportRect.bottom <= layout.personalizationRowRect.y + 0.5f)
			if (layout.showSidebarFooter) {
				assertTrue(layout.personalizationRowRect.bottom <= layout.footerRowRect.y + 0.5f)
			}
		}
	}

	@Test
	fun hubSearchEngineSupportsLocalFilteringAndGlobalCrossFeatureLookup() {
		FeatureBootstrap.ensureRegistered()
		val prevLang = FancyConfig.languageMode
		try {
			FancyConfig.languageMode = LanguageMode.EN_US
			val ctx = testContext()
			val host = testFeatureHost(ctx)
			val col = Column()
			PersonalizationRegistry.buildAll(UiBuilder(col), host)
			val scroll = ScrollContainer(col)
			scroll.layout(Rect(0f, 0f, 400f, 300f))

			assertTrue(HubSearchEngine.filterPage(scroll, "mica"))
			assertTrue(col.children.any { it.visible })

			assertFalse(HubSearchEngine.filterPage(scroll, "zzzz_no_match_xyz"))
			assertTrue(col.children.none { it.visible })

			assertTrue(HubSearchEngine.filterPage(scroll, ""))
			assertTrue(col.children.all { it.visible })

			// 跨模块全局搜索：搜索字体关键词命中 NativeFontFeature，搜索语言命中 PersonalizationSection
			val fontHits = HubSearchEngine.searchGlobal("freetype")
			assertTrue(fontHits.features.any { it.meta.id == NativeFontFeature.ID })

			val langHits = HubSearchEngine.searchGlobal("language")
			assertTrue(langHits.personalizationSections.any { it.id == "language" })
		} finally {
			FancyConfig.languageMode = prevLang
		}
	}

	@Test
	fun groupedSectionAndFancyCardRenderTheirChildren() {
		val recordedTexts = mutableListOf<String>()
		var shapeCount = 0
		val renderCtx = testContext(recordingRenderer(recordedTexts, onShape = { shapeCount++ }))

		val section = FancyGroupedSection(header = "测试分组", footer = "分组注释", showAlignmentGuides = true)
		section.addControlRow(FancySwitch(label = "开关子控件", checked = true))
		section.addControlRow(FancyButton(text = "分组内按钮"))
		val sh = section.measureHeight(360f)
		section.layout(Rect(20f, 20f, 360f, sh))
		section.render(renderCtx)

		assertTrue(recordedTexts.any { it.contains("测试分组") })
		assertTrue(recordedTexts.any { it.contains("开关子控件") })
		assertTrue(recordedTexts.any { it.contains("分组内按钮") })
		assertTrue(shapeCount >= 6)

		recordedTexts.clear()
		val card = FancyCard(title = "独立卡片")
		card.addChild(FancyButton(text = "卡片内按钮"))
		val ch = card.measureHeight(280f)
		card.layout(Rect(20f, 20f, 280f, ch))
		card.render(renderCtx)

		assertTrue(recordedTexts.any { it.contains("独立卡片") })
		assertTrue(recordedTexts.any { it.contains("卡片内按钮") })
	}

	@Test
	fun overlayAndToastAnimateBidirectionallyWithFrostedSurfaces() {
		var frostedCount = 0
		val renderCtx = testContext(recordingRenderer(onFrosted = { frostedCount++ }))
		var lastOpen = -1f

		renderCtx.overlays.showPopup(
			"owner",
			object : OverlayManager.OverlayPopup {
				override fun bounds(): Rect = Rect(100f, 100f, 200f, 120f)
				override fun render(ctx: UiContext, openProgress: Float) { lastOpen = openProgress }
				override fun mouseClicked(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean = true
			},
		)
		repeat(25) { renderCtx.overlays.render(renderCtx) }
		assertTrue(lastOpen > 0.85f)

		renderCtx.overlays.dismissPopup()
		assertFalse(renderCtx.overlays.hasActivePopup)
		renderCtx.overlays.render(renderCtx)
		assertTrue(lastOpen > 0.05f, "关闭弹窗应播放平滑缩隐动画而非瞬间清零")
		repeat(80) { renderCtx.overlays.render(renderCtx) }

		renderCtx.toasts.push("Notice 1", "First", ToastManager.ToastType.INFO, durationSeconds = 1.2f)
		renderCtx.toasts.push("Notice 2", "Second", ToastManager.ToastType.SUCCESS, durationSeconds = 3.0f)
		assertEquals(2, renderCtx.toasts.activeCount)
		repeat(10) { renderCtx.toasts.render(renderCtx) }
		assertTrue(frostedCount > 0, "毛玻璃模式下通知横幅应通过 drawFrostedRect 绘制局部高斯毛玻璃")
	}

	@Test
	fun atlasBaselineAlwaysSnapsToIntegerPhysicalPixels() {
		for (scale in listOf(1f, 2f, 3f, 4f)) {
			for (shift in listOf(-0.35f, 0f, 0.15f, 0.25f, 0.42f)) {
				val snapped = HdAtlasPage.snapBaselineToPixelGrid(shift, scale)
				val phys = snapped * scale
				assertEquals(kotlin.math.round(phys), phys, 1e-4f)
			}
		}
	}

	@Test
	fun noDemoPackageOrLegacyOsBrandTermsExistInClientSources() {
		val termMac = "mac"
		val termOs = "os"
		val termI = "i"
		val termApple = "apple"
		val forbidden = Regex("(?i)\\b($termMac|$termMac$termOs|$termI$termOs|$termApple)\\b|$termMac$termOs|$termMac\\s*$termOs|$termI$termOs\\s*18")
		for ((key, value) in I18n.allEntries()) {
			assertFalse(
				forbidden.containsMatchIn(value),
				"可见文案 [$key] 不应包含系统品牌字样: $value",
			)
		}
		for (preset in ThemeManager.presets) {
			assertFalse(
				forbidden.containsMatchIn(preset.localizedName()),
				"主题显示名不应包含系统品牌字样: ${preset.localizedName()}",
			)
			assertFalse(
				forbidden.containsMatchIn(preset.id),
				"主题 ID 不应包含系统品牌字样: ${preset.id}",
			)
		}

		// 确保 demo 包已彻底清除，且客户端源码无任何 demo 包引用或旧系统前缀
		assertFalse(Files.exists(Paths.get("src/client/kotlin/net/theresa/fancymc/demo")), "demo 包必须已彻底删除")

		val srcRoot = Paths.get("src/client")
		if (Files.exists(srcRoot)) {
			val badNameRegex = Regex("(?i)($termMac$termOs|\\b$termI$termOs|${termI}os[A-Z0-9_])")
			val declRegex = Regex("\\b(class|object|interface|enum\\s+class)\\s+([A-Za-z0-9_]+)")
			Files.walk(srcRoot).use { stream ->
				stream.filter { Files.isRegularFile(it) }.forEach { path ->
					val fileName = path.fileName.toString()
					assertFalse(badNameRegex.containsMatchIn(fileName), "源文件名不应包含旧系统前缀: $fileName")
					if (fileName.endsWith(".kt") || fileName.endsWith(".java") || fileName.endsWith(".fsh") || fileName.endsWith(".vsh")) {
						val content = Files.readString(path)
						assertFalse(content.contains("net.theresa.fancymc.demo"), "生产代码不应引用已移除的 demo 包: $fileName")
						for (m in declRegex.findAll(content)) {
							val typeName = m.groupValues[2]
							assertFalse(badNameRegex.containsMatchIn(typeName), "类/对象命名不应包含旧系统前缀: $typeName in $fileName")
						}
						assertFalse(
							forbidden.containsMatchIn(content),
							"源码或着色器注释不应残留旧系统品牌词: $fileName",
						)
					}
				}
			}
		}
	}

	@Test
	fun desktopFormControlsStayCompactAndRightAlignedInButtonRow() {
		val btnA = FancyButton("保存配置")
		val btnB = FancyButton("恢复默认")
		assertEquals(20f, btnA.measureHeight(400f), 1e-3f)
		assertEquals(20f, FancySwitch("开关").measureHeight(400f), 1e-3f)
		assertEquals(20f, FancySlider("强度").measureHeight(400f), 1e-3f)
		assertEquals(20f, FancySegmentedControl(listOf("毛玻璃", "云母", "纯色"), label = "窗口材质").measureHeight(400f), 1e-3f)
		assertEquals(20f, FancyDropdown(label = "预设方案", options = listOf("默认")).measureHeight(400f), 1e-3f)
		assertEquals(20f, FancyTextField(label = "标题").measureHeight(400f), 1e-3f)

		val row = Row(gap = 8f, align = Row.Alignment.END).apply {
			addWeighted(btnA)
			addWeighted(btnB)
		}
		row.layout(Rect(0f, 0f, 420f, 20f))
		assertTrue(btnA.bounds.width < 120f, "桌面按钮应自适应文本自然宽度而非拉满半行: ${btnA.bounds.width}")
		assertTrue(btnB.bounds.width < 120f, "桌面按钮应自适应文本自然宽度而非拉满半行: ${btnB.bounds.width}")
		assertEquals(420f, btnB.bounds.right, 0.5f, "桌面表单按钮组默认应优雅右对齐")
		assertEquals(btnA.bounds.right + 8f, btnB.bounds.x, 0.5f)
	}

	@Test
	fun concentricCornerRadiiAndTopInsetScrollGuardWorkCorrectly() {
		for (preset in ThemeManager.presets) {
			assertTrue(preset.windowRadius > preset.cardRadius)
			assertTrue(preset.cardRadius > preset.surfaceRadius)
			assertTrue(preset.surfaceRadius > preset.controlRadius)
			assertTrue(preset.controlRadius > preset.innerControlRadius)
			assertTrue(preset.innerControlRadius >= 3f)
			assertEquals(preset.controlRadius + UiTokens.WINDOW_CORNER_PAD, preset.windowRadius, 1e-4f)
			assertEquals(preset.controlRadius + UiTokens.POPOVER_PAD, preset.cardRadius, 1e-4f)
			assertEquals(preset.innerControlRadius + 1.5f, preset.controlRadius, 1e-4f)
		}
		assertEquals(UiTokens.CONTROL_H, UiTokens.VALUE_PILL_H, 1e-4f)
		assertEquals(UiTokens.CONTROL_H, UiTokens.COLOR_WELL_H, 1e-4f)

		var clicked = 0
		val col = Column(gap = 8f).apply {
			repeat(10) { i ->
				addChild(FancyButton("按钮 $i") { clicked++ })
			}
		}
		val scroll = ScrollContainer(col).padding(16f, 11f).topInset(36f)
		scroll.layout(Rect(0f, 0f, 400f, 180f))

		val ctx = testContext(recordingRenderer())
		scroll.mouseScrolled(ctx, 100.0, 100.0, 0.0, -3.0)
		repeat(20) { scroll.render(ctx) }
		assertTrue(scroll.visualScrollOffset > 10f, "滚动后 visualScrollOffset 应反映平滑偏移供顶栏毛玻璃使用")

		assertFalse(scroll.mouseClicked(ctx, 100.0, 18.0, UiInput.LEFT_BUTTON))
		assertEquals(0, clicked)
	}

	@Test
	fun designTokensAndSemanticThemeSurfacesAreConsistent() {
		val popovers = ThemeManager.presets.map { it.popoverBg }.toSet()
		val controls = ThemeManager.presets.map { it.controlSurface }.toSet()
		val tiles = ThemeManager.presets.map { it.tileBg }.toSet()
		val canvases = ThemeManager.presets.map { it.canvasBg }.toSet()
		assertEquals(ThemeManager.presets.size, popovers.size)
		assertEquals(ThemeManager.presets.size, controls.size)
		assertEquals(ThemeManager.presets.size, tiles.size)
		assertEquals(ThemeManager.presets.size, canvases.size)
		for (preset in ThemeManager.presets) {
			assertTrue(ColorUtil.alpha(preset.popoverBg) > 180)
			assertTrue(ColorUtil.alpha(preset.controlSurface) > 30)
			assertTrue(ColorUtil.alpha(preset.controlSurfaceHover) > 30)
			assertNotEquals(preset.controlSurface, preset.controlSurfaceHover)
			assertTrue(ColorUtil.alpha(preset.tileBg) > 160)
			assertTrue(ColorUtil.alpha(preset.canvasBg) > 160)
			assertTrue(ColorUtil.alpha(preset.focusRing) > 160)
		}

		val colW = UiTokens.formRightColWidth(440f)
		assertTrue(colW in 136f..240f)

		val iconBtn = FancyButton("午夜", leadingIcon = UiIcon.APPEARANCE)
		val naturalW = iconBtn.measureNaturalWidth()
		assertTrue(naturalW in 44f..110f, "带图标的桌面顶栏按钮自然宽度应精巧适中: $naturalW")
		val closeIconBtn = FancyButton("", leadingIcon = UiIcon.CLOSE_X, variant = FancyButton.Variant.PLAIN, hoverDanger = true)
		assertEquals(UiTokens.CONTROL_H, closeIconBtn.measureNaturalWidth(), 1e-3f)
		assertEquals(closeIconBtn.measureHeight(100f), closeIconBtn.measureNaturalWidth(), 1e-3f)
		val snappedSq = UiTokens.snapRectToPixels(100.37f, 20.62f, UiTokens.CONTROL_H, UiTokens.CONTROL_H)
		assertEquals(snappedSq.width, snappedSq.height, 1e-5f)
		assertEquals(6f, ThemeManager.presets.first().controlRadius, 1e-4f)
		assertEquals(12f, ThemeManager.presets.first().windowRadius, 1e-4f)

		val accentPicker = FancyAccentColorPicker(
			options = listOf(FancyAccentColorPicker.AccentOption("blue", 0xFF2563EB.toInt(), "蓝")),
			selectedKey = "blue",
			label = "预设颜色",
		)
		assertEquals(UiTokens.CONTROL_H, accentPicker.measureHeight(400f), 1e-3f)
		assertEquals(UiTokens.CONTROL_H, FancyColorPicker("色井").measureHeight(400f), 1e-3f)

		assertEquals(net.theresa.fancymc.render.FontWeight.SEMIBOLD, TextStyle.HEADLINE.weight)
		assertEquals(net.theresa.fancymc.render.FontWeight.SEMIBOLD, TextStyle.SECTION_TITLE.weight)
		assertEquals(net.theresa.fancymc.render.FontWeight.MEDIUM, TextStyle.BODY_MEDIUM.weight)
		assertEquals(net.theresa.fancymc.render.FontWeight.REGULAR, TextStyle.BODY.weight)
		assertEquals(net.theresa.fancymc.render.FontWeight.REGULAR, TextStyle.CAPTION.weight)
	}

	@Test
	fun refactoringUiDepthAndCoolSlateHierarchyHoldStrictly() {
		val light = UiTheme.LIGHT
		assertNotEquals(0xFF000000.toInt(), light.textPrimary)
		assertTrue(ColorUtil.blue(light.textPrimary) > ColorUtil.red(light.textPrimary))
		assertTrue(ColorUtil.blue(light.textSecondary) > ColorUtil.red(light.textSecondary))
		assertTrue(ColorUtil.luminance(light.controlBg) < ColorUtil.luminance(light.controlSurface))

		for (dark in listOf(UiTheme.DARK, UiTheme.MIDNIGHT)) {
			val wellLum = ColorUtil.luminance(dark.controlBg)
			val cardLum = ColorUtil.luminance(dark.cardBg)
			val raisedLum = ColorUtil.luminance(dark.controlSurface)
			val popLum = ColorUtil.luminance(dark.popoverBg)
			assertTrue(
				wellLum < cardLum && cardLum < raisedLum && raisedLum < popLum,
				"${dark.id} 必须满足 Lighter = Closer 景深定律: well=$wellLum, card=$cardLum, raised=$raisedLum, pop=$popLum",
			)
		}
		// 深色主题（DARK）严格保持纯净中性深炭灰（零明显蓝偏，|B - R| <= 6），午夜主题（MIDNIGHT）保留深海夜蓝特色
		for (surface in listOf(UiTheme.DARK.windowBg, UiTheme.DARK.cardBg, UiTheme.DARK.controlSurface, UiTheme.DARK.popoverBg)) {
			val blueCast = kotlin.math.abs(ColorUtil.blue(surface) - ColorUtil.red(surface))
			assertTrue(blueCast <= 6, "UiTheme.DARK 应保持纯净中性深炭灰而非发蓝: color=0x${Integer.toHexString(surface)}, |B-R|=$blueCast")
		}
		assertTrue(ColorUtil.blue(UiTheme.MIDNIGHT.cardBg) > ColorUtil.red(UiTheme.MIDNIGHT.cardBg), "MIDNIGHT 午夜主题保留冷蓝深海调性")
	}

	@Test
	fun globalNotificationsUseTranslucentFloatingGlassAndTypographyHierarchy() {
		val prevMaterial = FancyConfig.windowMaterial
		val prevStrength = FancyConfig.blurStrength
		try {
			FancyConfig.windowMaterial = WindowMaterial.FROSTED
			FancyConfig.blurStrength = 72

			val frostedModes = mutableListOf<Int>()
			val frostedAlphas = mutableListOf<Int>()
			val styledDraws = mutableListOf<Pair<String, TextStyle>>()
			val inspectorRenderer = object : UiRenderer {
				override fun drawRect(x: Float, y: Float, w: Float, h: Float, argb: Int) {}
				override fun drawGradientRect(x: Float, y: Float, w: Float, h: Float, topLeft: Int, topRight: Int, bottomRight: Int, bottomLeft: Int) {}
				override fun drawRoundedRect(x: Float, y: Float, w: Float, h: Float, radius: Float, argb: Int) {}
				override fun drawRoundedBorder(x: Float, y: Float, w: Float, h: Float, radius: Float, thickness: Float, argb: Int) {}
				override fun drawFrostedRect(x: Float, y: Float, w: Float, h: Float, radius: Float, tintArgb: Int, masterAlpha: Float, materialMode: Int) {
					frostedModes += materialMode
					frostedAlphas += ColorUtil.alpha(tintArgb)
				}
				override fun drawShadow(x: Float, y: Float, w: Float, h: Float, radius: Float, spread: Float, argb: Int) {}
				override fun drawCircle(cx: Float, cy: Float, radius: Float, argb: Int) {}
				override fun drawRing(cx: Float, cy: Float, radius: Float, argb: Int) {}
				override fun drawText(text: String, x: Float, y: Float, argb: Int, shadow: Boolean) {}
				override fun drawCenteredText(text: String, centerX: Float, y: Float, argb: Int, shadow: Boolean) {}
				override fun drawStyledText(text: String, x: Float, y: Float, style: TextStyle, argb: Int, shadow: Boolean) {
					styledDraws += text to style
				}
				override fun drawCenteredStyledText(text: String, centerX: Float, y: Float, style: TextStyle, argb: Int, shadow: Boolean) {
					styledDraws += text to style
				}
				override fun textWidth(text: String): Float = text.length * 6f
				override fun lineHeight(): Float = 9f
				override fun pushScissor(rect: Rect) {}
				override fun popScissor() {}
				override fun pushPose() {}
				override fun translate(dx: Float, dy: Float) {}
				override fun scale(sx: Float, sy: Float) {}
				override fun popPose() {}
			}

			val tm = ToastManager()
			tm.push("玻璃通知标题", "高斯模糊与倒计时细条", ToastManager.ToastType.SUCCESS, durationSeconds = 1.5f)
			val ctx = testContext(inspectorRenderer)
			repeat(12) { tm.render(ctx) }
			assertTrue(frostedModes.all { it == 3 }, "通知横幅应使用悬浮微玻璃 materialMode=3")
			assertTrue(frostedAlphas.all { it in 100..185 }, "通知横幅玻璃底色应保持清晰通透: ${frostedAlphas.firstOrNull()}")
			assertTrue(styledDraws.any { it.first == "玻璃通知标题" && it.second == TextStyle.BODY_MEDIUM })

			assertTrue(tm.mouseClicked(720.0, 26.0, UiInput.LEFT_BUTTON))
			repeat(90) { tm.render(ctx) }
			assertEquals(0, tm.activeCount, "点击关闭后通知应平滑滑出并清空队列")
		} finally {
			FancyConfig.windowMaterial = prevMaterial
			FancyConfig.blurStrength = prevStrength
		}
	}

	@Test
	fun popoverMenuComputesCompactBoundsAutoFlipsAndKeepsZeroHoverWeightShift() {
		var picked = ""
		val entries = listOf(
			FancyPopoverMenu.MenuItem("浅色", selected = false, swatchArgb = 0xFFF4F6FA.toInt()) { picked = "light" },
			FancyPopoverMenu.MenuItem("深色", selected = true, swatchArgb = 0xFF262D3B.toInt()) { picked = "dark" },
			FancyPopoverMenu.MenuItem("午夜", selected = false, swatchArgb = 0xFF0A0F1A.toInt()) { picked = "midnight" },
		)

		// 1. 顶栏正常下方右对齐：宽度精巧紧凑（112..156px，远瘦于旧 204px ActionSheet）
		val topAnchor = Rect(520f, 36f, 64f, 20f)
		val below = FancyPopoverMenu.computeLayout(entries, topAnchor, 800, 500, FancyPopoverMenu.Placement.BELOW_RIGHT)
		assertFalse(below.opensUpward)
		assertTrue(below.menuRect.width in 112f..156f, "气泡菜单应紧凑收敛: ${below.menuRect.width}")
		assertEquals(topAnchor.right, below.menuRect.right, 1f)
		assertTrue(below.menuRect.y >= topAnchor.bottom)

		// 2. 底部空间不足时 BELOW_RIGHT 自动向上翻转；底部 Dock 使用 ABOVE_CENTER 向上贴合展开
		val bottomAnchor = Rect(360f, 466f, 20f, 20f)
		val flipped = FancyPopoverMenu.computeLayout(entries, bottomAnchor, 800, 500, FancyPopoverMenu.Placement.BELOW_RIGHT)
		assertTrue(flipped.opensUpward, "贴近底边时应自动向上翻转防止裁剪")
		assertTrue(flipped.menuRect.bottom <= bottomAnchor.y)

		val dockAbove = FancyPopoverMenu.computeLayout(entries, bottomAnchor, 800, 500, FancyPopoverMenu.Placement.ABOVE_CENTER)
		assertTrue(dockAbove.opensUpward)
		assertTrue(dockAbove.menuRect.bottom <= bottomAnchor.y)

		// 3. 弹出与悬停未选中项时严格锁死字重为 BODY（零字重切换抖动），且点击后回调并平滑关闭
		val styledDraws = mutableListOf<Pair<String, TextStyle>>()
		val inspector = object : UiRenderer {
			override fun drawRect(x: Float, y: Float, w: Float, h: Float, argb: Int) {}
			override fun drawGradientRect(x: Float, y: Float, w: Float, h: Float, topLeft: Int, topRight: Int, bottomRight: Int, bottomLeft: Int) {}
			override fun drawRoundedRect(x: Float, y: Float, w: Float, h: Float, radius: Float, argb: Int) {}
			override fun drawRoundedBorder(x: Float, y: Float, w: Float, h: Float, radius: Float, thickness: Float, argb: Int) {}
			override fun drawShadow(x: Float, y: Float, w: Float, h: Float, radius: Float, spread: Float, argb: Int) {}
			override fun drawCircle(cx: Float, cy: Float, radius: Float, argb: Int) {}
			override fun drawRing(cx: Float, cy: Float, radius: Float, argb: Int) {}
			override fun drawText(text: String, x: Float, y: Float, argb: Int, shadow: Boolean) {}
			override fun drawCenteredText(text: String, centerX: Float, y: Float, argb: Int, shadow: Boolean) {}
			override fun drawStyledText(text: String, x: Float, y: Float, style: TextStyle, argb: Int, shadow: Boolean) {
				styledDraws += text to style
			}
			override fun drawCenteredStyledText(text: String, centerX: Float, y: Float, style: TextStyle, argb: Int, shadow: Boolean) {
				styledDraws += text to style
			}
			override fun textWidth(text: String): Float = text.length * 6f
			override fun lineHeight(): Float = 9f
			override fun pushScissor(rect: Rect) {}
			override fun popScissor() {}
			override fun pushPose() {}
			override fun translate(dx: Float, dy: Float) {}
			override fun scale(sx: Float, sy: Float) {}
			override fun popPose() {}
		}

		val overlays = OverlayManager()
		// 模拟真实点击阶段：UiContext.rendererOrNull == null 时打开气泡菜单绝不抛异常
		val clickStageCtx = UiContext(
			rendererOrNull = null,
			theme = UiTheme.DARK,
			overlays = overlays,
			toasts = ToastManager(),
			deltaSeconds = 0.016f,
			mouseX = topAnchor.centerX.toDouble(),
			mouseY = topAnchor.centerY.toDouble(),
			screenWidth = 800,
			screenHeight = 500,
			reducedMotion = true,
			pointerAllowed = true,
			focusedNode = null,
		)
		FancyPopoverMenu(entries, topAnchor, FancyPopoverMenu.Placement.BELOW_RIGHT).show(clickStageCtx, "test_popover")
		assertTrue(overlays.hasActivePopup)

		val openCtx = UiContext(
			rendererOrNull = inspector,
			theme = UiTheme.DARK,
			overlays = overlays,
			toasts = ToastManager(),
			deltaSeconds = 0.016f,
			mouseX = (below.menuRect.centerX).toDouble(),
			mouseY = (below.rowTops[0] + 10f).toDouble(),
			screenWidth = 800,
			screenHeight = 500,
			reducedMotion = true,
			pointerAllowed = true,
			focusedNode = null,
		)
		overlays.render(openCtx)

		// 悬停在第 0 行未选中项「浅色」时必须保持 BODY；只有持久化选中项「深色」才为 BODY_MEDIUM
		assertTrue(styledDraws.any { it.first == "浅色" && it.second == TextStyle.BODY }, "悬停未选中项严禁切换为 BODY_MEDIUM")
		assertTrue(styledDraws.any { it.first == "深色" && it.second == TextStyle.BODY_MEDIUM }, "持久选中项应使用 BODY_MEDIUM")

		assertTrue(overlays.mouseClicked(openCtx, below.menuRect.centerX.toDouble(), (below.rowTops[0] + 10f).toDouble(), UiInput.LEFT_BUTTON))
		assertEquals("light", picked)
		assertFalse(overlays.hasActivePopup)
	}

	@Test
	fun multiLevelNavStackBreadcrumbsAndActiveCategoryFilteringWorkCleanly() {
		FeatureBootstrap.ensureRegistered()

		// 1. 左侧领域分类自动隐藏空类（目前仅 VISUAL 下有字体与界面）
		val activeCats = FeatureRegistry.activeCategories()
		assertEquals(listOf(FeatureCategory.VISUAL), activeCats)

		// 2. 多级路由栈：画面 -> 界面 -> 标题屏幕 完整三级面包屑链路与回退
		var stack = HubNavStack.initial(HubRoute.Category(FeatureCategory.VISUAL))
		assertFalse(stack.canPop)
		assertEquals(1, stack.breadcrumbs().size)

		stack = stack.navigateToFeature(VanillaGuiFeature.ID)
		assertTrue(stack.canPop)
		assertEquals(2, stack.depth)
		assertEquals(HubRoute.Category(FeatureCategory.VISUAL), stack.sidebarRoute())

		stack = stack.push(HubRoute.FeatureDetail(VanillaGuiFeature.ID, listOf(VanillaGuiFeature.PAGE_TITLE_SCREEN)))
		assertEquals(3, stack.depth)
		val crumbs = stack.breadcrumbs()
		assertEquals(3, crumbs.size)
		assertFalse(crumbs[0].isCurrent)
		assertFalse(crumbs[1].isCurrent)
		assertTrue(crumbs[2].isCurrent)

		// 回退到第 2 层（界面）与直接点击面包屑第 0 层（画面）
		val backOne = stack.pop()
		assertEquals(2, backOne.depth)
		assertEquals(HubRoute.FeatureDetail(VanillaGuiFeature.ID), backOne.current)

		val backRoot = stack.popToIndex(0)
		assertEquals(1, backRoot.depth)
		assertEquals(HubRoute.Category(FeatureCategory.VISUAL), backRoot.current)

		// 深链初始路由自动补齐可返回的完整祖先链路
		val deepInitial = HubNavStack.initial(
			HubRoute.FeatureDetail(VanillaGuiFeature.ID, listOf(VanillaGuiFeature.PAGE_TITLE_SCREEN)),
		)
		assertEquals(3, deepInitial.depth)
		assertEquals(HubRoute.Category(FeatureCategory.VISUAL), deepInitial.root)

		// 三级子页面可独立解析与零副作用构建
		val titleSubPage = VanillaGuiFeature.resolveSubPage(listOf(VanillaGuiFeature.PAGE_TITLE_SCREEN))
		assertNotNull(titleSubPage)
		val ctx = testContext(recordingRenderer())
		val subCol = Column(gap = UiTokens.SECTION_GAP)
		titleSubPage!!.buildContent(UiBuilder(subCol), testFeatureHost(ctx))
		assertEquals(1, subCol.children.size)
	}

	@Test
	fun framelessOverviewTileRightClickToggleFilterAndDeepSubPageSearchWork() {
		FeatureBootstrap.ensureRegistered()
		val prevLang = FancyConfig.languageMode
		val prevEnabledOnly = OverviewPage.showEnabledOnly
		val prevGuiEnabled = VanillaGuiConfig.enabled
		try {
			FancyConfig.languageMode = LanguageMode.ZH_CN
			OverviewPage.showEnabledOnly = false
			val ctx = testContext(recordingRenderer())
			var navigated: String? = null
			var rebuilds = 0
			val host = testFeatureHost(
				ctx,
				onRebuild = { rebuilds++ },
				onNavigateFeature = { navigated = it },
			)

			// 1. 右键点击无框图标直接快速开关，且不误触发进入详情页
			val tile = FramelessFeatureTile(VanillaGuiFeature, host)
			tile.layout(Rect(0f, 0f, 108f, 96f))
			tile.render(ctx)
			val before = VanillaGuiFeature.enabled
			assertTrue(tile.mouseClicked(ctx, 54.0, 32.0, UiInput.RIGHT_BUTTON))
			assertEquals(!before, VanillaGuiFeature.enabled)
			assertNull(navigated)
			assertTrue(rebuilds >= 1)

			// 2. 开启「已启用」过滤后仅保留当前启用状态的功能
			VanillaGuiFeature.enabled = false
			OverviewPage.showEnabledOnly = true
			val filteredCol = Column(gap = UiTokens.SECTION_GAP)
			OverviewPage.build(UiBuilder(filteredCol), host)
			val grid = filteredCol.children.first() as FeatureCategoryGrid
			val gridNodes = (grid.children.last() as ContainerNode).children.filterIsInstance<FramelessFeatureTile>()
			assertTrue(gridNodes.all { it.feature.enabled }, "开启「已启用」过滤后不得出现停用状态的功能")

			// 3. 跨三级页面深度检索（中文「标语」与英文「splash」均直达 画面 / 界面 / 标题屏幕）
			val zhHits = HubSearchEngine.searchGlobal("标语")
			assertTrue(zhHits.subPages.any { it.feature.meta.id == VanillaGuiFeature.ID && it.pagePath == listOf(VanillaGuiFeature.PAGE_TITLE_SCREEN) })
			assertTrue(zhHits.subPages.first().breadcrumbPath.contains(" / "))

			FancyConfig.languageMode = LanguageMode.EN_US
			val enHits = HubSearchEngine.searchGlobal("splash")
			assertTrue(enHits.subPages.any { it.feature.meta.id == VanillaGuiFeature.ID && it.pagePath == listOf(VanillaGuiFeature.PAGE_TITLE_SCREEN) })

			val resCol = Column(gap = UiTokens.SECTION_GAP)
			HubSearchEngine.buildGlobalResultsPage(UiBuilder(resCol), "splash", enHits, host)
			assertTrue(resCol.children.isNotEmpty())
		} finally {
			FancyConfig.languageMode = prevLang
			OverviewPage.showEnabledOnly = prevEnabledOnly
			VanillaGuiConfig.enabled = prevGuiEnabled
		}
	}

	@Test
	fun allThemesUseHarmoniousTranslucentCardSurfaces() {
		// 浅色、深色、午夜三套主题的分组卡片统一为通透微玻璃层次（彻底告别不透明大黑块）
		for (preset in ThemeManager.presets) {
			val cardAlpha = ColorUtil.alpha(preset.cardBg)
			if (preset.lightTheme) {
				assertTrue(cardAlpha in 160..205, "浅色卡片应保持温润通透瓷白微玻璃: alpha=$cardAlpha")
			} else {
				assertTrue(cardAlpha in 78..130, "${preset.id} 卡片应为轻透微玻璃而非不透明黑块: alpha=$cardAlpha")
			}
			assertTrue(ColorUtil.alpha(preset.controlSurface) < 225, "${preset.id} 控件表面应与通透卡片协调一致")
		}
	}

	@Test
	fun fontNameReaderParsesOpenTypeNameTableAndDiscoveryScansAllSystemFonts() {
		// 1. 构造标准 Big-Endian OpenType name 表（含简中 0x0804 + 英文 0x0409 家族名）
		val zhBytes = "霞鹜文楷".toByteArray(java.nio.charset.StandardCharsets.UTF_16BE)
		val enBytes = "LXGW WenKai".toByteArray(java.nio.charset.StandardCharsets.UTF_16BE)
		val subBytes = "Regular".toByteArray(java.nio.charset.StandardCharsets.UTF_16BE)
		val recordCount = 3
		val stringOffset = 6 + recordCount * 12
		val totalLen = stringOffset + zhBytes.size + enBytes.size + subBytes.size
		val buf = java.nio.ByteBuffer.allocate(totalLen).order(java.nio.ByteOrder.BIG_ENDIAN)
		buf.putShort(0) // format
		buf.putShort(recordCount.toShort())
		buf.putShort(stringOffset.toShort())

		// Record 1: Windows Unicode BMP, zh-CN (0x0804), nameID=1 (Family)
		buf.putShort(3); buf.putShort(1); buf.putShort(0x0804.toShort()); buf.putShort(1)
		buf.putShort(zhBytes.size.toShort()); buf.putShort(0)
		// Record 2: Windows Unicode BMP, en-US (0x0409), nameID=1 (Family)
		buf.putShort(3); buf.putShort(1); buf.putShort(0x0409.toShort()); buf.putShort(1)
		buf.putShort(enBytes.size.toShort()); buf.putShort(zhBytes.size.toShort())
		// Record 3: Windows Unicode BMP, en-US (0x0409), nameID=2 (Subfamily = Regular -> 应自动省略)
		buf.putShort(3); buf.putShort(1); buf.putShort(0x0409.toShort()); buf.putShort(2)
		buf.putShort(subBytes.size.toShort()); buf.putShort((zhBytes.size + enBytes.size).toShort())

		buf.put(zhBytes)
		buf.put(enBytes)
		buf.put(subBytes)
		buf.flip()

		val parsed = FontNameReader.parseNameTable(buf)
		assertEquals("霞鹜文楷", parsed.zhDisplayName)
		assertEquals("LXGW WenKai", parsed.enDisplayName)

		// 2. 全量系统字体扫描（解除 48 个硬截断，确保每个条目具备有效展示名与多语种检索词）
		val discovered = FontDiscovery.discoverAllFontFiles(null)
		assertTrue(discovered.isNotEmpty(), "当前主机应扫描到系统已安装字体")
		for (entry in discovered) {
			assertTrue(entry.resolvedDisplayName().isNotBlank())
			assertTrue(entry.searchKeywords().contains(entry.path.fileName.toString()))
		}
		// Windows 常规机器通常包含远超 48 个系统字体，确保未被截断
		if (System.getProperty("os.name").lowercase().contains("win")) {
			assertTrue(discovered.size > 48, "Windows 系统字体不应被截断在 48 个以内: 实际=${discovered.size}")
		}
	}

	@Test
	fun searchableDropdownFiltersBilingualKeywordsAndMaintainsOriginalIndex() {
		val options = listOf("跟随预设", "微软雅黑", "JetBrains Mono", "霞鹜文楷", "思源黑体 CN")
		val keywords = listOf(
			"跟随预设 follow preset",
			"微软雅黑 Microsoft YaHei msyh.ttc",
			"JetBrains Mono jetbrainsmono-regular.ttf",
			"霞鹜文楷 LXGW WenKai LXGWWenKai-Regular.ttf",
			"思源黑体 CN Noto Sans CJK SC notosanscjksc-regular.otf",
		)

		// 1. 中文、英文、文件名与多词空格搜索均精确映射原始索引
		assertEquals(listOf(0, 1, 2, 3, 4), FancyDropdown.filterOptionIndices(options, keywords, ""))
		assertEquals(listOf(1), FancyDropdown.filterOptionIndices(options, keywords, "yahei"))
		assertEquals(listOf(1), FancyDropdown.filterOptionIndices(options, keywords, "msyh"))
		assertEquals(listOf(3), FancyDropdown.filterOptionIndices(options, keywords, "霞鹜"))
		assertEquals(listOf(3), FancyDropdown.filterOptionIndices(options, keywords, "lxgw wenkai"))
		assertEquals(listOf(4), FancyDropdown.filterOptionIndices(options, keywords, "noto sc"))
		assertTrue(FancyDropdown.filterOptionIndices(options, keywords, "nonexistent_font_xyz").isEmpty())

		// 2. 弹出可搜索下拉菜单时自动将焦点赋予内嵌搜索框，渲染零异常
		val ctx = testContext(recordingRenderer())
		val dd = FancyDropdown(
			label = "主字体",
			options = options,
			selectedIndex = 1,
			searchable = true,
			searchPlaceholder = "搜索字体",
			optionSearchKeywords = keywords,
		)
		dd.layout(Rect(20f, 40f, 360f, UiTokens.CONTROL_H))
		assertTrue(dd.mouseClicked(ctx, 320.0, 50.0, UiInput.LEFT_BUTTON))
		assertTrue(ctx.overlays.hasActivePopup)
		assertTrue(ctx.focusedNode is FancyTextField, "打开可搜索下拉列表时应自动聚焦顶部搜索框以便直接输入")
		ctx.overlays.render(ctx)
	}
}
