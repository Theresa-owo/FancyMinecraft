package net.theresa.fancymc

import com.mojang.blaze3d.platform.InputConstants
import com.mojang.brigadier.Command
import net.fabricmc.api.ClientModInitializer
import net.fabricmc.fabric.api.client.command.v2.ClientCommands
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper
import net.minecraft.client.KeyMapping
import net.minecraft.client.Minecraft
import net.minecraft.resources.Identifier
import net.theresa.fancymc.config.FancyConfig
import net.theresa.fancymc.demo.DemoHudOverlay
import net.theresa.fancymc.demo.FancyDemoScreen
import net.theresa.fancymc.font.HdFontEngine
import net.theresa.fancymc.font.HdTextPipeline
import net.theresa.fancymc.render.UiShaders
import org.slf4j.LoggerFactory

/**
 * FancyMinecraft 客户端模组初始化入口（Kotlin Adapter）。
 *
 * 初始化顺序：
 * 1. 首先预注册 `fancyminecraft:pipeline/hd_text` 专属着色器管线；
 * 2. 加载持久化配置并应用至主题、字体、模糊与 HUD 各子系统；
 * 3. 初始化 FreeType 4-Phase 亚像素双轨字体引擎；
 * 4. 注册 `Right Shift` 热键、`/fancymc` 客户端命令及游戏内 HUD 小组件。
 */
object FancyMinecraftClient : ClientModInitializer {
	private val LOGGER = LoggerFactory.getLogger("FancyMinecraft")
	private val KEY_CATEGORY = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("fancyminecraft", "general"))
	private lateinit var openWorkbenchKey: KeyMapping

	override fun onInitializeClient() {
		// 1. 最早阶段注册自定义 RenderPipeline（高清字体、解析式超椭圆 SDF、局部毛玻璃/云母材质）
		HdTextPipeline.ensureRegistered()
		UiShaders.ensureRegistered()

		// 2. 加载本地 JSON 配置与初始化运行期各模块状态
		FancyConfig.load(Minecraft.getInstance().gameDirectory.toPath())
		FancyConfig.applyToRuntime()

		// 3. 启动 4-Phase 亚像素高清字体引擎
		HdFontEngine.ensureInitialized()

		// 4. 注册热键 (默认 Right Shift) 与游戏内 HUD 小组件
		openWorkbenchKey = KeyMappingHelper.registerKeyMapping(
			KeyMapping(
				"key.fancyminecraft.open_workbench",
				InputConstants.Type.KEYBOARD,
				InputConstants.KEY_RSHIFT,
				KEY_CATEGORY,
			),
		)

		DemoHudOverlay.register()

		ClientTickEvents.END_CLIENT_TICK.register { client ->
			while (openWorkbenchKey.consumeClick()) {
				openWorkbench(client)
			}
		}

		ClientCommandRegistrationCallback.EVENT.register { dispatcher, _ ->
			dispatcher.register(
				ClientCommands.literal("fancymc").executes { ctx ->
					val client = ctx.source.client
					client.execute { openWorkbench(client) }
					Command.SINGLE_SUCCESS
				},
			)
		}

		LOGGER.info("FancyMinecraft client initialized (Fancy Desktop Workbench + GPU SDF + 4-Phase HD Fonts).")
	}

	private fun openWorkbench(client: Minecraft) {
		val current = client.gui.screen()
		if (current is FancyDemoScreen) {
			current.onClose()
		} else {
			client.gui.setScreen(FancyDemoScreen(current))
		}
	}
}
