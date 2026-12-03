package net.theresa.fancymc.theme

import net.minecraft.client.Minecraft
import net.theresa.fancymc.config.FancyConfig
import net.theresa.fancymc.config.WindowMaterial
import net.theresa.fancymc.core.Rect
import net.theresa.fancymc.render.ColorUtil
import net.theresa.fancymc.render.UiRenderer
import kotlin.math.round
import kotlin.math.roundToInt

/**
 * FancyMinecraft 桌面设计系统唯一令牌事实源（遵循 Refactoring UI 系统化标尺与物理光源深度规范）。
 *
 * - **规整间距网格（Spacing Scale）**：组内紧凑关联（`2px / 6px`），组间充裕呼吸（`18px`），卡片内留白均衡舒展（`12px`）；
 * - **双层向下偏移投影（Two-Part Offset Shadows）**：组合紧贴底边的锐利接触影与柔和漫射环境影，并染色为冷岩暗影而非纯黑脏影；
 * - **区分凸起（Raised）与凹陷（Inset）**：凸起控件带顶部高光切边与双层底影；凹陷槽位（输入框、分段底槽）顶沿微沉且零外影。
 */
object UiTokens {
	// 1. 窗口与分区骨架尺寸（窗角边距 6px 与 windowRadius=12 / controlRadius=6 精确满足 6+6=12 黄金 1:2 同心）
	const val WINDOW_MAX_W = 656f
	const val WINDOW_MAX_H = 420f
	const val SIDEBAR_MIN_W = 152f
	const val SIDEBAR_MAX_W = 162f
	const val SIDEBAR_PAD = 6f
	const val TOPBAR_H = 32f
	const val WINDOW_CORNER_PAD = 6f

	// 2. 页面与卡片内边距网格（充裕呼吸留白 + 明确亲密性分组）
	const val PAGE_PAD_X = 16f
	const val PAGE_PAD_Y = 14f
	const val SECTION_GAP = 18f
	const val CARD_PAD_X = 12f
	const val CARD_ROW_PAD_Y = 6f
	const val CARD_OUTER_PAD_Y = 3f
	const val POPOVER_PAD = 3f
	const val DIALOG_PAD = 12f
	const val NAV_ROW_H = 32f
	const val SECTION_HEADER_H = 16f
	const val SECTION_HEADER_GAP = 6f
	const val SECTION_FOOTER_GAP = 5f
	const val SECTION_FOOTER_LINE_H = 11.5f

	// 3. 控件标准尺寸与间距
	const val CONTROL_H = 20f
	const val CONTROL_GAP = 8f
	const val LABEL_CONTROL_GAP = 12f
	const val TRACK_H = 3.5f
	const val SWITCH_W = 26f
	const val SWITCH_H = 15f
	const val SWITCH_DESC_ROW_H = 28f
	const val COLOR_WELL_W = 28f
	const val COLOR_WELL_H = CONTROL_H
	const val VALUE_PILL_W = 48f
	const val VALUE_PILL_H = CONTROL_H
	const val VALUE_PILL_GAP = 10f

	// 4. 统一单色图标尺度
	const val ICON_SM = 10.8f
	const val ICON_MD = 12.0f
	const val ICON_TEXT_GAP = 8f

	// 5. 克制细腻描边阶梯（Use Fewer / Subtler Borders）
	const val BORDER_HAIRLINE = 0.68f
	const val BORDER_LIT_RIM = 0.72f
	const val BORDER_FOCUS_INNER = 0.95f
	const val BORDER_FOCUS_HALO = 1.50f

	// 6. 全站唯一三级标准投影参数
	const val ELEVATION_CONTROL = 1.15f
	const val ELEVATION_CARD = 2.20f
	const val ELEVATION_FLOATING = 10f
	const val ELEVATION_MODAL = 10f
	const val ELEVATION_WINDOW = 15f

	// 7. 统一交互态参数
	const val DISABLED_ALPHA = 0.42f
	const val HOVER_SPEED = 16f
	const val PRESS_SPEED = 22f

	fun currentGuiScale(): Float =
		runCatching { Minecraft.getInstance().window.guiScale.coerceAtLeast(1).toFloat() }.getOrDefault(1f)

	/**
	 * 将控件矩形吸附到当前物理像素栅格：宽高独立量化，保证正方形（如 `20×20` 关闭按钮）在任何坐标下物理像素长宽严格相等。
	 */
	fun snapRectToPixels(x: Float, y: Float, w: Float, h: Float): Rect {
		val gs = currentGuiScale()
		val px = round(x * gs)
		val py = round(y * gs)
		val pw = round(w * gs).coerceAtLeast(1f)
		val ph = round(h * gs).coerceAtLeast(1f)
		return Rect(px / gs, py / gs, pw / gs, ph / gs)
	}

	fun formRightColWidth(availableWidth: Float): Float {
		// 超紧凑双列格（<= 225px）：给左标题与右控件精确平衡空间
		if (availableWidth <= 225f) {
			return (availableWidth * 0.58f).coerceIn(96f, 130f).coerceAtMost((availableWidth - 48f).coerceAtLeast(82f))
		}
		// 标准双列单元格（225..330px）
		if (availableWidth <= 330f) {
			return (availableWidth * 0.54f).coerceIn(112f, 162f).coerceAtMost((availableWidth - 62f).coerceAtLeast(92f))
		}
		// 现代桌面标准单列聚焦表单：右栏控制在 48%（上限 212px），避免宽屏下把控件拉成空洞巨条
		return (availableWidth * 0.48f).coerceIn(144f, 212f).coerceAtMost((availableWidth - 88f).coerceAtLeast(96f))
	}

	/**
	 * Refactoring UI 双层向下偏移控件微投影（Two-Part Offset Control Shadow）：
	 * 1) 紧贴底边的 1px 清晰接触影（赋予按钮/滑钮明确落座感）；
	 * 2) 稍向下偏移的柔和漫射影（赋予自然空气感，使用主题冷岩暗影色而非死黑）。
	 */
	fun drawControlShadow(
		r: UiRenderer,
		x: Float,
		y: Float,
		w: Float,
		h: Float,
		radius: Float,
		theme: UiTheme,
		alphaMul: Float = 1f,
	) {
		val mul = alphaMul.coerceIn(0f, 1f)
		if (mul <= 0.02f || w <= 0f || h <= 0f) return
		val contactA = ((if (theme.lightTheme) 15 else 30) * mul).toInt()
		val ambientA = ((if (theme.lightTheme) 10 else 22) * mul).toInt()
		val rInner = (radius - 0.2f).coerceAtLeast(0.5f)
		if (ambientA > 1) {
			r.drawShadow(x + 0.2f, y + 1.05f, (w - 0.4f).coerceAtLeast(1f), h, rInner, 1.55f, ColorUtil.withAlpha(theme.shadow, ambientA))
		}
		if (contactA > 1) {
			r.drawShadow(x + 0.25f, y + 0.45f, (w - 0.5f).coerceAtLeast(1f), h, rInner, 0.85f, ColorUtil.withAlpha(theme.shadow, contactA))
		}
	}

	/**
	 * Refactoring UI 双层向下偏移卡片投影（Two-Part Offset Card Shadow）：
	 * 让白色/深岩卡片依靠柔和光影与色阶对比自然浮起，摆脱生硬黑边框依赖。
	 */
	fun drawCardShadow(
		r: UiRenderer,
		x: Float,
		y: Float,
		w: Float,
		h: Float,
		radius: Float,
		theme: UiTheme,
		alphaMul: Float = 1f,
	) {
		val mul = alphaMul.coerceIn(0f, 1f)
		if (mul <= 0.02f || w <= 0f || h <= 0f) return
		// 通透微玻璃卡片使用极轻盈投影，避免底层暗影透过半透明卡片发乌发黑
		val contactA = ((if (theme.lightTheme) 9 else 10) * mul).toInt()
		val ambientA = ((if (theme.lightTheme) 11 else 12) * mul).toInt()
		val rInner = (radius - 0.2f).coerceAtLeast(0.5f)
		if (ambientA > 1) {
			r.drawShadow(x + 0.15f, y + 1.35f, (w - 0.3f).coerceAtLeast(1f), h, rInner, 2.35f, ColorUtil.withAlpha(theme.shadow, ambientA))
		}
		if (contactA > 1) {
			r.drawShadow(x + 0.2f, y + 0.45f, (w - 0.4f).coerceAtLeast(1f), h, rInner, 0.90f, ColorUtil.withAlpha(theme.shadow, contactA))
		}
	}

	/**
	 * 统一绘制带边框圆角控件表面（凸起控件 `elevated = true` 带顶部光源微亮切边与双层偏移底影）。
	 */
	fun drawControlSurface(
		r: UiRenderer,
		x: Float,
		y: Float,
		w: Float,
		h: Float,
		radius: Float,
		fillArgb: Int,
		borderArgb: Int,
		thickness: Float = BORDER_LIT_RIM,
		litBorder: Boolean = true,
		elevated: Boolean = false,
		theme: UiTheme? = null,
		shadowAlphaMul: Float = 1f,
		snapPixels: Boolean = true,
	) {
		if (w <= 0f || h <= 0f) return
		val box = if (snapPixels) snapRectToPixels(x, y, w, h) else Rect(x, y, w, h)
		val bx = box.x
		val by = box.y
		val bw = box.width
		val bh = box.height
		val rad = radius.coerceIn(0f, minOf(bw, bh) * 0.5f)

		if (elevated && theme != null) {
			drawControlShadow(r, bx, by, bw, bh, rad, theme, shadowAlphaMul)
		}

		val hasBorder = thickness > 0.05f && ColorUtil.alpha(borderArgb) > 4
		val inset = if (hasBorder && ColorUtil.alpha(borderArgb) >= 140) (thickness * 0.42f).coerceAtMost(0.45f) else 0f
		val fx = bx + inset
		val fy = by + inset
		val fw = (bw - inset * 2f).coerceAtLeast(0.5f)
		val fh = (bh - inset * 2f).coerceAtLeast(0.5f)
		val fr = (rad - inset).coerceAtLeast(0f)
		r.drawSquircleRect(fx, fy, fw, fh, fr, fillArgb)
		if (hasBorder) {
			if (litBorder) {
				r.drawLitSquircleBorder(bx, by, bw, bh, rad, thickness, borderArgb)
			} else {
				r.drawSquircleBorder(bx, by, bw, bh, rad, thickness, borderArgb)
			}
		}
	}

	/**
	 * Refactoring UI 凹陷槽位表面（Inset Well — 供搜索框、表单输入框、分段器底槽共享）：
	 * 无外部投影，依靠柔和内凹色差 + 顶内沿一丝极轻微的投射暗影模拟真实凹槽质感。
	 */
	fun drawInsetWell(
		r: UiRenderer,
		x: Float,
		y: Float,
		w: Float,
		h: Float,
		radius: Float,
		fillArgb: Int,
		borderArgb: Int,
		theme: UiTheme,
		alphaMul: Float = 1f,
		snapPixels: Boolean = true,
	) {
		if (w <= 0f || h <= 0f) return
		val box = if (snapPixels) snapRectToPixels(x, y, w, h) else Rect(x, y, w, h)
		val rad = radius.coerceIn(0f, minOf(box.width, box.height) * 0.5f)
		r.drawSquircleRect(box.x, box.y, box.width, box.height, rad, fillArgb)
		// 顶部内沿极微暗影（模拟上方光线被槽口上沿遮挡）
		val innerLipAlpha = ((if (theme.lightTheme) 12 else 36) * alphaMul.coerceIn(0f, 1f)).toInt()
		if (innerLipAlpha > 1 && box.width > rad * 2f) {
			r.drawHairline(
				box.x + rad * 0.75f,
				box.y + 0.65f,
				box.width - rad * 1.5f,
				0.85f,
				ColorUtil.withAlpha(0xFF09090B.toInt(), innerLipAlpha),
			)
		}
		if (ColorUtil.alpha(borderArgb) > 4) {
			val effectiveBorder = if (theme.lightTheme) borderArgb else ColorUtil.multiplyAlpha(borderArgb, 0.46f)
			r.drawSquircleBorder(box.x, box.y, box.width, box.height, rad, BORDER_HAIRLINE, effectiveBorder)
		}
	}

	fun drawFocusRing(
		r: UiRenderer,
		x: Float,
		y: Float,
		w: Float,
		h: Float,
		radius: Float,
		progress: Float,
		theme: UiTheme,
	) {
		val p = progress.coerceIn(0f, 1f)
		if (p <= 0.03f) return
		val box = snapRectToPixels(x, y, w, h)
		val haloCol = ColorUtil.withAlpha(theme.focusRing, (58 * p).toInt())
		r.drawSquircleBorder(box.x - 1.4f, box.y - 1.4f, box.width + 2.8f, box.height + 2.8f, radius + 1.4f, BORDER_FOCUS_HALO, haloCol)
		val ringCol = ColorUtil.withAlpha(theme.focusRing, (215 * p).toInt())
		r.drawSquircleBorder(box.x, box.y, box.width, box.height, radius, BORDER_FOCUS_INNER, ringCol)
	}

	/**
	 * 全站唯一悬浮毛玻璃 / 云母 / 纯色浮层面板合成原语（HUD 小组件、Notification 通知卡片、弹出菜单与对话框 100% 共享）：
	 * 1. 先绘制 GPU 解析式双层向下偏移柔和外投影；
	 * 2. 在 `FROSTED / MICA` 模式下将底色不透明度自动调谐至清透玻璃黄金区间（既清晰透出背后流动高斯模糊，又保障文字高对比可读）；
	 * 3. 顶边叠加 Refactoring UI 顶部自然受光精切超椭圆描边，赋予光学玻璃厚度感。
	 */
	fun drawFrostedPanel(
		r: UiRenderer,
		x: Float,
		y: Float,
		w: Float,
		h: Float,
		radius: Float,
		theme: UiTheme,
		alphaMul: Float = 1f,
		density: Float = 1f,
		elevation: Float = ELEVATION_FLOATING,
		shadowAlphaMul: Float = 0.80f,
		borderAlphaMul: Float = 0.82f,
		snapPixels: Boolean = true,
	) {
		val a = alphaMul.coerceIn(0f, 1f)
		if (w <= 0f || h <= 0f || a <= 0.01f) return
		val box = if (snapPixels) snapRectToPixels(x, y, w, h) else Rect(x, y, w, h)
		val rad = radius.coerceIn(0f, minOf(box.width, box.height) * 0.5f)
		val d = density.coerceIn(0.25f, 1.0f)

		if (elevation > 0.25f && shadowAlphaMul > 0.01f) {
			r.drawElevationShadow(
				box.x,
				box.y,
				box.width,
				box.height,
				rad,
				elevation,
				ColorUtil.multiplyAlpha(theme.shadow, a * shadowAlphaMul * (0.45f + 0.55f * d)),
			)
		}

		val material = FancyConfig.windowMaterial
		if (material != WindowMaterial.SOLID && FancyConfig.blurEnabled && FancyConfig.blurStrength > 0) {
			val matMode = if (material == WindowMaterial.MICA) 1 else 3
			// 毛玻璃浮层：浅色采用晶莹冰霜浓度 (0.72) 兼顾通透光晕与亮洁观感，深色/午夜采用通透黑曜石玻璃浓度 (0.56)
			val baseGlassAlpha = when {
				material == WindowMaterial.MICA && theme.lightTheme -> 0.76f
				material == WindowMaterial.MICA -> 0.64f
				theme.lightTheme -> 0.72f
				else -> 0.56f
			}
			val tintAlpha = (baseGlassAlpha * d * 255f).roundToInt().coerceIn(42, 236)
			val glassTint = ColorUtil.withAlpha(theme.popoverBg, tintAlpha)
			r.drawFrostedRect(box.x, box.y, box.width, box.height, rad, glassTint, a, matMode)
		} else {
			r.drawSquircleRect(
				box.x,
				box.y,
				box.width,
				box.height,
				rad,
				ColorUtil.multiplyAlpha(theme.popoverBg, a * (0.35f + 0.65f * d)),
			)
		}

		if (borderAlphaMul > 0.01f) {
			r.drawLitSquircleBorder(
				box.x,
				box.y,
				box.width,
				box.height,
				rad,
				BORDER_LIT_RIM,
				ColorUtil.multiplyAlpha(theme.borderStrong, a * borderAlphaMul),
			)
		}
	}
}
