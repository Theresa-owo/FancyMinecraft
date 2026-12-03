package net.theresa.fancymc

import com.google.gson.Gson
import net.theresa.fancymc.components.FancySlider
import net.theresa.fancymc.components.ToastManager
import net.theresa.fancymc.core.OverlayManager
import net.theresa.fancymc.core.Rect
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiInput
import net.theresa.fancymc.feature.gui.VanillaGuiConfig
import net.theresa.fancymc.feature.gui.VanillaGuiFeature
import net.theresa.fancymc.feature.gui.VanillaGuiSettings
import net.theresa.fancymc.feature.gui.ingame.PauseScreenLayout
import net.theresa.fancymc.feature.gui.multiplayer.PingTier
import net.theresa.fancymc.feature.gui.multiplayer.ServerConnectionState
import net.theresa.fancymc.feature.gui.multiplayer.ServerFilterItem
import net.theresa.fancymc.feature.gui.multiplayer.ServerListHelper
import net.theresa.fancymc.feature.gui.options.KeyBindConflictAnalyzer
import net.theresa.fancymc.feature.gui.options.KeyBindEntryData
import net.theresa.fancymc.feature.gui.options.LanguageEntryData
import net.theresa.fancymc.feature.gui.options.LanguageFilter
import net.theresa.fancymc.feature.gui.shared.FancyDialogScreen
import net.theresa.fancymc.feature.gui.shared.VanillaOptionBinder
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.theme.UiTheme
import net.theresa.fancymc.feature.gui.worlds.WorldListHelper
import net.theresa.fancymc.ui.GuiTakeoverRouter
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.ZoneOffset

/**
 * 全量原版 GUI 接管五大业务域与底座的回归单元测试。
 */
class VanillaGuiTakeoverTest {

	@Test
	fun allSixTakeoverDomainsRegisterCleanlyAndConfigIsBackwardCompatible() {
		VanillaGuiFeature.onInitialize()
		val adapters = GuiTakeoverRouter.registeredAdapters()
		val ids = adapters.map { it.id }
		assertEquals(ids.size, ids.toSet().size, "所有 GUI 接管适配器 ID 必须全局唯一")
		assertTrue(adapters.size >= 25, "全量接管应注册至少 25 个原版 Screen 适配器，实际=${adapters.size}")
		assertEquals(
			listOf("worlds", "options", "multiplayer", "ingame", "system"),
			VanillaGuiFeature.takeoverModules.map { it.moduleId },
		)

		val prev = VanillaGuiConfig.snapshot()
		try {
			val gson = Gson()
			// 模拟旧版仅有标题屏幕字段的 JSON，确认其余 5 组分域开关默认开启（向后兼容）
			val legacyJson = gson.fromJson("""{"enabled":true,"replaceTitleScreen":false}""", com.google.gson.JsonElement::class.java)
			VanillaGuiConfig.decodeAndApply(legacyJson, gson)
			assertTrue(VanillaGuiConfig.enabled)
			assertFalse(VanillaGuiConfig.replaceTitleScreen)
			assertTrue(VanillaGuiConfig.replaceWorldScreens)
			assertTrue(VanillaGuiConfig.replaceOptionsScreens)
			assertTrue(VanillaGuiConfig.replaceMultiplayerScreens)
			assertTrue(VanillaGuiConfig.replaceIngameScreens)
			assertTrue(VanillaGuiConfig.replaceSystemDialogs)

			// 完整读写往返校验
			VanillaGuiConfig.apply(
				VanillaGuiSettings(
					enabled = true,
					replaceTitleScreen = true,
					replaceWorldScreens = false,
					replaceOptionsScreens = true,
					replaceMultiplayerScreens = false,
					replaceIngameScreens = true,
					replaceSystemDialogs = false,
				),
			)
			val encoded = VanillaGuiConfig.encodeToJson(gson)
			VanillaGuiConfig.resetToDefaults()
			VanillaGuiConfig.decodeAndApply(encoded, gson)
			assertFalse(VanillaGuiConfig.replaceWorldScreens)
			assertTrue(VanillaGuiConfig.replaceOptionsScreens)
			assertFalse(VanillaGuiConfig.replaceMultiplayerScreens)
			assertTrue(VanillaGuiConfig.replaceIngameScreens)
			assertFalse(VanillaGuiConfig.replaceSystemDialogs)
		} finally {
			VanillaGuiConfig.apply(prev)
		}
	}

	@Test
	fun guiTakeoverRouterSafelyFallsBackToVanillaWhenAdapterThrows() {
		val original = "vanilla_screen_token"
		val fromMatchCrash = GuiTakeoverRouter.safeResolve(
			adapterId = "test_match_crash",
			original = original,
			matcher = { error("match failure") },
			factory = { "replacement" },
		)
		assertSame(original, fromMatchCrash, "匹配阶段异常必须安全回退原对象")

		val fromFactoryCrash = GuiTakeoverRouter.safeResolve(
			adapterId = "test_factory_crash",
			original = original,
			matcher = { true },
			factory = { error("factory failure") },
		)
		assertSame(original, fromFactoryCrash, "构造阶段异常必须安全回退原对象")

		val happyPath = GuiTakeoverRouter.safeResolve(
			adapterId = "test_ok",
			original = original,
			matcher = { true },
			factory = { "fancy_replacement" },
		)
		assertEquals("fancy_replacement", happyPath)
	}

	@Test
	fun vanillaOptionBinderStripsCaptionPrefixesCleanly() {
		assertEquals("90", VanillaOptionBinder.stripCaptionPrefix("FOV: 90", "FOV"))
		assertEquals("90", VanillaOptionBinder.stripCaptionPrefix("FOV:90", "FOV"))
		assertEquals("12 区块", VanillaOptionBinder.stripCaptionPrefix("渲染距离：12 区块", "渲染距离"))
		assertEquals("无限制", VanillaOptionBinder.stripCaptionPrefix("无限制", "最大帧率"))
	}

	@Test
	fun worldListHelperSortsFiltersAndValidatesCleanly() {
		val items = listOf(
			WorldListHelper.WorldSearchItem("survival_a", "主生存存档", 1_700_000_000_000L, "生存模式", "1.26.3"),
			WorldListHelper.WorldSearchItem("creative_lab", "红石实验室", 1_710_000_000_000L, "创造模式", "1.26.3"),
			WorldListHelper.WorldSearchItem("hardcore_run", "极限挑战", 1_705_000_000_000L, "极限模式", "1.26.3"),
		)
		val sorted = WorldListHelper.filterAndSort(items, "")
		assertEquals(listOf("creative_lab", "hardcore_run", "survival_a"), sorted.map { it.levelId })

		val filtered = WorldListHelper.filterAndSort(items, "红石 创造")
		assertEquals(listOf("creative_lab"), filtered.map { it.levelId })
		assertTrue(WorldListHelper.filterAndSort(items, "不存在的关键词").isEmpty())

		assertEquals("survival_a", WorldListHelper.formatWorldSubtitle("survival_a", 0L, ZoneOffset.UTC))
		assertTrue(WorldListHelper.formatWorldSubtitle("survival_a", 1_700_000_000_000L, ZoneOffset.UTC).contains(" · 2023-11-14"))
		assertFalse(WorldListHelper.validateWorldName("   "))
		assertTrue(WorldListHelper.validateWorldName("新世界"))
		assertEquals(75, WorldListHelper.formatPercent(0.754f))
		assertEquals("12 / 20", WorldListHelper.formatChunkCounter(10, 2, 20))
	}

	@Test
	fun serverListHelperClassifiesPingFiltersMovesAndSelectsCleanly() {
		assertEquals(PingTier.GOOD, ServerListHelper.classifyPingTier(ServerConnectionState.SUCCESSFUL, 35L))
		assertEquals(PingTier.FAIR, ServerListHelper.classifyPingTier(ServerConnectionState.SUCCESSFUL, 210L))
		assertEquals(PingTier.POOR, ServerListHelper.classifyPingTier(ServerConnectionState.SUCCESSFUL, 520L))
		assertEquals(PingTier.PINGING, ServerListHelper.classifyPingTier(ServerConnectionState.PINGING, -1L))
		assertEquals(PingTier.INCOMPATIBLE, ServerListHelper.classifyPingTier(ServerConnectionState.INCOMPATIBLE, 20L))
		assertEquals(PingTier.OFFLINE, ServerListHelper.classifyPingTier(ServerConnectionState.UNREACHABLE, -1L))

		assertEquals("Hello World", ServerListHelper.sanitizeSingleLineMotd("§aHello\n§lWorld  "))

		val list = listOf(
			ServerFilterItem(0, "Hypixel", "mc.hypixel.net", "SkyBlock & BedWars"),
			ServerFilterItem(1, "本地测试服", "127.0.0.1:25565", "Fabric 26.3"),
		)
		assertEquals(listOf(0), ServerListHelper.filterServers(list, "hypixel bedwars").map { it.index })
		assertEquals(listOf(1), ServerListHelper.filterServers(list, "127.0.0.1").map { it.index })

		assertNull(ServerListHelper.moveUpTargetIndex(0, 3))
		assertEquals(0, ServerListHelper.moveUpTargetIndex(1, 3))
		assertEquals(2, ServerListHelper.moveDownTargetIndex(1, 3))
		assertNull(ServerListHelper.moveDownTargetIndex(2, 3))
		assertEquals(1, ServerListHelper.selectionAfterDeletion(2, 2))
		assertEquals(-1, ServerListHelper.selectionAfterDeletion(0, 0))
	}

	@Test
	fun keyBindConflictAnalyzerDetectsDuplicatesAndIgnoresUnboundKeys() {
		val entries = listOf(
			KeyBindEntryData("key.forward", "前进", "key.keyboard.w", unbound = false, isDefault = true),
			KeyBindEntryData("key.custom", "自定义冲刺", "key.keyboard.w", unbound = false, isDefault = false),
			KeyBindEntryData("key.left", "向左移动", "key.keyboard.a", unbound = false, isDefault = true),
			KeyBindEntryData("key.debug.reload", "调试重载", "key.keyboard.a", unbound = false, isDefault = true),
			KeyBindEntryData("key.jump", "跳跃", "key.keyboard.space", unbound = false, isDefault = true),
			KeyBindEntryData("key.unused1", "未绑定1", "key.keyboard.unknown", unbound = true, isDefault = false),
			KeyBindEntryData("key.unused2", "未绑定2", "key.keyboard.unknown", unbound = true, isDefault = false),
		)
		val result = KeyBindConflictAnalyzer.analyzeEntries(entries)
		assertEquals(2, result.totalConflictingBindings)
		assertTrue(result.isConflicting("key.forward"))
		assertEquals(listOf("自定义冲刺"), result.conflictingNames("key.forward"))
		assertTrue(result.isConflicting("key.custom"))
		assertFalse(result.isConflicting("key.left"), "原版默认共存键不得误报冲突")
		assertFalse(result.isConflicting("key.debug.reload"), "原版默认共存键不得误报冲突")
		assertFalse(result.isConflicting("key.jump"))
		assertFalse(result.isConflicting("key.unused1"))
		assertFalse(result.isConflicting("key.unused2"))
	}

	@Test
	fun languageFilterMatchesCodeNameRegionWithPrefixPriority() {
		val entries = listOf(
			LanguageEntryData("en_us", "English", "US"),
			LanguageEntryData("zh_cn", "简体中文", "中国大陆"),
			LanguageEntryData("zh_tw", "繁體中文", "台灣"),
			LanguageEntryData("ja_jp", "日本語", "日本"),
		)
		assertEquals(listOf("zh_cn"), LanguageFilter.filter(entries, "zh_cn").map { it.code })
		assertEquals(listOf("zh_cn", "zh_tw"), LanguageFilter.filter(entries, "中文").map { it.code })
		assertEquals(listOf("ja_jp"), LanguageFilter.filter(entries, "日本").map { it.code })
		assertTrue(LanguageFilter.filter(entries, "不存在语言").isEmpty())
	}

	@Test
	fun pauseScreenLayoutMaintainsNonOverlappingGeometryAcrossResolutions() {
		val cases = listOf(800 to 450, 427 to 240, 320 to 240)
		for ((w, h) in cases) {
			val layout = PauseScreenLayout.compute(
				screenWidth = w,
				screenHeight = h,
				middleCount = 5,
				dockCount = 4,
				dockSeparatorBeforeIndex = 2,
			)
			assertTrue(layout.returnRect.y >= 4f, "返回游戏按钮不可越出顶边: $w×$h")
			assertTrue(layout.disconnectRect.bottom <= layout.dockRect.y + 4f, "退出按钮不应与底部 Dock 严重重叠: $w×$h")
			assertTrue(layout.dockRect.right <= w.toFloat(), "底部 Dock 不可越出右边: $w×$h")
			assertEquals(5, layout.middleRects.size)
			assertEquals(4, layout.dockButtonRects.size)
		}
	}

	@Test
	fun sliderCommitFiresOnlyOnReleaseAndWrappedTextInvalidatesCacheOnMutation() {
		var changeCount = 0
		var commitCount = 0
		var committedVal = -1f
		val slider = FancySlider(
			label = "渲染距离",
			min = 2f,
			max = 32f,
			value = 12f,
			step = 1f,
			onChanged = { changeCount++ },
			onCommit = { v ->
				commitCount++
				committedVal = v
			},
		)
		slider.layout(Rect(0f, 0f, 360f, 20f))
		val ctx = UiContext(
			rendererOrNull = null,
			theme = UiTheme.DARK,
			overlays = OverlayManager(),
			toasts = ToastManager(),
			deltaSeconds = 0.016f,
			mouseX = 240.0,
			mouseY = 10.0,
			screenWidth = 800,
			screenHeight = 500,
			reducedMotion = true,
			pointerAllowed = true,
			focusedNode = null,
		)
		assertTrue(slider.mouseClicked(ctx, 250.0, 10.0, UiInput.LEFT_BUTTON))
		assertTrue(slider.mouseDragged(ctx, 280.0, 10.0, UiInput.LEFT_BUTTON, 30.0, 0.0))
		assertEquals(0, commitCount, "拖动中途不得提前触发 onCommit 写盘")
		assertTrue(changeCount >= 1)
		assertTrue(slider.mouseReleased(ctx, 280.0, 10.0, UiInput.LEFT_BUTTON))
		assertEquals(1, commitCount, "松手时应精确触发一次 onCommit")
		assertEquals(slider.value, committedVal, 1e-4f)

		val wrapped = FancyDialogScreen.WrappedTextNode("短文本", style = TextStyle.BODY)
		val h1 = wrapped.measureHeight(180f)
		wrapped.text = "第一行\n第二行\n第三行\n第四行"
		val h2 = wrapped.measureHeight(180f)
		assertTrue(h2 > h1 * 2f, "WrappedTextNode 变更文本后必须失效缓存重新折行计算高度: h1=$h1, h2=$h2")
	}
}
