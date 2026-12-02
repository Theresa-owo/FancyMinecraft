package net.theresa.fancymc.theme

import net.theresa.fancymc.i18n.I18n

/**
 * FancyMinecraft 桌面端完整语义设计令牌（严格遵循 Refactoring UI 色彩与景深体系）。
 *
 * - **带色相饱和度的 Cool Slate 灰阶**：摒弃刺眼纯黑 `#000000` 与死灰，全系中性色注入微妙冷蓝岩灰饱和度；
 * - **物理深度明度阶梯（Lighter = Closer, Inset = Recessed）**：深色与午夜模式下，凸起控件亮于卡片表面，凹陷输入槽暗于卡片表面，并配合手工精选高光边替代泛白透明层；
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
		/** 预设 1：浅色（Tailwind Cool Slate 冰霜灰底 + 纯净白卡 + 温润深岩灰排版，零纯黑刺眼感） */
		val LIGHT = UiTheme(
			id = "fancy_light",
			displayNameKey = "fancyminecraft.theme.fancy_light",
			lightTheme = true,
			backdrop = 0x100F172A,
			windowBg = 0xD6F1F5F9.toInt(),          // Slate-100 通透冷云白
			sidebarBg = 0xC4E8EEF5.toInt(),         // 微冷侧栏磨砂
			topbarBg = 0xE2F4F7FB.toInt(),
			cardBg = 0xF7FFFFFF.toInt(),            // 纯净高对比白卡（靠色阶与柔和双层偏移阴影浮起）
			cardHoverBg = 0xFFF1F5F9.toInt(),       // Slate-100
			popoverBg = 0xFAFFFFFF.toInt(),
			controlBg = 0xFFEDF2F7.toInt(),         // 清透内凹冷灰槽（摒弃透明脏黑）
			controlHoverBg = 0xFFE2E8F0.toInt(),    // Slate-200
			controlSurface = 0xFFFFFFFF.toInt(),    // 凸起按钮纯白亮面
			controlSurfaceHover = 0xFFF8FAFC.toInt(),
			tileBg = 0xFFF4F7FA.toInt(),
			canvasBg = 0xFFE6ECF4.toInt(),
			accent = 0xFF2563EB.toInt(),            // 饱满克制的现代皇家蓝
			accentHover = 0xFF1D4ED8.toInt(),
			accentSoft = 0x1F2563EB,
			focusRing = 0xFF2563EB.toInt(),
			switchOn = 0xFF10B981.toInt(),
			segmentThumb = 0xFFFFFFFF.toInt(),
			textPrimary = 0xFF0F172A.toInt(),       // Slate-900 深岩黑（绝不用刺眼 #000000）
			textSecondary = 0xFF475569.toInt(),     // Slate-600 次级灰
			textMuted = 0xFF7B899D.toInt(),         // 柔和辅助灰（保留冷色相）
			separator = 0x160F172A,                 // 极克制行间微线（Use fewer/subtler borders）
			border = 0xDCE2E8F0.toInt(),            // Slate-200 轻柔收边
			borderStrong = 0xF0CBD5E1.toInt(),      // Slate-300 清晰凸起控件边缘
			shadow = 0x380F172A,                    // 注入冷蓝底色的柔和投影（摒弃纯黑脏影）
			success = 0xFF10B981.toInt(),
			warning = 0xFFF59E0B.toInt(),
			danger = 0xFFEF4444.toInt(),
		)

		/** 预设 2：深色（Cool Slate 岩灰层级：底板暗 -> 卡片中 -> 凸起按钮亮 / 凹陷输入槽更暗） */
		val DARK = UiTheme(
			id = "fancy_dark",
			displayNameKey = "fancyminecraft.theme.fancy_dark",
			lightTheme = false,
			backdrop = 0x1E020617,
			windowBg = 0xCE161B24.toInt(),          // 深岩底板
			sidebarBg = 0xB811151D.toInt(),         // 内敛侧栏
			topbarBg = 0xDA181E28.toInt(),
			cardBg = 0xD8212733.toInt(),            // 浮起一层卡片（Lighter = Closer）
			cardHoverBg = 0xE62A3241.toInt(),
			popoverBg = 0xF4343E50.toInt(),         // 顶层悬浮菜单最接近观察者，明度最高一级
			controlBg = 0xE6151922.toInt(),         // 凹陷槽位比卡片更深一级（Inset Well）
			controlHoverBg = 0xEB1B212D.toInt(),
			controlSurface = 0xF22E3646.toInt(),    // 凸起按钮比卡片更亮一级（Raised Element）
			controlSurfaceHover = 0xF5384255.toInt(),
			tileBg = 0xDE1A202B.toInt(),
			canvasBg = 0xFF131720.toInt(),
			accent = 0xFF3B82F6.toInt(),
			accentHover = 0xFF60A5FA.toInt(),
			accentSoft = 0x2E3B82F6,
			focusRing = 0xFF3B82F6.toInt(),
			switchOn = 0xFF10B981.toInt(),
			segmentThumb = 0xFF364052.toInt(),
			textPrimary = 0xFFF1F5F9.toInt(),       // Slate-100 柔和亮白
			textSecondary = 0xFF94A3B8.toInt(),     // Slate-400 冷银灰
			textMuted = 0xFF64748B.toInt(),         // Slate-500 退后元数据色
			separator = 0x1A94A3B8,
			border = 0xCC2E3748.toInt(),
			borderStrong = 0xE6414D63.toInt(),
			shadow = 0x76020617,
			success = 0xFF34D399.toInt(),
			warning = 0xFFFBBF24.toInt(),
			danger = 0xFFF87171.toInt(),
		)

		/** 预设 3：午夜（Slate-950 深海黑曜石：高纯度冷调景深阶梯） */
		val MIDNIGHT = UiTheme(
			id = "fancy_midnight",
			displayNameKey = "fancyminecraft.theme.fancy_midnight",
			lightTheme = false,
			backdrop = 0x24020617,
			windowBg = 0xD40B0F19.toInt(),          // Slate-950 黑曜石底板
			sidebarBg = 0xBE070A12.toInt(),
			topbarBg = 0xE00D121E.toInt(),
			cardBg = 0xDE131A29.toInt(),            // 浮起黑曜石卡片
			cardHoverBg = 0xEA1B2438.toInt(),
			popoverBg = 0xF425334A.toInt(),         // 顶层悬浮黑曜石浮窗明度最高一级
			controlBg = 0xEC090D16.toInt(),         // 深邃内凹输入槽
			controlHoverBg = 0xF00E1422.toInt(),
			controlSurface = 0xF21E293B.toInt(),    // Slate-800 凸起交互表面
			controlSurfaceHover = 0xF628354C.toInt(),
			tileBg = 0xE40F1523.toInt(),
			canvasBg = 0xFF080C15.toInt(),
			accent = 0xFF38BDF8.toInt(),
			accentHover = 0xFF7DD3FC.toInt(),
			accentSoft = 0x2E38BDF8,
			focusRing = 0xFF38BDF8.toInt(),
			switchOn = 0xFF10B981.toInt(),
			segmentThumb = 0xFF263349.toInt(),
			textPrimary = 0xFFF8FAFC.toInt(),
			textSecondary = 0xFF94A3B8.toInt(),
			textMuted = 0xFF64748B.toInt(),
			separator = 0x1894A3B8,
			border = 0xCC1E293B.toInt(),
			borderStrong = 0xE6334155.toInt(),
			shadow = 0x82020617.toInt(),
			success = 0xFF34D399.toInt(),
			warning = 0xFFFBBF24.toInt(),
			danger = 0xFFF87171.toInt(),
		)
	}
}
