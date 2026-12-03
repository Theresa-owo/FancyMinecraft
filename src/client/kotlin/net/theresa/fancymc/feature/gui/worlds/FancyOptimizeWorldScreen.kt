package net.theresa.fancymc.feature.gui.worlds

import it.unimi.dsi.fastutil.booleans.BooleanConsumer
import net.minecraft.network.chat.CommonComponents
import net.minecraft.network.chat.Component
import net.minecraft.util.worldupdate.WorldUpgrader
import net.theresa.fancymc.components.FancyButton
import net.theresa.fancymc.components.FancyProgressBar
import net.theresa.fancymc.dsl.TextNode
import net.theresa.fancymc.dsl.UiBuilder
import net.theresa.fancymc.feature.gui.shared.FancyDialogScreen
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.render.UiIcon

/**
 * 原版世界优化进度界面（[net.minecraft.client.gui.screens.worldselection.OptimizeWorldScreen]）的毛玻璃对话框接管。
 *
 * 实时轮询 [WorldUpgrader] 升级状态与区块计数，支持安全取消；
 * 严格禁用 Esc 误关闭并在 [removed] 阶段释放升级器线程与句柄，防止损坏存档。
 */
class FancyOptimizeWorldScreen(
	screenTitle: Component,
	private val upgrader: WorldUpgrader,
	private val callback: BooleanConsumer,
) : FancyDialogScreen(screenTitle, parentScreen = null) {

	override val dialogMaxWidth: Float = 384f
	override val dialogIcon: UiIcon = UiIcon.SLIDERS

	private var statusNode: TextNode? = null
	private var progressBar: FancyProgressBar? = null
	private var counterNode: TextNode? = null
	private var detailNode: TextNode? = null
	private var finishedDispatched: Boolean = false

	/** 禁止按 Esc 误关优化窗口，避免中断区域文件写入导致存档异常。 */
	override fun shouldCloseOnEsc(): Boolean = false

	/** 完成或取消后立即切回上级界面并清理资源，避免退场期间继续读取已关闭升级器。 */
	override fun useExitAnimation(): Boolean = false

	override fun buildDialogBody(root: UiBuilder) {
		root.section {
			statusNode = text(upgrader.status.string, style = TextStyle.BODY_MEDIUM)
			progressBar = progress(
				progress = upgrader.totalProgress.coerceIn(0f, 1f),
				label = I18n.tr("fancyminecraft.gui.worlds.optimize_progress"),
				showPercent = true,
			)
			counterNode = text(buildCounterText(), style = TextStyle.CAPTION, muted = true)
			detailNode = text(buildDetailText(), style = TextStyle.CAPTION, muted = true)
		}
	}

	override fun buildDialogActions(actions: MutableList<FancyButton>) {
		actions.add(
			FancyButton(
				text = CommonComponents.GUI_CANCEL.string,
				variant = FancyButton.Variant.DESTRUCTIVE,
				leadingIcon = UiIcon.CLOSE_X,
			) {
				cancelOptimization()
			},
		)
	}

	override fun tick() {
		super.tick()
		pollUpgraderState()
	}

	override fun onBeforeRenderContent(dt: Float, reducedMotion: Boolean) {
		super.onBeforeRenderContent(dt, reducedMotion)
		pollUpgraderState()
	}

	private fun pollUpgraderState() {
		if (finishedDispatched) return
		statusNode?.text = upgrader.status.string
		progressBar?.progress = upgrader.totalProgress.coerceIn(0f, 1f)
		counterNode?.text = buildCounterText()
		detailNode?.text = buildDetailText()

		if (upgrader.isFinished) {
			finishedDispatched = true
			callback.accept(true)
		}
	}

	private fun buildCounterText(): String {
		val total = upgrader.totalChunks
		if (total <= 0) return ""
		val processed = upgrader.converted + upgrader.skipped
		return Component.translatable("optimizeWorld.progress.counter", processed, total).string
	}

	private fun buildDetailText(): String {
		val total = upgrader.totalChunks
		if (total <= 0) return ""
		val convertedText = Component.translatable("optimizeWorld.info.converted", upgrader.converted).string
		val skippedText = Component.translatable("optimizeWorld.info.skipped", upgrader.skipped).string
		val totalText = Component.translatable("optimizeWorld.info.total", total).string
		return "$convertedText · $skippedText · $totalText"
	}

	private fun cancelOptimization() {
		if (finishedDispatched) return
		finishedDispatched = true
		runCatching { upgrader.cancel() }
		callback.accept(false)
	}

	override fun onClose() {
		cancelOptimization()
	}

	override fun removed() {
		runCatching { upgrader.cancel() }
		runCatching { upgrader.close() }
		super.removed()
	}
}
