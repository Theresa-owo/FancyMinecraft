package net.theresa.fancymc.theme

import net.theresa.fancymc.animation.AnimatedColor
import net.theresa.fancymc.render.ColorUtil
import kotlin.math.roundToInt

/**
 * 全局主题管理器：支持在 3 套预设间平滑 4 通道插值、强调色动态派生与窗体通透度调节。
 */
object ThemeManager {
	val presets: List<UiTheme> = listOf(
		UiTheme.LIGHT,
		UiTheme.DARK,
		UiTheme.MIDNIGHT,
	)

	var target: UiTheme = UiTheme.DARK
		private set
	var current: UiTheme = target
		private set

	var accentOverride: Int = 0
		private set
	var windowOpacity: Float = 0.72f
		private set

	private val backdrop = AnimatedColor(target.backdrop)
	private val windowBg = AnimatedColor(target.windowBg)
	private val sidebarBg = AnimatedColor(target.sidebarBg)
	private val topbarBg = AnimatedColor(target.topbarBg)
	private val cardBg = AnimatedColor(target.cardBg)
	private val cardHoverBg = AnimatedColor(target.cardHoverBg)
	private val popoverBg = AnimatedColor(target.popoverBg)
	private val controlBg = AnimatedColor(target.controlBg)
	private val controlHoverBg = AnimatedColor(target.controlHoverBg)
	private val controlSurface = AnimatedColor(target.controlSurface)
	private val controlSurfaceHover = AnimatedColor(target.controlSurfaceHover)
	private val tileBg = AnimatedColor(target.tileBg)
	private val canvasBg = AnimatedColor(target.canvasBg)
	private val accent = AnimatedColor(target.accent)
	private val accentHover = AnimatedColor(target.accentHover)
	private val accentSoft = AnimatedColor(target.accentSoft)
	private val focusRing = AnimatedColor(target.focusRing)
	private val switchOn = AnimatedColor(target.switchOn)
	private val segmentThumb = AnimatedColor(target.segmentThumb)
	private val textPrimary = AnimatedColor(target.textPrimary)
	private val textSecondary = AnimatedColor(target.textSecondary)
	private val textMuted = AnimatedColor(target.textMuted)
	private val separator = AnimatedColor(target.separator)
	private val border = AnimatedColor(target.border)
	private val borderStrong = AnimatedColor(target.borderStrong)
	private val shadow = AnimatedColor(target.shadow)
	private val success = AnimatedColor(target.success)
	private val warning = AnimatedColor(target.warning)
	private val danger = AnimatedColor(target.danger)

	fun setTheme(theme: UiTheme) {
		target = theme
		syncTargets()
	}

	fun setAccentOverride(argb: Int) {
		accentOverride = argb
		applyAccentTargets()
	}

	fun setWindowOpacity(opacity: Float) {
		windowOpacity = opacity.coerceIn(0.45f, 1.0f)
		applySurfaceOpacityTargets()
	}

	fun cycleNext(): UiTheme {
		val idx = presets.indexOfFirst { it.id == target.id }.coerceAtLeast(0)
		val next = presets[(idx + 1) % presets.size]
		setTheme(next)
		return next
	}

	fun update(deltaSeconds: Float, reducedMotion: Boolean = false) {
		current = target.copy(
			backdrop = backdrop.update(deltaSeconds, reducedMotion),
			windowBg = windowBg.update(deltaSeconds, reducedMotion),
			sidebarBg = sidebarBg.update(deltaSeconds, reducedMotion),
			topbarBg = topbarBg.update(deltaSeconds, reducedMotion),
			cardBg = cardBg.update(deltaSeconds, reducedMotion),
			cardHoverBg = cardHoverBg.update(deltaSeconds, reducedMotion),
			popoverBg = popoverBg.update(deltaSeconds, reducedMotion),
			controlBg = controlBg.update(deltaSeconds, reducedMotion),
			controlHoverBg = controlHoverBg.update(deltaSeconds, reducedMotion),
			controlSurface = controlSurface.update(deltaSeconds, reducedMotion),
			controlSurfaceHover = controlSurfaceHover.update(deltaSeconds, reducedMotion),
			tileBg = tileBg.update(deltaSeconds, reducedMotion),
			canvasBg = canvasBg.update(deltaSeconds, reducedMotion),
			accent = accent.update(deltaSeconds, reducedMotion),
			accentHover = accentHover.update(deltaSeconds, reducedMotion),
			accentSoft = accentSoft.update(deltaSeconds, reducedMotion),
			focusRing = focusRing.update(deltaSeconds, reducedMotion),
			switchOn = switchOn.update(deltaSeconds, reducedMotion),
			segmentThumb = segmentThumb.update(deltaSeconds, reducedMotion),
			textPrimary = textPrimary.update(deltaSeconds, reducedMotion),
			textSecondary = textSecondary.update(deltaSeconds, reducedMotion),
			textMuted = textMuted.update(deltaSeconds, reducedMotion),
			separator = separator.update(deltaSeconds, reducedMotion),
			border = border.update(deltaSeconds, reducedMotion),
			borderStrong = borderStrong.update(deltaSeconds, reducedMotion),
			shadow = shadow.update(deltaSeconds, reducedMotion),
			success = success.update(deltaSeconds, reducedMotion),
			warning = warning.update(deltaSeconds, reducedMotion),
			danger = danger.update(deltaSeconds, reducedMotion),
			useContinuousCorners = true,
		)
	}

	private fun syncTargets() {
		backdrop.setTarget(target.backdrop)
		applySurfaceOpacityTargets()
		cardBg.setTarget(target.cardBg)
		cardHoverBg.setTarget(target.cardHoverBg)
		popoverBg.setTarget(target.popoverBg)
		controlBg.setTarget(target.controlBg)
		controlHoverBg.setTarget(target.controlHoverBg)
		controlSurface.setTarget(target.controlSurface)
		controlSurfaceHover.setTarget(target.controlSurfaceHover)
		tileBg.setTarget(target.tileBg)
		canvasBg.setTarget(target.canvasBg)
		applyAccentTargets()
		switchOn.setTarget(target.switchOn)
		segmentThumb.setTarget(target.segmentThumb)
		textPrimary.setTarget(target.textPrimary)
		textSecondary.setTarget(target.textSecondary)
		textMuted.setTarget(target.textMuted)
		separator.setTarget(target.separator)
		border.setTarget(target.border)
		borderStrong.setTarget(target.borderStrong)
		shadow.setTarget(target.shadow)
		success.setTarget(target.success)
		warning.setTarget(target.warning)
		danger.setTarget(target.danger)
	}

	private fun applySurfaceOpacityTargets() {
		val winAlpha = (windowOpacity * 255f).roundToInt().coerceIn(96, 255)
		val sideAlpha = ((windowOpacity * 0.93f) * 255f).roundToInt().coerceIn(112, 248)
		val topAlpha = ((windowOpacity * 1.04f) * 255f).roundToInt().coerceIn(106, 255)
		windowBg.setTarget(ColorUtil.withAlpha(target.windowBg, winAlpha))
		sidebarBg.setTarget(ColorUtil.withAlpha(target.sidebarBg, sideAlpha))
		topbarBg.setTarget(ColorUtil.withAlpha(target.topbarBg, topAlpha))
	}

	private fun applyAccentTargets() {
		val base = if (accentOverride != 0) (accentOverride or 0xFF000000.toInt()) else target.accent
		val hover = if (target.lightTheme) {
			ColorUtil.lerp(base, 0xFF000000.toInt(), 0.14f)
		} else {
			ColorUtil.lerp(base, 0xFFFFFFFF.toInt(), 0.18f)
		}
		val soft = ColorUtil.withAlpha(base, if (target.lightTheme) 34 else 52)
		accent.setTarget(base)
		accentHover.setTarget(hover)
		accentSoft.setTarget(soft)
		focusRing.setTarget(base)
	}
}
