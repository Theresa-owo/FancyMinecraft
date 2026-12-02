package net.theresa.fancymc.demo

import net.theresa.fancymc.render.ColorUtil
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.render.UiIcon
import net.theresa.fancymc.render.UiRenderer
import net.theresa.fancymc.theme.UiTheme
import net.theresa.fancymc.theme.UiTokens

/**
 * 现代毛玻璃游戏内 HUD 浮岛卡片共享渲染器。
 *
 * 游戏内实机 [DemoHudOverlay] 与设置页交互舞台 [HudPreviewCanvas] 100% 复用本渲染器，
 * 保证圆角同心、玻璃通透度、双层投影、排版字重与结构化坐标胶囊像素级完全一致。
 */
object FancyHudWidget {
	const val BASE_WIDTH = 164f
	const val COMPACT_HEIGHT = 34f
	const val EXPANDED_HEIGHT = 62f

	data class Snapshot(
		val title: String,
		val fps: Int,
		val x: Int,
		val y: Int,
		val z: Int,
		val facingShort: String,
	)

	fun measureHeight(showCoords: Boolean): Float =
		if (showCoords) EXPANDED_HEIGHT else COMPACT_HEIGHT

	fun render(
		r: UiRenderer,
		t: UiTheme,
		snapshot: Snapshot,
		x: Float,
		y: Float,
		scale: Float,
		radius: Float,
		opacity: Float,
		accent: Int,
		showCoords: Boolean,
		useLiveFrostedGlass: Boolean = true,
		snapPixels: Boolean = true,
	) {
		val w = BASE_WIDTH
		val h = measureHeight(showCoords)
		val s = scale.coerceIn(0.70f, 1.40f)
		val rad = radius.coerceIn(0f, 14f)
		val dens = opacity.coerceIn(0.25f, 1.0f)

		r.pushPose()
		r.translate(x, y)
		if (kotlin.math.abs(s - 1f) > 0.001f) {
			r.scale(s, s)
		}

		// 1. 统一毛玻璃 / 云母 / 纯色悬浮玻璃底板（双层偏移投影 + 真实高斯模糊 + 顶部受光精切描边）
		if (useLiveFrostedGlass) {
			UiTokens.drawFrostedPanel(
				r = r,
				x = 0f,
				y = 0f,
				w = w,
				h = h,
				radius = rad,
				theme = t,
				alphaMul = 1f,
				density = dens,
				elevation = UiTokens.ELEVATION_FLOATING,
				shadowAlphaMul = 0.78f,
				borderAlphaMul = 0.85f,
				snapPixels = snapPixels,
			)
		} else {
			// 设置页预览画布位于虚拟场景色块之上，使用通透半透明玻璃模拟实际游戏内毛玻璃透感
			r.drawElevationShadow(
				0f,
				0f,
				w,
				h,
				rad,
				UiTokens.ELEVATION_FLOATING,
				ColorUtil.multiplyAlpha(t.shadow, 0.72f * (0.45f + 0.55f * dens)),
			)
			val previewAlpha = ((if (t.lightTheme) 0.74f else 0.68f) * dens).coerceIn(0.28f, 0.96f)
			r.drawSquircleRect(0f, 0f, w, h, rad, ColorUtil.withAlpha(t.popoverBg, (previewAlpha * 255f).toInt()))
			r.drawLitSquircleBorder(0f, 0f, w, h, rad, UiTokens.BORDER_LIT_RIM, ColorUtil.multiplyAlpha(t.borderStrong, 0.86f))
		}

		// 2. 顶部主信息栏（高度 34px，左右内边距 9px）
		val padX = 9f
		val topRowH = COMPACT_HEIGHT
		val iconBoxSize = 20f
		val iconBoxX = padX
		val iconBoxY = (topRowH - iconBoxSize) * 0.5f
		// 同心嵌套圆角：外圆角 - 间距，平滑收束至 controlRadius 范围
		val iconBoxRad = (rad - 3.5f).coerceIn(3.5f, t.controlRadius)
		val iconBgCol = ColorUtil.withAlpha(accent, if (t.lightTheme) 26 else 44)
		val iconRimCol = ColorUtil.withAlpha(accent, if (t.lightTheme) 56 else 84)
		val iconFgCol = if (t.lightTheme) {
			ColorUtil.mix(accent, 0xFF0F172A.toInt(), 0.14f)
		} else {
			ColorUtil.mix(accent, 0xFFFFFFFF.toInt(), 0.24f)
		}
		r.drawSquircleRect(iconBoxX, iconBoxY, iconBoxSize, iconBoxSize, iconBoxRad, iconBgCol)
		r.drawSquircleBorder(iconBoxX, iconBoxY, iconBoxSize, iconBoxSize, iconBoxRad, 0.55f, iconRimCol)
		r.drawIcon(UiIcon.WIDGET, iconBoxX + iconBoxSize * 0.5f, iconBoxY + iconBoxSize * 0.5f, UiTokens.ICON_SM, iconFgCol)

		// 右侧实时帧率语义状态芯片（带状态圆点 + 同色系高对比字色）
		val fpsColor = when {
			snapshot.fps >= 120 -> t.success
			snapshot.fps >= 60 -> accent
			else -> t.warning
		}
		val fpsText = "${snapshot.fps} FPS"
		val fpsTextW = r.styledTextWidth(fpsText, TextStyle.CAPTION)
		val chipH = 17f
		val chipPadX = 6f
		val dotSpan = 7.5f
		val chipW = (chipPadX * 2f + dotSpan + fpsTextW).coerceIn(44f, 66f)
		val chipX = w - padX - chipW
		val chipY = (topRowH - chipH) * 0.5f
		val chipRad = (rad - 4.5f).coerceIn(3f, t.innerControlRadius)
		val chipBg = ColorUtil.withAlpha(fpsColor, if (t.lightTheme) 24 else 38)
		val chipFg = if (t.lightTheme) {
			ColorUtil.mix(fpsColor, 0xFF0F172A.toInt(), 0.36f)
		} else {
			ColorUtil.mix(fpsColor, 0xFFFFFFFF.toInt(), 0.38f)
		}
		r.drawSquircleRect(chipX, chipY, chipW, chipH, chipRad, chipBg)
		val dotX = chipX + chipPadX + 2.0f
		val chipCy = chipY + chipH * 0.5f
		r.drawCircle(dotX, chipCy, 2.0f, fpsColor)
		val capLineH = r.styledLineHeight(TextStyle.CAPTION)
		r.drawStyledText(fpsText, chipX + chipPadX + dotSpan, chipY + (chipH - capLineH) * 0.5f, TextStyle.CAPTION, chipFg)

		// 中间主标题（Medium 字重确立清晰视觉层级）
		val titleX = iconBoxX + iconBoxSize + 7f
		val maxTitleW = (chipX - titleX - 6f).coerceAtLeast(20f)
		val title = ellipsizeWithRenderer(r, snapshot.title.ifBlank { "FancyHUD" }, maxTitleW, TextStyle.BODY_MEDIUM)
		val titleLineH = r.styledLineHeight(TextStyle.BODY_MEDIUM)
		r.drawStyledText(title, titleX, (topRowH - titleLineH) * 0.5f, TextStyle.BODY_MEDIUM, t.textPrimary)

		// 3. 下半区结构化 XYZ 坐标微胶囊与罗盘朝向徽标
		if (showCoords) {
			val sepCol = if (t.lightTheme) 0x1A0F172A else 0x22CBD5E1
			r.drawHairline(padX, topRowH, w - padX * 2f, 1f, sepCol)

			val innerW = w - padX * 2f
			val compassW = 18f
			val gap = 4f
			val pillH = 18f
			val pillY = topRowH + ((EXPANDED_HEIGHT - topRowH) - pillH) * 0.5f
			val pillRad = (rad - 4.5f).coerceIn(3f, t.innerControlRadius)
			val pillBg = if (t.lightTheme) {
				ColorUtil.withAlpha(0xFF0F172A.toInt(), 11)
			} else {
				ColorUtil.withAlpha(0xFFFFFFFF.toInt(), 13)
			}

			val coordTotalW = innerW - compassW - gap
			val pillW = (coordTotalW - gap * 2f) / 3f
			val coords = arrayOf(
				"X" to snapshot.x.toString(),
				"Y" to snapshot.y.toString(),
				"Z" to snapshot.z.toString(),
			)
			for (i in coords.indices) {
				val px = padX + i * (pillW + gap)
				val (axis, valueStr) = coords[i]
				r.drawSquircleRect(px, pillY, pillW, pillH, pillRad, pillBg)

				val axisW = r.styledTextWidth(axis, TextStyle.CAPTION)
				val valAvailW = (pillW - axisW - 9f).coerceAtLeast(10f)
				val clippedVal = ellipsizeWithRenderer(r, valueStr, valAvailW, TextStyle.CAPTION)
				val valW = r.styledTextWidth(clippedVal, TextStyle.CAPTION)
				val contentW = axisW + 3f + valW
				val startX = px + (pillW - contentW) * 0.5f
				val textY = pillY + (pillH - capLineH) * 0.5f
				val axisCol = ColorUtil.mix(t.textSecondary, t.textMuted, 0.35f)
				r.drawStyledText(axis, startX, textY, TextStyle.CAPTION, axisCol)
				r.drawStyledText(clippedVal, startX + axisW + 3f, textY, TextStyle.CAPTION, t.textPrimary)
			}

			// 右侧罗盘朝向徽标
			val cx = padX + coordTotalW + gap
			r.drawSquircleRect(cx, pillY, compassW, pillH, pillRad, iconBgCol)
			val dir = snapshot.facingShort.ifBlank { "N" }.take(1)
			r.drawCenteredStyledText(dir, cx + compassW * 0.5f, pillY + (pillH - capLineH) * 0.5f, TextStyle.CAPTION, iconFgCol)
		}

		r.popPose()
	}

	private fun ellipsizeWithRenderer(r: UiRenderer, text: String, maxWidth: Float, style: TextStyle): String {
		if (text.isEmpty() || r.styledTextWidth(text, style) <= maxWidth) return text
		val ellipsis = "…"
		val ellW = r.styledTextWidth(ellipsis, style)
		if (maxWidth <= ellW) return ellipsis
		var end = text.length
		while (end > 0 && r.styledTextWidth(text.substring(0, end), style) + ellW > maxWidth) {
			end--
		}
		return if (end <= 0) ellipsis else text.substring(0, end) + ellipsis
	}
}
