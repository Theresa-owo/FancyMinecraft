package net.theresa.fancymc.render

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 现代桌面解析式有符号距离场（SDF）矢量图标集。
 *
 * 所有 43 枚图标均作为 `64×64` 4x SSAA 图块直接烘焙进单张 [UiMegaAtlas]（预留 126 槽位），
 * 零动态小圆点、零多纹理切换、单次合批渲染。
 */
enum class UiIcon {
	APPEARANCE,
	SETTINGS,
	LANGUAGE,
	FONT,
	COMPONENTS,
	RULER,
	SLIDERS,
	WIDGET,
	ALERT,
	SHEET,
	CHECK,
	BELL,
	INFO,
	SPARKLE,
	PALETTE,
	FOLDER,
	CHEVRON_LEFT,
	CHEVRON_RIGHT,
	CHEVRON_UP_DOWN,
	CLOSE_X,
	SEARCH,
	PLAY,
	GLOBE,
	CLOUD,
	ACCESSIBILITY,
	POWER,
	ARROW_LEFT,
	PLUS,
	TRASH,
	EDIT,
	REFRESH,
	COPY,
	LOCK,
	UNLOCK,
	VOLUME,
	KEYBOARD,
	MONITOR,
	USER,
	CHAT,
	PACKAGE,
	SIGNAL,
	SHIELD,
	EXTERNAL_LINK,
}

object UiIcons {
	fun drawIconBadge(
		r: UiRenderer,
		x: Float,
		y: Float,
		size: Float,
		bgColor: Int,
		icon: UiIcon,
		fgColor: Int = 0xFFFFFFFF.toInt(),
	) {
		val rad = size * 0.25f
		if (ColorUtil.alpha(bgColor) > 0) {
			r.drawSquircleRect(x, y, size, size, rad, bgColor)
		}
		drawIcon(r, icon, x + size * 0.5f, y + size * 0.5f, size * 0.64f, fgColor)
	}

	fun drawIcon(r: UiRenderer, icon: UiIcon, cx: Float, cy: Float, size: Float, color: Int) =
		r.drawIcon(icon, cx, cy, size, color)

	fun drawCheckmark(r: UiRenderer, cx: Float, cy: Float, size: Float, color: Int) =
		drawIcon(r, UiIcon.CHECK, cx, cy, size * 1.15f, color)

	fun drawChevronRight(r: UiRenderer, cx: Float, cy: Float, size: Float, color: Int) =
		drawIcon(r, UiIcon.CHEVRON_RIGHT, cx, cy, size * 1.15f, color)

	fun drawUpDownChevrons(r: UiRenderer, cx: Float, cy: Float, color: Int) =
		drawIcon(r, UiIcon.CHEVRON_UP_DOWN, cx, cy, 10f, color)

	fun drawCloseX(r: UiRenderer, cx: Float, cy: Float, halfSpan: Float, color: Int, thickness: Float = 1.25f) =
		drawIcon(r, UiIcon.CLOSE_X, cx, cy, max(halfSpan * 2.75f, thickness * 5.5f), color)

	fun drawSearchGlass(r: UiRenderer, cx: Float, cy: Float, color: Int) =
		drawIcon(r, UiIcon.SEARCH, cx, cy, 11.5f, color)

	/**
	 * 在归一化坐标系 `[-1, 1]^2` 上评估解析 SDF（实体内部 < 0，外部留白 > 0）。
	 */
	fun sampleSignedDistance(icon: UiIcon, x: Float, y: Float): Float = when (icon) {
		// 统一现代桌面线性图标族：相同光学边界 (±0.72) 与均衡描边线宽 (~0.088~0.105)
		UiIcon.APPEARANCE -> {
			var d = abs(hypot(x, y) - 0.31f) - 0.084f
			for (i in 0 until 8) {
				val a = i * (PI * 0.25)
				val ca = cos(a).toFloat()
				val sa = sin(a).toFloat()
				d = min(d, sdSegment(x, y, ca * 0.55f, sa * 0.55f, ca * 0.72f, sa * 0.72f, 0.072f))
			}
			d
		}
		UiIcon.SETTINGS -> {
			val outerRing = abs(hypot(x, y) - 0.44f) - 0.092f
			var teeth = 10f
			for (i in 0 until 6) {
				val a = i * (PI / 3.0)
				val ca = cos(a).toFloat()
				val sa = sin(a).toFloat()
				teeth = min(teeth, sdSegment(x, y, ca * 0.50f, sa * 0.50f, ca * 0.71f, sa * 0.71f, 0.088f))
			}
			max(min(outerRing, teeth), -sdCircle(x, y, 0.26f))
		}
		UiIcon.LANGUAGE -> {
			val ring = abs(hypot(x, y) - 0.66f) - 0.075f
			val equator = sdSegment(x, y, -0.66f, 0f, 0.66f, 0f, 0.062f)
			val meridianAxis = sdSegment(x, y, 0f, -0.66f, 0f, 0.66f, 0.062f)
			val meridianArc = abs(hypot(x * 1.90f, y) - 0.66f) - 0.062f
			min(min(ring, equator), min(meridianAxis, meridianArc))
		}
		UiIcon.FONT -> {
			val left = sdSegment(x, y, 0f, -0.64f, -0.58f, 0.64f, 0.098f)
			val right = sdSegment(x, y, 0f, -0.64f, 0.58f, 0.64f, 0.098f)
			val cross = sdSegment(x, y, -0.36f, 0.22f, 0.36f, 0.22f, 0.090f)
			min(min(left, right), cross)
		}
		UiIcon.COMPONENTS -> {
			val q1 = abs(sdRoundedBox(x + 0.38f, y + 0.38f, 0.24f, 0.24f, 0.08f)) - 0.074f
			val q2 = abs(sdRoundedBox(x - 0.38f, y + 0.38f, 0.24f, 0.24f, 0.08f)) - 0.074f
			val q3 = abs(sdRoundedBox(x + 0.38f, y - 0.38f, 0.24f, 0.24f, 0.08f)) - 0.074f
			val q4 = abs(sdRoundedBox(x - 0.38f, y - 0.38f, 0.24f, 0.24f, 0.08f)) - 0.074f
			min(min(q1, q2), min(q3, q4))
		}
		UiIcon.RULER -> {
			// 设计规范标尺与基准框图标：圆角外框 + 顶部三枚精密标尺刻度线 + 内部分隔基准线
			val frame = abs(sdRoundedBox(x, y, 0.66f, 0.62f, 0.14f)) - 0.076f
			val t1 = sdSegment(x, y, -0.32f, -0.60f, -0.32f, -0.30f, 0.068f)
			val t2 = sdSegment(x, y, 0f, -0.60f, 0f, -0.20f, 0.068f)
			val t3 = sdSegment(x, y, 0.32f, -0.60f, 0.32f, -0.30f, 0.068f)
			val baseLine = sdSegment(x, y, -0.40f, 0.22f, 0.40f, 0.22f, 0.068f)
			min(min(frame, baseLine), min(min(t1, t2), t3))
		}
		UiIcon.SLIDERS -> {
			val r1 = sdSegment(x, y, -0.68f, -0.46f, 0.68f, -0.46f, 0.066f)
			val r2 = sdSegment(x, y, -0.68f, 0f, 0.68f, 0f, 0.066f)
			val r3 = sdSegment(x, y, -0.68f, 0.46f, 0.68f, 0.46f, 0.066f)
			val k1 = sdCircle(x + 0.30f, y + 0.46f, 0.145f)
			val k2 = sdCircle(x - 0.32f, y, 0.145f)
			val k3 = sdCircle(x + 0.10f, y - 0.46f, 0.145f)
			min(min(min(r1, r2), r3), min(min(k1, k2), k3))
		}
		UiIcon.WIDGET -> {
			val frame = abs(sdRoundedBox(x, y, 0.66f, 0.60f, 0.14f)) - 0.078f
			val hBar = sdSegment(x, y, -0.64f, -0.06f, 0.64f, -0.06f, 0.072f)
			val vBar = sdSegment(x, y, 0f, -0.06f, 0f, 0.58f, 0.072f)
			min(frame, min(hBar, vBar))
		}
		UiIcon.ALERT -> {
			val stem = sdSegment(x, y, 0f, -0.66f, 0f, 0.18f, 0.11f)
			val dot = sdCircle(x, y - 0.56f, 0.125f)
			min(stem, dot)
		}
		UiIcon.SHEET -> {
			val body = sdRoundedBox(x, y + 0.20f, 0.72f, 0.44f, 0.13f)
			val cancel = sdRoundedBox(x, y - 0.54f, 0.72f, 0.19f, 0.11f)
			min(body, cancel)
		}
		UiIcon.CHECK -> {
			val s1 = sdSegment(x, y, -0.56f, 0.04f, -0.14f, 0.48f, 0.135f)
			val s2 = sdSegment(x, y, -0.14f, 0.48f, 0.60f, -0.44f, 0.135f)
			min(s1, s2)
		}
		UiIcon.BELL -> {
			val dome = sdCircle(x, y + 0.18f, 0.44f)
			val skirt = sdRoundedBox(x, y - 0.14f, 0.44f, 0.34f, 0.08f)
			val rim = sdRoundedBox(x, y - 0.38f, 0.72f, 0.11f, 0.055f)
			val clapper = sdCircle(x, y - 0.62f, 0.135f)
			min(min(dome, skirt), min(rim, clapper))
		}
		UiIcon.INFO -> {
			val dot = sdCircle(x, y + 0.52f, 0.125f)
			val stem = sdSegment(x, y, 0f, -0.14f, 0f, 0.64f, 0.11f)
			min(dot, stem)
		}
		UiIcon.SPARKLE -> {
			val ax = abs(x)
			val ay = abs(y)
			val rootSum = sqrt(ax + 1e-4f) + sqrt(ay + 1e-4f)
			val star = (rootSum * rootSum - 0.90f) * 0.42f
			val miniDot = sdCircle(x - 0.56f, y + 0.54f, 0.13f)
			min(star, miniDot)
		}
		UiIcon.PALETTE -> {
			val base = sdCircle(x, y, 0.72f)
			val thumbHole = sdCircle(x - 0.34f, y - 0.30f, 0.17f)
			val d1 = sdCircle(x + 0.34f, y + 0.16f, 0.10f)
			val d2 = sdCircle(x + 0.02f, y + 0.38f, 0.10f)
			val d3 = sdCircle(x - 0.32f, y + 0.24f, 0.10f)
			max(max(max(base, -thumbHole), -d1), max(-d2, -d3))
		}
		UiIcon.FOLDER -> {
			val tab = sdRoundedBox(x + 0.34f, y + 0.42f, 0.36f, 0.18f, 0.08f)
			val body = sdRoundedBox(x, y - 0.10f, 0.74f, 0.48f, 0.12f)
			min(tab, body)
		}
		UiIcon.CHEVRON_LEFT -> {
			val top = sdSegment(x, y, 0.24f, -0.50f, -0.28f, 0f, 0.105f)
			val bot = sdSegment(x, y, -0.28f, 0f, 0.24f, 0.50f, 0.105f)
			min(top, bot)
		}
		UiIcon.CHEVRON_RIGHT -> {
			val top = sdSegment(x, y, -0.24f, -0.50f, 0.28f, 0f, 0.105f)
			val bot = sdSegment(x, y, 0.28f, 0f, -0.24f, 0.50f, 0.105f)
			min(top, bot)
		}
		UiIcon.CHEVRON_UP_DOWN -> {
			val upL = sdSegment(x, y, -0.34f, -0.22f, 0f, -0.58f, 0.095f)
			val upR = sdSegment(x, y, 0f, -0.58f, 0.34f, -0.22f, 0.095f)
			val dnL = sdSegment(x, y, -0.34f, 0.22f, 0f, 0.58f, 0.095f)
			val dnR = sdSegment(x, y, 0f, 0.58f, 0.34f, 0.22f, 0.095f)
			min(min(upL, upR), min(dnL, dnR))
		}
		UiIcon.CLOSE_X -> {
			val d1 = sdSegment(x, y, -0.44f, -0.44f, 0.44f, 0.44f, 0.105f)
			val d2 = sdSegment(x, y, 0.44f, -0.44f, -0.44f, 0.44f, 0.105f)
			min(d1, d2)
		}
		UiIcon.SEARCH -> {
			val lens = abs(hypot(x + 0.13f, y + 0.13f) - 0.48f) - 0.095f
			val handle = sdSegment(x, y, 0.24f, 0.24f, 0.64f, 0.64f, 0.10f)
			min(lens, handle)
		}
		UiIcon.PLAY -> {
			// 均衡现代播放三角轮廓（视觉重心略右移，与光学中心完全对齐）
			val e1 = sdSegment(x, y, -0.34f, -0.54f, 0.56f, 0f, 0.098f)
			val e2 = sdSegment(x, y, 0.56f, 0f, -0.34f, 0.54f, 0.098f)
			val e3 = sdSegment(x, y, -0.34f, 0.54f, -0.34f, -0.54f, 0.098f)
			min(min(e1, e2), e3)
		}
		UiIcon.GLOBE -> {
			// 多人游戏双人联机图标（与底部语言地球图标清晰区分）：主用户居中偏左 + 副用户靠右肩后
			val head1 = abs(sdCircle(x + 0.16f, y + 0.28f, 0.22f)) - 0.082f
			val body1 = max(abs(sdCircle(x + 0.16f, y - 0.50f, 0.44f)) - 0.082f, y - 0.56f)
			val body1Clipped = max(body1, -(y - 0.06f))
			val head2 = abs(sdCircle(x - 0.34f, y + 0.20f, 0.16f)) - 0.076f
			val body2 = max(abs(sdCircle(x - 0.34f, y - 0.48f, 0.34f)) - 0.076f, y - 0.52f)
			val body2Clipped = max(max(body2, -(y - 0.10f)), -(x - 0.10f))
			min(min(head1, body1Clipped), min(head2, body2Clipped))
		}
		UiIcon.CLOUD -> {
			// 经典平底上拱单线云廓（y = -1 为顶、y = +1 为底：顶峰在上 y=-0.14，平底在下 y=+0.19）
			val cLeft = sdCircle(x + 0.34f, y - 0.10f, 0.23f)
			val cTop = sdCircle(x + 0.02f, y + 0.14f, 0.34f)
			val cRight = sdCircle(x - 0.36f, y - 0.12f, 0.21f)
			val cBase = sdRoundedBox(x, y - 0.19f, 0.37f, 0.14f, 0.07f)
			val union = min(min(cLeft, cTop), min(cRight, cBase))
			abs(union) - 0.080f
		}
		UiIcon.ACCESSIBILITY -> {
			// 极简无障碍通用徽标：头部圆点 + 舒展双臂 + 稳固双腿
			val head = sdCircle(x, y + 0.50f, 0.145f)
			val arms = sdSegment(x, y, -0.56f, -0.18f, 0.56f, -0.18f, 0.088f)
			val torso = sdSegment(x, y, 0f, -0.18f, 0f, 0.18f, 0.092f)
			val legL = sdSegment(x, y, 0f, 0.18f, -0.34f, 0.64f, 0.088f)
			val legR = sdSegment(x, y, 0f, 0.18f, 0.34f, 0.64f, 0.088f)
			min(min(head, arms), min(torso, min(legL, legR)))
		}
		UiIcon.POWER -> {
			// 经典电源符号：顶部开口圆环 + 居中顶部竖线
			val ring = abs(hypot(x, y - 0.04f) - 0.54f) - 0.092f
			val topGap = sdRoundedBox(x, y + 0.52f, 0.24f, 0.24f, 0.04f)
			val openRing = max(ring, -topGap)
			val stem = sdSegment(x, y, 0f, -0.66f, 0f, -0.12f, 0.096f)
			min(openRing, stem)
		}
		UiIcon.ARROW_LEFT -> {
			// 精致简洁的水平返回箭头（用于面包屑顶栏返回上级页面）
			val shaft = sdSegment(x, y, -0.44f, 0f, 0.50f, 0f, 0.088f)
			val upper = sdSegment(x, y, -0.44f, 0f, -0.02f, -0.42f, 0.088f)
			val lower = sdSegment(x, y, -0.44f, 0f, -0.02f, 0.42f, 0.088f)
			min(shaft, min(upper, lower))
		}
		UiIcon.PLUS -> {
			val h = sdSegment(x, y, -0.52f, 0f, 0.52f, 0f, 0.095f)
			val v = sdSegment(x, y, 0f, -0.52f, 0f, 0.52f, 0.095f)
			min(h, v)
		}
		UiIcon.TRASH -> {
			val lid = sdSegment(x, y, -0.56f, -0.42f, 0.56f, -0.42f, 0.082f)
			val handle = sdSegment(x, y, -0.18f, -0.60f, 0.18f, -0.60f, 0.078f)
			val body = abs(sdRoundedBox(x, y - 0.12f, 0.40f, 0.50f, 0.08f)) - 0.078f
			val ribL = sdSegment(x, y, -0.14f, -0.16f, -0.14f, 0.36f, 0.068f)
			val ribR = sdSegment(x, y, 0.14f, -0.16f, 0.14f, 0.36f, 0.068f)
			min(min(min(lid, handle), body), min(ribL, ribR))
		}
		UiIcon.EDIT -> {
			val shaft = sdSegment(x, y, -0.36f, 0.36f, 0.44f, -0.44f, 0.115f)
			val tip = sdSegment(x, y, -0.56f, 0.56f, -0.34f, 0.34f, 0.078f)
			val baseLine = sdSegment(x, y, -0.58f, 0.62f, 0.56f, 0.62f, 0.074f)
			min(min(shaft, tip), baseLine)
		}
		UiIcon.REFRESH -> {
			val ring = abs(hypot(x, y) - 0.50f) - 0.084f
			val gap = sdRoundedBox(x - 0.46f, y + 0.16f, 0.24f, 0.24f, 0.04f)
			val arc = max(ring, -gap)
			val arrow1 = sdSegment(x, y, 0.46f, -0.18f, 0.22f, -0.30f, 0.078f)
			val arrow2 = sdSegment(x, y, 0.46f, -0.18f, 0.54f, -0.46f, 0.078f)
			min(arc, min(arrow1, arrow2))
		}
		UiIcon.COPY -> {
			val front = abs(sdRoundedBox(x - 0.14f, y - 0.14f, 0.42f, 0.46f, 0.10f)) - 0.076f
			val backRaw = abs(sdRoundedBox(x + 0.18f, y + 0.18f, 0.42f, 0.46f, 0.10f)) - 0.076f
			val frontFill = sdRoundedBox(x - 0.14f, y - 0.14f, 0.42f, 0.46f, 0.10f)
			val back = max(backRaw, -frontFill)
			min(front, back)
		}
		UiIcon.LOCK -> {
			val body = abs(sdRoundedBox(x, y - 0.22f, 0.50f, 0.36f, 0.10f)) - 0.082f
			val shackleRaw = abs(hypot(x, y + 0.20f) - 0.30f) - 0.080f
			val shackle = max(shackleRaw, y + 0.12f)
			val keyhole = sdCircle(x, y - 0.22f, 0.10f)
			min(min(body, shackle), keyhole)
		}
		UiIcon.UNLOCK -> {
			val body = abs(sdRoundedBox(x, y - 0.22f, 0.50f, 0.36f, 0.10f)) - 0.082f
			val shackleRaw = abs(hypot(x - 0.12f, y + 0.24f) - 0.30f) - 0.080f
			val shackle = max(max(shackleRaw, y + 0.14f), -(x + 0.10f))
			val keyhole = sdCircle(x, y - 0.22f, 0.10f)
			min(min(body, shackle), keyhole)
		}
		UiIcon.VOLUME -> {
			val cone1 = sdSegment(x, y, -0.56f, -0.20f, -0.10f, -0.52f, 0.084f)
			val cone2 = sdSegment(x, y, -0.56f, 0.20f, -0.10f, 0.52f, 0.084f)
			val coneBack = sdSegment(x, y, -0.56f, -0.20f, -0.56f, 0.20f, 0.084f)
			val coneFront = sdSegment(x, y, -0.10f, -0.52f, -0.10f, 0.52f, 0.084f)
			val wave1 = max(abs(hypot(x - 0.04f, y) - 0.30f) - 0.076f, -(x - 0.16f))
			val wave2 = max(abs(hypot(x - 0.04f, y) - 0.54f) - 0.076f, -(x - 0.28f))
			min(min(min(cone1, cone2), min(coneBack, coneFront)), min(wave1, wave2))
		}
		UiIcon.KEYBOARD -> {
			val frame = abs(sdRoundedBox(x, y, 0.68f, 0.44f, 0.12f)) - 0.078f
			val k1 = sdSegment(x, y, -0.44f, -0.14f, -0.26f, -0.14f, 0.068f)
			val k2 = sdSegment(x, y, -0.09f, -0.14f, 0.09f, -0.14f, 0.068f)
			val k3 = sdSegment(x, y, 0.26f, -0.14f, 0.44f, -0.14f, 0.068f)
			val space = sdSegment(x, y, -0.34f, 0.18f, 0.34f, 0.18f, 0.072f)
			min(min(frame, space), min(min(k1, k2), k3))
		}
		UiIcon.MONITOR -> {
			val screen = abs(sdRoundedBox(x, y + 0.14f, 0.68f, 0.46f, 0.10f)) - 0.078f
			val neck = sdSegment(x, y, 0f, 0.34f, 0f, 0.60f, 0.084f)
			val stand = sdSegment(x, y, -0.34f, 0.62f, 0.34f, 0.62f, 0.082f)
			min(screen, min(neck, stand))
		}
		UiIcon.USER -> {
			val head = abs(sdCircle(x, y + 0.30f, 0.24f)) - 0.084f
			val arcRaw = abs(sdCircle(x, y - 0.56f, 0.54f)) - 0.084f
			val shoulders = max(max(arcRaw, y - 0.62f), -(y - 0.06f))
			min(head, shoulders)
		}
		UiIcon.CHAT -> {
			val bubble = abs(sdRoundedBox(x, y + 0.08f, 0.64f, 0.46f, 0.16f)) - 0.080f
			val tail = sdSegment(x, y, -0.26f, 0.36f, -0.52f, 0.62f, 0.080f)
			val line1 = sdSegment(x, y, -0.32f, -0.18f, 0.32f, -0.18f, 0.064f)
			val line2 = sdSegment(x, y, -0.32f, 0.04f, 0.16f, 0.04f, 0.064f)
			min(min(bubble, tail), min(line1, line2))
		}
		UiIcon.PACKAGE -> {
			val box = abs(sdRoundedBox(x, y, 0.62f, 0.58f, 0.12f)) - 0.078f
			val topBar = sdSegment(x, y, -0.60f, -0.18f, 0.60f, -0.18f, 0.072f)
			val midBar = sdSegment(x, y, 0f, -0.56f, 0f, 0.16f, 0.072f)
			min(box, min(topBar, midBar))
		}
		UiIcon.SIGNAL -> {
			val b1 = sdSegment(x, y, -0.44f, 0.56f, -0.44f, 0.24f, 0.095f)
			val b2 = sdSegment(x, y, 0f, 0.56f, 0f, -0.08f, 0.095f)
			val b3 = sdSegment(x, y, 0.44f, 0.56f, 0.44f, -0.44f, 0.095f)
			min(min(b1, b2), b3)
		}
		UiIcon.SHIELD -> {
			val top = sdSegment(x, y, -0.52f, -0.44f, 0f, -0.64f, 0.082f)
			val topR = sdSegment(x, y, 0f, -0.64f, 0.52f, -0.44f, 0.082f)
			val sideL = sdSegment(x, y, -0.52f, -0.44f, -0.44f, 0.12f, 0.082f)
			val sideR = sdSegment(x, y, 0.52f, -0.44f, 0.44f, 0.12f, 0.082f)
			val botL = sdSegment(x, y, -0.44f, 0.12f, 0f, 0.64f, 0.082f)
			val botR = sdSegment(x, y, 0.44f, 0.12f, 0f, 0.64f, 0.082f)
			min(min(min(top, topR), min(sideL, sideR)), min(botL, botR))
		}
		UiIcon.EXTERNAL_LINK -> {
			val frame = abs(sdRoundedBox(x + 0.10f, y - 0.10f, 0.50f, 0.50f, 0.10f)) - 0.078f
			val cutout = sdRoundedBox(x - 0.34f, y + 0.34f, 0.36f, 0.36f, 0.04f)
			val openBox = max(frame, -cutout)
			val diag = sdSegment(x, y, -0.02f, 0.02f, 0.56f, -0.56f, 0.084f)
			val headH = sdSegment(x, y, 0.18f, -0.56f, 0.56f, -0.56f, 0.084f)
			val headV = sdSegment(x, y, 0.56f, -0.56f, 0.56f, -0.18f, 0.084f)
			min(min(openBox, diag), min(headH, headV))
		}
	}

	fun drawFallbackGeometry(r: UiRenderer, icon: UiIcon, cx: Float, cy: Float, size: Float, color: Int) {
		val radius = (size * 0.36f).coerceAtLeast(1.5f)
		when (icon) {
			UiIcon.CHEVRON_LEFT, UiIcon.CHEVRON_RIGHT, UiIcon.CHECK, UiIcon.CLOSE_X, UiIcon.CHEVRON_UP_DOWN, UiIcon.ARROW_LEFT ->
				r.drawCircle(cx, cy, radius * 0.55f, color)
			UiIcon.SEARCH, UiIcon.SETTINGS, UiIcon.LANGUAGE ->
				r.drawRing(cx, cy, radius, color)
			else -> r.drawRoundedRect(cx - radius, cy - radius, radius * 2f, radius * 2f, radius * 0.45f, color)
		}
	}

	private fun sdCircle(x: Float, y: Float, r: Float): Float = hypot(x, y) - r

	private fun sdRoundedBox(x: Float, y: Float, halfW: Float, halfH: Float, r: Float): Float {
		val qx = abs(x) - (halfW - r)
		val qy = abs(y) - (halfH - r)
		return hypot(max(qx, 0f), max(qy, 0f)) + min(max(qx, qy), 0f) - r
	}

	private fun sdSegment(
		px: Float, py: Float,
		ax: Float, ay: Float,
		bx: Float, by: Float,
		r: Float,
	): Float {
		val pax = px - ax
		val pay = py - ay
		val bax = bx - ax
		val bay = by - ay
		val lenSq = bax * bax + bay * bay
		val h = if (lenSq <= 1e-6f) 0f else ((pax * bax + pay * bay) / lenSq).coerceIn(0f, 1f)
		return hypot(pax - bax * h, pay - bay * h) - r
	}
}
