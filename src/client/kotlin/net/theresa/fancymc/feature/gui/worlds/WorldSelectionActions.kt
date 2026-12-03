package net.theresa.fancymc.feature.gui.worlds

import com.mojang.blaze3d.platform.NativeImage
import it.unimi.dsi.fastutil.booleans.BooleanConsumer
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.toasts.SystemToast
import net.minecraft.client.gui.screens.AlertScreen
import net.minecraft.client.gui.screens.ConfirmScreen
import net.minecraft.client.gui.screens.FaviconTexture
import net.minecraft.client.gui.screens.GenericMessageScreen
import net.minecraft.client.gui.screens.NoticeWithLinkScreen
import net.minecraft.client.gui.screens.ProgressScreen
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen
import net.minecraft.client.gui.screens.worldselection.EditWorldScreen
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen
import net.minecraft.client.renderer.RenderPipelines
import net.minecraft.network.chat.CommonComponents
import net.minecraft.network.chat.Component
import net.minecraft.world.level.storage.LevelResource
import net.minecraft.world.level.storage.LevelSummary
import net.minecraft.world.level.validation.ContentValidationException
import net.theresa.fancymc.core.Rect
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.render.ColorUtil
import net.theresa.fancymc.theme.UiTokens
import org.slf4j.LoggerFactory
import java.io.IOException
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.attribute.BasicFileAttributes

/**
 * 单人世界核心操作桥接器（进入、新建、编辑、重建、确认删除）。
 *
 * 与原版 [net.minecraft.client.gui.screens.worldselection.WorldSelectionList.WorldListEntry]
 * 保持完全一致的锁管理、符号链接安全校验、异常兜底与屏幕返回链路。
 */
internal object WorldSelectionActions {
	private val LOGGER = LoggerFactory.getLogger("FancyMinecraft/WorldActions")

	fun joinWorld(minecraft: Minecraft, summary: LevelSummary, parentScreen: Screen?) {
		if (!summary.primaryActionActive()) return
		if (summary is LevelSummary.SymlinkLevelSummary) {
			minecraft.gui.setScreen(
				NoticeWithLinkScreen.createWorldSymlinkWarningScreen { returnToList(minecraft, parentScreen) },
			)
			return
		}
		minecraft.createWorldOpenFlows().openWorld(summary.levelId) {
			returnToList(minecraft, parentScreen)
		}
	}

	fun openCreateWorld(minecraft: Minecraft, parentScreen: Screen?) {
		CreateWorldScreen.openFresh(minecraft) {
			returnToList(minecraft, parentScreen)
		}
	}

	fun editWorld(minecraft: Minecraft, summary: LevelSummary, parentScreen: Screen?) {
		if (!summary.canEdit()) return
		queueLoadScreen(minecraft)
		val levelId = summary.levelId
		val access = try {
			minecraft.levelSource.validateAndCreateAccess(levelId)
		} catch (e: ContentValidationException) {
			LOGGER.warn("{}", e.message)
			minecraft.gui.setScreen(
				NoticeWithLinkScreen.createWorldSymlinkWarningScreen { returnToList(minecraft, parentScreen) },
			)
			return
		} catch (e: IOException) {
			LOGGER.error("访问世界 '{}' 失败", levelId, e)
			SystemToast.onWorldAccessFailure(minecraft, levelId)
			returnToList(minecraft, parentScreen)
			return
		}

		val editScreen = try {
			EditWorldScreen.create(minecraft, access) { _ ->
				access.safeClose()
				returnToList(minecraft, parentScreen)
			}
		} catch (e: Exception) {
			access.safeClose()
			LOGGER.error("读取世界 '{}' 数据失败", levelId, e)
			SystemToast.onWorldAccessFailure(minecraft, levelId)
			returnToList(minecraft, parentScreen)
			return
		}
		minecraft.gui.setScreen(editScreen)
	}

	fun recreateWorld(minecraft: Minecraft, summary: LevelSummary, parentScreen: Screen?) {
		if (!summary.canRecreate()) return
		queueLoadScreen(minecraft)
		try {
			minecraft.levelSource.validateAndCreateAccess(summary.levelId).use { access ->
				val pair = minecraft.createWorldOpenFlows().recreateWorldData(access)
				val levelSettings = pair.first
				val creationContext = pair.second
				val tempPacksDir = CreateWorldScreen.createTempDataPackDirFromExistingWorld(
					access.getLevelPath(LevelResource.DATAPACK_DIR),
					minecraft,
				)
				creationContext.validate()
				if (creationContext.options().isOldCustomizedWorld) {
					minecraft.gui.setScreen(
						ConfirmScreen(
							BooleanConsumer { confirmed ->
								if (confirmed) {
									minecraft.gui.setScreen(
										CreateWorldScreen.createFromExisting(
											minecraft,
											{ returnToList(minecraft, parentScreen) },
											levelSettings,
											creationContext,
											tempPacksDir,
										),
									)
								} else {
									returnToList(minecraft, parentScreen)
								}
							},
							Component.translatable("selectWorld.recreate.customized.title"),
							Component.translatable("selectWorld.recreate.customized.text"),
							CommonComponents.GUI_PROCEED,
							CommonComponents.GUI_CANCEL,
						),
					)
				} else {
					minecraft.gui.setScreen(
						CreateWorldScreen.createFromExisting(
							minecraft,
							{ returnToList(minecraft, parentScreen) },
							levelSettings,
							creationContext,
							tempPacksDir,
						),
					)
				}
			}
		} catch (e: ContentValidationException) {
			LOGGER.warn("{}", e.message)
			minecraft.gui.setScreen(
				NoticeWithLinkScreen.createWorldSymlinkWarningScreen { returnToList(minecraft, parentScreen) },
			)
		} catch (e: Exception) {
			LOGGER.error("重建世界 '{}' 失败", summary.levelId, e)
			minecraft.gui.setScreen(
				AlertScreen(
					{ returnToList(minecraft, parentScreen) },
					Component.translatable("selectWorld.recreate.error.title"),
					Component.translatable("selectWorld.recreate.error.text"),
				),
			)
		}
	}

	fun confirmDeleteWorld(minecraft: Minecraft, summary: LevelSummary, parentScreen: Screen?) {
		if (!summary.canDelete()) return
		minecraft.gui.setScreen(
			ConfirmScreen(
				BooleanConsumer { confirmed ->
					if (confirmed) {
						minecraft.gui.setScreen(ProgressScreen(true))
						doDeleteWorld(minecraft, summary.levelId)
					}
					returnToList(minecraft, parentScreen)
				},
				Component.translatable("selectWorld.deleteQuestion"),
				Component.translatable("selectWorld.deleteWarning", summary.levelName),
				Component.translatable("selectWorld.deleteButton"),
				CommonComponents.GUI_CANCEL,
			),
		)
	}

	private fun doDeleteWorld(minecraft: Minecraft, levelId: String) {
		try {
			minecraft.levelSource.createAccess(levelId).use { access ->
				access.deleteLevel()
			}
		} catch (e: IOException) {
			LOGGER.error("删除世界 '{}' 失败", levelId, e)
			SystemToast.onWorldDeleteFailure(minecraft, levelId)
		}
	}

	private fun queueLoadScreen(minecraft: Minecraft) {
		minecraft.setScreenAndShow(GenericMessageScreen(Component.translatable("selectWorld.data_read")))
	}

	private fun returnToList(minecraft: Minecraft, parentScreen: Screen?) {
		minecraft.gui.setScreen(SelectWorldScreen(parentScreen ?: net.minecraft.client.gui.screens.TitleScreen()))
	}
}

/**
 * 世界列表缩略图动态纹理缓存（带符号链接安全验证与统一释放，零 GPU 纹理泄漏）。
 */
internal class WorldIconCache : AutoCloseable {
	private val textures = HashMap<String, FaviconTexture>()

	operator fun get(levelId: String): FaviconTexture? = textures[levelId]

	fun rebuild(minecraft: Minecraft, summaries: List<LevelSummary>) {
		clear()
		for (summary in summaries) {
			val iconPath = validateIconPath(minecraft, summary.icon) ?: continue
			val tex = FaviconTexture.forWorld(minecraft.textureManager, summary.levelId)
			try {
				Files.newInputStream(iconPath).use { stream ->
					tex.upload(NativeImage.read(stream))
				}
				textures[summary.levelId] = tex
			} catch (e: Throwable) {
				LOGGER.warn("加载世界 '{}' 缩略图失败，回退矢量图标", summary.levelId, e)
				runCatching { tex.close() }
			}
		}
	}

	fun createDrawer(
		favicon: FaviconTexture,
		guiSupplier: () -> GuiGraphicsExtractor?,
	): (UiContext, Rect) -> Unit = { ctx, rect ->
		val gui = guiSupplier()
		val r = ctx.renderer
		val t = ctx.theme
		if (gui != null && !favicon.isClosed) {
			val sz = rect.width.toInt().coerceAtLeast(1)
			gui.blit(
				RenderPipelines.GUI_TEXTURED,
				favicon.textureLocation(),
				rect.x.toInt(),
				rect.y.toInt(),
				0f,
				0f,
				sz,
				sz,
				sz,
				sz,
			)
			r.drawSquircleBorder(
				rect.x,
				rect.y,
				rect.width,
				rect.height,
				4f,
				UiTokens.BORDER_HAIRLINE,
				ColorUtil.withAlpha(t.borderStrong, 150),
			)
		}
	}

	fun clear() {
		for (tex in textures.values) {
			if (!tex.isClosed) {
				runCatching { tex.close() }
			}
		}
		textures.clear()
	}

	override fun close() {
		clear()
	}

	private fun validateIconPath(minecraft: Minecraft, path: Path?): Path? {
		if (path == null) return null
		return runCatching {
			var attrs = Files.readAttributes(path, BasicFileAttributes::class.java, LinkOption.NOFOLLOW_LINKS)
			if (attrs.isSymbolicLink) {
				val issues = minecraft.directoryValidator().validateSymlink(path)
				if (issues.isNotEmpty()) return null
				attrs = Files.readAttributes(path, BasicFileAttributes::class.java)
			}
			if (attrs.isRegularFile) path else null
		}.getOrNull()
	}

	companion object {
		private val LOGGER = LoggerFactory.getLogger("FancyMinecraft/WorldIcons")
	}
}
