package net.theresa.fancymc.feature.gui.options

import net.minecraft.client.OptionInstance
import net.minecraft.world.entity.player.PlayerModelPart
import net.theresa.fancymc.components.FancyGroupedSection
import net.theresa.fancymc.core.UiNode
import net.theresa.fancymc.dsl.UiBuilder
import net.theresa.fancymc.feature.gui.shared.VanillaOptionBinder
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.layout.Column
import java.util.Collections
import java.util.IdentityHashMap

/**
 * 统一设置中心全量跨分类实时搜索聚合引擎。
 *
 * 键入任意关键词时跨 10 大分区实时检索并去重：
 * - 所有命中的原版 [OptionInstance] 与皮肤部件均构建为真实双向绑定控件，原地即可调节并立即保存；
 * - 同步聚合命中的按键绑定（支持原地录制/重置）与语言条目（点击即时切换）；
 * - 当停留于「按键」或「语言」分区时优先将对应领域命中项置顶呈现。
 */
internal object OptionsGlobalSearch {
	fun buildResults(
		target: Column,
		query: String,
		activeTab: OptionsTab,
		host: OptionsActionHost,
	): Int {
		val trimmed = query.trim()
		if (trimmed.isEmpty()) return 0
		val tokens = trimmed.lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
		var totalHits = 0

		fun appendKeyBindMatches() {
			val kbCol = Column(gap = target.gap)
			val kbHits = FancyKeyBindsPanel.populateInto(kbCol, host.options, host.keyBindController, trimmed)
			if (kbHits > 0) {
				for (child in kbCol.children) {
					target.addChild(child)
				}
				totalHits += kbHits
			}
		}

		fun appendLanguageMatches() {
			val langCol = Column(gap = 6f)
			val langHits = FancyLanguagePanel.populateInto(
				target = langCol,
				minecraft = host.minecraft,
				options = host.options,
				languageManager = host.languageManager,
				query = trimmed,
				showMetadataFooter = false,
				onLanguageApplied = { code, name -> host.onLanguageApplied(code, name) },
			)
			if (langHits > 0) {
				target.addChild(
					FancyGroupedSection(header = OptionsTab.LANGUAGE.headerTitle()).apply {
						for (child in langCol.children) {
							addControlRow(child)
						}
					},
				)
				totalHits += langHits
			}
		}

		if (activeTab == OptionsTab.KEYBINDS) appendKeyBindMatches()
		if (activeTab == OptionsTab.LANGUAGE) appendLanguageMatches()

		val seen = Collections.newSetFromMap(IdentityHashMap<OptionInstance<*>, Boolean>())
		val opts = host.options
		for ((tab, specs) in OptionsSectionBuilders.searchableTabBuckets(opts, host)) {
			val tabLabel = "${tab.sidebarLabel()} ${tab.headerTitle()}".lowercase()
			val matchedNodes = ArrayList<UiNode>()
			for (spec in specs) {
				if (!seen.add(spec.option)) continue
				if (matchesOption(spec.option, tabLabel, tokens)) {
					matchedNodes.add(OptionsSectionBuilders.createBoundNode(spec, opts))
				}
			}
			if (matchedNodes.isNotEmpty()) {
				val section = FancyGroupedSection(header = tab.headerTitle(), columns = 2, compact = true)
				for (node in matchedNodes) {
					section.addControlRow(node)
				}
				target.addChild(section)
				totalHits += matchedNodes.size
			}
		}

		// 皮肤部件与主手
		val skinTabLabel = "${OptionsTab.SKIN.sidebarLabel()} ${OptionsTab.SKIN.headerTitle()}".lowercase()
		val matchedSkin = ArrayList<UiNode>()
		for (part in PlayerModelPart.entries) {
			val label = part.getName().string
			val hay = "$skinTabLabel ${label.lowercase()} ${part.id.lowercase()}"
			if (tokens.all { hay.contains(it) }) {
				matchedSkin.add(OptionsSectionBuilders.createSkinPartSwitch(part, opts))
			}
		}
		if (seen.add(opts.mainHand()) && matchesOption(opts.mainHand(), skinTabLabel, tokens)) {
			matchedSkin.add(VanillaOptionBinder.createNode(opts.mainHand(), opts, compactCell = true) { opts.broadcastOptions() })
		}
		if (matchedSkin.isNotEmpty()) {
			val section = FancyGroupedSection(header = OptionsTab.SKIN.headerTitle(), columns = 2, compact = true)
			for (node in matchedSkin) {
				section.addControlRow(node)
			}
			target.addChild(section)
			totalHits += matchedSkin.size
		}

		if (activeTab != OptionsTab.KEYBINDS) appendKeyBindMatches()
		if (activeTab != OptionsTab.LANGUAGE) appendLanguageMatches()

		if (totalHits == 0) {
			UiBuilder(target).section(header = I18n.tr("fancyminecraft.search.empty_header")) {
				text(I18n.tr("fancyminecraft.search.empty_desc", trimmed), muted = true)
			}
		}
		return totalHits
	}

	private fun matchesOption(option: OptionInstance<*>, tabLabelLower: String, tokens: List<String>): Boolean {
		val caption = VanillaOptionBinder.captionText(option).lowercase()
		val tip = VanillaOptionBinder.tooltipText(option)?.lowercase().orEmpty()
		val hay = "$tabLabelLower $caption $tip"
		return tokens.all { hay.contains(it) }
	}
}
