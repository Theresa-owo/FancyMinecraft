package net.theresa.fancymc.feature.gui.ingame

import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.CreditsAndAttributionScreen
import net.minecraft.client.gui.screens.DeathScreen
import net.minecraft.client.gui.screens.PauseScreen
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.WorldOptionsScreen
import net.minecraft.client.gui.screens.achievement.StatsScreen
import net.minecraft.client.gui.screens.packs.PackSelectionScreen
import net.theresa.fancymc.feature.gui.VanillaGuiConfig
import net.theresa.fancymc.feature.gui.shared.GuiTakeoverModule
import net.theresa.fancymc.mixin.accessor.CreditsAndAttributionScreenAccessor
import net.theresa.fancymc.mixin.accessor.DeathScreenAccessor
import net.theresa.fancymc.mixin.accessor.PackSelectionModelAccessor
import net.theresa.fancymc.mixin.accessor.PackSelectionScreenAccessor
import net.theresa.fancymc.mixin.accessor.PauseScreenAccessor
import net.theresa.fancymc.mixin.accessor.StatsScreenAccessor
import net.theresa.fancymc.mixin.accessor.WorldOptionsScreenAccessor
import net.theresa.fancymc.ui.ScreenAdapter

/**
 * 游戏内暂停、世界选项、资源包、死亡、统计与致谢领域接管模块。
 *
 * 受 [VanillaGuiConfig.enabled] 与 [VanillaGuiConfig.replaceIngameScreens] 联合开关控制；
 * 所有原版私有字段读取均通过只读 Mixin Accessor 完成。
 */
object IngameTakeoverModule : GuiTakeoverModule {
	override val moduleId: String = "ingame"

	fun isEnabled(): Boolean =
		VanillaGuiConfig.enabled && VanillaGuiConfig.replaceIngameScreens

	override fun createAdapters(): List<ScreenAdapter> = listOf(
		PauseScreenAdapter,
		WorldOptionsScreenAdapter,
		PackSelectionScreenAdapter,
		DeathScreenAdapter,
		StatsScreenAdapter,
		CreditsScreenAdapter,
	)

	/** 仅在显示完整暂停菜单时接管 [PauseScreen]；F3+Esc 无菜单暂停态保持原版通透提示。 */
	private object PauseScreenAdapter : ScreenAdapter {
		override val id: String = "vanilla_pause_screen"

		override fun matches(screen: Screen): Boolean {
			if (!isEnabled() || screen !is PauseScreen) return false
			return ((screen as Any) as PauseScreenAccessor).`fancymc$getShowPauseMenu`()
		}

		override fun createReplacement(original: Screen): Screen = FancyPauseScreen()
	}

	/** 接管 MC 26.3 [WorldOptionsScreen]（世界难度、游戏模式、游戏规则与局域网开放）。 */
	private object WorldOptionsScreenAdapter : ScreenAdapter {
		override val id: String = "vanilla_world_options_screen"

		override fun matches(screen: Screen): Boolean =
			isEnabled() && screen is WorldOptionsScreen

		override fun createReplacement(original: Screen): Screen {
			val accessor = (original as Any) as WorldOptionsScreenAccessor
			return FancyWorldOptionsScreen(
				lastScreen = accessor.`fancymc$getLastScreen`(),
				level = accessor.`fancymc$getLevel`(),
			)
		}
	}

	/** 接管 [PackSelectionScreen]（资源包与数据包双栏选择器），重绑安全模型防 NPE。 */
	private object PackSelectionScreenAdapter : ScreenAdapter {
		override val id: String = "vanilla_pack_selection_screen"

		override fun matches(screen: Screen): Boolean =
			isEnabled() && screen is PackSelectionScreen

		override fun createReplacement(original: Screen): Screen {
			val screenAcc = (original as Any) as PackSelectionScreenAccessor
			val modelAcc = (screenAcc.`fancymc$getModel`() as Any) as PackSelectionModelAccessor
			val fallbackParent = runCatching { Minecraft.getInstance().gui.screen() }.getOrNull()
			val packDir = screenAcc.`fancymc$getPackDir`()
			val repository = modelAcc.`fancymc$getRepository`()
			val output = modelAcc.`fancymc$getOutput`()
			// 关闭被替换原版 PackSelectionScreen 构造期已打开的 WatchService，防止 OS 句柄泄漏及 Windows 临时数据包目录删不掉
			runCatching { screenAcc.`fancymc$invokeCloseWatcher`() }
			return FancyPackSelectionScreen(
				title = original.title,
				repository = repository,
				output = output,
				packDir = packDir,
				fallbackParent = fallbackParent,
			)
		}
	}

	/** 接管 [DeathScreen]，完整保留 20 tick 防误触延迟与普通/极限分支。 */
	private object DeathScreenAdapter : ScreenAdapter {
		override val id: String = "vanilla_death_screen"

		override fun matches(screen: Screen): Boolean =
			isEnabled() && screen is DeathScreen

		override fun createReplacement(original: Screen): Screen {
			val accessor = (original as Any) as DeathScreenAccessor
			return FancyDeathScreen(
				causeOfDeath = accessor.`fancymc$getCauseOfDeath`(),
				hardcore = accessor.`fancymc$isHardcore`(),
				deathScore = accessor.`fancymc$getDeathScore`(),
				player = accessor.`fancymc$getPlayer`(),
			)
		}
	}

	/** 接管 [StatsScreen]，提供分段过滤与实时搜索统计视图。 */
	private object StatsScreenAdapter : ScreenAdapter {
		override val id: String = "vanilla_stats_screen"

		override fun matches(screen: Screen): Boolean =
			isEnabled() && screen is StatsScreen

		override fun createReplacement(original: Screen): Screen {
			val accessor = (original as Any) as StatsScreenAccessor
			return FancyStatsScreen(
				lastScreen = accessor.`fancymc$getLastScreen`(),
				stats = accessor.`fancymc$getStats`(),
			)
		}
	}

	/** 接管 [CreditsAndAttributionScreen]，保留演职员表与官方归属/许可外链确认。 */
	private object CreditsScreenAdapter : ScreenAdapter {
		override val id: String = "vanilla_credits_screen"

		override fun matches(screen: Screen): Boolean =
			isEnabled() && screen is CreditsAndAttributionScreen

		override fun createReplacement(original: Screen): Screen {
			val accessor = (original as Any) as CreditsAndAttributionScreenAccessor
			return FancyCreditsScreen(
				lastScreen = accessor.`fancymc$getLastScreen`(),
			)
		}
	}
}
