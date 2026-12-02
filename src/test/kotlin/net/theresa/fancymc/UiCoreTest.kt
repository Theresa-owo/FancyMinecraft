package net.theresa.fancymc

import com.mojang.blaze3d.platform.InputConstants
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
import net.theresa.fancymc.demo.DemoPages
import net.theresa.fancymc.demo.FancyDemoScreen
import net.theresa.fancymc.demo.FancyHudWidget
import net.theresa.fancymc.demo.UiSpecPage
import net.theresa.fancymc.dsl.UiBuilder
import net.theresa.fancymc.font.GlyphAlphaProcessor
import net.theresa.fancymc.font.HdAtlasPage
import net.theresa.fancymc.font.HdFontEngine
import net.theresa.fancymc.font.SkylineAtlasPacker
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.layout.Column
import net.theresa.fancymc.layout.ContainerNode
import net.theresa.fancymc.layout.Row
import net.theresa.fancymc.layout.ScrollContainer
import net.theresa.fancymc.render.ColorUtil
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

/**
 * FancyMinecraft 桌面设置工作台核心交互、GPU 解析几何数学、设计规范蓝图、4-Phase 字体与双向动效回归测试。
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
		assertEquals(20, UiIcon.entries.size)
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
		for (cp in listOf(0x4E2D, 0x6587, 0x82F9, 0x679C, 0x2605, 0x0041)) {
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
	fun configJsonRoundTripMigratesLegacyThemesAndClampsMaterial() {
		val legacyPrefix = "legacy"
		val sample = FancyConfig.Data(
			themeId = "${legacyPrefix}_dark_elevated",
			accentOverride = 0xFFFF2D55.toInt(),
			windowMaterial = WindowMaterial.MICA,
			blurStrength = 145,
			windowOpacity = 0.1f,
			languageMode = LanguageMode.EN_US,
			clarityMode = ClarityMode.SUBPIXEL_4X_1X,
			fontSizePt = 18.0f,
			gamma = 0.2f,
			sharpness = 2.0f,
			hudTitle = "   ",
		)
		val restored = FancyConfig.fromJson(FancyConfig.toJson(sample))
		assertEquals("fancy_midnight", restored.themeId)
		assertEquals(WindowMaterial.MICA, restored.windowMaterial)
		assertEquals(100, restored.blurStrength)
		assertEquals(0.45f, restored.windowOpacity, 1e-4f)
		assertEquals(LanguageMode.EN_US, restored.languageMode)
		assertEquals(ClarityMode.SUBPIXEL_4X_1X, restored.clarityMode)
		assertEquals(11.5f, restored.fontSizePt, 1e-4f)
		assertEquals(0.55f, restored.gamma, 1e-4f)
		assertEquals(0.50f, restored.sharpness, 1e-4f)
		assertEquals("FancyHUD", restored.hudTitle)
	}

	@Test
	fun i18nSwitchesBilingualStringsAndFormatsSafely() {
		val prev = FancyConfig.languageMode
		try {
			FancyConfig.languageMode = LanguageMode.ZH_CN
			assertTrue(I18n.isChinese())
			assertEquals("Fancy 设置", I18n.tr("app.settings_title"))
			assertEquals("144 FPS", I18n.tr("app.fps_badge", 144))

			FancyConfig.languageMode = LanguageMode.EN_US
			assertFalse(I18n.isChinese())
			assertEquals("Fancy Settings", I18n.tr("app.settings_title"))
			assertEquals("unknown.key.test", I18n.tr("unknown.key.test"))
		} finally {
			FancyConfig.languageMode = prev
		}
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
	fun demoScreenBlurOverrideRemainsInactiveOutsideScreen() {
		assertFalse(FancyDemoScreen.isBlurOverrideActive())
		assertEquals(0, FancyDemoScreen.getDynamicBlurStrength())
	}

	@Test
	fun allFiveDemoPagesBuildWithZeroSideEffectsAndTriggerOnlyOnClick() {
		val ctx = testContext()
		var toastCount = 0
		var rebuildCount = 0
		val onToast: (String, String, ToastManager.ToastType) -> Unit = { _, _, _ -> toastCount++ }
		val onRebuild: () -> Unit = { rebuildCount++ }

		val galleryCol = Column()
		DemoPages.buildAppearancePage(UiBuilder(Column()), { ctx }, onRebuild, onToast)
		DemoPages.buildGeneralPage(UiBuilder(Column()), { ctx }, onRebuild, onToast)
		DemoPages.buildFontStudioPage(UiBuilder(Column()), onRebuild, onToast)
		DemoPages.buildGalleryPage(UiBuilder(galleryCol), { ctx }, onRebuild, onToast)
		DemoPages.buildHudPage(UiBuilder(Column()), onToast)

		assertEquals(0, toastCount)
		assertEquals(0, rebuildCount)
		assertFalse(ctx.overlays.hasActivePopup)

		fun findFirstClickableButton(node: UiNode): FancyButton? {
			if (node is FancyButton && node.onClick != null) return node
			if (node is ContainerNode) {
				for (c in node.children) findFirstClickableButton(c)?.let { return it }
			}
			return null
		}
		val targetBtn = findFirstClickableButton(galleryCol)
		assertNotNull(targetBtn)
		targetBtn!!.layout(Rect(10f, 10f, 80f, 22f))
		assertTrue(targetBtn.mouseClicked(ctx, 40.0, 20.0, UiInput.LEFT_BUTTON))
		assertTrue(targetBtn.mouseReleased(ctx, 40.0, 20.0, UiInput.LEFT_BUTTON))
		assertEquals(1, toastCount)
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

		// 非即时关闭：触发退场动画逐渐归零，随后自动卸载
		renderCtx.overlays.dismissPopup()
		assertFalse(renderCtx.overlays.hasActivePopup)
		renderCtx.overlays.render(renderCtx)
		assertTrue(lastOpen > 0.05f, "关闭弹窗应播放平滑缩隐动画而非瞬间清零")
		repeat(80) { renderCtx.overlays.render(renderCtx) }

		// Toast 队列滑入、局部毛玻璃绘制及平滑补位退场
		renderCtx.toasts.push("Notice 1", "First", ToastManager.ToastType.INFO, durationSeconds = 1.2f)
		renderCtx.toasts.push("Notice 2", "Second", ToastManager.ToastType.SUCCESS, durationSeconds = 3.0f)
		assertEquals(2, renderCtx.toasts.activeCount)
		repeat(10) { renderCtx.toasts.render(renderCtx) }
		assertTrue(frostedCount > 0, "毛玻璃模式下通知横幅应通过 drawFrostedRect 绘制局部高斯毛玻璃")
	}

	@Test
	fun searchFilterMatchesSectionsAndRestoresOnClear() {
		val prevLang = FancyConfig.languageMode
		try {
			FancyConfig.languageMode = LanguageMode.EN_US
			val ctx = testContext()
			val col = Column()
			DemoPages.buildAppearancePage(UiBuilder(col), { ctx }, {}, { _, _, _ -> })
			val scroll = ScrollContainer(col)
			scroll.layout(Rect(0f, 0f, 400f, 300f))

			assertTrue(DemoPages.applySearchFilter(scroll, "mica"))
			assertTrue(col.children.any { it.visible })

			assertFalse(DemoPages.applySearchFilter(scroll, "zzzz_no_match_xyz"))
			assertTrue(col.children.none { it.visible })

			assertTrue(DemoPages.applySearchFilter(scroll, ""))
			assertTrue(col.children.all { it.visible })
		} finally {
			FancyConfig.languageMode = prevLang
		}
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
	fun allUserFacingTextsAndSourceNamesContainNoLegacyOsBrandTerms() {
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
				forbidden.containsMatchIn(preset.displayName),
				"主题显示名不应包含系统品牌字样: ${preset.displayName}",
			)
			assertFalse(
				forbidden.containsMatchIn(preset.id),
				"主题 ID 不应包含系统品牌字样: ${preset.id}",
			)
		}
		assertFalse(forbidden.containsMatchIn(net.theresa.fancymc.demo.DemoState.galleryText))
		assertFalse(forbidden.containsMatchIn(net.theresa.fancymc.demo.DemoState.hudTitle))

		// 校验客户端源码文件名与类型声明彻底不含旧前缀
		val srcRoot = java.nio.file.Paths.get("src/client")
		if (java.nio.file.Files.exists(srcRoot)) {
			val badNameRegex = Regex("(?i)($termMac$termOs|\\b$termI$termOs|${termI}os[A-Z0-9_])")
			val declRegex = Regex("\\b(class|object|interface|enum\\s+class)\\s+([A-Za-z0-9_]+)")
			java.nio.file.Files.walk(srcRoot).use { stream ->
				stream.filter { java.nio.file.Files.isRegularFile(it) }.forEach { path ->
					val fileName = path.fileName.toString()
					assertFalse(badNameRegex.containsMatchIn(fileName), "源文件名不应包含旧系统前缀: $fileName")
					if (fileName.endsWith(".kt") || fileName.endsWith(".java") || fileName.endsWith(".fsh") || fileName.endsWith(".vsh")) {
						val content = java.nio.file.Files.readString(path)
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
		assertEquals(20f, FancySegmentedControl(listOf("毛玻璃", "云母", "纯色"), label = "表面材质").measureHeight(400f), 1e-3f)
		assertEquals(20f, FancyDropdown(label = "字体方案", options = listOf("默认")).measureHeight(400f), 1e-3f)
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
			// 严格数学同心等式：R_outer = R_inner + padding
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
		// 向下滚动，使第一个按钮进入顶栏遮挡区内
		scroll.mouseScrolled(ctx, 100.0, 100.0, 0.0, -3.0)
		repeat(20) { scroll.render(ctx) }
		assertTrue(scroll.visualScrollOffset > 10f, "滚动后 visualScrollOffset 应反映平滑偏移供顶栏毛玻璃使用")

		// 点击顶栏遮挡区域（y = 18 < 36）必须被屏蔽，绝不误触被遮挡的底层按钮
		assertFalse(scroll.mouseClicked(ctx, 100.0, 18.0, UiInput.LEFT_BUTTON))
		assertEquals(0, clicked)
	}

	@Test
	fun designTokensAndSemanticThemeSurfacesAreConsistent() {
		// 三套主题各自拥有独立且非透明的语义表面色，确保浅色/深色/午夜三套主题色温 100% 联动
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

		// 唯一表单右栏宽度策略在常规桌面宽度下给出一致且合理的列宽
		val colW = UiTokens.formRightColWidth(440f)
		assertTrue(colW in 136f..240f)

		// 图标按钮自然宽度使用 BODY 排版估算，纯图标工具栏关闭按钮严格保持 1:1 等边正方形 (CONTROL_H × CONTROL_H)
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

		// 强调色行与取色器行高度 100% 统一为 UiTokens.CONTROL_H，杜绝同卡上下行距失衡
		val accentPicker = FancyAccentColorPicker(
			options = listOf(FancyAccentColorPicker.AccentOption("blue", 0xFF2563EB.toInt(), "蓝")),
			selectedKey = "blue",
			label = "主题强调色",
		)
		assertEquals(UiTokens.CONTROL_H, accentPicker.measureHeight(400f), 1e-3f)
		assertEquals(UiTokens.CONTROL_H, FancyColorPicker("色井").measureHeight(400f), 1e-3f)

		// 排版字重分级完整：标题与分组标题为 SEMIBOLD，选中项为 MEDIUM，正文与说明为 REGULAR
		assertEquals(net.theresa.fancymc.render.FontWeight.SEMIBOLD, TextStyle.HEADLINE.weight)
		assertEquals(net.theresa.fancymc.render.FontWeight.SEMIBOLD, TextStyle.SECTION_TITLE.weight)
		assertEquals(net.theresa.fancymc.render.FontWeight.MEDIUM, TextStyle.BODY_MEDIUM.weight)
		assertEquals(net.theresa.fancymc.render.FontWeight.REGULAR, TextStyle.BODY.weight)
		assertEquals(net.theresa.fancymc.render.FontWeight.REGULAR, TextStyle.CAPTION.weight)
	}

	@Test
	fun refactoringUiDepthAndCoolSlateHierarchyHoldStrictly() {
		// 浅色主题：摒弃纯黑 #000000 文字，采用饱和冷蓝岩灰阶（Blue > Red），凹陷槽明度低于纯白凸起表面
		val light = UiTheme.LIGHT
		assertNotEquals(0xFF000000.toInt(), light.textPrimary)
		assertTrue(ColorUtil.blue(light.textPrimary) > ColorUtil.red(light.textPrimary))
		assertTrue(ColorUtil.blue(light.textSecondary) > ColorUtil.red(light.textSecondary))
		assertTrue(ColorUtil.luminance(light.controlBg) < ColorUtil.luminance(light.controlSurface))

		// 深色与午夜主题：严格满足 Inset Well < Card < Raised Surface < Popover 亮度景深递进
		for (dark in listOf(UiTheme.DARK, UiTheme.MIDNIGHT)) {
			val wellLum = ColorUtil.luminance(dark.controlBg)
			val cardLum = ColorUtil.luminance(dark.cardBg)
			val raisedLum = ColorUtil.luminance(dark.controlSurface)
			val popLum = ColorUtil.luminance(dark.popoverBg)
			assertTrue(
				wellLum < cardLum && cardLum < raisedLum && raisedLum < popLum,
				"${dark.id} 必须满足 Lighter = Closer 景深定律: well=$wellLum, card=$cardLum, raised=$raisedLum, pop=$popLum",
			)
			assertTrue(ColorUtil.blue(dark.cardBg) > ColorUtil.red(dark.cardBg), "${dark.id} 中性底色应携带冷蓝岩饱和度")
		}
	}

	@Test
	fun uiSpecPageBuildsAndRendersAllBlueprintsAndAlignmentBench() {
		var toastCount = 0
		val recordedTexts = mutableListOf<String>()
		var shapeCount = 0
		val renderCtx = testContext(recordingRenderer(recordedTexts, onShape = { shapeCount++ }))

		val specCol = Column(gap = UiTokens.SECTION_GAP)
		UiSpecPage.build(UiBuilder(specCol)) { _, _, _ -> toastCount++ }
		assertEquals(0, toastCount)
		assertEquals(7, specCol.children.size, "UI 设计规范页应包含 7 个结构化规范分组模块")

		val totalH = specCol.measureHeight(468f)
		assertTrue(totalH > 600f, "UI 设计规范页高度应完整容纳全部蓝图与检验台: $totalH")
		specCol.layout(Rect(0f, 0f, 468f, totalH))
		specCol.render(renderCtx)

		assertTrue(shapeCount > 80, "规范蓝图画布应输出完整的标尺、圆角、景深样块与组件几何图形: $shapeCount")
		assertTrue(recordedTexts.any { it.contains("windowRadius") })
		assertTrue(recordedTexts.any { it.contains("Section") })
		assertTrue(recordedTexts.any { it.contains("0. Inset") })
	}

	@Test
	fun redesignedHudWidgetAndNotificationsUseTranslucentFloatingGlassAndTypographyHierarchy() {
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

			// 1. 验证重做后的 HUD 卡片走悬浮微玻璃 (mode=3)、通透底色且完整绘制标题/FPS/XYZ/朝向
			FancyHudWidget.render(
				r = inspectorRenderer,
				t = UiTheme.DARK,
				snapshot = FancyHudWidget.Snapshot("FancyHUD", 144, 128, 64, -32, "N"),
				x = 14f,
				y = 14f,
				scale = 1f,
				radius = 10f,
				opacity = 0.85f,
				accent = UiTheme.DARK.accent,
				showCoords = true,
				useLiveFrostedGlass = true,
			)
			assertEquals(listOf(3), frostedModes, "毛玻璃模式下 HUD 应使用悬浮微玻璃 materialMode=3")
			assertTrue(frostedAlphas.first() in 80..185, "HUD 玻璃底色应保持真实通透感而非不透明盖死模糊: ${frostedAlphas.first()}")
			assertTrue(styledDraws.any { it.first == "FancyHUD" && it.second == TextStyle.BODY_MEDIUM })
			assertTrue(styledDraws.any { it.first == "144 FPS" })
			assertTrue(styledDraws.any { it.first == "128" } && styledDraws.any { it.first == "-32" })
			assertTrue(styledDraws.any { it.first == "N" })

			// 2. 验证重做后的 Notification 使用悬浮微玻璃、BODY_MEDIUM 标题、悬停暂停与点击退场
			frostedModes.clear()
			frostedAlphas.clear()
			styledDraws.clear()
			val tm = ToastManager()
			tm.push("玻璃通知标题", "高斯模糊与倒计时细条", ToastManager.ToastType.SUCCESS, durationSeconds = 1.5f)
			val ctx = testContext(inspectorRenderer)
			repeat(12) { tm.render(ctx) }
			assertTrue(frostedModes.all { it == 3 }, "通知横幅应使用悬浮微玻璃 materialMode=3")
			assertTrue(frostedAlphas.all { it in 100..185 }, "通知横幅玻璃底色应保持清晰通透: ${frostedAlphas.firstOrNull()}")
			assertTrue(styledDraws.any { it.first == "玻璃通知标题" && it.second == TextStyle.BODY_MEDIUM })

			// 点击通知卡片触发平滑退场
			assertTrue(tm.mouseClicked(720.0, 26.0, UiInput.LEFT_BUTTON))
			repeat(90) { tm.render(ctx) }
			assertEquals(0, tm.activeCount, "点击关闭后通知应平滑滑出并清空队列")
		} finally {
			FancyConfig.windowMaterial = prevMaterial
			FancyConfig.blurStrength = prevStrength
		}
	}
}
