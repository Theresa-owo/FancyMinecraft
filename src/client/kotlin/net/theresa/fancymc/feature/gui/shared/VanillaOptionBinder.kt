package net.theresa.fancymc.feature.gui.shared

import net.minecraft.client.OptionInstance
import net.minecraft.client.Options
import net.minecraft.network.chat.Component
import net.theresa.fancymc.components.FancyDropdown
import net.theresa.fancymc.components.FancySegmentedControl
import net.theresa.fancymc.components.FancySlider
import net.theresa.fancymc.components.FancySwitch
import net.theresa.fancymc.core.UiNode
import net.theresa.fancymc.dsl.SectionBuilder
import net.theresa.fancymc.dsl.TextNode
import net.theresa.fancymc.mixin.accessor.OptionInstanceAccessor
import net.theresa.fancymc.mixin.accessor.TooltipAccessor
import kotlin.math.roundToInt

/**
 * Minecraft 26.3 原版 [OptionInstance] 到 FancyMC 控件库的无损双向绑定引擎。
 *
 * 自动识别以下全部原版值域并生成风格一致的组件，自动读取原版多语种标题、动态格式值与 Tooltip 说明，
 * 并在值变更时执行校验、回写与持久化：
 * - `Boolean` → [FancySwitch]
 * - `IntRangeBase` / `SliderableValueSet`（且非强制循环按钮）→ [FancySlider]
 * - `CycleableValueSet`（2~3 项短文案 → [FancySegmentedControl]；4+ 项或长文案 → [FancyDropdown]，≥12 项自动开启实时搜索）
 */
object VanillaOptionBinder {

	/** 从 [OptionInstance] 提取纯标题文本。 */
	@Suppress("UNCHECKED_CAST")
	fun <T : Any> captionText(option: OptionInstance<T>): String {
		val acc = (option as Any) as OptionInstanceAccessor<T>
		return acc.`fancymc$getCaption`().string
	}

	/** 从 [OptionInstance] 提取指定取值下的纯值显示文本（自动剥离原版 `标题: ` 前缀）。 */
	@Suppress("UNCHECKED_CAST")
	fun <T : Any> formatValueText(option: OptionInstance<T>, value: T): String {
		val acc = (option as Any) as OptionInstanceAccessor<T>
		val caption = acc.`fancymc$getCaption`().string
		val full = runCatching { acc.`fancymc$getToString`().apply(value).string }.getOrDefault(value.toString())
		return stripCaptionPrefix(full, caption)
	}

	/** 提取当前取值的原版 Tooltip 简明提示文案（作为控件的副标题描述展示）。 */
	@Suppress("UNCHECKED_CAST")
	fun <T : Any> tooltipText(option: OptionInstance<T>): String? {
		val acc = (option as Any) as OptionInstanceAccessor<T>
		val tip = runCatching { acc.`fancymc$getTooltip`().apply(option.get()) }.getOrNull() ?: return null
		val raw = runCatching { (tip as Any as TooltipAccessor).`fancymc$getMessage`().string }.getOrNull()?.trim()
		return raw?.takeIf { it.isNotEmpty() }?.replace('\n', ' ')
	}

	/** 剥离原版 `GenericValueLabel` 拼出的 `"<标题>: <值>"` 或 `"<标题>：<值>"` 前缀。 */
	fun stripCaptionPrefix(fullText: String, caption: String): String {
		if (caption.isEmpty()) return fullText.trim()
		if (fullText.startsWith("$caption: ")) return fullText.removePrefix("$caption: ").trim()
		if (fullText.startsWith("$caption:")) return fullText.removePrefix("$caption:").trim()
		if (fullText.startsWith("$caption：")) return fullText.removePrefix("$caption：").trim()
		return fullText.trim()
	}

	/**
	 * 将单个原版 [OptionInstance] 自动绑定并追加到 [SectionBuilder] 中。
	 */
	fun <T : Any> bindInto(
		section: SectionBuilder,
		option: OptionInstance<T>,
		options: Options? = null,
		descriptionOverride: String? = null,
		onAfterChange: ((T) -> Unit)? = null,
	): UiNode {
		val node = createNode(option, options, descriptionOverride, onAfterChange)
		section.control(node)
		return node
	}

	/**
	 * 为任意原版 [OptionInstance] 生成对应的 Fancy 控件节点（纯绑定逻辑，便于单元测试与按需挂载）。
	 */
	@Suppress("UNCHECKED_CAST")
	fun <T : Any> createNode(
		option: OptionInstance<T>,
		options: Options? = null,
		descriptionOverride: String? = null,
		onAfterChange: ((T) -> Unit)? = null,
	): UiNode {
		val label = captionText(option)
		val desc = descriptionOverride ?: tooltipText(option)
		val valueSet = option.values()
		val current = option.get()

		// 1. 布尔开关
		if (valueSet === OptionInstance.BOOLEAN_VALUES || current is Boolean) {
			val boolOpt = option as OptionInstance<Boolean>
			return FancySwitch(
				label = label,
				description = desc,
				checked = boolOpt.get(),
				onChanged = { on ->
					boolOpt.set(on)
					options?.save()
					onAfterChange?.invoke(on as T)
				},
			).apply {
				searchKeywords = buildKeywords(label, desc)
			}
		}

		// 2. 滑块型值域（遵循原版 applyValueImmediately：高开销选项松手提交，且仅松手写盘避免拖动卡顿）
		val forceCycle = valueSet is OptionInstance.SliderableOrCyclableValueSet<*> && valueSet.createCycleButton()
		if (valueSet is OptionInstance.SliderableValueSet<*> && !forceCycle) {
			val sliderSet = valueSet as OptionInstance.SliderableValueSet<T>
			val applyImmediately = sliderSet.applyValueImmediately()
			if (sliderSet is OptionInstance.IntRangeBase) {
				val intOpt = option as OptionInstance<Int>
				val minVal = sliderSet.minInclusive()
				val maxVal = sliderSet.maxInclusive().coerceAtLeast(minVal + 1)
				return FancySlider(
					label = label,
					min = minVal.toFloat(),
					max = maxVal.toFloat(),
					value = intOpt.get().coerceIn(minVal, maxVal).toFloat(),
					step = 1f,
					valueFormat = { fv ->
						val iv = fv.roundToInt().coerceIn(minVal, maxVal)
						formatValueText(intOpt, iv)
					},
					onChanged = { fv ->
						if (applyImmediately) {
							val iv = fv.roundToInt().coerceIn(minVal, maxVal)
							if (intOpt.get() != iv) {
								intOpt.set(iv)
								onAfterChange?.invoke(iv as T)
							}
						}
					},
					onCommit = { fv ->
						val iv = fv.roundToInt().coerceIn(minVal, maxVal)
						val changed = intOpt.get() != iv
						if (changed) {
							intOpt.set(iv)
							onAfterChange?.invoke(iv as T)
						}
						if (changed || applyImmediately) {
							options?.save()
						}
					},
				).apply {
					searchKeywords = buildKeywords(label, desc)
				}
			}

			val initNorm = sliderSet.toSliderValue(current).toFloat().coerceIn(0f, 1f)
			return FancySlider(
				label = label,
				min = 0f,
				max = 1f,
				value = initNorm,
				step = 0f,
				valueFormat = { norm ->
					val mapped = sliderSet.fromSliderValue(norm.toDouble().coerceIn(0.0, 1.0))
					formatValueText(option, mapped)
				},
				onChanged = { norm ->
					if (applyImmediately) {
						val mapped = sliderSet.fromSliderValue(norm.toDouble().coerceIn(0.0, 1.0))
						if (option.get() != mapped) {
							option.set(mapped)
							onAfterChange?.invoke(mapped)
						}
					}
				},
				onCommit = { norm ->
					val mapped = sliderSet.fromSliderValue(norm.toDouble().coerceIn(0.0, 1.0))
					val changed = option.get() != mapped
					if (changed) {
						option.set(mapped)
						onAfterChange?.invoke(mapped)
					}
					if (changed || applyImmediately) {
						options?.save()
					}
				},
			).apply {
				searchKeywords = buildKeywords(label, desc)
			}
		}

		// 3. 离散循环/枚举型值域
		if (valueSet is OptionInstance.CycleableValueSet<*>) {
			val cycleSet = valueSet as OptionInstance.CycleableValueSet<T>
			val listSupplier = cycleSet.valueListSupplier()
			val candidates = listSupplier.selectedList.ifEmpty { listSupplier.defaultList }
			val labels = candidates.map { formatValueText(option, it) }
			val curIdx = candidates.indexOf(current).coerceAtLeast(0)
			val setter = cycleSet.valueSetter()

			val useSegmented = candidates.size in 2..3 && labels.all { it.length <= 8 }
			if (useSegmented) {
				return FancySegmentedControl(
					options = labels,
					selectedIndex = curIdx,
					label = label,
					onChanged = { idx, _ ->
						val picked = candidates.getOrNull(idx) ?: return@FancySegmentedControl
						setter.set(option, picked)
						options?.save()
						onAfterChange?.invoke(picked)
					},
				).apply {
					searchKeywords = buildKeywords(label, desc, labels.joinToString(" "))
				}
			}

			return FancyDropdown(
				label = label,
				options = labels,
				selectedIndex = curIdx,
				searchable = candidates.size >= 12,
				optionSearchKeywords = labels,
				onChanged = { idx, _ ->
					val picked = candidates.getOrNull(idx) ?: return@FancyDropdown
					setter.set(option, picked)
					options?.save()
					onAfterChange?.invoke(picked)
				},
			).apply {
				searchKeywords = buildKeywords(label, desc, labels.joinToString(" "))
			}
		}

		// 4. 安全回退：对第三方模组未知 ValueSet 优雅降级为只读展示行
		return TextNode("$label: ${formatValueText(option, current)}", muted = true).apply {
			searchKeywords = buildKeywords(label, desc)
		}
	}

	private fun buildKeywords(vararg parts: String?): String =
		parts.filterNotNull().filter { it.isNotBlank() }.joinToString(" ")

	/** 便捷读取原版 `Component.translatable` 字符串。 */
	fun vanillaText(key: String, vararg args: Any): String =
		Component.translatable(key, *args).string
}
