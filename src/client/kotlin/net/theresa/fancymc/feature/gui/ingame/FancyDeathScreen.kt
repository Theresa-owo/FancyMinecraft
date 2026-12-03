package net.theresa.fancymc.feature.gui.ingame

import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.TitleScreen
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.client.player.LocalPlayer
import net.minecraft.network.chat.CommonComponents
import net.minecraft.network.chat.Component
import net.theresa.fancymc.components.FancyButton
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.dsl.TextNode
import net.theresa.fancymc.dsl.UiBuilder
import net.theresa.fancymc.feature.gui.shared.FancyDialogScreen
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.render.ColorUtil
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.render.UiIcon
import net.theresa.fancymc.theme.ThemeManager

/**
 * 居中克制毛玻璃死亡界面。
 *
 * - 取消全屏厚重刺眼红幕，仅在屏幕顶部叠加极轻暖红柔光微染，让世界场景保持可辨识；
 * - 完整保留 MC 26.3 原版 20 tick（1 秒）防误触延迟、`shouldCloseOnEsc() = false` 与极限/普通模式分支；
 * - 退出至标题屏幕支持二次确认与草稿举报安全托管。
 */
class FancyDeathScreen(
	private val causeOfDeath: Component?,
	private val hardcore: Boolean,
	private val deathScore: Component,
	private val player: LocalPlayer,
) : FancyDialogScreen(
	title = Component.translatable(if (hardcore) "deathScreen.title.hardcore" else "deathScreen.title"),
	parentScreen = null,
) {
	override val dialogMaxWidth: Float = 356f
	override val dialogIcon: UiIcon = UiIcon.ALERT
	override val dialogIconTint: Int
		get() = ThemeManager.current.danger

	private var stateInitialized: Boolean = false
	private var delayTicker: Int = 0
	private var respawnClicked: Boolean = false
	private var respawnButton: FancyButton? = null
	private var titleButton: FancyButton? = null
	private var delayHintNode: TextNode? = null

	override fun shouldCloseOnEsc(): Boolean = false
	override fun isPauseScreen(): Boolean = false
	override fun isAllowedInPortal(): Boolean = true
	override fun useExitAnimation(): Boolean = false

	override fun onInitContent() {
		if (!stateInitialized) {
			delayTicker = 0
			respawnClicked = false
			stateInitialized = true
		}
		super.onInitContent()
		setActionsEnabled(delayTicker >= UNLOCK_DELAY_TICKS)
	}

	override fun dialogMessage(): String? {
		val causeText = causeOfDeath?.string?.trim()
		if (!causeText.isNullOrEmpty()) return causeText
		return if (hardcore) {
			I18n.tr("fancyminecraft.gui.ingame.death.hardcore_fallback")
		} else {
			null
		}
	}

	override fun buildDialogBody(root: UiBuilder) {
		val t = ThemeManager.current
		root.section {
			navRow(
				title = I18n.tr("fancyminecraft.gui.ingame.death.score_label"),
				value = deathScore.string,
				icon = UiIcon.SPARKLE,
			)
			if (hardcore) {
				text(
					text = I18n.tr("fancyminecraft.gui.ingame.death.hardcore_note"),
					style = TextStyle.CAPTION,
					muted = false,
					color = t.warning,
				)
			}
		}

		delayHintNode = root.text(
			text = I18n.tr("fancyminecraft.gui.ingame.death.unlocking"),
			style = TextStyle.CAPTION,
			muted = true,
		)
	}

	override fun buildDialogActions(actions: MutableList<FancyButton>) {
		val titleBtn = FancyButton(
			text = Component.translatable("deathScreen.titleScreen").string,
			variant = FancyButton.Variant.DESTRUCTIVE,
		) {
			onExitToTitleClicked()
		}.apply {
			enabled = delayTicker >= UNLOCK_DELAY_TICKS
		}
		titleButton = titleBtn
		actions += titleBtn

		val primaryLabel = Component.translatable(
			if (hardcore) "deathScreen.spectate" else "deathScreen.respawn",
		).string
		val respawnBtn = FancyButton(
			text = primaryLabel,
			variant = FancyButton.Variant.FILLED,
			leadingIcon = UiIcon.PLAY,
		) {
			onRespawnClicked()
		}.apply {
			enabled = delayTicker >= UNLOCK_DELAY_TICKS && !respawnClicked
		}
		respawnButton = respawnBtn
		actions += respawnBtn
	}

	private fun setActionsEnabled(active: Boolean) {
		respawnButton?.enabled = active && !respawnClicked
		titleButton?.enabled = active
		delayHintNode?.text = if (active) "" else I18n.tr("fancyminecraft.gui.ingame.death.unlocking")
	}

	override fun tick() {
		super.tick()
		if (delayTicker < UNLOCK_DELAY_TICKS) {
			delayTicker++
			if (delayTicker >= UNLOCK_DELAY_TICKS) {
				setActionsEnabled(true)
			}
		}
	}

	private fun onRespawnClicked() {
		if (delayTicker < UNLOCK_DELAY_TICKS || respawnClicked) return
		respawnClicked = true
		respawnButton?.enabled = false
		player.respawn()
	}

	private fun onExitToTitleClicked() {
		if (delayTicker < UNLOCK_DELAY_TICKS) return
		minecraft.reportingContext.draftReportHandled(
			minecraft,
			this,
			{ confirmExitToTitleScreen() },
			true,
		)
	}

	private fun confirmExitToTitleScreen() {
		// 对齐原版 DeathScreen：极限模式直接返回标题屏幕；非极限模式通过标准 ConfirmScreen 主动切屏，
		// 彻底避免从 draftReportHandled 丢弃草稿回调触发时弹窗写入后台 overlays 引发的软死锁
		if (hardcore) {
			exitToTitleScreen()
			return
		}
		val confirmScreen = net.minecraft.client.gui.screens.ConfirmScreen(
			{ confirmed ->
				if (confirmed) {
					exitToTitleScreen()
				} else {
					minecraft.gui.setScreen(this)
				}
			},
			Component.translatable("deathScreen.quit.confirm"),
			Component.literal(I18n.tr("fancyminecraft.gui.ingame.death.confirm_quit_normal")),
			Component.translatable("deathScreen.titleScreen"),
			CommonComponents.GUI_CANCEL,
		)
		minecraft.gui.setScreen(confirmScreen)
	}

	private fun exitToTitleScreen() {
		minecraft.level?.disconnect(ClientLevel.DEFAULT_QUIT_MESSAGE)
		minecraft.disconnectWithSavingScreen()
		minecraft.gui.setScreen(TitleScreen())
	}

	override fun onRenderContent(
		gui: GuiGraphicsExtractor,
		ctx: UiContext,
		openProgress: Float,
		alphaMul: Float,
		modalDepth: Float,
		partialTick: Float,
	) {
		// 仅在屏幕顶部叠加极轻暖红顶光微染，彻底摒弃全屏刺眼血红底幕
		val r = ctx.renderer
		val glowH = (height * 0.42f).coerceAtLeast(80f)
		val topGlow = ColorUtil.withAlpha(0xFF991B1B.toInt(), (36f * alphaMul).toInt().coerceIn(0, 44))
		val zeroGlow = 0x00991B1B
		r.drawGradientRect(0f, 0f, width.toFloat(), glowH, topGlow, topGlow, zeroGlow, zeroGlow)

		super.onRenderContent(gui, ctx, openProgress, alphaMul, modalDepth, partialTick)
	}

	companion object {
		private const val UNLOCK_DELAY_TICKS = 20
	}
}
