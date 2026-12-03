package net.theresa.fancymc.feature.gui.multiplayer

import net.minecraft.client.multiplayer.ServerData
import net.minecraft.client.server.LanServer
import net.minecraft.network.chat.Component
import net.theresa.fancymc.core.Rect
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiNode
import net.theresa.fancymc.feature.gui.shared.FancySelectableRow
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.render.ColorUtil
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.render.UiIcon
import net.theresa.fancymc.theme.UiTheme
import net.theresa.fancymc.theme.UiTokens

/**
 * 多人服务器与局域网列表行构造与状态微件绘制工具。
 *
 * 将 [FancySelectableRow] 的文案映射、3 格色阶延迟徽章与分组标题条抽离于此，
 * 保持 [FancyMultiplayerScreen] 简洁高内聚且遵循零大色块视觉规范。
 */
internal object ServerRowRenderer {
	const val SERVER_ROW_HEIGHT = 52f
	const val LAN_ROW_HEIGHT = 46f
	const val TRAILING_AREA_WIDTH = 98f

	/** 将原版 [ServerData.State] 映射为纯领域 [ServerConnectionState]。 */
	fun toConnectionState(state: ServerData.State?): ServerConnectionState = when (state) {
		ServerData.State.INITIAL, null -> ServerConnectionState.INITIAL
		ServerData.State.PINGING -> ServerConnectionState.PINGING
		ServerData.State.SUCCESSFUL -> ServerConnectionState.SUCCESSFUL
		ServerData.State.INCOMPATIBLE -> ServerConnectionState.INCOMPATIBLE
		ServerData.State.UNREACHABLE -> ServerConnectionState.UNREACHABLE
	}

	/** 构造已保存服务器的展示标题。 */
	fun resolveServerTitle(server: ServerData): String =
		server.name.ifBlank { Component.translatable("selectServer.defaultName").string }

	/** 构造已保存服务器的单行 MOTD / 状态副标题。 */
	fun resolveServerSubtitle(server: ServerData): String {
		val motd = ServerListHelper.sanitizeSingleLineMotd(server.motd.string)
		if (motd.isNotEmpty()) return motd
		return when (toConnectionState(server.state())) {
			ServerConnectionState.INITIAL,
			ServerConnectionState.PINGING,
			-> Component.translatable("multiplayer.status.pinging").string

			ServerConnectionState.INCOMPATIBLE ->
				ServerListHelper.sanitizeSingleLineMotd(server.version.string)
					.ifEmpty { Component.translatable("multiplayer.status.incompatible").string }

			ServerConnectionState.UNREACHABLE ->
				Component.translatable("multiplayer.status.no_connection").string

			ServerConnectionState.SUCCESSFUL ->
				Component.translatable("multiplayer.status.online").string
		}
	}

	/** 构造已保存服务器的地址元信息（遵循原版隐藏地址隐私开关）。 */
	fun resolveServerAddress(ip: String, hideAddress: Boolean): String =
		if (hideAddress) Component.translatable("selectServer.hiddenAddress").string else ip

	/** 将已保存服务器数据同步刷新到现有列表行（零整屏重建、不丢搜索框焦点）。 */
	fun syncSavedServerRow(row: FancySelectableRow, server: ServerData, hideAddress: Boolean) {
		row.title = resolveServerTitle(server)
		row.subtitle = resolveServerSubtitle(server)
		row.metaText = resolveServerAddress(server.ip, hideAddress)
	}

	/** 创建单条已保存服务器的可选列表行。 */
	fun createSavedServerRow(
		server: ServerData,
		selected: Boolean,
		hideAddress: Boolean,
		onSelect: () -> Unit,
		onDoubleClick: () -> Unit,
		onRightClick: (UiContext, Double, Double) -> Unit,
	): FancySelectableRow = FancySelectableRow(
		title = resolveServerTitle(server),
		subtitle = resolveServerSubtitle(server),
		metaText = resolveServerAddress(server.ip, hideAddress),
		selected = selected,
		leadingIcon = UiIcon.GLOBE,
		rowHeight = SERVER_ROW_HEIGHT,
		customTrailingDrawer = { ctx, rect -> drawServerStatusTrailing(ctx, rect, server) },
		trailingReservedWidth = TRAILING_AREA_WIDTH,
		onSelect = onSelect,
		onDoubleClick = onDoubleClick,
		onRightClick = onRightClick,
	)

	/** 创建单条局域网世界的可选列表行。 */
	fun createLanServerRow(
		lan: LanServer,
		selected: Boolean,
		hideAddress: Boolean,
		theme: UiTheme,
		onSelect: () -> Unit,
		onDoubleClick: () -> Unit,
		onRightClick: (UiContext, Double, Double) -> Unit,
	): FancySelectableRow = FancySelectableRow(
		title = lan.motd.ifBlank { Component.translatable("lanServer.title").string },
		subtitle = Component.translatable("lanServer.title").string,
		metaText = resolveServerAddress(lan.address, hideAddress),
		badgeText = I18n.tr("fancyminecraft.gui.multiplayer.lan_badge"),
		badgeColor = theme.success,
		selected = selected,
		leadingIcon = UiIcon.SIGNAL,
		rowHeight = LAN_ROW_HEIGHT,
		onSelect = onSelect,
		onDoubleClick = onDoubleClick,
		onRightClick = onRightClick,
	)

	/**
	 * 在列表行右侧绘制：
	 * 1. 上排：通透微染色延迟胶囊（内置 3 格色阶信号柱 + 延迟毫秒/状态文本）；
	 * 2. 下排：在线人数（`server.status`）或不兼容版本信息。
	 */
	private fun drawServerStatusTrailing(ctx: UiContext, rect: Rect, server: ServerData) {
		val r = ctx.renderer
		val t = ctx.theme
		val state = toConnectionState(server.state())
		val tier = ServerListHelper.classifyPingTier(state, server.ping)
		val tierColor = colorForTier(tier, t)

		val latencyText = ServerListHelper.formatLatencyLabel(
			state = state,
			pingMillis = server.ping,
			pingingText = I18n.tr("fancyminecraft.gui.multiplayer.status_pinging_short"),
			incompatibleText = I18n.tr("fancyminecraft.gui.multiplayer.status_incompatible_short"),
			offlineText = I18n.tr("fancyminecraft.gui.multiplayer.status_offline"),
		)

		val capH = r.styledLineHeight(TextStyle.CAPTION)
		val barsBlockW = 11f
		val gapBetweenBarsAndText = 4.5f
		val padX = 5.5f
		val textW = r.styledTextWidth(latencyText, TextStyle.CAPTION)
		val badgeW = (padX * 2f + barsBlockW + gapBetweenBarsAndText + textW).coerceIn(42f, rect.width)
		val badgeH = 15.5f

		val statusLine = resolvePlayerOrVersionLine(server, state)
		val hasStatusLine = statusLine.isNotEmpty()
		val totalH = if (hasStatusLine) badgeH + 3.5f + capH else badgeH
		val topY = rect.y + (rect.height - totalH) * 0.5f

		// 1. 延迟胶囊底板（轻透色阶染色，绝不使用高饱和大色块）
		val bx = rect.right - badgeW
		val by = topY
		r.drawSquircleRect(
			bx,
			by,
			badgeW,
			badgeH,
			4.5f,
			ColorUtil.withAlpha(tierColor, if (t.lightTheme) 22 else 36),
		)
		r.drawSquircleBorder(
			bx,
			by,
			badgeW,
			badgeH,
			4.5f,
			UiTokens.BORDER_HAIRLINE,
			ColorUtil.withAlpha(tierColor, if (t.lightTheme) 58 else 78),
		)

		// 2. 3 格信号强度柱（左低右高递增）
		drawThreeBarSignal(
			ctx = ctx,
			x = bx + padX,
			bottomY = by + badgeH - 3.2f,
			tier = tier,
			activeColor = tierColor,
		)

		// 3. 延迟毫秒数或短状态标签
		val labelX = bx + padX + barsBlockW + gapBetweenBarsAndText
		val labelMaxW = (bx + badgeW - padX - labelX).coerceAtLeast(10f)
		val labelColor = if (tier == PingTier.OFFLINE) t.textMuted else tierColor
		r.drawStyledText(
			ctx.ellipsize(latencyText, labelMaxW),
			labelX,
			by + (badgeH - capH) * 0.5f,
			TextStyle.CAPTION,
			labelColor,
		)

		// 4. 在线人数 / 版本信息（位于延迟徽章正下方右对齐）
		if (hasStatusLine) {
			val clipped = ctx.ellipsize(statusLine, rect.width)
			val sw = r.styledTextWidth(clipped, TextStyle.CAPTION)
			val statusCol = if (state == ServerConnectionState.INCOMPATIBLE) t.warning else t.textSecondary
			r.drawStyledText(clipped, rect.right - sw, by + badgeH + 3.5f, TextStyle.CAPTION, statusCol)
		}
	}

	private fun drawThreeBarSignal(
		ctx: UiContext,
		x: Float,
		bottomY: Float,
		tier: PingTier,
		activeColor: Int,
	) {
		val r = ctx.renderer
		val t = ctx.theme
		val barW = 2.2f
		val barGap = 1.7f
		val heights = floatArrayOf(4.2f, 6.6f, 9.0f)
		val inactiveColor = ColorUtil.withAlpha(t.textMuted, if (t.lightTheme) 62 else 74)
		val scanStep = if (tier == PingTier.PINGING) ((System.currentTimeMillis() / 240L) % 3L).toInt() else -1

		for (i in 0 until 3) {
			val h = heights[i]
			val bx = x + i * (barW + barGap)
			val by = bottomY - h
			val col = when (tier) {
				PingTier.GOOD, PingTier.FAIR, PingTier.POOR ->
					if (i < tier.activeBars) activeColor else inactiveColor

				PingTier.PINGING ->
					if (i == scanStep) activeColor else ColorUtil.withAlpha(activeColor, 72)

				PingTier.INCOMPATIBLE -> ColorUtil.withAlpha(activeColor, 160)
				PingTier.OFFLINE -> inactiveColor
			}
			r.drawRoundedRect(bx, by, barW, h, 1f, col)
		}
	}

	private fun resolvePlayerOrVersionLine(server: ServerData, state: ServerConnectionState): String {
		if (state == ServerConnectionState.INCOMPATIBLE) {
			return ServerListHelper.sanitizeSingleLineMotd(server.version.string)
		}
		return ServerListHelper.sanitizeSingleLineMotd(server.status.string)
	}

	private fun colorForTier(tier: PingTier, theme: UiTheme): Int = when (tier) {
		PingTier.GOOD -> theme.success
		PingTier.FAIR -> theme.warning
		PingTier.POOR -> theme.danger
		PingTier.PINGING -> theme.accent
		PingTier.INCOMPATIBLE -> theme.warning
		PingTier.OFFLINE -> theme.textMuted
	}
}

/**
 * 服务器列表轻量分组标头节点（用于区分「已保存服务器」与「局域网世界」）。
 */
internal class ServerSectionHeaderNode(
	var title: String,
	var trailingText: String? = null,
	var showPulseDot: Boolean = false,
) : UiNode() {
	init {
		preferredHeight = 16f
	}

	override fun measureHeight(availableWidth: Float): Float = 16f

	override fun onRender(ctx: UiContext) {
		val r = ctx.renderer
		val t = ctx.theme
		val titleH = r.styledLineHeight(TextStyle.SECTION_TITLE)
		val titleY = bounds.y + (bounds.height - titleH) * 0.5f

		var rightLimit = bounds.right
		val trailing = trailingText
		if (!trailing.isNullOrEmpty()) {
			val capH = r.styledLineHeight(TextStyle.CAPTION)
			val tw = r.styledTextWidth(trailing, TextStyle.CAPTION)
			val tx = (bounds.right - tw).coerceAtLeast(bounds.x + 64f)
			r.drawStyledText(ctx.ellipsize(trailing, bounds.right - tx), tx, bounds.y + (bounds.height - capH) * 0.5f, TextStyle.CAPTION, t.textMuted)
			rightLimit = tx - 8f
			if (showPulseDot) {
				val pulse = if (ctx.reducedMotion) 0.75f else {
					val phase = (System.currentTimeMillis() % 1600L) / 1600f
					0.45f + 0.55f * kotlin.math.sin(phase * Math.PI).toFloat()
				}
				r.drawCircle(tx - 7f, bounds.centerY, 2.3f, ColorUtil.multiplyAlpha(t.accent, pulse))
				rightLimit -= 10f
			}
		}

		val maxTitleW = (rightLimit - bounds.x).coerceAtLeast(36f)
		r.drawStyledText(ctx.ellipsize(title, maxTitleW), bounds.x, titleY, TextStyle.SECTION_TITLE, t.textPrimary)
	}
}
