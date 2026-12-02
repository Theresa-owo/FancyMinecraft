package net.theresa.fancymc.render

import net.theresa.fancymc.core.Rect

/**
 * FreeType 矢量字重分级（通过轮廓精准微膨胀实现无重影真字重层级）。
 */
enum class FontWeight(val emboldenFactor: Float) {
	REGULAR(0f),
	MEDIUM(0.010f),
	SEMIBOLD(0.016f),
}

/**
 * 现代桌面多层级动态排版比例与字重规范。
 */
enum class TextStyle(
	val ptScale: Float,
	val baselineOffset: Float,
	val weight: FontWeight = FontWeight.REGULAR,
) {
	LARGE_TITLE(12.0f, 2.20f, FontWeight.SEMIBOLD),
	TITLE(10.6f, 1.15f, FontWeight.SEMIBOLD),
	HEADLINE(9.5f, 0.25f, FontWeight.SEMIBOLD),
	SECTION_TITLE(9.0f, 0f, FontWeight.SEMIBOLD),
	BODY_MEDIUM(9.0f, 0f, FontWeight.MEDIUM),
	BODY(9.0f, 0f, FontWeight.REGULAR),
	CAPTION(7.8f, -0.75f, FontWeight.REGULAR),
}

/**
 * 现代化 GPU 解析式 2D UI 渲染接口。
 *
 * 所有圆角矩形、超椭圆、描边与阴影均通过解析式片元 SDF 单 Quad 提交（零 9-Slice 变形）；
 * 窗体与浮窗支持实时屏幕空间采样局部高斯模糊 / 云母材质 ([drawFrostedRect])。
 */
interface UiRenderer {
	fun drawRect(x: Float, y: Float, w: Float, h: Float, argb: Int)

	fun drawGradientRect(
		x: Float,
		y: Float,
		w: Float,
		h: Float,
		topLeft: Int,
		topRight: Int,
		bottomRight: Int,
		bottomLeft: Int,
	)

	fun drawRoundedRect(x: Float, y: Float, w: Float, h: Float, radius: Float, argb: Int)

	fun drawSquircleRect(x: Float, y: Float, w: Float, h: Float, radius: Float, argb: Int) =
		drawRoundedRect(x, y, w, h, radius, argb)

	fun drawRoundedBorder(x: Float, y: Float, w: Float, h: Float, radius: Float, thickness: Float, argb: Int)

	fun drawSquircleBorder(x: Float, y: Float, w: Float, h: Float, radius: Float, thickness: Float, argb: Int) =
		drawRoundedBorder(x, y, w, h, radius, thickness, argb)

	/**
	 * 绘制带轻微左上斜角定向微光折射的超椭圆描边（GPU 片元解析法线计算，零额外开销）。
	 */
	fun drawLitSquircleBorder(x: Float, y: Float, w: Float, h: Float, radius: Float, thickness: Float, argb: Int) =
		drawSquircleBorder(x, y, w, h, radius, thickness, argb)

	/**
	 * 绘制带真实局部高斯模糊 / 云母效果的超椭圆玻璃表面（仅表面内部模糊，窗外世界保持 100% 锐利）。
	 *
	 * @param materialMode `0` = 主窗体毛玻璃，`1` = 云母材质（Mica），`2` = 侧栏高透毛玻璃。
	 */
	fun drawFrostedRect(
		x: Float,
		y: Float,
		w: Float,
		h: Float,
		radius: Float,
		tintArgb: Int,
		masterAlpha: Float = 1f,
		materialMode: Int = 0,
	) = drawSquircleRect(x, y, w, h, radius, ColorUtil.multiplyAlpha(tintArgb, masterAlpha))

	fun drawHairline(x: Float, y: Float, w: Float, h: Float, argb: Int) =
		drawRect(x, y, w, h, argb)

	fun drawShadow(x: Float, y: Float, w: Float, h: Float, radius: Float, spread: Float, argb: Int)

	fun drawElevationShadow(x: Float, y: Float, w: Float, h: Float, radius: Float, elevation: Float, argb: Int) =
		drawShadow(x, y + elevation * 0.25f, w, h, radius, elevation, argb)

	fun drawCircle(cx: Float, cy: Float, radius: Float, argb: Int)

	fun drawRing(cx: Float, cy: Float, radius: Float, argb: Int)

	fun drawCircleShadow(cx: Float, cy: Float, radius: Float, argb: Int) =
		drawCircle(cx, cy, radius, argb)

	fun drawMulticolorRing(cx: Float, cy: Float, radius: Float, argb: Int) =
		drawCircle(cx, cy, radius, argb)

	fun drawIcon(icon: UiIcon, cx: Float, cy: Float, size: Float, argb: Int) =
		UiIcons.drawFallbackGeometry(this, icon, cx, cy, size, argb)

	fun drawText(text: String, x: Float, y: Float, argb: Int, shadow: Boolean = false)

	fun drawCenteredText(text: String, centerX: Float, y: Float, argb: Int, shadow: Boolean = false)

	fun textWidth(text: String): Float

	fun lineHeight(): Float

	fun drawStyledText(text: String, x: Float, y: Float, style: TextStyle, argb: Int, shadow: Boolean = false) =
		drawText(text, x, y, argb, shadow)

	fun drawCenteredStyledText(text: String, centerX: Float, y: Float, style: TextStyle, argb: Int, shadow: Boolean = false) =
		drawCenteredText(text, centerX, y, argb, shadow)

	fun styledTextWidth(text: String, style: TextStyle): Float = textWidth(text)

	fun styledLineHeight(style: TextStyle): Float = lineHeight() * (style.ptScale / TextStyle.BODY.ptScale)

	fun pushScissor(rect: Rect)

	fun popScissor()

	fun pushPose()

	fun translate(dx: Float, dy: Float)

	fun scale(sx: Float, sy: Float)

	fun popPose()
}
