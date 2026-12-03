package net.theresa.fancymc.theme

import net.theresa.fancymc.i18n.I18n

/**
 * FancyMinecraft 桌面端完整语义设计令牌（严格遵循 Refactoring UI 色彩与景深体系）。
 *
 * - **带色相饱和度的 Cool Slate 灰阶**：摒弃刺眼纯黑 `#000000` 与死灰，全系中性色注入微妙冷蓝岩灰饱和度；
 * - **全主题统一通透微玻璃分层（Translucent Glass Layers）**：浅色、深色、午夜三套主题均采用半透明分层玻璃卡片与控件，彻底消除深色实心大黑块割裂感；
 * - **物理深度明度阶梯（Lighter = Closer, Inset = Recessed）**：深色与午夜模式下，凸起控件亮于卡片表面，凹陷输入槽暗于卡片表面；
 * - **黄金 1:2 数学同心连续圆角**：`window(12) = control(6) + pad(6)`，`card(9) = control(6) + 3`，`inner(4.5) = control(6) - 1.5`。
 */
data class UiTheme(
	val id: String,
	val displayNameKey: String,
	val lightTheme: Boolean,
	val backdrop: Int,
	val windowBg: Int,
	val sidebarBg: Int,
	val topbarBg: Int,
	val cardBg: Int,
	val cardHoverBg: Int,
	val popoverBg: Int,
	val controlBg: Int,
	val controlHoverBg: Int,
	val controlSurface: Int,
	val controlSurfaceHover: Int,
	val tileBg: Int,
	val canvasBg: Int,
	val accent: Int,
	val accentHover: Int,
	val accentSoft: Int,
	val focusRing: Int,
	val switchOn: Int,
	val segmentThumb: Int,
	val textPrimary: Int,
	val textSecondary: Int,
	val textMuted: Int,
	val separator: Int,
	val border: Int,
	val borderStrong: Int,
	val shadow: Int,
	val success: Int,
	val warning: Int,
	val danger: Int,
	val windowRadius: Float = 12f,
	val cardRadius: Float = 9f,
	val surfaceRadius: Float = 7f,
	val controlRadius: Float = 6f,
	val innerControlRadius: Float = 4.5f,
	val useContinuousCorners: Boolean = true,
) {
	/** 返回当前界面语言下的本地化主题名称。 */
	fun localizedName(): String = I18n.tr(displayNameKey)

	companion object {
		/** 预设 1：浅色（Cool Slate 冰霜灰底 + 通透瓷白微玻璃卡 + 温润深岩灰排版，零纯黑刺眼感） */
		val LIGHT = UiTheme(
			id = "fancy_light",
			displayNameKey = "fancyminecraft.theme.fancy_light",
			lightTheme = true,
			backdrop = 0x100F172A,
			windowBg = 0xD6F1F5F9.toInt(),          // Slate-100 通透冷云白
			sidebarBg = 0xC4E8EEF5.toInt(),         // 微冷侧栏磨砂
			topbarBg = 0xE2F4F7FB.toInt(),
			cardBg = 0xB8FFFFFF.toInt(),            // 72% 通透瓷白微玻璃卡（与深色/午夜体系统一通透质感）
			cardHoverBg = 0xD4F1F5F9.toInt(),
			popoverBg = 0xF2FFFFFF.toInt(),
			controlBg = 0x99E2E8F0.toInt(),         // 60% 清透内凹冷灰槽
			controlHoverBg = 0xB8CBD5E1.toInt(),
			controlSurface = 0xD6FFFFFF.toInt(),    // 84% 轻盈凸起白玻璃面
			controlSurfaceHover = 0xEEFFFFFF.toInt(),
			tileBg = 0xB8F4F7FA.toInt(),
			canvasBg = 0xB8E6ECF4.toInt(),
			accent = 0xFF2563EB.toInt(),            // 饱满克制的现代皇家蓝
			accentHover = 0xFF1D4ED8.toInt(),
			accentSoft = 0x1F2563EB,
			focusRing = 0xFF2563EB.toInt(),
			switchOn = 0xFF10B981.toInt(),
			segmentThumb = 0xF0FFFFFF.toInt(),
			textPrimary = 0xFF0F172A.toInt(),       // Slate-900 深岩黑（绝不用刺眼 #000000）
			textSecondary = 0xFF475569.toInt(),     // Slate-600 次级灰
			textMuted = 0xFF6B7A90.toInt(),         // 柔和辅助灰（保留冷色相且提高半透底上的对比度）
			separator = 0x160F172A,
			border = 0x99CBD5E1.toInt(),            // 60% 轻透边缘高光
			borderStrong = 0xBD94A3B8.toInt(),      // 74% 清晰凸起控件边缘
			shadow = 0x300F172A,
			success = 0xFF10B981.toInt(),
			warning = 0xFFF59E0B.toInt(),
			danger = 0xFFEF4444.toInt(),
		)

		/** 预设 2：深色（纯净中性深炭灰通透微玻璃：零偏蓝塑料感，与任意游戏场景色温自然融合） */
		val DARK = UiTheme(
			id = "fancy_dark",
			displayNameKey = "fancyminecraft.theme.fancy_dark",
			lightTheme = false,
			backdrop = 0x1E0A0A0B,
			windowBg = 0xCC1C1C1E.toInt(),          // 纯净深炭底板（中性炭灰层级）
			sidebarBg = 0xB4161618.toInt(),         // 通透内敛侧栏
			topbarBg = 0xD61E1E20.toInt(),
			cardBg = 0x522A2A2D.toInt(),            // 32% 轻透中性炭灰分组玻璃卡（零蓝偏、零黑块）
			cardHoverBg = 0x7636363A.toInt(),
			popoverBg = 0xEC38383C.toInt(),         // 顶层悬浮气泡明度最高一级
			controlBg = 0x66161618.toInt(),         // 40% 轻透凹陷中性槽位（比卡片更深一级且通透）
			controlHoverBg = 0x80202023.toInt(),
			controlSurface = 0x84343438.toInt(),    // 52% 通透凸起中性炭灰交互面（比卡片更亮一级）
			controlSurfaceHover = 0xA2404045.toInt(),
			tileBg = 0xA6222225.toInt(),
			canvasBg = 0xB418181A.toInt(),
			accent = 0xFF3B82F6.toInt(),
			accentHover = 0xFF60A5FA.toInt(),
			accentSoft = 0x2E3B82F6,
			focusRing = 0xFF3B82F6.toInt(),
			switchOn = 0xFF10B981.toInt(),
			segmentThumb = 0xB846464B.toInt(),      // 清爽中性选中滑块（零蓝偏）
			textPrimary = 0xFFF5F5F7.toInt(),       // 柔白主文字
			textSecondary = 0xFFB4B4BA.toInt(),     // 纯净中性银灰次级文字
			textMuted = 0xFF86868D.toInt(),         // 退后元数据中性灰
			separator = 0x1EFFFFFF,                 // 极轻盈发丝分割线
			border = 0x3CFFFFFF,                    // 细腻柔和中性受光描边
			borderStrong = 0x5EFFFFFF,
			shadow = 0x52000000,
			success = 0xFF34D399.toInt(),
			warning = 0xFFFBBF24.toInt(),
			danger = 0xFFF87171.toInt(),
		)

		/** 预设 3：午夜（纯净极夜黑曜石通透微玻璃：比深色更深邃高对比，严格零偏蓝） */
		val MIDNIGHT = UiTheme(
			id = "fancy_midnight",
			displayNameKey = "fancyminecraft.theme.fancy_midnight",
			lightTheme = false,
			backdrop = 0x26050506,
			windowBg = 0xD60E0E10.toInt(),          // 纯净黑曜石底板（零偏蓝）
			sidebarBg = 0xBE09090B.toInt(),         // 深邃墨黑侧栏
			topbarBg = 0xE0111113.toInt(),
			cardBg = 0x541B1B1E.toInt(),            // 33% 轻透黑曜石微玻璃卡（彻底告别藏青蓝）
			cardHoverBg = 0x7826262A.toInt(),
			popoverBg = 0xEE2E2E32.toInt(),         // 顶层悬浮黑曜石浮窗明度最高一级
			controlBg = 0x6E0B0B0D.toInt(),         // 43% 深邃通透内凹槽
			controlHoverBg = 0x86151518.toInt(),
			controlSurface = 0x86252528.toInt(),    // 53% 轻盈通透中性炭黑凸起交互面
			controlSurfaceHover = 0xA4313136.toInt(),
			tileBg = 0xA6141417.toInt(),
			canvasBg = 0xB80C0C0E.toInt(),
			accent = 0xFF38BDF8.toInt(),
			accentHover = 0xFF7DD3FC.toInt(),
			accentSoft = 0x2E38BDF8,
			focusRing = 0xFF38BDF8.toInt(),
			switchOn = 0xFF10B981.toInt(),
			segmentThumb = 0xBC35353A.toInt(),      // 纯净中性黑曜石选中滑块（零藏青蓝）
			textPrimary = 0xFFF8F8FA.toInt(),
			textSecondary = 0xFFAEAEB5.toInt(),
			textMuted = 0xFF7E7E86.toInt(),
			separator = 0x1CFFFFFF,
			border = 0x36FFFFFF,
			borderStrong = 0x56FFFFFF,
			shadow = 0x5C000000,
			success = 0xFF34D399.toInt(),
			warning = 0xFFFBBF24.toInt(),
			danger = 0xFFF87171.toInt(),
		)
	}
}
