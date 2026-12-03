package net.theresa.fancymc.feature.gui.ingame

import net.minecraft.SharedConstants
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.toasts.NowPlayingToast
import net.minecraft.client.gui.screens.ConfirmLinkScreen
import net.minecraft.client.gui.screens.PauseScreen
import net.minecraft.client.gui.screens.WorldOptionsScreen
import net.minecraft.client.gui.screens.achievement.StatsScreen
import net.minecraft.client.gui.screens.advancements.AdvancementsScreen
import net.minecraft.client.gui.screens.options.OptionsScreen
import net.minecraft.client.gui.screens.social.SocialInteractionsScreen
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.core.Holder
import net.minecraft.core.registries.Registries
import net.minecraft.network.chat.CommonComponents
import net.minecraft.network.chat.Component
import net.minecraft.server.dialog.Dialog
import net.minecraft.server.dialog.Dialogs
import net.minecraft.sounds.SoundSource
import net.minecraft.tags.DialogTags
import net.minecraft.util.CommonLinks
import net.theresa.fancymc.components.FancyPopoverMenu
import net.theresa.fancymc.components.ToastManager
import net.theresa.fancymc.config.FancyConfig
import net.theresa.fancymc.core.Rect
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiNode
import net.theresa.fancymc.feature.FeatureHost
import net.theresa.fancymc.hub.personalization.PersonalizationRegistry
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.render.ColorUtil
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.render.UiIcon
import net.theresa.fancymc.theme.UiTokens
import net.theresa.fancymc.ui.FancyScreenBase
import net.theresa.fancymc.ui.GuiTakeoverRouter
import kotlin.math.abs

/**
 * FancyMinecraft 开放式极简悬浮暂停界面（与开放式全景标题屏幕视觉基因大统一）。
 *
 * - 右侧半幅以上 3D 实时游戏画面完全敞开通透可见，仅左缘采用四段柔和电影暗角渐变羽化；
 * - 左侧无框排版导航舞台集成返回游戏、进度、统计、选项、世界选项、服务端扩展对话框与 FancyMinecraft；
 * - 底部克制危红退出按钮完整复用 MC 26.3 原版断连链路，自动区分单人存档、多人服务器与 Realms；
 * - 底部轻盈悬浮玻璃工具 Dock 承载玩家举报、反馈、Bug 报告与主题快速切换。
 */
class FancyPauseScreen : FancyScreenBase(Component.translatable("menu.game"), null) {
	private var layout: PauseScreenLayout = PauseScreenLayout.EMPTY

	private lateinit var returnLink: PauseNavLink
	private val middleLinks = ArrayList<PauseNavLink>()
	private lateinit var disconnectLink: PauseNavLink
	private val dockButtons = ArrayList<PauseDockButton>()
	private var dockSeparatorBeforeIndex: Int = -1
	private var themeButton: PauseDockButton? = null
	private var disconnectTriggered: Boolean = false

	private val popoverHost = object : FeatureHost {
		override fun interactionContext(): UiContext = createInteractionContext()
		override fun notify(title: String, message: String, type: ToastManager.ToastType) = toasts.push(title, message, type)
		override fun requestRebuild() = rebuildControls()
		override fun saveConfig() = FancyConfig.syncFromRuntimeAndSave()
		override fun navigateToFeature(featureId: String) = GuiTakeoverRouter.openManagerScreen(this@FancyPauseScreen)
		override fun navigateToPersonalization() = GuiTakeoverRouter.openManagerScreen(this@FancyPauseScreen)
	}

	override fun isPauseScreen(): Boolean = true
	override fun shouldCloseOnEsc(): Boolean = true
	override fun useExitAnimation(): Boolean = false

	override fun onClose() = resumeGame()

	private fun resumeGame() {
		minecraft.gui.setScreen(null)
		minecraft.mouseHandler.grabMouse()
	}

	override fun onInitContent() {
		if (!IngameTakeoverModule.isEnabled()) {
			GuiTakeoverRouter.runBypassed { minecraft.gui.setScreen(PauseScreen(true)) }
			return
		}
		disconnectTriggered = false
		rebuildControls()
	}

	private fun rebuildControls() {
		middleLinks.clear()
		dockButtons.clear()

		returnLink = PauseNavLink(Component.translatable("menu.returnToGame").string, UiIcon.PLAY, PauseNavLink.Kind.PRIMARY) {
			resumeGame()
		}

		minecraft.player?.let { player ->
			middleLinks += PauseNavLink(Component.translatable("gui.advancements").string, UiIcon.CHECK) {
				minecraft.gui.setScreen(AdvancementsScreen(player.connection.advancements, this))
			}
			middleLinks += PauseNavLink(Component.translatable("gui.stats").string, UiIcon.SIGNAL) {
				minecraft.gui.setScreen(StatsScreen(this, player.stats))
			}
		}

		minecraft.level?.let { worldLevel ->
			middleLinks += PauseNavLink(Component.translatable("menu.options").string, UiIcon.SETTINGS) {
				minecraft.gui.setScreen(OptionsScreen(this, minecraft.options))
			}
			middleLinks += PauseNavLink(Component.translatable("options.worldOptions.button").string, UiIcon.GLOBE) {
				minecraft.gui.setScreen(WorldOptionsScreen(this, worldLevel))
			}
		}

		findCustomServerDialog()?.let { dialogHolder ->
			middleLinks += PauseNavLink(dialogHolder.value().common().computeExternalTitle().string, UiIcon.EXTERNAL_LINK) {
				minecraft.player?.connection?.showDialog(dialogHolder, this)
			}.apply {
				tooltip = Component.translatable("menu.custom_options.tooltip").string
			}
		}

		middleLinks += PauseNavLink(I18n.tr("fancyminecraft.app.title"), UiIcon.SPARKLE, PauseNavLink.Kind.ACCENT) {
			GuiTakeoverRouter.openManagerScreen(this)
		}

		val hasDraft = runCatching { minecraft.reportingContext.hasDraftReport() }.getOrDefault(false)
		disconnectLink = PauseNavLink(
			text = CommonComponents.disconnectButtonLabel(minecraft.isLocalServer).string,
			icon = UiIcon.POWER,
			kind = PauseNavLink.Kind.DANGER,
			showAlertDot = hasDraft,
		) {
			triggerDisconnect()
		}

		buildDockButtons()
		onLayoutContent()
	}

	private fun buildDockButtons() {
		val hasOtherPlayers = hasReportablePlayers()
		dockButtons += PauseDockButton(UiIcon.SHIELD) {
			minecraft.gui.setScreen(SocialInteractionsScreen(this))
		}.apply {
			enabled = hasOtherPlayers
			tooltip = Component.translatable(
				if (hasOtherPlayers) "menu.playerReporting" else "menu.playerReporting.no_players",
			).string
		}

		val feedbackUri = if (SharedConstants.getCurrentVersion().stable()) CommonLinks.RELEASE_FEEDBACK else CommonLinks.SNAPSHOT_FEEDBACK
		dockButtons += PauseDockButton(UiIcon.CHAT) {
			ConfirmLinkScreen.confirmLinkNow(this, feedbackUri)
		}.apply { tooltip = Component.translatable("menu.sendFeedback").string }

		dockButtons += PauseDockButton(UiIcon.ALERT) {
			ConfirmLinkScreen.confirmLinkNow(this, CommonLinks.SNAPSHOT_BUGS_FEEDBACK)
		}.apply {
			enabled = !SharedConstants.getCurrentVersion().dataVersion().isSideSeries
			tooltip = Component.translatable("menu.reportBugs").string
		}

		dockSeparatorBeforeIndex = dockButtons.size
		val themeDockBtn = PauseDockButton(UiIcon.APPEARANCE) {
			themeButton?.let { btn ->
				PersonalizationRegistry.showThemePopover(
					host = popoverHost,
					anchor = btn.bounds,
					placement = FancyPopoverMenu.Placement.ABOVE_CENTER,
					owner = "pause_dock_theme",
				)
			}
		}.apply { tooltip = I18n.tr("fancyminecraft.app.tooltip_theme") }
		themeButton = themeDockBtn
		dockButtons += themeDockBtn

		dockButtons += PauseDockButton(UiIcon.SPARKLE, accentTint = true) {
			GuiTakeoverRouter.openManagerScreen(this)
		}.apply { tooltip = I18n.tr("key.fancyminecraft.open_manager") }
	}

	private fun hasReportablePlayers(): Boolean {
		val singleplayer = minecraft.singleplayerServer ?: return true
		val player = minecraft.player ?: return true
		return player.connection.seenPlayers.keys.any { it != player.uuid } || singleplayer.isPublished
	}

	private fun findCustomServerDialog(): Holder<Dialog>? {
		val conn = minecraft.player?.connection ?: return null
		return runCatching {
			val registry = conn.registryAccess().lookupOrThrow(Registries.DIALOG)
			val tagOpt = registry.get(DialogTags.PAUSE_SCREEN_ADDITIONS)
			when {
				tagOpt.isPresent && tagOpt.get().size() == 1 -> tagOpt.get().get(0)
				tagOpt.isPresent && tagOpt.get().size() > 1 -> registry.get(Dialogs.CUSTOM_OPTIONS).orElse(null)
				!conn.serverLinks().isEmpty -> registry.get(Dialogs.SERVER_LINKS).orElse(null)
				else -> null
			}
		}.getOrNull()
	}

	private fun triggerDisconnect() {
		if (disconnectTriggered) return
		disconnectTriggered = true
		disconnectLink.enabled = false
		minecraft.reportingContext.draftReportHandled(
			minecraft,
			this,
			{ minecraft.disconnectFromWorld(ClientLevel.DEFAULT_QUIT_MESSAGE) },
			true,
		)
	}

	private fun worldStatusLabel(): Pair<String, Boolean> {
		val sp = minecraft.singleplayerServer
		if (sp != null) {
			val name = runCatching { sp.worldData.levelName }.getOrDefault("")
			return if (sp.isPublished) {
				I18n.tr("fancyminecraft.gui.ingame.pause.lan_active", name, sp.port) to true
			} else {
				name.ifBlank { I18n.tr("fancyminecraft.gui.ingame.pause.singleplayer_world") } to false
			}
		}
		val server = minecraft.currentServer
		return if (server != null) {
			server.name.ifBlank { server.ip } to true
		} else {
			I18n.tr("fancyminecraft.gui.ingame.pause.multiplayer_session") to true
		}
	}

	private fun rendersNowPlayingToast(): Boolean {
		val opts = minecraft.options
		return opts.musicToast().get().renderInPauseScreen() && opts.getFinalSoundSourceVolume(SoundSource.MUSIC) > 0f
	}

	override fun tick() {
		super.tick()
		if (rendersNowPlayingToast()) NowPlayingToast.tickMusicNotes()
	}

	override fun extractBackground(gui: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, partialTick: Float) {
		super.extractBackground(gui, mouseX, mouseY, partialTick)
		minecraft.gui.hud.extractDeferredSubtitles()
	}

	override fun onLayoutContent() {
		if (!this::returnLink.isInitialized) return
		layout = PauseScreenLayout.compute(width, height, middleLinks.size, dockButtons.size, dockSeparatorBeforeIndex)
		returnLink.layout(layout.returnRect)
		for (i in middleLinks.indices) layout.middleRects.getOrNull(i)?.let { middleLinks[i].layout(it) }
		disconnectLink.layout(layout.disconnectRect)
		for (i in dockButtons.indices) layout.dockButtonRects.getOrNull(i)?.let { dockButtons[i].layout(it) }
		toasts.anchorBounds = Rect(0f, 30f, width.toFloat(), (height - 48f).coerceAtLeast(60f))
	}

	private fun allInteractiveControls(): List<UiNode> = buildList {
		if (!this@FancyPauseScreen::returnLink.isInitialized) return@buildList
		add(returnLink)
		addAll(middleLinks)
		add(disconnectLink)
		addAll(dockButtons)
	}

	override fun onRenderContent(
		gui: GuiGraphicsExtractor,
		ctx: UiContext,
		openProgress: Float,
		alphaMul: Float,
		modalDepth: Float,
		partialTick: Float,
	) {
		if (!this::returnLink.isInitialized) return
		val r = ctx.renderer
		val t = ctx.theme
		val sw = width.toFloat()
		val sh = height.toFloat()

		// 1. 左缘四段非线性暗角渐变羽化（右侧 3D 世界完全通透锐利）
		val a0 = ((if (t.lightTheme) 172f else 192f) * alphaMul).toInt().coerceIn(0, 255)
		val a1 = ((if (t.lightTheme) 132f else 150f) * alphaMul).toInt().coerceIn(0, 255)
		val a2 = ((if (t.lightTheme) 68f else 82f) * alphaMul).toInt().coerceIn(0, 255)
		val a3 = ((if (t.lightTheme) 20f else 26f) * alphaMul).toInt().coerceIn(0, 255)
		val scrimBase = 0x00070B14
		val c0 = scrimBase or (a0 shl 24)
		val c1 = scrimBase or (a1 shl 24)
		val c2 = scrimBase or (a2 shl 24)
		val c3 = scrimBase or (a3 shl 24)
		val wScrim = layout.scrimWidth
		val x1 = wScrim * 0.34f
		val x2 = wScrim * 0.58f
		val x3 = wScrim * 0.80f
		r.drawGradientRect(0f, 0f, x1, sh, c0, c1, c1, c0)
		r.drawGradientRect(x1, 0f, x2 - x1, sh, c1, c2, c2, c1)
		r.drawGradientRect(x2, 0f, x3 - x2, sh, c2, c3, c3, c2)
		r.drawGradientRect(x3, 0f, wScrim - x3, sh, c3, scrimBase, scrimBase, c3)
		r.drawGradientRect(0f, sh - 54f, sw, 54f, scrimBase, scrimBase, scrimBase or ((80f * alphaMul).toInt().coerceIn(0, 255) shl 24), scrimBase or ((80f * alphaMul).toInt().coerceIn(0, 255) shl 24))

		// 2. 左侧标题、当前世界副标题与无框导航舞台
		val slideX = (1f - alphaMul) * -8f
		r.pushPose()
		if (abs(slideX) > 0.05f) r.translate(slideX, 0f)
		val titleX = layout.navLeftX + 10f
		val titleY = layout.headerTopY
		r.drawStyledText(title.string, titleX, titleY + 1.0f, TextStyle.LARGE_TITLE, ColorUtil.withAlpha(0xFF020617.toInt(), (130 * alphaMul).toInt()))
		r.drawStyledText(title.string, titleX, titleY, TextStyle.LARGE_TITLE, ColorUtil.multiplyAlpha(0xFFFFFFFF.toInt(), alphaMul))

		val (worldLabel, isOnline) = worldStatusLabel()
		val subY = titleY + r.styledLineHeight(TextStyle.LARGE_TITLE) + 4f
		val capH = r.styledLineHeight(TextStyle.CAPTION)
		val dotCol = if (isOnline) t.success else ColorUtil.mix(t.accent, 0xFFFFFFFF.toInt(), 0.24f)
		r.drawCircle(titleX + 2.5f, subY + capH * 0.5f, 2.2f, ColorUtil.multiplyAlpha(dotCol, alphaMul))
		val shownSub = ctx.ellipsize(worldLabel, (layout.scrimWidth - titleX - 24f).coerceAtLeast(80f) * (TextStyle.BODY.ptScale / TextStyle.CAPTION.ptScale))
		r.drawStyledText(shownSub, titleX + 8.5f, subY + 0.7f, TextStyle.CAPTION, ColorUtil.withAlpha(0xFF020617.toInt(), (125 * alphaMul).toInt()))
		r.drawStyledText(shownSub, titleX + 8.5f, subY, TextStyle.CAPTION, ColorUtil.multiplyAlpha(0xFFE2E8F0.toInt(), alphaMul * 0.92f))

		returnLink.alphaMultiplier = alphaMul
		returnLink.render(ctx)
		val divCol = ColorUtil.withAlpha(0xFFFFFFFF.toInt(), (52 * alphaMul).toInt())
		r.drawHairline(layout.navLeftX + 12f, layout.topDividerY, layout.dividerWidth, 1f, divCol)
		for (link in middleLinks) {
			link.alphaMultiplier = alphaMul
			link.render(ctx)
		}
		r.drawHairline(layout.navLeftX + 12f, layout.bottomDividerY, layout.dividerWidth, 1f, divCol)
		disconnectLink.showAlertDot = runCatching { minecraft.reportingContext.hasDraftReport() }.getOrDefault(false)
		disconnectLink.alphaMultiplier = alphaMul
		disconnectLink.render(ctx)
		r.popPose()

		// 3. 底部悬浮玻璃工具 Dock
		val dock = layout.dockRect
		if (!dock.isEmpty) {
			val dockSlideY = (1f - alphaMul) * 6f
			r.pushPose()
			if (abs(dockSlideY) > 0.05f) r.translate(0f, dockSlideY)
			UiTokens.drawFrostedPanel(
				r = r, x = dock.x, y = dock.y, w = dock.width, h = dock.height,
				radius = t.controlRadius + PauseScreenLayout.DOCK_PAD,
				theme = t, alphaMul = alphaMul * 0.94f, density = 0.88f,
				elevation = UiTokens.ELEVATION_FLOATING, shadowAlphaMul = 0.65f, borderAlphaMul = 0.78f,
				snapPixels = abs(dockSlideY) <= 0.05f,
			)
			if (layout.dockSeparatorX > 0f) {
				r.drawHairline(layout.dockSeparatorX, dock.y + 6f, 1f, dock.height - 12f, ColorUtil.multiplyAlpha(t.separator, alphaMul * 0.72f))
			}
			for (btn in dockButtons) {
				btn.alphaMultiplier = alphaMul
				btn.render(ctx)
			}
			r.popPose()
		}

		if (rendersNowPlayingToast()) NowPlayingToast.extractToast(gui, minecraft.font)
	}

	override fun onContentMouseClicked(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		for (ctrl in allInteractiveControls()) {
			if (ctrl.mouseClicked(ctx, mouseX, mouseY, button)) return true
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
