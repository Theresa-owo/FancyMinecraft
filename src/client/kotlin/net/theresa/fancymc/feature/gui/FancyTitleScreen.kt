package net.theresa.fancymc.feature.gui

import com.mojang.realmsclient.RealmsMainScreen
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.SharedConstants
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.LogoRenderer
import net.minecraft.client.gui.components.SplashRenderer
import net.minecraft.client.gui.screens.CreditsAndAttributionScreen
import net.minecraft.client.gui.screens.TitleScreen
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen
import net.minecraft.client.gui.screens.options.AccessibilityOptionsScreen
import net.minecraft.client.gui.screens.options.LanguageSelectScreen
import net.minecraft.client.gui.screens.options.OptionsScreen
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen
import net.minecraft.network.chat.Component
import net.theresa.fancymc.animation.AnimatedFloat
import net.theresa.fancymc.components.FancyButton
import net.theresa.fancymc.components.FancyPopoverMenu
import net.theresa.fancymc.components.ToastManager
import net.theresa.fancymc.config.FancyConfig
import net.theresa.fancymc.core.Rect
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiNode
import net.theresa.fancymc.feature.FeatureHost
import net.theresa.fancymc.hub.FancyManagerScreen
import net.theresa.fancymc.hub.personalization.PersonalizationRegistry
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.render.ColorUtil
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.render.UiIcon
import net.theresa.fancymc.theme.ThemeManager
import net.theresa.fancymc.theme.UiTokens
import net.theresa.fancymc.ui.FancyScreenBase
import net.theresa.fancymc.ui.GuiTakeoverRouter

/**
 * FancyMinecraft 原创开放式全景标题屏幕（彻底脱离 MC 原版居中盒子菜单）。
 *
 * 视觉架构：
 * - 右侧大幅空间完整敞开 3D 旋转世界全景，仅左侧叠加极柔两段式暗角渐变羽化（零大色块、零硬矩形框）；
 * - 左侧开放式无框排版舞台：左对齐经典 Logo（或极简大字标头）+ 无框导航项（悬停浮现强调光条与微右移）；
 * - 底部居中轻盈悬浮玻璃 Dock（全屏唯一小巧毛玻璃微浮岛，点击主题图标在其正上方展开 [FancyPopoverMenu]）；
 * - 四角极简无框纯文字水印（右上绿点 FPS、左下版本/模组数、右下可点击致谢版权）。
 */
class FancyTitleScreen : FancyScreenBase(Component.translatable("narrator.screen.title")) {
	private val logoRenderer = LogoRenderer(false)
	private var splash: SplashRenderer? = null
	private var layout: TitleScreenLayout = TitleScreenLayout.EMPTY

	private lateinit var singleplayerLink: TitleNavLink
	private lateinit var multiplayerLink: TitleNavLink
	private var realmsLink: TitleNavLink? = null
	private lateinit var optionsLink: TitleNavLink
	private lateinit var managerLink: TitleNavLink

	private lateinit var languageBtn: FancyButton
	private lateinit var accessibilityBtn: FancyButton
	private lateinit var themeBtn: FancyButton
	private lateinit var dockManagerBtn: FancyButton
	private lateinit var quitBtn: FancyButton

	private var copyrightHovered = false
	private val copyrightHoverAnim = AnimatedFloat(0f, UiTokens.HOVER_SPEED)
	private var copyrightRect: Rect = Rect.EMPTY

	private val popoverHost = object : FeatureHost {
		override fun interactionContext(): UiContext = createInteractionContext()

		override fun notify(title: String, message: String, type: ToastManager.ToastType) {
			toasts.push(title, message, type)
		}

		override fun requestRebuild() {
			refreshLocalizedTexts()
		}

		override fun saveConfig() {
			FancyConfig.syncFromRuntimeAndSave()
		}

		override fun navigateToFeature(featureId: String) {
			minecraft.gui.setScreen(FancyManagerScreen(this@FancyTitleScreen))
		}

		override fun navigateToPersonalization() {
			minecraft.gui.setScreen(FancyManagerScreen(this@FancyTitleScreen))
		}
	}

	override fun shouldCloseOnEsc(): Boolean = false
	override fun isPauseScreen(): Boolean = false
	override fun useExitAnimation(): Boolean = false

	override fun onInitContent() {
		// 热开关：若在管理页中关闭了标题屏幕接管，返回时自动优雅切回原版 TitleScreen
		if (!VanillaGuiFeature.shouldReplaceTitleScreen()) {
			GuiTakeoverRouter.runBypassed {
				minecraft.gui.setScreen(TitleScreen(false))
			}
			return
		}

		if (splash == null) {
			splash = runCatching { minecraft.gui.splashManager().splash }.getOrNull()
		}

		val mpAllowed = runCatching { minecraft.allowsMultiplayer() }.getOrDefault(true)
		val realmsAllowed = runCatching { minecraft.allowsRealms() }.getOrDefault(true)
		val showRealms = VanillaGuiConfig.titleShowRealms && !minecraft.isDemo

		singleplayerLink = TitleNavLink(
			text = I18n.tr("fancyminecraft.title_screen.singleplayer"),
			icon = UiIcon.PLAY,
			isPrimary = true,
		) {
			minecraft.gui.setScreen(SelectWorldScreen(this))
		}

		multiplayerLink = TitleNavLink(
			text = I18n.tr("fancyminecraft.title_screen.multiplayer"),
			icon = UiIcon.GLOBE,
		) {
			minecraft.gui.setScreen(JoinMultiplayerScreen(this))
		}.apply {
			enabled = mpAllowed
			if (!mpAllowed) {
				tooltip = I18n.tr("fancyminecraft.title_screen.multiplayer_disabled")
			}
		}

		realmsLink = if (showRealms) {
			TitleNavLink(
				text = I18n.tr("fancyminecraft.title_screen.realms"),
				icon = UiIcon.CLOUD,
			) {
				minecraft.gui.setScreen(RealmsMainScreen(this))
			}.apply {
				enabled = realmsAllowed
				if (!realmsAllowed) {
					tooltip = I18n.tr("fancyminecraft.title_screen.realms_disabled")
				}
			}
		} else {
			null
		}

		optionsLink = TitleNavLink(
			text = I18n.tr("fancyminecraft.title_screen.options"),
			icon = UiIcon.SETTINGS,
		) {
			minecraft.gui.setScreen(OptionsScreen(this, minecraft.options))
		}

		managerLink = TitleNavLink(
			text = I18n.tr("fancyminecraft.app.title"),
			icon = UiIcon.SPARKLE,
			accentIcon = true,
		) {
			minecraft.gui.setScreen(FancyManagerScreen(this))
		}

		languageBtn = FancyButton(
			text = "",
			variant = FancyButton.Variant.PLAIN,
			leadingIcon = UiIcon.LANGUAGE,
		) {
			minecraft.gui.setScreen(LanguageSelectScreen(this, minecraft.options, minecraft.languageManager))
		}.apply {
			tooltip = I18n.tr("fancyminecraft.title_screen.tooltip_language")
		}

		accessibilityBtn = FancyButton(
			text = "",
			variant = FancyButton.Variant.PLAIN,
			leadingIcon = UiIcon.ACCESSIBILITY,
		) {
			minecraft.gui.setScreen(AccessibilityOptionsScreen(this, minecraft.options))
		}.apply {
			tooltip = I18n.tr("fancyminecraft.title_screen.tooltip_accessibility")
		}

		themeBtn = FancyButton(
			text = "",
			variant = FancyButton.Variant.PLAIN,
			leadingIcon = UiIcon.APPEARANCE,
		) {
			PersonalizationRegistry.showThemePopover(
				host = popoverHost,
				anchor = themeBtn.bounds,
				placement = FancyPopoverMenu.Placement.ABOVE_CENTER,
				owner = "title_dock_theme",
			)
		}.apply {
			tooltip = I18n.tr("fancyminecraft.app.tooltip_theme")
		}

		dockManagerBtn = FancyButton(
			text = "",
			variant = FancyButton.Variant.PLAIN,
			leadingIcon = UiIcon.SPARKLE,
		) {
			minecraft.gui.setScreen(FancyManagerScreen(this))
		}.apply {
			tooltip = I18n.tr("key.fancyminecraft.open_manager")
		}

		quitBtn = FancyButton(
			text = "",
			variant = FancyButton.Variant.PLAIN,
			leadingIcon = UiIcon.POWER,
			hoverDanger = true,
		) {
			minecraft.stop()
		}.apply {
			tooltip = I18n.tr("fancyminecraft.title_screen.quit")
		}

		onLayoutContent()
	}

	private fun refreshLocalizedTexts() {
		if (!this::singleplayerLink.isInitialized) return
		singleplayerLink.text = I18n.tr("fancyminecraft.title_screen.singleplayer")
		multiplayerLink.text = I18n.tr("fancyminecraft.title_screen.multiplayer")
		realmsLink?.text = I18n.tr("fancyminecraft.title_screen.realms")
		optionsLink.text = I18n.tr("fancyminecraft.title_screen.options")
		managerLink.text = I18n.tr("fancyminecraft.app.title")
		languageBtn.tooltip = I18n.tr("fancyminecraft.title_screen.tooltip_language")
		accessibilityBtn.tooltip = I18n.tr("fancyminecraft.title_screen.tooltip_accessibility")
		themeBtn.tooltip = I18n.tr("fancyminecraft.app.tooltip_theme")
		dockManagerBtn.tooltip = I18n.tr("key.fancyminecraft.open_manager")
		quitBtn.tooltip = I18n.tr("fancyminecraft.title_screen.quit")
		onLayoutContent()
	}

	private fun navLinks(): List<TitleNavLink> = buildList {
		if (!this@FancyTitleScreen::singleplayerLink.isInitialized) return@buildList
		add(singleplayerLink)
		add(multiplayerLink)
		realmsLink?.let { add(it) }
		add(optionsLink)
		add(managerLink)
	}

	private fun dockButtons(): List<FancyButton> = buildList {
		if (!this@FancyTitleScreen::languageBtn.isInitialized) return@buildList
		add(languageBtn)
		add(accessibilityBtn)
		add(themeBtn)
		add(dockManagerBtn)
		add(quitBtn)
	}

	private fun allInteractiveControls(): List<UiNode> = buildList {
		addAll(navLinks())
		addAll(dockButtons())
	}

	override fun onLayoutContent() {
		if (!this::singleplayerLink.isInitialized) return
		layout = TitleScreenLayout.compute(
			screenWidth = width,
			screenHeight = height,
			showVanillaLogo = VanillaGuiConfig.titleShowVanillaLogo,
			showRealms = realmsLink != null,
		)

		singleplayerLink.layout(layout.primaryRects[0])
		multiplayerLink.layout(layout.primaryRects[1])
		realmsLink?.let { link ->
			if (layout.primaryRects.size > 2) link.layout(layout.primaryRects[2])
		}
		optionsLink.layout(layout.optionsRect)
		managerLink.layout(layout.managerRect)

		languageBtn.layout(layout.languageRect)
		accessibilityBtn.layout(layout.accessibilityRect)
		themeBtn.layout(layout.themeRect)
		dockManagerBtn.layout(layout.dockManagerRect)
		quitBtn.layout(layout.quitRect)

		toasts.anchorBounds = Rect(0f, 30f, width.toFloat(), (height - 48f).coerceAtLeast(60f))
	}

	override fun onRenderContent(
		gui: GuiGraphicsExtractor,
		ctx: UiContext,
		openProgress: Float,
		alphaMul: Float,
		modalDepth: Float,
		partialTick: Float,
	) {
		if (!this::singleplayerLink.isInitialized) return
		val r = ctx.renderer
		val t = ctx.theme
		val sw = width.toFloat()
		val sh = height.toFloat()

		// 1. 左缘两段超柔电影暗角渐变羽化（无矩形边界、无大色块，同时保障任意晴天全景下文字清澈）
		val edgeAlpha = (if (t.lightTheme) 112f else 142f) * alphaMul
		val midAlpha = (if (t.lightTheme) 48f else 66f) * alphaMul
		val scrimBase = 0x00070B14
		val cLeft = scrimBase or (edgeAlpha.toInt().coerceIn(0, 255) shl 24)
		val cMid = scrimBase or (midAlpha.toInt().coerceIn(0, 255) shl 24)
		val cZero = scrimBase
		val midX = layout.scrimWidth * 0.46f
		r.drawGradientRect(0f, 0f, midX, sh, cLeft, cMid, cMid, cLeft)
		r.drawGradientRect(midX, 0f, layout.scrimWidth - midX, sh, cMid, cZero, cZero, cMid)

		// 极柔底部地平线微晕，衬托无框底角纯文字与悬浮 Dock 的空间层次
		val bottomH = 54f
		val cBottom = scrimBase or ((56f * alphaMul).toInt().coerceIn(0, 255) shl 24)
		r.drawGradientRect(0f, sh - bottomH, sw, bottomH, cZero, cZero, cBottom, cBottom)

		// 2. 左侧品牌区（左对齐缩放版原版高清立体 Logo + 紧贴右下角的标语，或极简矢量标题）
		val enterSlideX = (1f - alphaMul) * -10f
		if (VanillaGuiConfig.titleShowVanillaLogo) {
			gui.pose().pushMatrix()
			gui.pose().translate(layout.logoLeftX + enterSlideX, layout.logoTopY)
			gui.pose().scale(layout.logoScale, layout.logoScale)
			logoRenderer.extractRenderState(gui, 256, alphaMul, 0)
			if (VanillaGuiConfig.titleShowSplash) {
				gui.pose().translate(0f, -30f)
				splash?.extractRenderState(gui, 256, minecraft.font, alphaMul)
			}
			gui.pose().popMatrix()
		} else {
			val titleText = I18n.tr("fancyminecraft.title_screen.brand_title")
			val subText = I18n.tr("fancyminecraft.title_screen.brand_subtitle")
			val tx = layout.minimalTitleX + enterSlideX
			val ty = layout.minimalTitleY
			r.drawStyledText(titleText, tx, ty + 0.9f, TextStyle.LARGE_TITLE, ColorUtil.withAlpha(0xFF020617.toInt(), (125 * alphaMul).toInt()))
			r.drawStyledText(titleText, tx, ty, TextStyle.LARGE_TITLE, ColorUtil.multiplyAlpha(0xFFFFFFFF.toInt(), alphaMul))
			val subY = ty + r.styledLineHeight(TextStyle.LARGE_TITLE) + 4f
			val softAccent = ColorUtil.mix(t.accent, 0xFFFFFFFF.toInt(), 0.24f)
			r.drawCircle(tx + 2.5f, subY + r.styledLineHeight(TextStyle.CAPTION) * 0.5f, 2.2f, ColorUtil.multiplyAlpha(softAccent, alphaMul))
			r.drawStyledText(subText, tx + 8f, subY + 0.6f, TextStyle.CAPTION, ColorUtil.withAlpha(0xFF020617.toInt(), (105 * alphaMul).toInt()))
			r.drawStyledText(subText, tx + 8f, subY, TextStyle.CAPTION, ColorUtil.multiplyAlpha(0xFFE2E8F0.toInt(), alphaMul * 0.92f))
		}

		// 3. 左侧开放式无框排版导航（无背景盒子，零大色块）
		r.pushPose()
		if (kotlin.math.abs(enterSlideX) > 0.05f) {
			r.translate(enterSlideX, 0f)
		}
		for (link in navLinks()) {
			link.alphaMultiplier = alphaMul
			link.render(ctx)
		}
		r.drawHairline(
			layout.navLeftX + 12f,
			layout.dividerY,
			layout.dividerWidth,
			1f,
			ColorUtil.withAlpha(0xFFFFFFFF.toInt(), (52 * alphaMul).toInt()),
		)
		r.popPose()

		// 4. 底部居中轻盈悬浮玻璃 Dock（全屏唯一小巧毛玻璃微浮岛）
		val dock = layout.dockRect
		val dockSlideY = (1f - alphaMul) * 8f
		val dockRad = t.controlRadius + TitleScreenLayout.DOCK_PAD // 6 + 4 = 10px 与内部按钮严格数学同心
		r.pushPose()
		if (kotlin.math.abs(dockSlideY) > 0.05f) {
			r.translate(0f, dockSlideY)
		}
		UiTokens.drawFrostedPanel(
			r = r,
			x = dock.x,
			y = dock.y,
			w = dock.width,
			h = dock.height,
			radius = dockRad,
			theme = t,
			alphaMul = alphaMul * 0.94f,
			density = 0.88f,
			elevation = UiTokens.ELEVATION_FLOATING,
			shadowAlphaMul = 0.65f,
			borderAlphaMul = 0.78f,
			snapPixels = kotlin.math.abs(dockSlideY) <= 0.05f,
		)
		r.drawHairline(
			layout.dockSeparatorX,
			dock.y + 6f,
			1f,
			dock.height - 12f,
			ColorUtil.multiplyAlpha(t.separator, alphaMul * 0.72f),
		)
		for (btn in dockButtons()) {
			btn.alphaMultiplier = alphaMul
			btn.render(ctx)
		}
		r.popPose()

		// 5. 右上角极简纯文字无框 FPS 微读数
		if (VanillaGuiConfig.titleShowFpsBadge) {
			val fps = minecraft.fps
			val fpsText = I18n.tr("fancyminecraft.app.fps_badge", fps)
			val capH = r.styledLineHeight(TextStyle.CAPTION)
			val textW = r.styledTextWidth(fpsText, TextStyle.CAPTION)
			val fx = sw - 14f - textW
			val fy = 12f
			val dotCol = if (fps >= 120) t.success else ColorUtil.mix(t.accent, 0xFFFFFFFF.toInt(), 0.22f)
			r.drawCircle(fx - 7f, fy + capH * 0.5f, 2.3f, ColorUtil.multiplyAlpha(dotCol, alphaMul))
			r.drawStyledText(fpsText, fx, fy + 0.65f, TextStyle.CAPTION, ColorUtil.withAlpha(0xFF020617.toInt(), (115 * alphaMul).toInt()))
			r.drawStyledText(fpsText, fx, fy, TextStyle.CAPTION, ColorUtil.multiplyAlpha(0xFFF1F5F9.toInt(), alphaMul * 0.94f))
		}

		// 6. 左下角极简无框纯文字版本水印
		val capH = r.styledLineHeight(TextStyle.CAPTION)
		val footerY = sh - 12f - capH
		val mcVer = runCatching { SharedConstants.getCurrentVersion().name() }.getOrDefault("26.3")
		val modCount = runCatching { FabricLoader.getInstance().allMods.size }.getOrDefault(1)
		val versionText = I18n.tr("fancyminecraft.title_screen.version_info", mcVer, modCount)
		val verMaxW = (dock.x - 24f).coerceAtLeast(60f)
		val shownVer = ctx.ellipsize(versionText, verMaxW * (TextStyle.BODY.ptScale / TextStyle.CAPTION.ptScale))
		r.drawStyledText(shownVer, 14f, footerY + 0.65f, TextStyle.CAPTION, ColorUtil.withAlpha(0xFF020617.toInt(), (115 * alphaMul).toInt()))
		r.drawStyledText(shownVer, 14f, footerY, TextStyle.CAPTION, ColorUtil.multiplyAlpha(0xFFE2E8F0.toInt(), alphaMul * 0.86f))

		// 7. 右下角可点击无框纯文字版权信息（悬停平滑提亮 + 极细下划线）
		val copyText = I18n.tr("fancyminecraft.title_screen.copyright")
		val copyMaxW = (sw - dock.right - 24f).coerceAtLeast(72f)
		val shownCopy = ctx.ellipsize(copyText, copyMaxW * (TextStyle.BODY.ptScale / TextStyle.CAPTION.ptScale))
		val copyW = r.styledTextWidth(shownCopy, TextStyle.CAPTION)
		val copyX = sw - 14f - copyW
		copyrightRect = Rect(copyX - 4f, footerY - 3f, copyW + 8f, capH + 6f)
		copyrightHovered = ctx.pointerAllowed && copyrightRect.contains(ctx.mouseX, ctx.mouseY)
		copyrightHoverAnim.setTarget(if (copyrightHovered) 1f else 0f)
		val chp = copyrightHoverAnim.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)
		r.drawStyledText(shownCopy, copyX, footerY + 0.65f, TextStyle.CAPTION, ColorUtil.withAlpha(0xFF020617.toInt(), (115 * alphaMul).toInt()))
		val copyCol = ColorUtil.lerp(0xFFE2E8F0.toInt(), 0xFFFFFFFF.toInt(), chp)
		r.drawStyledText(shownCopy, copyX, footerY, TextStyle.CAPTION, ColorUtil.multiplyAlpha(copyCol, alphaMul * (0.84f + 0.16f * chp)))
		if (chp > 0.04f) {
			r.drawHairline(copyX, footerY + capH + 1f, copyW, 1f, ColorUtil.withAlpha(0xFFFFFFFF.toInt(), (150 * alphaMul * chp).toInt()))
		}
	}

	override fun onContentMouseClicked(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		for (ctrl in allInteractiveControls()) {
			if (ctrl.mouseClicked(ctx, mouseX, mouseY, button)) return true
		}
		if (copyrightHovered) {
			minecraft.gui.setScreen(CreditsAndAttributionScreen(this))
			return true
		}
		return false
	}

	override fun onContentMouseReleased(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		var handled = false
		for (ctrl in allInteractiveControls()) {
			handled = ctrl.mouseReleased(ctx, mouseX, mouseY, button) || handled
		}
		return handled
	}
}
