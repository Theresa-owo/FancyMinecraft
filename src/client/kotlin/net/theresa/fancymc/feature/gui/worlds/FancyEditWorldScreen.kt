package net.theresa.fancymc.feature.gui.worlds

import com.mojang.blaze3d.Blaze3D
import it.unimi.dsi.fastutil.booleans.BooleanConsumer
import net.minecraft.client.gui.components.toasts.SystemToast
import net.minecraft.client.gui.screens.BackupConfirmScreen
import net.minecraft.client.gui.screens.worldselection.EditWorldScreen
import net.minecraft.client.gui.screens.worldselection.OptimizeWorldScreen
import net.minecraft.network.chat.CommonComponents
import net.minecraft.network.chat.Component
import net.minecraft.util.FileUtil
import net.minecraft.world.level.storage.LevelResource
import net.minecraft.world.level.storage.LevelStorageSource
import net.theresa.fancymc.components.FancyButton
import net.theresa.fancymc.components.ToastManager
import net.theresa.fancymc.core.UiNode
import net.theresa.fancymc.dsl.UiBuilder
import net.theresa.fancymc.feature.gui.shared.FancyWindowScreen
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.render.UiIcon
import org.slf4j.LoggerFactory
import java.nio.file.Files

/**
 * 原版编辑世界界面（[EditWorldScreen]）的毛玻璃窗体接管。
 *
 * 复用原版 [LevelStorageSource.LevelStorageAccess] 与 [BooleanConsumer] 回调，
 * 提供重命名、制作备份、打开世界/备份目录、重置图标与优化世界完整流程，
 * 并严格保证退出或异常路径均准确触发回调，防止存档目录锁泄漏。
 */
class FancyEditWorldScreen(
	private val levelAccess: LevelStorageSource.LevelStorageAccess,
	private val callback: BooleanConsumer,
) : FancyWindowScreen(Component.translatable("selectWorld.edit.title"), parentScreen = null) {

	override val maxWindowWidth: Float = 472f
	override val maxWindowHeight: Float = 360f

	private var worldName: String = runCatching { levelAccess.fixAndGetSummary().levelName }
		.getOrElse { levelAccess.levelId }
	private var hasCustomIcon: Boolean = checkIconPresent()
	private var saveButton: FancyButton? = null
	private var callbackDispatched: Boolean = false
	private var suspendedForChildFlow: Boolean = false

	/** 编辑世界由调用方 callback 负责关闭锁并切换界面，关闭时直接生效。 */
	override fun useExitAnimation(): Boolean = false

	override fun onInitContent() {
		suspendedForChildFlow = false
		super.onInitContent()
	}

	override fun headerSubtitle(): String = levelAccess.levelId

	override fun buildBody(root: UiBuilder) {
		root.section(header = I18n.tr("fancyminecraft.gui.worlds.edit_section_info")) {
			val field = textField(
				value = worldName,
				label = Component.translatable("selectWorld.enterName").string,
				onChanged = { next ->
					worldName = next
					saveButton?.enabled = WorldListHelper.validateWorldName(next)
				},
			)
			field.onSubmit = {
				if (WorldListHelper.validateWorldName(worldName)) {
					saveAndClose()
				}
			}
		}

		root.section(header = I18n.tr("fancyminecraft.gui.worlds.edit_section_files")) {
			navRow(
				title = Component.translatable("selectWorld.edit.backup").string,
				icon = UiIcon.COPY,
			) {
				makeBackup()
			}
			navRow(
				title = Component.translatable("selectWorld.edit.openFolder").string,
				icon = UiIcon.FOLDER,
			) {
				openWorldFolder()
			}
			navRow(
				title = Component.translatable("selectWorld.edit.backupFolder").string,
				icon = UiIcon.EXTERNAL_LINK,
			) {
				openBackupsFolder()
			}
		}

		root.section(header = I18n.tr("fancyminecraft.gui.worlds.edit_section_maintenance")) {
			val iconStatus = I18n.tr(
				if (hasCustomIcon) "fancyminecraft.gui.worlds.icon_custom"
				else "fancyminecraft.gui.worlds.icon_none",
			)
			navRow(
				title = Component.translatable("selectWorld.edit.resetIcon").string,
				value = iconStatus,
				icon = UiIcon.REFRESH,
			) {
				resetWorldIcon()
			}
			navRow(
				title = Component.translatable("selectWorld.edit.optimize").string,
				icon = UiIcon.SLIDERS,
			) {
				openOptimizeConfirm()
			}
		}
	}

	override fun buildFooter(left: MutableList<UiNode>, right: MutableList<UiNode>) {
		right.add(
			FancyButton(
				text = CommonComponents.GUI_CANCEL.string,
				variant = FancyButton.Variant.PLAIN,
			) {
				finishWithResult(false)
			},
		)
		val saveBtn = FancyButton(
			text = Component.translatable("selectWorld.edit.save").string,
			variant = FancyButton.Variant.FILLED,
			leadingIcon = UiIcon.CHECK,
		) {
			saveAndClose()
		}.apply {
			enabled = WorldListHelper.validateWorldName(worldName)
		}
		saveButton = saveBtn
		right.add(saveBtn)
	}

	private fun checkIconPresent(): Boolean =
		levelAccess.iconFile.filter { Files.isRegularFile(it) }.isPresent

	private fun saveAndClose() {
		if (!WorldListHelper.validateWorldName(worldName)) return
		try {
			levelAccess.renameLevel(worldName.trim())
		} catch (e: Exception) {
			LOGGER.error("重命名世界 '{}' 失败", levelAccess.levelId, e)
			SystemToast.onWorldAccessFailure(minecraft, levelAccess.levelId)
		}
		finishWithResult(true)
	}

	private fun makeBackup() {
		suspendedForChildFlow = true
		EditWorldScreen.makeBackupAndShowToast(levelAccess)
			.whenCompleteAsync({ succeeded, error ->
				suspendedForChildFlow = false
				if (error != null) {
					LOGGER.error("制作世界 '{}' 备份失败", levelAccess.levelId, error)
					finishWithResult(false)
				} else {
					finishWithResult(succeeded != true)
				}
			}, minecraft)
	}

	private fun openWorldFolder() {
		runCatching {
			Blaze3D.openPath(levelAccess.getLevelPath(LevelResource.ROOT))
		}.onSuccess {
			toasts.push(
				I18n.tr("fancyminecraft.gui.worlds.folder_opened_title"),
				levelAccess.levelId,
				ToastManager.ToastType.INFO,
			)
		}.onFailure { err ->
			LOGGER.warn("无法打开世界文件夹 '{}'", levelAccess.levelId, err)
			toasts.push(
				I18n.tr("fancyminecraft.gui.worlds.folder_open_failed"),
				err.message ?: levelAccess.levelId,
				ToastManager.ToastType.WARNING,
			)
		}
	}

	private fun openBackupsFolder() {
		runCatching {
			val backupDir = minecraft.levelSource.backupPath
			FileUtil.createDirectoriesSafe(backupDir)
			Blaze3D.openPath(backupDir)
		}.onSuccess {
			toasts.push(
				I18n.tr("fancyminecraft.gui.worlds.folder_opened_title"),
				Component.translatable("selectWorld.edit.backupFolder").string,
				ToastManager.ToastType.INFO,
			)
		}.onFailure { err ->
			LOGGER.warn("无法打开备份文件夹", err)
			toasts.push(
				I18n.tr("fancyminecraft.gui.worlds.folder_open_failed"),
				err.message ?: "",
				ToastManager.ToastType.WARNING,
			)
		}
	}

	private fun resetWorldIcon() {
		if (!hasCustomIcon) {
			toasts.push(
				Component.translatable("selectWorld.edit.resetIcon").string,
				I18n.tr("fancyminecraft.gui.worlds.icon_none"),
				ToastManager.ToastType.INFO,
			)
			return
		}
		var deleted = false
		levelAccess.iconFile.ifPresent { path ->
			runCatching {
				deleted = Files.deleteIfExists(path)
			}.onFailure { err ->
				LOGGER.warn("重置世界 '{}' 图标失败", levelAccess.levelId, err)
			}
		}
		hasCustomIcon = checkIconPresent()
		if (deleted || !hasCustomIcon) {
			toasts.push(
				I18n.tr("fancyminecraft.gui.worlds.icon_reset_title"),
				I18n.tr("fancyminecraft.gui.worlds.icon_reset_msg"),
				ToastManager.ToastType.SUCCESS,
			)
		}
		requestRebuild()
	}

	private fun openOptimizeConfirm() {
		suspendedForChildFlow = true
		val confirm = BackupConfirmScreen(
			{
				suspendedForChildFlow = false
				minecraft.gui.setScreen(this)
			},
			BackupConfirmScreen.Listener { backup, eraseCache ->
				EditWorldScreen.conditionallyMakeBackupAndShowToast(backup, levelAccess)
					.thenAcceptAsync({
						val optimize = OptimizeWorldScreen.create(
							minecraft,
							callback,
							minecraft.fixerUpper,
							levelAccess,
							eraseCache,
						)
						if (optimize != null) {
							// 存档锁与 callback 所有权移交给 OptimizeWorldScreen
							callbackDispatched = true
							suspendedForChildFlow = false
							minecraft.gui.setScreen(optimize)
						} else {
							suspendedForChildFlow = false
							toasts.push(
								Component.translatable("selectWorld.edit.optimize").string,
								I18n.tr("fancyminecraft.gui.worlds.optimize_failed"),
								ToastManager.ToastType.WARNING,
							)
							finishWithResult(false)
						}
					}, minecraft)
			},
			Component.translatable("optimizeWorld.confirm.title"),
			Component.translatable("optimizeWorld.confirm.description"),
			Component.translatable("optimizeWorld.confirm.proceed"),
			true,
		)
		minecraft.gui.setScreen(confirm)
	}

	private fun finishWithResult(modified: Boolean) {
		if (callbackDispatched) return
		callbackDispatched = true
		suspendedForChildFlow = false
		callback.accept(modified)
	}

	override fun onClose() {
		finishWithResult(false)
	}

	override fun removed() {
		// 外部强行切屏时兜底释放 session.lock，防止存档永久锁定（不触发 callback 以免覆盖目标新屏幕）
		if (!callbackDispatched && !suspendedForChildFlow) {
			callbackDispatched = true
			runCatching { levelAccess.safeClose() }
		}
		super.removed()
	}

	companion object {
		private val LOGGER = LoggerFactory.getLogger("FancyMinecraft/EditWorld")
	}
}
