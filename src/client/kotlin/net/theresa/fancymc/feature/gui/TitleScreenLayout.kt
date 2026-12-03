package net.theresa.fancymc.feature.gui

import net.theresa.fancymc.animation.AnimatedFloat
import net.theresa.fancymc.core.Rect
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiInput
import net.theresa.fancymc.core.UiNode
import net.theresa.fancymc.render.ColorUtil
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.render.UiIcon
import net.theresa.fancymc.theme.UiTokens

/**
 * 开放式全景标题屏幕纯数学响应式几何快照（脱离 GPU 依赖，可由单元测试全分辨率验证零重叠）。
 *
 * 设计结构（彻底跳出 MC 原版居中大盒子框架）：
 * - 左侧开放式排版舞台：左对齐品牌 Logo + 无框竖排导航（主玩法项 + 短分割线 + 选项 / FancyMinecraft）；
 * - 右侧 65%~75% 空间完整敞开 3D 世界全景（仅左缘做极柔渐变羽化，无矩形大色块）；
 * - 底部居中轻盈悬浮玻璃 Dock（高 `28px`，收纳 5 枚 `20×20` 纯单色图标工具按钮）。
 */
data class TitleScreenLayout(
	val scrimWidth: Float,
	val navLeftX: Float,
	val logoLeftX: Float,
	val logoTopY: Float,
	val logoScale: Float,
	val minimalTitleX: Float,
	val minimalTitleY: Float,
	val primaryRects: List<Rect>,
	val dividerY: Float,
	val dividerWidth: Float,
	val optionsRect: Rect,
	val managerRect: Rect,
	val dockRect: Rect,
	val languageRect: Rect,
	val accessibilityRect: Rect,
	val themeRect: Rect,
	val dockManagerRect: Rect,
	val dockSeparatorX: Float,
	val quitRect: Rect,
) {
	companion object {
		const val DOCK_HEIGHT: Float = 28f
		const val DOCK_PAD: Float = 4f
		const val DOCK_BTN_SIZE: Float = UiTokens.CONTROL_H // 20×20 严格物理等边正方形

		val EMPTY = TitleScreenLayout(
			scrimWidth = 0f,
			navLeftX = 32f,
			logoLeftX = 32f,
			logoTopY = 32f,
			logoScale = 0.72f,
			minimalTitleX = 32f,
			minimalTitleY = 36f,
			primaryRects = emptyList(),
			dividerY = 0f,
			dividerWidth = 44f,
			optionsRect = Rect.EMPTY,
			managerRect = Rect.EMPTY,
			dockRect = Rect.EMPTY,
			languageRect = Rect.EMPTY,
			accessibilityRect = Rect.EMPTY,
			themeRect = Rect.EMPTY,
			dockManagerRect = Rect.EMPTY,
			dockSeparatorX = 0f,
			quitRect = Rect.EMPTY,
		)

		fun compute(
			screenWidth: Int,
			screenHeight: Int,
			showVanillaLogo: Boolean,
			showRealms: Boolean,
		): TitleScreenLayout {
			val sw = screenWidth.coerceAtLeast(320).toFloat()
			val sh = screenHeight.coerceAtLeast(240).toFloat()
			val compactH = sh < 300f
			val compactW = sw < 560f

			// 1. 左侧柔和四段暗角羽化宽度（覆盖左侧导航区确保纯白雪块/亮空下高可读性，右侧 50%+ 全景完全原色敞开）
			val scrimWidth = (sw * 0.50f).coerceIn(220f, 390f)

			// 2. 左侧开放式排版基准轴与列宽
			val navLeftX = (sw * 0.068f).coerceIn(22f, 52f)
			val navWidth = (sw * 0.28f).coerceIn(148f, 198f)
			val primaryCount = if (showRealms) 3 else 2

			val firstRowH = if (compactH) 25f else 29f
			val otherRowH = if (compactH) 22f else 25f
			val rowGap = if (compactH) 2.5f else 4f
			val secRowH = if (compactH) 21f else 24f
			val divGap = if (compactH) 6f else 8f

			val logoScale = when {
				compactH || compactW -> 0.58f
				sw < 720f -> 0.66f
				else -> 0.72f
			}
			val logoBlockH = if (showVanillaLogo) {
				52f * logoScale
			} else {
				if (compactH) 28f else 34f
			}
			val logoNavGap = if (compactH) 12f else 20f

			val primaryBlockH = firstRowH + (primaryCount - 1) * (otherRowH + rowGap)
			val secondaryBlockH = secRowH * 2f + rowGap
			val totalNavGroupH = logoBlockH + logoNavGap + primaryBlockH + divGap * 2f + 1f + secondaryBlockH

			// 底部保留给悬浮玻璃 Dock 与水印的安全区
			val dockMarginBottom = if (compactH) 10f else 14f
			val dockY = (sh - dockMarginBottom - DOCK_HEIGHT).coerceAtLeast(8f)
			val availableTopH = (dockY - 12f).coerceAtLeast(totalNavGroupH + 8f)

			val groupTop = ((availableTopH - totalNavGroupH) * 0.44f)
				.coerceIn(if (compactH) 12f else 22f, (availableTopH - totalNavGroupH).coerceAtLeast(10f))

			val logoLeftX = navLeftX + 6f
			val logoTopY = groupTop
			val minimalTitleX = navLeftX + 10f
			val minimalTitleY = groupTop + 2f

			val primaryRects = ArrayList<Rect>(primaryCount)
			var y = groupTop + logoBlockH + logoNavGap
			for (i in 0 until primaryCount) {
				val rh = if (i == 0) firstRowH else otherRowH
				primaryRects += UiTokens.snapRectToPixels(navLeftX, y, navWidth, rh)
				y += rh + rowGap
			}
			y -= rowGap

			val dividerY = y + divGap
			val dividerWidth = 42f
			val optY = dividerY + 1f + divGap
			val optionsRect = UiTokens.snapRectToPixels(navLeftX, optY, navWidth, secRowH)
			val managerRect = UiTokens.snapRectToPixels(navLeftX, optY + secRowH + rowGap, navWidth, secRowH)

			// 3. 底部居中轻盈悬浮玻璃 Dock（5 枚 20×20 纯单色图标钮 + 退出前竖线分隔）
			val btnSize = DOCK_BTN_SIZE
			val btnGap = 4f
			val sepPad = 5f
			val sepTotal = sepPad * 2f + 1f
			val dockW = DOCK_PAD * 2f + btnSize * 5f + btnGap * 3f + sepTotal
			val dockRect = UiTokens.snapRectToPixels((sw - dockW) * 0.5f, dockY, dockW, DOCK_HEIGHT)
			val btnY = dockRect.y + (dockRect.height - btnSize) * 0.5f

			var bx = dockRect.x + DOCK_PAD
			val languageRect = UiTokens.snapRectToPixels(bx, btnY, btnSize, btnSize)
			bx += btnSize + btnGap
			val accessibilityRect = UiTokens.snapRectToPixels(bx, btnY, btnSize, btnSize)
			bx += btnSize + btnGap
			val themeRect = UiTokens.snapRectToPixels(bx, btnY, btnSize, btnSize)
			bx += btnSize + btnGap
			val dockManagerRect = UiTokens.snapRectToPixels(bx, btnY, btnSize, btnSize)
			bx += btnSize + sepPad
			val dockSeparatorX = bx
			bx += 1f + sepPad
			val quitRect = UiTokens.snapRectToPixels(bx, btnY, btnSize, btnSize)

			return TitleScreenLayout(
				scrimWidth = scrimWidth,
				navLeftX = navLeftX,
				logoLeftX = logoLeftX,
				logoTopY = logoTopY,
				logoScale = logoScale,
				minimalTitleX = minimalTitleX,
				minimalTitleY = minimalTitleY,
				primaryRects = primaryRects,
				dividerY = dividerY,
				dividerWidth = dividerWidth,
				optionsRect = optionsRect,
				managerRect = managerRect,
				dockRect = dockRect,
				languageRect = languageRect,
				accessibilityRect = accessibilityRect,
				themeRect = themeRect,
				dockManagerRect = dockManagerRect,
				dockSeparatorX = dockSeparatorX,
				quitRect = quitRect,
			)
		}
	}
}

/**
 * 开放式主界面左侧无框排版导航项。
 *
 * - 常态彻底零矩形大色块，只呈现纯净单色图标 + 高清矢量文字 + 轻盈阅读阴影；
 * - 悬停时严格锁定原 [TextStyle] 绝不切换字重（彻底零抖动），通过轻盈透明微光底、
 *   左沿 2.2px 强调色伸展光条与 +3.5px 阻尼水平滑移表达现代桌面响应手感。
 */
internal class TitleNavLink(
	var text: String,
	val icon: UiIcon,
	val isPrimary: Boolean = false,
	val accentIcon: Boolean = false,
	var onClick: (() -> Unit)? = null,
) : UiNode() {
	private val linkHoverAnim = AnimatedFloat(0f, UiTokens.HOVER_SPEED)
	private val linkPressAnim = AnimatedFloat(0f, UiTokens.PRESS_SPEED)
	private var linkPressed = false
	var alphaMultiplier: Float = 1f

	override fun measureHeight(availableWidth: Float): Float = bounds.height.takeIf { it > 0f } ?: 25f

	override fun onRender(ctx: UiContext) {
		val r = ctx.renderer
		val t = ctx.theme
		val hovered = isInteractiveAt(ctx, ctx.mouseX, ctx.mouseY)
		linkHoverAnim.setTarget(if (hovered) 1f else 0f)
		linkPressAnim.setTarget(if (linkPressed && hovered) 1f else 0f)
		val hp = linkHoverAnim.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)
		val pp = linkPressAnim.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)
		val dim = (if (enabled) 1f else 0.42f) * alphaMultiplier.coerceIn(0f, 1f)

		val box = UiTokens.snapRectToPixels(bounds.x, bounds.y, bounds.width, bounds.height)
		val softAccent = ColorUtil.mix(t.accent, 0xFFFFFFFF.toInt(), 0.24f)

		// 1. 仅悬停时平滑淡现极轻盈透明微光背衬（零大色块、零硬边框）
		if (hp > 0.02f) {
			val fillAlpha = ((28f * hp) + (14f * pp)).toInt().coerceIn(0, 52)
			r.drawSquircleRect(
				box.x,
				box.y,
				box.width,
				box.height,
				t.controlRadius,
				ColorUtil.withAlpha(0xFFFFFFFF.toInt(), (fillAlpha * dim).toInt()),
			)
		}

		// 2. 左沿 2.2px 强调色光条（主入口常态保留微弱柔光锚点，悬停向两端舒展）
		val barProgress = if (isPrimary) (0.34f + 0.66f * hp) else hp
		if (barProgress > 0.03f) {
			val maxBarH = (box.height * 0.56f).coerceIn(11f, 16f)
			val barH = maxBarH * barProgress
			val barY = box.centerY - barH * 0.5f
			val barAlpha = if (isPrimary) (0.58f + 0.42f * hp) else hp
			r.drawRoundedRect(
				box.x + 2.5f,
				barY,
				2.2f,
				barH,
				1.1f,
				ColorUtil.multiplyAlpha(softAccent, dim * barAlpha),
			)
		}

		// 3. 整体轻微阻尼水平右移（+3.5px，按压微回收 1px）— 丝滑且文字字重恒定零抖动
		val shiftX = hp * 3.5f - pp * 1.0f
		val iconCx = box.x + 15.5f + shiftX
		val iconSize = if (isPrimary) 11.2f else 10.0f

		val style = if (isPrimary) TextStyle.TITLE else TextStyle.BODY_MEDIUM
		val lineH = r.styledLineHeight(style)
		val textX = box.x + 28.5f + shiftX
		val textY = box.y + (box.height - lineH) * 0.5f
		val maxTextW = (box.right - textX - 8f).coerceAtLeast(32f)
		val shown = ctx.ellipsize(text, maxTextW * (TextStyle.BODY.ptScale / style.ptScale))

		val iconCol = when {
			!enabled -> ColorUtil.withAlpha(0xFFCBD5E1.toInt(), 180)
			isPrimary || accentIcon -> ColorUtil.mix(softAccent, 0xFFFFFFFF.toInt(), hp * 0.28f)
			else -> ColorUtil.mix(0xFFE2E8F0.toInt(), 0xFFFFFFFF.toInt(), 0.45f + 0.55f * hp)
		}
		// 图标锐利暗底影 + 清晰前景（依靠整体平滑四段暗角与双层文字阴影保证可读性，避免单行局部灰晕烟圈）
		r.drawIcon(icon, iconCx + 0.4f, box.centerY + 0.9f, iconSize, ColorUtil.withAlpha(0xFF020617.toInt(), (155f * dim).toInt()))
		r.drawIcon(icon, iconCx, box.centerY, iconSize, ColorUtil.multiplyAlpha(iconCol, dim))

		// 双层阅读暗影（深接触影 + 柔偏移影）：纯白雪山与复杂方块纹理下白字依然清澈锐利
		r.drawStyledText(
			shown,
			textX,
			textY + 1.35f,
			style,
			ColorUtil.withAlpha(0xFF020617.toInt(), (125f * dim).toInt()),
		)
		r.drawStyledText(
			shown,
			textX + 0.45f,
			textY + 0.80f,
			style,
			ColorUtil.withAlpha(0xFF020617.toInt(), (180f * dim).toInt()),
		)
		val textCol = when {
			!enabled -> 0xFFCBD5E1.toInt()
			isPrimary -> 0xFFFFFFFF.toInt()
			else -> ColorUtil.mix(0xFFF1F5F9.toInt(), 0xFFFFFFFF.toInt(), hp)
		}
		r.drawStyledText(
			shown,
			textX,
			textY,
			style,
			ColorUtil.multiplyAlpha(textCol, dim),
		)
	}

	override fun mouseClicked(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		if (!UiInput.isLeftButton(button) || !isInteractiveAt(ctx, mouseX, mouseY)) return false
		linkPressed = true
		return true
	}

	override fun mouseReleased(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		if (!UiInput.isLeftButton(button) || !linkPressed) return false
		linkPressed = false
		if (isInteractiveAt(ctx, mouseX, mouseY)) {
			onClick?.invoke()
		}
		return true
	}
}

/**
 * 底部悬浮玻璃 Dock 专属无框单色图标按钮。
 *
 * 常态零多余内嵌方框（杜绝玻璃壳内再套 5 个小方块的「框中框」感），
 * 悬停时柔和淡现同心中性微光底，退出按钮悬停柔和呈现危险警示色。
 */
internal class TitleDockIconButton(
	val icon: UiIcon,
	val hoverDanger: Boolean = false,
	val accentTint: Boolean = false,
	var onClick: (() -> Unit)? = null,
) : UiNode() {
	private val dockHoverAnim = AnimatedFloat(0f, UiTokens.HOVER_SPEED)
	private val dockPressAnim = AnimatedFloat(0f, UiTokens.PRESS_SPEED)
	private var dockPressed = false
	var alphaMultiplier: Float = 1f

	override fun measureHeight(availableWidth: Float): Float = TitleScreenLayout.DOCK_BTN_SIZE

	override fun onRender(ctx: UiContext) {
		val r = ctx.renderer
		val t = ctx.theme
		val hovered = isInteractiveAt(ctx, ctx.mouseX, ctx.mouseY)
		dockHoverAnim.setTarget(if (hovered) 1f else 0f)
		dockPressAnim.setTarget(if (dockPressed && hovered) 1f else 0f)
		val hp = dockHoverAnim.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)
		val pp = dockPressAnim.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)
		val dim = (if (enabled) 1f else UiTokens.DISABLED_ALPHA) * alphaMultiplier.coerceIn(0f, 1f)

		val box = UiTokens.snapRectToPixels(bounds.x, bounds.y, bounds.width, bounds.height)
		if (hp > 0.02f || pp > 0.02f) {
			val fillCol = when {
				hoverDanger -> ColorUtil.withAlpha(t.danger, ((if (t.lightTheme) 26 else 42) * hp + 20 * pp).toInt())
				t.lightTheme -> ColorUtil.withAlpha(0xFF0F172A.toInt(), (16 * hp + 12 * pp).toInt())
				else -> ColorUtil.withAlpha(0xFFFFFFFF.toInt(), (24 * hp + 16 * pp).toInt())
			}
			r.drawSquircleRect(box.x, box.y, box.width, box.height, t.controlRadius, ColorUtil.multiplyAlpha(fillCol, dim))
		}

		val softAccent = if (t.lightTheme) t.accent else ColorUtil.mix(t.accent, 0xFFFFFFFF.toInt(), 0.22f)
		val iconCol = when {
			hoverDanger -> ColorUtil.mix(t.textSecondary, t.danger, hp)
			accentTint -> ColorUtil.mix(softAccent, t.textPrimary, hp * 0.20f)
			else -> ColorUtil.mix(t.textSecondary, t.textPrimary, 0.40f + 0.60f * hp)
		}
		val iconScale = 1f - pp * 0.06f
		r.drawIcon(icon, box.centerX, box.centerY, 10.6f * iconScale, ColorUtil.multiplyAlpha(iconCol, dim))
	}

	override fun mouseClicked(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		if (!UiInput.isLeftButton(button) || !isInteractiveAt(ctx, mouseX, mouseY)) return false
		dockPressed = true
		return true
	}

	override fun mouseReleased(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		if (!UiInput.isLeftButton(button) || !dockPressed) return false
		dockPressed = false
		if (isInteractiveAt(ctx, mouseX, mouseY)) {
			onClick?.invoke()
		}
		return true
	}
}
