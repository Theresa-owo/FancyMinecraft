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
import net.theresa.fancymc.components.FancyBadge
import net.theresa.fancymc.components.FancyButton
import net.theresa.fancymc.components.ToastManager
import net.theresa.fancymc.config.FancyConfig
import net.theresa.fancymc.config.WindowMaterial
import net.theresa.fancymc.core.Rect
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiInput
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
import kotlin.math.abs

/**
 * 标题屏幕纯数学响应式几何快照（脱离 GPU 依赖，可由单元测试全分辨率验证零重叠）。
 */
data class TitleScreenLayout(
	val logoY: Int,
	val minimalTitleY: Float,
	val panelRect: Rect,
	val primaryRects: List<Rect>,
	val dividerY: Float,
	val optionsRect: Rect,
	val managerRect: Rect,
	val toolbarDividerY: Float,
	val languageRect: Rect,
	val accessibilityRect: Rect,
	val themeRect: Rect,
	val quitRect: Rect,
	val fpsBadgeRect: Rect,
	val versionPillRect: Rect,
	val copyrightRect: Rect,
) {
	companion object {
		val EMPTY = TitleScreenLayout(
			logoY = 24,
			minimalTitleY = 36f,
			panelRect = Rect.EMPTY,
			primaryRects = emptyList(),
			dividerY = 0f,
			optionsRect = Rect.EMPTY,
			managerRect = Rect.EMPTY,
			toolbarDividerY = 0f,
			languageRect = Rect.EMPTY,
			accessibilityRect = Rect.EMPTY,
			themeRect = Rect.EMPTY,
			quitRect = Rect.EMPTY,
			fpsBadgeRect = Rect.EMPTY,
			versionPillRect = Rect.EMPTY,
			copyrightRect = Rect.EMPTY,
		)

		fun compute(
			screenWidth: Int,
			screenHeight: Int,
			showVanillaLogo: Boolean,
			showRealms: Boolean,
		): TitleScreenLayout {
			val sw = screenWidth.coerceAtLeast(320).toFloat()
			val sh = screenHeight.coerceAtLeast(240).toFloat()
			val compact = sh < 300f

			val pad = UiTokens.WINDOW_CORNER_PAD // 6px 与 windowRadius(12) = controlRadius(6) + pad(6) 绝对同心
			val gap = 6f
			val panelW = (sw - 36f).coerceIn(220f, 252f)
			val primaryH = if (compact) 23f else 26f
			val secondaryH = if (compact) 21f else 23f
			val toolH = UiTokens.CONTROL_H // 20px 标准工具行高度
			val primaryCount = if (showRealms) 3 else 2

			val primaryBlockH = primaryCount * primaryH + (primaryCount - 1) * gap
			val sepGap = if (compact) 5f else 6f
			val panelH = pad + primaryBlockH + sepGap + 1f + sepGap + secondaryH + sepGap + 1f + sepGap + toolH + pad

			val logoBlockH = if (showVanillaLogo) {
				if (compact) 54f else 66f
			} else {
				if (compact) 32f else 42f
			}
			val logoPanelGap = if (compact) 10f else 18f
			val totalGroupH = logoBlockH + logoPanelGap + panelH
			val bottomFooterReserve = 24f

			val groupTop = ((sh - bottomFooterReserve - totalGroupH) * 0.48f)
				.coerceIn(if (compact) 10f else 18f, (sh - bottomFooterReserve - totalGroupH).coerceAtLeast(10f))
			val logoY = groupTop.toInt().coerceAtLeast(8)
			val minimalTitleY = groupTop + 4f

			val panelX = (sw - panelW) * 0.5f
			val panelY = (groupTop + logoBlockH + logoPanelGap).coerceAtMost((sh - bottomFooterReserve - panelH).coerceAtLeast(8f))
			val panelRect = UiTokens.snapRectToPixels(panelX, panelY, panelW, panelH)

			val innerX = panelRect.x + pad
			val innerW = panelRect.width - pad * 2f

			val primaryRects = ArrayList<Rect>(primaryCount)
			var y = panelRect.y + pad
			for (i in 0 until primaryCount) {
				primaryRects += UiTokens.snapRectToPixels(innerX, y, innerW, primaryH)
				y += primaryH + gap
			}
			y -= gap

			val dividerY = y + sepGap
			val secY = dividerY + 1f + sepGap
			val halfW = (innerW - gap) * 0.5f
			val optionsRect = UiTokens.snapRectToPixels(innerX, secY, halfW, secondaryH)
			val managerRect = UiTokens.snapRectToPixels(innerX + halfW + gap, secY, innerW - halfW - gap, secondaryH)

			val toolbarDividerY = secY + secondaryH + sepGap
			val toolY = toolbarDividerY + 1f + sepGap
			val iconBtnSize = toolH // 严格 20×20 物理正方形
			val languageRect = UiTokens.snapRectToPixels(innerX, toolY, iconBtnSize, iconBtnSize)
			val accessibilityRect = UiTokens.snapRectToPixels(languageRect.right + gap, toolY, iconBtnSize, iconBtnSize)

			val remainingW = (panelRect.right - pad) - (accessibilityRect.right + gap)
			val quitW = (remainingW * 0.46f).coerceIn(58f, 84f)
			val themeW = (remainingW - gap - quitW).coerceAtLeast(54f)
			val themeRect = UiTokens.snapRectToPixels(accessibilityRect.right + gap, toolY, themeW, toolH)
			val quitRect = UiTokens.snapRectToPixels(themeRect.right + gap, toolY, (panelRect.right - pad) - (themeRect.right + gap), toolH)

			val fpsW = 74f
			val fpsBadgeRect = UiTokens.snapRectToPixels(sw - 10f - fpsW, 10f, fpsW, toolH)
			val versionPillRect = UiTokens.snapRectToPixels(10f, sh - 22f, 168f, 16f)
			val copyrightRect = Rect(sw - 210f, sh - 18f, 200f, 14f)

			return TitleScreenLayout(
				logoY = logoY,
				minimalTitleY = minimalTitleY,
				panelRect = panelRect,
				primaryRects = primaryRects,
				dividerY = dividerY,
				optionsRect = optionsRect,
				managerRect = managerRect,
				toolbarDividerY = toolbarDividerY,
				languageRect = languageRect,
				accessibilityRect = accessibilityRect,
				themeRect = themeRect,
				quitRect = quitRect,
				fpsBadgeRect = fpsBadgeRect,
				versionPillRect = versionPillRect,
				copyrightRect = copyrightRect,
			)
		}
	}
}

/**
 * 标题屏幕专用主入口按钮（柔和微染色玻璃强调主项 + 标准凸起次项，彻底去除大色块压迫感）。
 */
private class TitleMenuActionButton(
	var text: String,
	val icon: UiIcon,
	val primaryAccent: Boolean = false,
	val accentIconTint: Boolean = false,
	var onClick: (() -> Unit)? = null,
) : UiNode() {
	private val hoverState = AnimatedFloat(0f, UiTokens.HOVER_SPEED)
	private val pressState = AnimatedFloat(0f, UiTokens.PRESS_SPEED)
	private var btnPressed = false
	var alphaMultiplier: Float = 1f

	override fun measureHeight(availableWidth: Float): Float = bounds.height.takeIf { it > 0f } ?: 26f

	override fun onRender(ctx: UiContext) {
		val r = ctx.renderer
		val t = ctx.theme
		val isHover = isInteractiveAt(ctx, ctx.mouseX, ctx.mouseY)
		hoverState.setTarget(if (isHover) 1f else 0f)
		pressState.setTarget(if (btnPressed && isHover) 1f else 0f)
		val hp = hoverState.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)
		val pp = pressState.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)
		val dim = (if (enabled) 1f else UiTokens.DISABLED_ALPHA) * alphaMultiplier.coerceIn(0f, 1f)

		val box = UiTokens.snapRectToPixels(bounds.x, bounds.y, bounds.width, bounds.height)
		val rad = t.controlRadius
		val scale = 1f - pp * 0.018f
		val applyScale = abs(scale - 1f) > 0.001f

		r.pushPose()
		if (applyScale) {
			r.translate(box.centerX, box.centerY)
			r.scale(scale, scale)
			r.translate(-box.centerX, -box.centerY)
		}

		val softAccent = if (t.lightTheme) t.accent else ColorUtil.mix(t.accent, 0xFFFFFFFF.toInt(), 0.22f)

		if (primaryAccent) {
			// 主入口：柔和微染色玻璃胶囊 + 细腻同色相描边 + 左沿 2.2px 圆角强调色指示细条（绝不使用刺眼实心大色块）
			val baseFill = if (t.lightTheme) {
				ColorUtil.withAlpha(ColorUtil.mix(t.controlSurface, t.accent, 0.09f + hp * 0.05f), 214)
			} else {
				ColorUtil.withAlpha(ColorUtil.mix(t.controlSurface, t.accent, 0.16f + hp * 0.07f), 192)
			}
			val borderCol = ColorUtil.withAlpha(t.accent, ((if (t.lightTheme) 62 else 88) + hp * 52).toInt().coerceIn(0, 220))
			UiTokens.drawControlSurface(
				r = r,
				x = box.x,
				y = box.y,
				w = box.width,
				h = box.height,
				radius = rad,
				fillArgb = ColorUtil.multiplyAlpha(baseFill, dim),
				borderArgb = ColorUtil.multiplyAlpha(borderCol, dim),
				thickness = UiTokens.BORDER_LIT_RIM,
				litBorder = true,
				elevated = true,
				theme = t,
				shadowAlphaMul = dim,
				snapPixels = !applyScale,
			)
			val barH = (box.height * 0.48f).coerceIn(10f, 13f)
			r.drawRoundedRect(
				box.x + 3.2f,
				box.y + (box.height - barH) * 0.5f,
				2.2f,
				barH,
				1.1f,
				ColorUtil.multiplyAlpha(softAccent, dim * 0.94f),
			)
		} else {
			// 次级入口：标准凸起表面 + 柔和悬停提亮
			val fill = ColorUtil.mix(t.controlSurface, t.controlSurfaceHover, hp)
			val border = ColorUtil.lerp(t.borderStrong, ColorUtil.withAlpha(t.accent, if (t.lightTheme) 110 else 130), hp * 0.5f)
			UiTokens.drawControlSurface(
				r = r,
				x = box.x,
				y = box.y,
				w = box.width,
				h = box.height,
				radius = rad,
				fillArgb = ColorUtil.multiplyAlpha(fill, dim),
				borderArgb = ColorUtil.multiplyAlpha(border, dim),
				thickness = UiTokens.BORDER_LIT_RIM,
				litBorder = true,
				elevated = true,
				theme = t,
				shadowAlphaMul = dim,
				snapPixels = !applyScale,
			)
		}

		val style = if (primaryAccent) TextStyle.BODY_MEDIUM else TextStyle.BODY
		val lineH = r.styledLineHeight(style)
		val iconSize = UiTokens.ICON_MD
		val textW = r.textWidth(text)
		val contentW = iconSize + 7f + textW
		val startX = (box.centerX - contentW * 0.5f).coerceAtLeast(box.x + 12f)
		val iconCol = when {
			primaryAccent || accentIconTint -> softAccent
			else -> ColorUtil.mix(t.textSecondary, t.textPrimary, 0.45f + hp * 0.55f)
		}
		val textCol = if (primaryAccent) t.textPrimary else ColorUtil.mix(t.textSecondary, t.textPrimary, 0.85f + hp * 0.15f)
		r.drawIcon(icon, startX + iconSize * 0.5f, box.centerY, iconSize, ColorUtil.multiplyAlpha(iconCol, dim))
		r.drawStyledText(
			ctx.ellipsize(text, (box.right - (startX + iconSize + 7f) - 8f).coerceAtLeast(24f)),
			startX + iconSize + 7f,
			box.y + (box.height - lineH) * 0.5f,
			style,
			ColorUtil.multiplyAlpha(textCol, dim),
		)

		r.popPose()
		if (isHover && tooltip != null) {
			ctx.overlays.requestTooltip(tooltip!!, ctx.mouseX.toFloat(), ctx.mouseY.toFloat())
		}
	}

	override fun mouseClicked(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		if (!UiInput.isLeftButton(button) || !isInteractiveAt(ctx, mouseX, mouseY)) return false
		btnPressed = true
		return true
	}

	override fun mouseReleased(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		if (!btnPressed || !UiInput.isLeftButton(button)) return false
		btnPressed = false
		if (isInteractiveAt(ctx, mouseX, mouseY)) {
			onClick?.invoke()
		}
		return true
	}
}

/**
 * FancyMinecraft 第 1 期原生界面接管：现代化标题屏幕。
 *
 * - 窗外 3D 旋转全景保持 100% 锐利清晰，仅中央主控卡与悬浮胶囊呈现局部真高斯毛玻璃 / 云母质感；
 * - 支持原版 `MINECRAFT` 立体 Logo（100% 兼容资源包替换）与「极简矢量文字标头」无缝切换；
 * - 完整还原单人、多人（含权限禁令校验）、Realms、选项、语言、无障碍、致谢版权与退出游戏全部原版能力；
 * - 若在管理界面中关闭了标题屏幕接管，返回时自动零闪烁回退至原版 [TitleScreen]。
 */
class FancyTitleScreen : FancyScreenBase(
	title = Component.translatable("narrator.screen.title"),
	parentScreen = null,
) {
	private val logoRenderer = LogoRenderer(false)
	private var splash: SplashRenderer? = null
	private var layout: TitleScreenLayout = TitleScreenLayout.EMPTY
	private var copyrightHovered: Boolean = false
	private val copyrightHoverAnim = AnimatedFloat(0f, UiTokens.HOVER_SPEED)

	private lateinit var singleplayerBtn: TitleMenuActionButton
	private lateinit var multiplayerBtn: TitleMenuActionButton
	private var realmsBtn: TitleMenuActionButton? = null
	private lateinit var optionsBtn: TitleMenuActionButton
	private lateinit var managerBtn: TitleMenuActionButton

	private lateinit var languageBtn: FancyButton
	private lateinit var accessibilityBtn: FancyButton
	private lateinit var themeBtn: FancyButton
	private lateinit var quitBtn: FancyButton
	private lateinit var fpsBadge: FancyBadge

	private val themeSheetHost = object : FeatureHost {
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
		override fun navigateToFeature(featureId: String) {}
		override fun navigateToPersonalization() {}
	}

	override fun shouldCloseOnEsc(): Boolean = false
	override fun isPauseScreen(): Boolean = false
	override fun useExitAnimation(): Boolean = false

	override fun onInitContent() {
		// 若用户在管理页关闭了标题屏幕接管，返回标题屏幕时自动无缝恢复原版 TitleScreen
		if (!VanillaGuiFeature.shouldReplaceTitleScreen()) {
			minecraft.execute {
				if (!VanillaGuiFeature.shouldReplaceTitleScreen()) {
					GuiTakeoverRouter.runBypassed {
						minecraft.gui.setScreen(TitleScreen(false))
					}
				}
			}
			return
		}

		if (splash == null) {
			splash = runCatching { minecraft.gui.splashManager().splash }.getOrNull()
		}

		val mpAllowed = runCatching { minecraft.allowsMultiplayer() }.getOrDefault(true)
		val realmsAllowed = runCatching { minecraft.allowsRealms() }.getOrDefault(true)

		singleplayerBtn = TitleMenuActionButton(
			text = I18n.tr("fancyminecraft.title_screen.singleplayer"),
			icon = UiIcon.PLAY,
			primaryAccent = true,
		) {
			minecraft.gui.setScreen(SelectWorldScreen(this))
		}

		multiplayerBtn = TitleMenuActionButton(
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

		realmsBtn = if (VanillaGuiConfig.titleShowRealms) {
			TitleMenuActionButton(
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

		optionsBtn = TitleMenuActionButton(
			text = I18n.tr("fancyminecraft.title_screen.options"),
			icon = UiIcon.SETTINGS,
		) {
			minecraft.gui.setScreen(OptionsScreen(this, minecraft.options))
		}

		managerBtn = TitleMenuActionButton(
			text = I18n.tr("fancyminecraft.app.title"),
			icon = UiIcon.SPARKLE,
			accentIconTint = true,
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
			text = ThemeManager.target.localizedName(),
			variant = FancyButton.Variant.PLAIN,
			leadingIcon = UiIcon.APPEARANCE,
		) {
			PersonalizationRegistry.showThemePopover(
				host = themeSheetHost,
				anchor = themeBtn.bounds,
				placement = net.theresa.fancymc.components.FancyPopoverMenu.Placement.ABOVE_CENTER,
			)
		}.apply {
			tooltip = I18n.tr("fancyminecraft.app.tooltip_theme")
		}

		quitBtn = FancyButton(
			text = I18n.tr("fancyminecraft.title_screen.quit"),
			variant = FancyButton.Variant.PLAIN,
			leadingIcon = UiIcon.POWER,
			hoverDanger = true,
		) {
			minecraft.stop()
		}

		fpsBadge = FancyBadge(
			text = I18n.tr("fancyminecraft.app.fps_badge", minecraft.fps),
			customColor = ThemeManager.current.success,
			filled = false,
			toolbarStyle = true,
			showStatusDot = true,
		)

		onLayoutContent()
	}

	private fun refreshLocalizedTexts() {
		if (!this::singleplayerBtn.isInitialized) return
		singleplayerBtn.text = I18n.tr("fancyminecraft.title_screen.singleplayer")
		multiplayerBtn.text = I18n.tr("fancyminecraft.title_screen.multiplayer")
		realmsBtn?.text = I18n.tr("fancyminecraft.title_screen.realms")
		optionsBtn.text = I18n.tr("fancyminecraft.title_screen.options")
		managerBtn.text = I18n.tr("fancyminecraft.app.title")
		languageBtn.tooltip = I18n.tr("fancyminecraft.title_screen.tooltip_language")
		accessibilityBtn.tooltip = I18n.tr("fancyminecraft.title_screen.tooltip_accessibility")
		themeBtn.text = ThemeManager.target.localizedName()
		themeBtn.tooltip = I18n.tr("fancyminecraft.app.tooltip_theme")
		quitBtn.text = I18n.tr("fancyminecraft.title_screen.quit")
		onLayoutContent()
	}

	private fun allInteractiveControls(): List<UiNode> = buildList {
		if (!this@FancyTitleScreen::singleplayerBtn.isInitialized) return@buildList
		add(singleplayerBtn)
		add(multiplayerBtn)
		realmsBtn?.let { add(it) }
		add(optionsBtn)
		add(managerBtn)
		add(languageBtn)
		add(accessibilityBtn)
		add(themeBtn)
		add(quitBtn)
	}

	override fun onLayoutContent() {
		if (!this::singleplayerBtn.isInitialized) return
		layout = TitleScreenLayout.compute(
			screenWidth = width,
			screenHeight = height,
			showVanillaLogo = VanillaGuiConfig.titleShowVanillaLogo,
			showRealms = realmsBtn != null,
		)

		singleplayerBtn.layout(layout.primaryRects[0])
		multiplayerBtn.layout(layout.primaryRects[1])
		realmsBtn?.let { btn ->
			if (layout.primaryRects.size > 2) btn.layout(layout.primaryRects[2])
		}
		optionsBtn.layout(layout.optionsRect)
		managerBtn.layout(layout.managerRect)
		languageBtn.layout(layout.languageRect)
		accessibilityBtn.layout(layout.accessibilityRect)
		themeBtn.layout(layout.themeRect)
		quitBtn.layout(layout.quitRect)

		val fpsW = fpsBadge.measureNaturalWidth().coerceIn(66f, 96f)
		fpsBadge.layout(UiTokens.snapRectToPixels(width - 10f - fpsW, 10f, fpsW, UiTokens.CONTROL_H))
		toasts.anchorBounds = Rect(0f, 36f, width.toFloat(), (height - 46f).coerceAtLeast(60f))
	}

	override fun onRenderContent(
		gui: GuiGraphicsExtractor,
		ctx: UiContext,
		openProgress: Float,
		alphaMul: Float,
		modalDepth: Float,
		partialTick: Float,
	) {
		if (!this::singleplayerBtn.isInitialized) return
		val r = ctx.renderer
		val t = ctx.theme

		// 动态同步 FPS 与主题按钮文本
		val fps = minecraft.fps
		val desiredFps = I18n.tr("fancyminecraft.app.fps_badge", fps)
		if (fpsBadge.text.length != desiredFps.length) {
			fpsBadge.text = desiredFps
			val fpsW = fpsBadge.measureNaturalWidth().coerceIn(66f, 96f)
			fpsBadge.layout(UiTokens.snapRectToPixels(width - 10f - fpsW, 10f, fpsW, UiTokens.CONTROL_H))
		} else {
			fpsBadge.text = desiredFps
		}
		fpsBadge.customColor = if (fps >= 120) t.success else t.accent
		themeBtn.text = ThemeManager.target.localizedName()

		// 1. 顶部品牌视觉区（原版高清 Logo + 标语，或极简矢量文字标头）
		if (VanillaGuiConfig.titleShowVanillaLogo) {
			logoRenderer.extractRenderState(gui, width, alphaMul, layout.logoY)
			if (VanillaGuiConfig.titleShowSplash) {
				splash?.extractRenderState(gui, width, minecraft.font, alphaMul)
			}
		} else {
			val centerX = width * 0.5f
			val titleText = I18n.tr("fancyminecraft.title_screen.brand_title")
			val subText = I18n.tr("fancyminecraft.title_screen.brand_subtitle")
			// 轻盈阅读投影确保任意明暗全景下矢量文字清晰醒目
			r.drawCenteredStyledText(titleText, centerX, layout.minimalTitleY + 0.8f, TextStyle.LARGE_TITLE, ColorUtil.withAlpha(0xFF020617.toInt(), (110 * alphaMul).toInt()))
			r.drawCenteredStyledText(titleText, centerX, layout.minimalTitleY, TextStyle.LARGE_TITLE, ColorUtil.multiplyAlpha(0xFFF8FAFC.toInt(), alphaMul))
			val subY = layout.minimalTitleY + r.styledLineHeight(TextStyle.LARGE_TITLE) + 4f
			r.drawCenteredStyledText(subText, centerX, subY + 0.6f, TextStyle.CAPTION, ColorUtil.withAlpha(0xFF020617.toInt(), (95 * alphaMul).toInt()))
			r.drawCenteredStyledText(subText, centerX, subY, TextStyle.CAPTION, ColorUtil.multiplyAlpha(0xFFE2E8F0.toInt(), alphaMul * 0.92f))
		}

		// 2. 中央悬浮毛玻璃主控面板（模态弹出时轻微退后景深缩放）
		val panel = layout.panelRect
		val scale = (0.95f + 0.05f * openProgress) * (1f - modalDepth * 0.018f)
		val applyScale = abs(scale - 1f) > 0.001f

		r.pushPose()
		if (applyScale) {
			r.translate(panel.centerX, panel.centerY)
			r.scale(scale, scale)
			r.translate(-panel.centerX, -panel.centerY)
		}

		val wRad = t.windowRadius
		val isFrosted = FancyConfig.windowMaterial != WindowMaterial.SOLID && FancyConfig.blurEnabled && FancyConfig.blurStrength > 0
		val matMode = if (FancyConfig.windowMaterial == WindowMaterial.MICA) 1 else 0

		r.drawElevationShadow(
			panel.x,
			panel.y,
			panel.width,
			panel.height,
			wRad,
			UiTokens.ELEVATION_WINDOW,
			ColorUtil.multiplyAlpha(t.shadow, alphaMul),
		)
		if (isFrosted) {
			r.drawFrostedRect(panel.x, panel.y, panel.width, panel.height, wRad, t.windowBg, alphaMul, matMode)
		} else {
			r.drawSquircleRect(panel.x, panel.y, panel.width, panel.height, wRad, ColorUtil.multiplyAlpha(t.windowBg, alphaMul))
		}

		val pad = UiTokens.WINDOW_CORNER_PAD
		r.drawHairline(panel.x + pad + 4f, layout.dividerY, panel.width - (pad + 4f) * 2f, 1f, ColorUtil.multiplyAlpha(t.separator, alphaMul * 0.8f))
		r.drawHairline(panel.x + pad + 4f, layout.toolbarDividerY, panel.width - (pad + 4f) * 2f, 1f, ColorUtil.multiplyAlpha(t.separator, alphaMul * 0.8f))

		for (ctrl in allInteractiveControls()) {
			when (ctrl) {
				is TitleMenuActionButton -> ctrl.alphaMultiplier = alphaMul
				is FancyButton -> ctrl.alphaMultiplier = alphaMul
			}
			ctrl.render(ctx)
		}

		r.drawSquircleBorder(
			panel.x,
			panel.y,
			panel.width,
			panel.height,
			wRad,
			UiTokens.BORDER_HAIRLINE,
			ColorUtil.multiplyAlpha(t.borderStrong, alphaMul * 0.72f),
		)
		r.popPose()

		// 3. 右上角精巧 FPS 毛玻璃胶囊（垫一层通透悬浮微玻璃，确保在亮蓝天/白云全景上依然高对比清晰）
		if (VanillaGuiConfig.titleShowFpsBadge) {
			val fb = fpsBadge.bounds
			UiTokens.drawFrostedPanel(
				r = r,
				x = fb.x,
				y = fb.y,
				w = fb.width,
				h = fb.height,
				radius = t.controlRadius,
				theme = t,
				alphaMul = alphaMul * 0.92f,
				density = 0.82f,
				elevation = 3f,
				shadowAlphaMul = 0.40f,
				borderAlphaMul = 0.60f,
			)
			fpsBadge.alphaMultiplier = alphaMul
			fpsBadge.render(ctx)
		}

		// 4. 左下角轻透版本/模组数信息胶囊（毛玻璃微托底，不抢主视觉）
		val mcVer = runCatching { SharedConstants.getCurrentVersion().name() }.getOrDefault("26.3")
		val modCount = runCatching { FabricLoader.getInstance().allMods.size }.getOrDefault(1)
		val versionText = I18n.tr("fancyminecraft.title_screen.version_info", mcVer, modCount)
		val verTextW = r.textWidth(versionText) * (TextStyle.CAPTION.ptScale / TextStyle.BODY.ptScale)
		val verW = (verTextW + 14f).coerceIn(76f, width * 0.45f)
		val verH = 16f
		val verRect = UiTokens.snapRectToPixels(10f, height - 10f - verH, verW, verH)
		UiTokens.drawFrostedPanel(
			r = r,
			x = verRect.x,
			y = verRect.y,
			w = verRect.width,
			h = verRect.height,
			radius = t.controlRadius,
			theme = t,
			alphaMul = alphaMul * 0.88f,
			density = 0.78f,
			elevation = 3f,
			shadowAlphaMul = 0.35f,
			borderAlphaMul = 0.55f,
		)
		r.drawStyledText(
			ctx.ellipsize(versionText, (verRect.width - 12f) * (TextStyle.BODY.ptScale / TextStyle.CAPTION.ptScale)),
			verRect.x + 7f,
			verRect.y + (verRect.height - r.styledLineHeight(TextStyle.CAPTION)) * 0.5f,
			TextStyle.CAPTION,
			ColorUtil.multiplyAlpha(t.textSecondary, alphaMul),
		)

		// 5. 右下角可点击版权归属信息（悬停柔和提亮，点击打开 CreditsAndAttributionScreen）
		val copyText = I18n.tr("fancyminecraft.title_screen.copyright")
		val copyW = (r.textWidth(copyText) * (TextStyle.CAPTION.ptScale / TextStyle.BODY.ptScale) + 12f).coerceIn(96f, width * 0.46f)
		val copyRect = Rect(width - 10f - copyW, height - 10f - verH, copyW, verH)
		copyrightHovered = ctx.pointerAllowed && copyRect.contains(ctx.mouseX, ctx.mouseY)
		copyrightHoverAnim.setTarget(if (copyrightHovered) 1f else 0f)
		val chp = copyrightHoverAnim.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)
		if (chp > 0.02f) {
			UiTokens.drawFrostedPanel(
				r = r,
				x = copyRect.x,
				y = copyRect.y,
				w = copyRect.width,
				h = copyRect.height,
				radius = t.controlRadius,
				theme = t,
				alphaMul = alphaMul * chp * 0.85f,
				density = 0.78f,
				elevation = 2f,
				shadowAlphaMul = 0.25f,
				borderAlphaMul = 0.45f,
			)
		}
		val copyY = copyRect.y + (copyRect.height - r.styledLineHeight(TextStyle.CAPTION)) * 0.5f
		if (chp < 0.5f) {
			r.drawStyledText(copyText, copyRect.x + 6f, copyY + 0.6f, TextStyle.CAPTION, ColorUtil.withAlpha(0xFF020617.toInt(), (95 * alphaMul * (1f - chp)).toInt()))
		}
		val copyCol = ColorUtil.lerp(0xFFE2E8F0.toInt(), t.textPrimary, chp)
		r.drawStyledText(copyText, copyRect.x + 6f, copyY, TextStyle.CAPTION, ColorUtil.multiplyAlpha(copyCol, alphaMul))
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
