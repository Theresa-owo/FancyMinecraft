package net.theresa.fancymc.hub.personalization

import net.theresa.fancymc.config.FancyConfig
import net.theresa.fancymc.dsl.UiBuilder
import net.theresa.fancymc.feature.FeatureHost
import net.theresa.fancymc.i18n.I18n

/**
 * 个性化分段 4：动效（弹性滚动与减弱动画）。
 */
object MotionSection : PersonalizationSection {
	override val id: String = "motion"
	override val order: Int = 40
	override val titleKey: String = "fancyminecraft.personalization.motion.header"
	override val keywordKeys: List<String> = listOf("fancyminecraft.personalization.motion.keywords")

	override fun build(root: UiBuilder, host: FeatureHost) {
		root.section(
			header = I18n.tr("fancyminecraft.personalization.motion.header"),
		) {
			switch(
				label = I18n.tr("fancyminecraft.personalization.motion.rubberband"),
				description = I18n.tr("fancyminecraft.personalization.motion.rubberband_desc"),
				checked = FancyConfig.rubberBandScroll,
				onChanged = { on ->
					FancyConfig.rubberBandScroll = on
					host.saveConfig()
				},
			)

			switch(
				label = I18n.tr("fancyminecraft.personalization.motion.reduced"),
				description = I18n.tr("fancyminecraft.personalization.motion.reduced_desc"),
				checked = FancyConfig.reducedMotion,
				onChanged = { on ->
					FancyConfig.reducedMotion = on
					host.saveConfig()
				},
			)
		}
	}
}
