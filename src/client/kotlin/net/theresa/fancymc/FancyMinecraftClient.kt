package net.theresa.fancymc

import com.mojang.blaze3d.platform.InputConstants
import com.mojang.brigadier.Command
import net.fabricmc.api.ClientModInitializer
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback
import net.fabricmc.fabric.api.client.command.v2.ClientCommands
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper
import net.minecraft.client.KeyMapping
import net.minecraft.client.Minecraft
import net.minecraft.resources.Identifier
import net.theresa.fancymc.config.FancyConfig
import net.theresa.fancymc.feature.FeatureBootstrap
import net.theresa.fancymc.feature.FeatureRegistry
import net.theresa.fancymc.font.HdTextPipeline
import net.theresa.fancymc.hub.FancyHudHost
import net.theresa.fancymc.hub.FancyManagerScreen
import net.theresa.fancymc.render.UiShaders
import net.theresa.fancymc.ui.GuiTakeoverRouter
import org.slf4j.LoggerFactory

/**
 * FancyMinecraft 客户端模组初始化入口（Kotlin Adapter）。
 *
 * 启动顺序：
 * 1. 注册自定义 GPU 渲染管线（4-Phase 高清字体、解析式超椭圆 SDF、局部毛玻璃/云母材质）；
 * 2. 通过 [FeatureBootstrap] 注册全部插件化游戏子功能模块；
 * 3. 加载 Schema v2 模块化持久化配置并分发至主题与各子功能；
 * 4. 初始化所有已注册子功能生命周期；
 * 5. 注册 `Right Shift` 快捷键、`/fancymc` 客户端命令与统一 HUD/通知宿主 [FancyHudHost]。
 */
object FancyMinecraftClient : ClientModInitializer {
	private val LOGGER = LoggerFactory.getLogger("FancyMinecraft")
	private val KEY_CATEGORY = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("fancyminecraft", "general"))
	private lateinit var openManagerKey: KeyMapping

	override fun onInitializeClient() {
		// 1. 预注册自定义 RenderPipeline
		HdTextPipeline.ensureRegistered()
		UiShaders.ensureRegistered()

		// 2. 注册所有插件化游戏子功能（须在加载配置前完成，以便配置按命名空间解码分发）
		FeatureBootstrap.ensureRegistered()

		// 3. 加载本地配置并应用至系统主题与所有子功能
		FancyConfig.load(Minecraft.getInstance().gameDirectory.toPath())
		FancyConfig.applyToRuntime()

		// 4. 初始化所有子功能引擎并绑定管理系统界面工厂
		GuiTakeoverRouter.setManagerScreenFactory { parent -> FancyManagerScreen(parent) }
		FeatureRegistry.initializeAll()

		// 5. 注册打开管理界面热键、命令与统一 HUD 宿主
		openManagerKey = KeyMappingHelper.registerKeyMapping(
			KeyMapping(
				"key.fancyminecraft.open_manager",
				InputConstants.Type.KEYBOARD,
				InputConstants.KEY_RSHIFT,
				KEY_CATEGORY,
			),
		)

		FancyHudHost.register()

		ClientTickEvents.END_CLIENT_TICK.register { client ->
			while (openManagerKey.consumeClick()) {
				toggleManagerScreen(client)
			}
			FeatureRegistry.tickEnabled(client)
		}

		ClientCommandRegistrationCallback.EVENT.register { dispatcher, _ ->
			dispatcher.register(
				ClientCommands.literal("fancymc").executes { ctx ->
					val client = ctx.source.client
					client.execute { toggleManagerScreen(client) }
					Command.SINGLE_SUCCESS
				},
			)
		}

		LOGGER.info("FancyMinecraft client initialized (${FeatureRegistry.all().size} features registered).")
	}

	private fun toggleManagerScreen(client: Minecraft) {
		val current = client.gui.screen()
		if (current is FancyManagerScreen) {
			current.onClose()
		} else {
			client.gui.setScreen(FancyManagerScreen(current))
		}
	}
}
