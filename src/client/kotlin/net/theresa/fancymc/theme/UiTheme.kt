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

		/** 预设 2：深色（Cool Slate 通透微玻璃层级：告别死黑砖块，背后毛玻璃光晕温柔透出） */
		val DARK = UiTheme(
			id = "fancy_dark",
			displayNameKey = "fancyminecraft.theme.fancy_dark",
			lightTheme = false,
			backdrop = 0x1E020617,
			windowBg = 0xCE161B24.toInt(),          // 深岩底板
			sidebarBg = 0xB811151D.toInt(),         // 内敛侧栏
			topbarBg = 0xDA181E28.toInt(),
			cardBg = 0x5E242D3C.toInt(),            // 37% 轻透冷岩蓝微玻璃（Lighter = Closer，彻底告别大黑块）
			cardHoverBg = 0x7E303C4F.toInt(),
			popoverBg = 0xEE3C485E.toInt(),         // 顶层悬浮气泡明度最高一级
			controlBg = 0x6A141A24.toInt(),         // 42% 轻透凹陷槽位（比卡片更深一级但完全透光）
			controlHoverBg = 0x821C2432.toInt(),
			controlSurface = 0x8A313C50.toInt(),    // 54% 通透凸起交互表面（比卡片更亮一级）
			controlSurfaceHover = 0xA63D4B63.toInt(),
			tileBg = 0xA41B2230.toInt(),
			canvasBg = 0xB8141924.toInt(),
			accent = 0xFF3B82F6.toInt(),
			accentHover = 0xFF60A5FA.toInt(),
			accentSoft = 0x2E3B82F6,
			focusRing = 0xFF3B82F6.toInt(),
			switchOn = 0xFF10B981.toInt(),
			segmentThumb = 0xB83C4961.toInt(),
			textPrimary = 0xFFF1F5F9.toInt(),       // Slate-100 柔和亮白
			textSecondary = 0xFFA5B4C8.toInt(),     // 略提亮的冷银灰，确保在通透微玻璃上轻松易读
			textMuted = 0xFF7B8CA3.toInt(),         // 退后元数据色（保持可读性）
			separator = 0x22CBD5E1,
			border = 0x5264748B.toInt(),            // 32% 细腻玻璃受光描边
			borderStrong = 0x7C8396B2.toInt(),
			shadow = 0x50020617,
			success = 0xFF34D399.toInt(),
			warning = 0xFFFBBF24.toInt(),
			danger = 0xFFF87171.toInt(),
		)

		/** 预设 3：午夜（Slate-950 深海黑曜石通透微玻璃：高纯度冷调景深阶梯） */
		val MIDNIGHT = UiTheme(
			id = "fancy_midnight",
			displayNameKey = "fancyminecraft.theme.fancy_midnight",
			lightTheme = false,
			backdrop = 0x24020617,
			windowBg = 0xD40B0F19.toInt(),          // Slate-950 黑曜石底板
			sidebarBg = 0xBE070A12.toInt(),
			topbarBg = 0xE00D121E.toInt(),
			cardBg = 0x62162033.toInt(),            // 38% 轻透午夜冷蓝微玻璃（无厚重死黑块）
			cardHoverBg = 0x82202E47.toInt(),
			popoverBg = 0xEE2C3D58.toInt(),         // 顶层悬浮黑曜石浮窗明度最高一级
			controlBg = 0x6E0A0F1C.toInt(),         // 43% 深邃通透内凹槽
			controlHoverBg = 0x8611192C.toInt(),
			controlSurface = 0x8C212F46.toInt(),    // 55% 轻盈通透凸起交互表面
			controlSurfaceHover = 0xA82D3E5C.toInt(),
			tileBg = 0xA6101828.toInt(),
			canvasBg = 0xB80A0F1B.toInt(),
			accent = 0xFF38BDF8.toInt(),
			accentHover = 0xFF7DD3FC.toInt(),
			accentSoft = 0x2E38BDF8,
			focusRing = 0xFF38BDF8.toInt(),
			switchOn = 0xFF10B981.toInt(),
			segmentThumb = 0xBA2A3B56.toInt(),
			textPrimary = 0xFFF8FAFC.toInt(),
			textSecondary = 0xFFA5B4C8.toInt(),
			textMuted = 0xFF7B8CA3.toInt(),
			separator = 0x20CBD5E1,
			border = 0x4D4C607E.toInt(),
			borderStrong = 0x76647896.toInt(),
			shadow = 0x58020617,
			success = 0xFF34D399.toInt(),
			warning = 0xFFFBBF24.toInt(),
			danger = 0xFFF87171.toInt(),
		)
	}
}
