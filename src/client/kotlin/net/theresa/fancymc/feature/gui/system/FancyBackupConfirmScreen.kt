package net.theresa.fancymc.feature.gui.system

import net.minecraft.client.gui.screens.BackupConfirmScreen
import net.minecraft.client.input.KeyEvent
import net.minecraft.network.chat.CommonComponents
import net.minecraft.network.chat.Component
import net.theresa.fancymc.components.FancyButton
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.dsl.UiBuilder
import net.theresa.fancymc.feature.gui.shared.FancyDialogScreen
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.mixin.accessor.BackupConfirmScreenAccessor
import net.theresa.fancymc.render.UiIcon
import net.theresa.fancymc.theme.ThemeManager

/**
 * 原版 [BackupConfirmScreen] 存档升级备份确认对话框。
 *
 * - 支持可选 `promptForCacheErase` 清理缓存开关（收纳于微玻璃分组卡片中）；
 * - 提供「取消」「直接加载」「备份并加载」三动作，精确透传 `onCancel.run()` 与 `onProceed.proceed(backup, eraseCache)`；
 * - 按 `Esc` 与原版一致触发 `onCancel.run()`。
 */
class FancyBackupConfirmScreen(
	title: Component,
	private val description: Component,
	private val confirmation: Component,
	private val promptForCacheErase: Boolean,
	private val onCancel: Runnable,
	private val onProceed: BackupConfirmScreen.Listener,
) : FancyDialogScreen(title) {

	override val dialogMaxWidth: Float = 436f
	override val dialogIcon: UiIcon = UiIcon.ALERT
	override val dialogIconTint: Int get() = ThemeManager.current.warning

	private var eraseCacheChecked: Boolean = false
	private var actionDispatched: Boolean = false
	private val footerButtons = ArrayList<FancyButton>(3)

	override fun shouldCloseOnEsc(): Boolean = false

	override fun getNarrationMessage(): Component =
		CommonComponents.joinForNarration(super.getNarrationMessage(), description)

	override fun dialogMessage(): String? = description.string.takeIf { it.isNotBlank() }

	override fun onInitContent() {
		actionDispatched = false
		super.onInitContent()
	}

	override fun buildDialogBody(root: UiBuilder) {
		if (promptForCacheErase) {
			root.section {
				switch(
					label = Component.translatable("selectWorld.backupEraseCache").string,
					description = I18n.tr("fancyminecraft.gui.system.backup.erase_cache_desc"),
					checked = eraseCacheChecked,
					onChanged = { eraseCacheChecked = it },
				)
			}
		}
	}

	override fun buildDialogActions(actions: MutableList<FancyButton>) {
		footerButtons.clear()

		val cancelBtn = FancyButton(
			text = CommonComponents.GUI_CANCEL.string,
			variant = FancyButton.Variant.PLAIN,
		) {
			dispatchCancel()
		}

		val skipBtn = FancyButton(
			text = Component.translatable("selectWorld.backupJoinSkipButton").string,
			variant = FancyButton.Variant.TINTED,
		) {
			dispatchProceed(backup = false)
		}

		val backupBtn = FancyButton(
			text = confirmation.string.ifBlank {
				Component.translatable("selectWorld.backupJoinConfirmButton").string
			},
			variant = FancyButton.Variant.FILLED,
		) {
			dispatchProceed(backup = true)
		}

		actions.add(cancelBtn)
		actions.add(skipBtn)
		actions.add(backupBtn)
		footerButtons.add(cancelBtn)
		footerButtons.add(skipBtn)
		footerButtons.add(backupBtn)
	}

	override fun onLayoutContent() {
		super.onLayoutContent()
		SystemDialogSupport.fitFooterButtons(dialogRect, footerButtons)
	}

	override fun onContentKeyPressed(ctx: UiContext, event: KeyEvent): Boolean {
		if (super.onContentKeyPressed(ctx, event)) return true
		if (event.isEscape) {
			dispatchCancel()
			return true
		}
		return false
	}

	private fun dispatchCancel() {
		if (actionDispatched) return
		actionDispatched = true
		onCancel.run()
	}

	private fun dispatchProceed(backup: Boolean) {
		if (actionDispatched) return
		actionDispatched = true
		onProceed.proceed(backup, eraseCacheChecked)
	}

	companion object {
		fun fromVanilla(original: BackupConfirmScreen): FancyBackupConfirmScreen {
			val accessor = (original as Any) as BackupConfirmScreenAccessor
			return FancyBackupConfirmScreen(
				title = original.title,
				description = accessor.`fancymc$getDescription`() ?: CommonComponents.EMPTY,
				confirmation = accessor.`fancymc$getConfirmation`()
					?: Component.translatable("selectWorld.backupJoinConfirmButton"),
				promptForCacheErase = accessor.`fancymc$getPromptForCacheErase`(),
				onCancel = accessor.`fancymc$getOnCancel`(),
				onProceed = accessor.`fancymc$getOnProceed`(),
			)
		}
	}
}
