package net.theresa.fancymc.feature.gui.options

import net.minecraft.client.Minecraft
import net.minecraft.client.Options
import net.minecraft.client.resources.language.LanguageInfo
import net.minecraft.client.resources.language.LanguageManager
import net.theresa.fancymc.components.ToastManager
import net.theresa.fancymc.dsl.TextNode
import net.theresa.fancymc.feature.gui.shared.FancySelectableRow
import net.theresa.fancymc.feature.gui.shared.VanillaOptionBinder
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.layout.Column
import net.theresa.fancymc.layout.GridLayout
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.render.UiIcon
import net.theresa.fancymc.theme.ThemeManager

/**
 * 纯数据语言条目（便于脱离 Minecraft 运行期执行搜索与排序测试）。
 */
data class LanguageEntryData(
	val code: String,
	val name: String,
	val region: String,
)

/**
 * 语言列表多词实时检索引擎（同时匹配本地语言名、地区名与语言代码）。
 */
object LanguageFilter {
	fun filter(entries: List<LanguageEntryData>, query: String): List<LanguageEntryData> {
		val trimmed = query.trim().lowercase()
		if (trimmed.isEmpty()) return entries
		val tokens = trimmed.split(Regex("\\s+")).filter { it.isNotEmpty() }
		val exactOrPrefix = ArrayList<LanguageEntryData>()
		val others = ArrayList<LanguageEntryData>()
		for (entry in entries) {
			val codeLower = entry.code.lowercase()
			val nameLower = entry.name.lowercase()
			val regionLower = entry.region.lowercase()
			val matches = tokens.all { tok ->
				codeLower.contains(tok) || nameLower.contains(tok) || regionLower.contains(tok)
			}
			if (!matches) continue
			if (codeLower.startsWith(trimmed) || nameLower.startsWith(trimmed)) {
				exactOrPrefix.add(entry)
			} else {
				others.add(entry)
			}
		}
		exactOrPrefix.addAll(others)
		return exactOrPrefix
	}
}

/**
 * 语言选择子面板构建器：从 [LanguageManager] 读取全部语言，支持本地名/地区名/语言代码实时过滤，
 * 当前语言柔和强调高亮并附勾选图标，点击即完成切换、持久化与资源重载。
 */
object FancyLanguagePanel {
	fun populateInto(
		target: Column,
		minecraft: Minecraft,
		options: Options,
		languageManager: LanguageManager,
		query: String = "",
		showMetadataFooter: Boolean = true,
		onLanguageApplied: (code: String, displayName: String) -> Unit,
	): Int {
		val allEntries = extractEntries(languageManager)
		val activeCode = languageManager.selected
		val filteredRaw = LanguageFilter.filter(allEntries, query)
		// 未输入搜索词时将当前激活语言自动置顶至首位，打开即见当前选择
		val filtered = if (query.isBlank()) {
			val cur = filteredRaw.filter { it.code.equals(activeCode, ignoreCase = true) }
			val rest = filteredRaw.filterNot { it.code.equals(activeCode, ignoreCase = true) }
			cur + rest
		} else {
			filteredRaw
		}

		if (showMetadataFooter && query.isBlank()) {
			target.addChild(
				TextNode(
					text = I18n.tr("fancyminecraft.gui.options.language.count_footer", allEntries.size),
					style = TextStyle.CAPTION,
					muted = true,
				),
			)
		}

		val accentColor = ThemeManager.current.accent
		fun createLanguageRow(entry: LanguageEntryData, isCurrent: Boolean): FancySelectableRow =
			FancySelectableRow(
				title = entry.name,
				subtitle = "${entry.region} · ${entry.code}",
				badgeText = if (isCurrent) I18n.tr("fancyminecraft.gui.options.language.current_badge") else null,
				badgeColor = if (isCurrent) accentColor else null,
				selected = isCurrent,
				leadingIcon = if (isCurrent) UiIcon.CHECK else UiIcon.LANGUAGE,
				rowHeight = if (isCurrent) 36f else 32f,
				onSelect = {
					applyLanguage(
						minecraft = minecraft,
						options = options,
						languageManager = languageManager,
						entry = entry,
						onLanguageApplied = onLanguageApplied,
					)
				},
			)

		if (query.isBlank() && filtered.size > 1) {
			// 当前语言置顶满宽展示，其余 140+ 种语言采用响应式双列紧凑网格，大幅提升浏览效率
			val top = filtered.first()
			val topIsCurrent = top.code.equals(activeCode, ignoreCase = true)
			val rest = if (topIsCurrent) {
				target.addChild(createLanguageRow(top, isCurrent = true))
				filtered.drop(1)
			} else {
				filtered
			}
			val grid = GridLayout(columns = 2, colGap = 6f, rowGap = 5f, minColumnWidth = 172f)
			for (entry in rest) {
				val isCurrent = entry.code.equals(activeCode, ignoreCase = true)
				grid.add(createLanguageRow(entry, isCurrent))
			}
			target.addChild(grid)
		} else {
			for (entry in filtered) {
				val isCurrent = entry.code.equals(activeCode, ignoreCase = true)
				target.addChild(createLanguageRow(entry, isCurrent))
			}
		}

		if (showMetadataFooter && filtered.isNotEmpty() && query.isBlank()) {
			val warningText = VanillaOptionBinder.vanillaText("options.languageAccuracyWarning")
			target.addChild(
				TextNode(
					text = warningText,
					style = TextStyle.CAPTION,
					muted = true,
				),
			)
		}

		return filtered.size
	}

	private fun extractEntries(languageManager: LanguageManager): List<LanguageEntryData> {
		val map: Map<String, LanguageInfo> = languageManager.languages
		return map.entries.map { (code, info) ->
			LanguageEntryData(
				code = code,
				name = info.name(),
				region = info.region(),
			)
		}
	}

	private fun applyLanguage(
		minecraft: Minecraft,
		options: Options,
		languageManager: LanguageManager,
		entry: LanguageEntryData,
		onLanguageApplied: (code: String, displayName: String) -> Unit,
	) {
		if (entry.code == languageManager.selected) return
		languageManager.selected = entry.code
		options.languageCode = entry.code
		options.save()
		ToastManager.global.push(
			VanillaOptionBinder.vanillaText("options.language.title"),
			I18n.tr("fancyminecraft.gui.options.language.switched", entry.name),
			ToastManager.ToastType.INFO,
			durationSeconds = 2.0f,
		)
		onLanguageApplied(entry.code, entry.name)
		// 资源包重载为异步过程，完成后在主线程二次触发重建确保全界面切换至新语言文案
		minecraft.reloadResourcePacks().thenRunAsync(
			{ onLanguageApplied(entry.code, entry.name) },
			minecraft,
		)
	}
}
