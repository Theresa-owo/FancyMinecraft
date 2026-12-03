package net.theresa.fancymc.feature.gui.options

import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.client.KeyMapping
import net.minecraft.client.Options
import net.minecraft.client.input.KeyEvent
import net.minecraft.network.chat.Component
import net.theresa.fancymc.animation.AnimatedFloat
import net.theresa.fancymc.components.FancyButton
import net.theresa.fancymc.components.FancyGroupedSection
import net.theresa.fancymc.core.Rect
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiInput
import net.theresa.fancymc.core.UiNode
import net.theresa.fancymc.feature.gui.shared.VanillaOptionBinder
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.layout.Column
import net.theresa.fancymc.render.ColorUtil
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.theme.UiTokens
import kotlin.math.sin

/**
 * 纯数据按键条目（便于脱离 Minecraft 运行期执行冲突分析单元测试）。
 */
data class KeyBindEntryData(
	val id: String,
	val displayName: String,
	val keyCodeName: String,
	val unbound: Boolean,
	val isDefault: Boolean = false,
)

/**
 * 按键冲突分析快照。
 */
data class KeyBindConflictResult(
	val conflictsById: Map<String, List<String>>,
) {
	fun isConflicting(id: String): Boolean = conflictsById.containsKey(id)

	fun conflictingNames(id: String): List<String> = conflictsById[id].orEmpty()

	val totalConflictingBindings: Int
		get() = conflictsById.size
}

/**
 * 纯逻辑按键冲突检测器。
 *
 * 忽略全部未绑定（[InputConstants.UNKNOWN]）条目，按唯一键码名线性分组，
 * 快速识别所有重复键码并收集与之冲突的其他动作名称。
 */
object KeyBindConflictAnalyzer {
	fun analyzeEntries(entries: List<KeyBindEntryData>): KeyBindConflictResult {
		val grouped = LinkedHashMap<String, MutableList<KeyBindEntryData>>()
		for (entry in entries) {
			if (entry.unbound || entry.keyCodeName.isBlank()) continue
			grouped.getOrPut(entry.keyCodeName) { ArrayList(2) }.add(entry)
		}
		val conflicts = LinkedHashMap<String, List<String>>()
		for (bucket in grouped.values) {
			if (bucket.size <= 1) continue
			for (item in bucket) {
				// 严格对齐 MC 26.3 原版 KeyBindsList 规则：双方均为原版默认键时不视为冲突（如 F3+A/S/D 调试组合与移动键天然共存）
				val others = bucket
					.filter { other -> other.id != item.id && (!item.isDefault || !other.isDefault) }
					.map { it.displayName }
				if (others.isNotEmpty()) {
					conflicts[item.id] = others
				}
			}
		}
		return KeyBindConflictResult(conflicts)
	}

	fun analyze(mappings: Array<KeyMapping>): KeyBindConflictResult =
		analyzeEntries(
			mappings.map { mapping ->
				KeyBindEntryData(
					id = mapping.name,
					displayName = Component.translatable(mapping.name).string,
					keyCodeName = mapping.saveString(),
					unbound = mapping.isUnbound,
					isDefault = mapping.isDefault,
				)
			},
		)
}

/**
 * 按键录制控制器（由设置主屏幕与按键面板共享，确保在主分区或全局搜索结果中均可安全拦截键鼠事件）。
 */
class KeyBindCaptureController(
	private val options: Options,
	private val onBindingsMutated: () -> Unit,
) {
	var recordingMapping: KeyMapping? = null
		private set

	var conflicts: KeyBindConflictResult = KeyBindConflictAnalyzer.analyze(options.keyMappings)
		private set

	val isRecording: Boolean
		get() = recordingMapping != null

	fun beginRecording(mapping: KeyMapping) {
		recordingMapping = if (recordingMapping === mapping) null else mapping
		onBindingsMutated()
	}

	fun cancelRecording() {
		if (recordingMapping != null) {
			recordingMapping = null
			onBindingsMutated()
		}
	}

	fun refreshConflicts() {
		conflicts = KeyBindConflictAnalyzer.analyze(options.keyMappings)
	}

	fun hasAnyNonDefault(): Boolean = options.keyMappings.any { !it.isDefault }

	fun handleRecordedKey(event: KeyEvent): Boolean {
		val target = recordingMapping ?: return false
		val newKey = if (event.isEscape) {
			InputConstants.UNKNOWN
		} else {
			InputConstants.getKey(event)
		}
		applyBinding(target, newKey)
		return true
	}

	fun handleRecordedMouseButton(button: Int): Boolean {
		val target = recordingMapping ?: return false
		applyBinding(target, InputConstants.Type.MOUSE.getOrCreate(button))
		return true
	}

	fun resetSingle(mapping: KeyMapping) {
		if (recordingMapping === mapping) {
			recordingMapping = null
		}
		mapping.setKey(mapping.defaultKey)
		KeyMapping.resetMapping()
		options.save()
		refreshConflicts()
		onBindingsMutated()
	}

	fun resetAll() {
		recordingMapping = null
		for (mapping in options.keyMappings) {
			mapping.setKey(mapping.defaultKey)
		}
		KeyMapping.resetMapping()
		options.save()
		refreshConflicts()
		onBindingsMutated()
	}

	private fun applyBinding(target: KeyMapping, key: InputConstants.Key) {
		target.setKey(key)
		recordingMapping = null
		KeyMapping.resetMapping()
		options.save()
		refreshConflicts()
		onBindingsMutated()
	}
}

/**
 * 按键绑定交互面板构建工具：按原版 [KeyMapping.Category] 顺序分组构建 [FancyGroupedSection] 列表，
 * 支持按动作名、当前键名、分类名进行多词不区分大小写实时过滤。
 */
object FancyKeyBindsPanel {
	fun populateInto(
		target: Column,
		options: Options,
		controller: KeyBindCaptureController,
		query: String = "",
	): Int {
		controller.refreshConflicts()
		val tokens = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
		val sorted = options.keyMappings.copyOf().apply { sort() }

		val byCategory = LinkedHashMap<KeyMapping.Category, MutableList<KeyMapping>>()
		for (mapping in sorted) {
			val categoryLabel = mapping.category.label().string
			val actionLabel = Component.translatable(mapping.name).string
			val keyLabel = mapping.translatedKeyMessage.string
			if (tokens.isNotEmpty()) {
				val haystack = buildString {
					append(actionLabel.lowercase()).append(' ')
					append(keyLabel.lowercase()).append(' ')
					append(categoryLabel.lowercase()).append(' ')
					append(mapping.name.lowercase()).append(' ')
					append(mapping.saveString().lowercase())
				}
				if (!tokens.all { haystack.contains(it) }) continue
			}
			byCategory.getOrPut(mapping.category) { ArrayList() }.add(mapping)
		}

		var totalRows = 0
		for ((category, mappings) in byCategory) {
			val section = FancyGroupedSection(header = category.label().string, columns = 2, compact = true)
			for (mapping in mappings) {
				section.addControlRow(KeyBindRow(mapping, controller))
				totalRows++
			}
			target.addChild(section)
		}
		return totalRows
	}
}

/**
 * 单个按键绑定行：左侧动作名，右侧「绑定按钮（支持录制态脉冲与柔和冲突红标注）+ 单键重置按钮」。
 *
 * 严格遵循零 Hover 字重偏移与点击阶段无渲染器访问安全纪律。
 */
class KeyBindRow(
	private val mapping: KeyMapping,
	private val controller: KeyBindCaptureController,
) : UiNode() {
	private val bindHoverAnim = AnimatedFloat(0f, UiTokens.HOVER_SPEED)
	private val resetHoverAnim = AnimatedFloat(0f, UiTokens.HOVER_SPEED)
	private var pulseTime = 0f
	private var pressingBind = false
	private var pressingReset = false

	init {
		preferredHeight = 22f
	}

	private fun actionLabel(): String = Component.translatable(mapping.name).string

	private fun resetText(): String = VanillaOptionBinder.vanillaText("controls.reset")

	private fun computeButtonRects(): Pair<Rect, Rect> {
		val h = UiTokens.CONTROL_H
		val y = bounds.y + (bounds.height - h) * 0.5f
		val compactCell = bounds.width <= 330f
		val ultraCompact = bounds.width <= 225f
		val resetW = (FancyButton.estimateBodyWidth(resetText()) + (if (ultraCompact) 8f else if (compactCell) 10f else 14f))
			.coerceIn(28f, if (ultraCompact) 34f else if (compactCell) 44f else 56f)
		val gap = if (compactCell) 4f else 6f
		val maxBindW = when {
			ultraCompact -> (bounds.width * 0.30f).coerceIn(50f, 64f)
			compactCell -> (bounds.width * 0.30f).coerceIn(58f, 82f)
			else -> (bounds.width * 0.36f).coerceIn(72f, 118f)
		}
		val resetRect = Rect(bounds.right - resetW, y, resetW, h)
		val bindRect = Rect(resetRect.x - gap - maxBindW, y, maxBindW, h)
		return bindRect to resetRect
	}

	override fun measureHeight(availableWidth: Float): Float = preferredHeight

	override fun matchesFilter(queryLower: String): Boolean {
		if (queryLower.isEmpty()) return true
		return actionLabel().lowercase().contains(queryLower) ||
			mapping.translatedKeyMessage.string.lowercase().contains(queryLower) ||
			mapping.category.label().string.lowercase().contains(queryLower)
	}

	override fun onRender(ctx: UiContext) {
		val r = ctx.renderer
		val t = ctx.theme
		val (rawBind, rawReset) = computeButtonRects()
		val bindRect = UiTokens.snapRectToPixels(rawBind.x, rawBind.y, rawBind.width, rawBind.height)
		val resetRect = UiTokens.snapRectToPixels(rawReset.x, rawReset.y, rawReset.width, rawReset.height)

		val isRecording = controller.recordingMapping === mapping
		val conflictNames = controller.conflicts.conflictingNames(mapping.name)
		val hasConflict = conflictNames.isNotEmpty()
		val isUnbound = mapping.isUnbound
		val canReset = !mapping.isDefault

		if (isRecording) {
			pulseTime += ctx.deltaSeconds * 4.5f
		}

		// 左侧动作名称（恒保持 BODY 字重）
		val bodyH = r.styledLineHeight(TextStyle.BODY)
		val labelGap = if (bounds.width <= 310f) 7f else UiTokens.LABEL_CONTROL_GAP
		val maxLabelW = (bindRect.x - bounds.x - labelGap).coerceAtLeast(32f)
		val labelCol = if (hasConflict && !isRecording) ColorUtil.mix(t.textPrimary, t.danger, 0.32f) else t.textPrimary
		r.drawStyledText(
			ctx.ellipsize(actionLabel(), maxLabelW),
			bounds.x,
			bounds.y + (bounds.height - bodyH) * 0.5f,
			TextStyle.BODY,
			labelCol,
		)

		// 1. 绑定按钮
		val bindHovered = ctx.pointerAllowed && bindRect.contains(ctx.mouseX, ctx.mouseY)
		bindHoverAnim.setTarget(if (bindHovered) 1f else 0f)
		val bhp = bindHoverAnim.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)

		val bindFill: Int
		val bindBorder: Int
		val bindFg: Int
		val bindText: String
		when {
			isRecording -> {
				val pulse = if (ctx.reducedMotion) 0.65f else (0.5f + 0.5f * sin(pulseTime.toDouble()).toFloat())
				bindFill = ColorUtil.withAlpha(t.accent, if (t.lightTheme) 26 else 44)
				bindBorder = ColorUtil.withAlpha(t.accent, (150 + (80 * pulse).toInt()).coerceIn(120, 235))
				bindFg = if (t.lightTheme) ColorUtil.mix(t.accent, 0xFF0F172A.toInt(), 0.16f) else ColorUtil.mix(t.accent, 0xFFFFFFFF.toInt(), 0.35f)
				bindText = I18n.tr("fancyminecraft.gui.options.keybinds.press_any_key")
			}
			hasConflict -> {
				val baseFill = ColorUtil.withAlpha(t.danger, if (t.lightTheme) 24 else 38)
				val hoverFill = ColorUtil.withAlpha(t.danger, if (t.lightTheme) 38 else 56)
				bindFill = ColorUtil.mix(baseFill, hoverFill, bhp)
				bindBorder = ColorUtil.withAlpha(t.danger, if (t.lightTheme) 118 else 142)
				bindFg = if (t.lightTheme) ColorUtil.mix(t.danger, 0xFF0F172A.toInt(), 0.22f) else ColorUtil.mix(t.danger, 0xFFFFFFFF.toInt(), 0.28f)
				bindText = mapping.translatedKeyMessage.string
			}
			else -> {
				bindFill = ColorUtil.mix(t.controlSurface, t.controlSurfaceHover, bhp)
				bindBorder = t.borderStrong
				bindFg = if (isUnbound) t.textMuted else t.textPrimary
				bindText = mapping.translatedKeyMessage.string
			}
		}

		UiTokens.drawControlSurface(
			r = r,
			x = bindRect.x,
			y = bindRect.y,
			w = bindRect.width,
			h = bindRect.height,
			radius = t.controlRadius,
			fillArgb = bindFill,
			borderArgb = bindBorder,
			thickness = if (isRecording) UiTokens.BORDER_FOCUS_INNER else UiTokens.BORDER_HAIRLINE,
			litBorder = !isRecording && !hasConflict,
			elevated = !isRecording && !hasConflict,
			theme = t,
			snapPixels = false,
		)
		r.drawCenteredStyledText(
			ctx.ellipsize(bindText, (bindRect.width - 10f).coerceAtLeast(16f)),
			bindRect.centerX,
			bindRect.y + (bindRect.height - bodyH) * 0.5f,
			TextStyle.BODY,
			bindFg,
		)

		if (bindHovered && hasConflict && !isRecording) {
			val joined = conflictNames.take(3).joinToString(" / ")
			ctx.overlays.requestTooltip(
				I18n.tr("fancyminecraft.gui.options.keybinds.conflict_tooltip", joined),
				bindRect.centerX,
				bindRect.bottom,
			)
		}

		// 2. 单键重置按钮
		val resetHovered = canReset && ctx.pointerAllowed && resetRect.contains(ctx.mouseX, ctx.mouseY)
		resetHoverAnim.setTarget(if (resetHovered) 1f else 0f)
		val rhp = resetHoverAnim.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)
		val resetAlpha = if (canReset) 1f else UiTokens.DISABLED_ALPHA
		val resetBg = ColorUtil.mix(t.controlSurface, t.controlSurfaceHover, rhp)
		UiTokens.drawControlSurface(
			r = r,
			x = resetRect.x,
			y = resetRect.y,
			w = resetRect.width,
			h = resetRect.height,
			radius = t.controlRadius,
			fillArgb = ColorUtil.multiplyAlpha(resetBg, resetAlpha),
			borderArgb = ColorUtil.multiplyAlpha(t.borderStrong, resetAlpha),
			thickness = UiTokens.BORDER_HAIRLINE,
			litBorder = canReset,
			elevated = canReset,
			theme = t,
			shadowAlphaMul = resetAlpha,
			snapPixels = false,
		)
		r.drawCenteredStyledText(
			ctx.ellipsize(resetText(), (resetRect.width - 8f).coerceAtLeast(12f)),
			resetRect.centerX,
			resetRect.y + (resetRect.height - bodyH) * 0.5f,
			TextStyle.BODY,
			ColorUtil.multiplyAlpha(if (canReset) t.textPrimary else t.textMuted, resetAlpha),
		)
	}

	override fun mouseClicked(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		if (!UiInput.isLeftButton(button) || !isInteractiveAt(ctx, mouseX, mouseY)) return false
		val (bindRect, resetRect) = computeButtonRects()
		if (bindRect.contains(mouseX, mouseY)) {
			ctx.clearFocus()
			pressingBind = true
			return true
		}
		if (!mapping.isDefault && resetRect.contains(mouseX, mouseY)) {
			pressingReset = true
			return true
		}
		return false
	}

	override fun mouseReleased(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		if (!UiInput.isLeftButton(button)) return false
		val (bindRect, resetRect) = computeButtonRects()
		if (pressingBind) {
			pressingBind = false
			if (bindRect.contains(mouseX, mouseY)) {
				controller.beginRecording(mapping)
			}
			return true
		}
		if (pressingReset) {
			pressingReset = false
			if (!mapping.isDefault && resetRect.contains(mouseX, mouseY)) {
				controller.resetSingle(mapping)
			}
			return true
		}
		return false
	}
}
