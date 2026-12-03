package net.theresa.fancymc.feature.gui.ingame

import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.packs.PackSelectionModel
import net.minecraft.client.renderer.RenderPipelines
import net.theresa.fancymc.animation.AnimatedFloat
import net.theresa.fancymc.core.Rect
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiInput
import net.theresa.fancymc.core.UiNode
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.layout.ContainerNode
import net.theresa.fancymc.layout.ScrollContainer
import net.theresa.fancymc.render.ColorUtil
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.render.UiIcon
import net.theresa.fancymc.theme.UiTokens
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * 资源包双栏单侧通透玻璃列表容器（标题栏 + 数量胶囊 + 独立 [ScrollContainer]）。
 */
internal class PackColumnPane(
	private val header: String,
	private val count: Int,
	private val scroll: ScrollContainer,
) : ContainerNode() {
	private val headerH = 26f

	init {
		addChild(scroll)
	}

	override fun measureHeight(availableWidth: Float): Float = 180f

	override fun layout(bounds: Rect) {
		super.layout(bounds)
		scroll.layout(Rect(bounds.x, bounds.y + headerH, bounds.width, (bounds.height - headerH).coerceAtLeast(24f)))
	}

	override fun onRender(ctx: UiContext) {
		val r = ctx.renderer
		val t = ctx.theme
		val box = UiTokens.snapRectToPixels(bounds.x, bounds.y, bounds.width, bounds.height)
		val panelBg = ColorUtil.withAlpha(t.controlBg, if (t.lightTheme) 118 else 92)
		r.drawSquircleRect(box.x, box.y, box.width, box.height, t.cardRadius, panelBg)
		r.drawSquircleBorder(box.x, box.y, box.width, box.height, t.cardRadius, UiTokens.BORDER_HAIRLINE, ColorUtil.withAlpha(t.border, 130))

		val titleH = r.styledLineHeight(TextStyle.SECTION_TITLE)
		val ty = box.y + (headerH - titleH) * 0.5f
		r.drawStyledText(ctx.ellipsize(header, (box.width - 48f).coerceAtLeast(32f)), box.x + 10f, ty, TextStyle.SECTION_TITLE, t.textPrimary)

		val countText = count.toString()
		val cw = (r.styledTextWidth(countText, TextStyle.CAPTION) + 10f).coerceAtLeast(18f)
		val ch = 14f
		val cx = box.right - 9f - cw
		val cy = box.y + (headerH - ch) * 0.5f
		r.drawSquircleRect(cx, cy, cw, ch, 4.5f, ColorUtil.withAlpha(t.accent, if (t.lightTheme) 24 else 38))
		val capH = r.styledLineHeight(TextStyle.CAPTION)
		r.drawCenteredStyledText(countText, cx + cw * 0.5f, cy + (ch - capH) * 0.5f, TextStyle.CAPTION, t.accent)

		r.drawHairline(box.x + 8f, box.y + headerH, box.width - 16f, 1f, ColorUtil.multiplyAlpha(t.separator, 0.72f))
		scroll.render(ctx)
	}
}

/**
 * 单个资源包/数据包行卡片（真实 `pack.png` 图标 + 名称/描述 + 不兼容警示胶囊 + 移入/移出/排序按钮）。
 *
 * 严格遵循 Hover 零字重切换与点击阶段零访问 `ctx.renderer` 纪律。
 */
internal class PackEntryRow(
	private val entry: PackSelectionModel.Entry,
	private val isSelectedSide: Boolean,
	private val guiProvider: () -> GuiGraphicsExtractor?,
	private val onTransfer: () -> Unit,
	private val onMoveUp: (() -> Unit)? = null,
	private val onMoveDown: (() -> Unit)? = null,
) : UiNode() {
	private val rowHeight = 46f
	private val hoverRowAnim = AnimatedFloat(0f, UiTokens.HOVER_SPEED)
	private var lastClickNanos: Long = 0L

	private var upRect = Rect.EMPTY
	private var downRect = Rect.EMPTY
	private var actionRect = Rect.EMPTY

	init {
		preferredHeight = rowHeight
	}

	override fun measureHeight(availableWidth: Float): Float = rowHeight

	override fun layout(bounds: Rect) {
		super.layout(bounds)
		val btnSize = 18f
		val gap = 3f
		val cy = bounds.centerY - btnSize * 0.5f
		var rx = bounds.right - 7f
		if (isSelectedSide) {
			actionRect = if (entry.canUnselect()) {
				rx -= btnSize
				val r = Rect(rx, cy, btnSize, btnSize)
				rx -= gap
				r
			} else {
				Rect.EMPTY
			}
			downRect = if (entry.canMoveDown()) {
				rx -= btnSize
				val r = Rect(rx, cy, btnSize, btnSize)
				rx -= gap
				r
			} else {
				Rect.EMPTY
			}
			upRect = if (entry.canMoveUp()) {
				rx -= btnSize
				Rect(rx, cy, btnSize, btnSize)
			} else {
				Rect.EMPTY
			}
		} else {
			upRect = Rect.EMPTY
			downRect = Rect.EMPTY
			actionRect = if (entry.canSelect()) {
				Rect(rx - btnSize, cy, btnSize, btnSize)
			} else {
				Rect.EMPTY
			}
		}
	}

	override fun onRender(ctx: UiContext) {
		val r = ctx.renderer
		val t = ctx.theme
		val box = UiTokens.snapRectToPixels(bounds.x, bounds.y, bounds.width, bounds.height)
		val hovered = isInteractiveAt(ctx, ctx.mouseX, ctx.mouseY)
		hoverRowAnim.setTarget(if (hovered) 1f else 0f)
		val hp = hoverRowAnim.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)

		val incompat = !entry.compatibility.isCompatible()
		val baseBg = ColorUtil.withAlpha(t.cardBg, if (t.lightTheme) 148 else 76)
		val fill = ColorUtil.lerp(baseBg, t.cardHoverBg, hp * 0.72f)
		val border = if (incompat) {
			ColorUtil.withAlpha(t.warning, if (hovered) 150 else 95)
		} else {
			ColorUtil.withAlpha(t.border, if (hovered) 160 else 108)
		}
		r.drawSquircleRect(box.x, box.y, box.width, box.height, t.surfaceRadius, fill)
		r.drawSquircleBorder(box.x, box.y, box.width, box.height, t.surfaceRadius, UiTokens.BORDER_HAIRLINE, border)

		val iconSz = 28f
		val ix = box.x + 8f
		val iy = box.centerY - iconSz * 0.5f
		val slotBg = if (t.lightTheme) ColorUtil.withAlpha(0xFF0F172A.toInt(), 12) else ColorUtil.withAlpha(0xFFFFFFFF.toInt(), 14)
		r.drawSquircleRect(ix, iy, iconSz, iconSz, 5.5f, slotBg)
		val gui = guiProvider()
		if (gui != null) {
			val szInt = iconSz.roundToInt().coerceAtLeast(16)
			runCatching {
				gui.blit(
					RenderPipelines.GUI_TEXTURED,
					entry.iconTexture,
					floor(ix).toInt(),
					floor(iy).toInt(),
					0f,
					0f,
					szInt,
					szInt,
					szInt,
					szInt,
				)
			}.onFailure {
				r.drawIcon(UiIcon.PACKAGE, ix + iconSz * 0.5f, iy + iconSz * 0.5f, 14f, t.textSecondary)
			}
		} else {
			r.drawIcon(UiIcon.PACKAGE, ix + iconSz * 0.5f, iy + iconSz * 0.5f, 14f, t.textSecondary)
		}

		var rightLimit = box.right - 8f
		if (!actionRect.isEmpty) {
			drawMiniIconButton(ctx, actionRect, if (isSelectedSide) UiIcon.CLOSE_X else UiIcon.PLUS, isDanger = isSelectedSide)
			rightLimit = minOf(rightLimit, actionRect.x - 5f)
		} else if (isSelectedSide && entry.isRequired) {
			r.drawIcon(UiIcon.LOCK, box.right - 15f, box.centerY, 10f, t.textMuted)
			rightLimit = box.right - 25f
		}
		if (!downRect.isEmpty) {
			drawMiniArrowButton(ctx, downRect, "↓")
			rightLimit = minOf(rightLimit, downRect.x - 4f)
		}
		if (!upRect.isEmpty) {
			drawMiniArrowButton(ctx, upRect, "↑")
			rightLimit = minOf(rightLimit, upRect.x - 4f)
		}

		val textX = ix + iconSz + 8f
		val availW = (rightLimit - textX).coerceAtLeast(28f)
		val bodyH = r.styledLineHeight(TextStyle.BODY)
		val capH = r.styledLineHeight(TextStyle.CAPTION)
		val desc = entry.extendedDescription.string.replace('\n', ' ')
		val titleStr = entry.title.string
		val topY = box.y + (box.height - (bodyH + capH + 3f)) * 0.5f

		var titleAvailW = availW
		if (incompat) {
			val badge = I18n.tr("fancyminecraft.gui.ingame.packs.incompatible_badge")
			val bw = (r.styledTextWidth(badge, TextStyle.CAPTION) + 9f).coerceAtMost(availW * 0.48f)
			val bh = 13.5f
			val bx = textX + availW - bw
			val by = topY - 1f
			r.drawSquircleRect(bx, by, bw, bh, 4f, ColorUtil.withAlpha(t.warning, if (t.lightTheme) 26 else 40))
			r.drawCenteredStyledText(ctx.ellipsize(badge, bw - 6f), bx + bw * 0.5f, by + (bh - capH) * 0.5f, TextStyle.CAPTION, t.warning)
			titleAvailW = (bx - textX - 5f).coerceAtLeast(24f)
		}

		r.drawStyledText(ctx.ellipsize(titleStr, titleAvailW), textX, topY, TextStyle.BODY, t.textPrimary)
		val subText = if (incompat) "${entry.compatibility.description.string} · $desc" else desc
		r.drawStyledText(ctx.ellipsize(subText, availW), textX, topY + bodyH + 2.5f, TextStyle.CAPTION, if (incompat) t.warning else t.textSecondary)
	}

	private fun drawMiniIconButton(ctx: UiContext, rect: Rect, icon: UiIcon, isDanger: Boolean) {
		val r = ctx.renderer
		val t = ctx.theme
		val over = ctx.pointerAllowed && rect.contains(ctx.mouseX, ctx.mouseY)
		val bg = when {
			over && isDanger -> ColorUtil.withAlpha(t.danger, if (t.lightTheme) 34 else 56)
			over -> ColorUtil.withAlpha(t.accent, if (t.lightTheme) 34 else 54)
			else -> ColorUtil.withAlpha(t.controlSurface, if (t.lightTheme) 150 else 108)
		}
		val fg = when {
			over && isDanger -> t.danger
			over -> t.accent
			else -> t.textSecondary
		}
		r.drawSquircleRect(rect.x, rect.y, rect.width, rect.height, 4.5f, bg)
		r.drawIcon(icon, rect.centerX, rect.centerY, 9.2f, fg)
	}

	private fun drawMiniArrowButton(ctx: UiContext, rect: Rect, glyph: String) {
		val r = ctx.renderer
		val t = ctx.theme
		val over = ctx.pointerAllowed && rect.contains(ctx.mouseX, ctx.mouseY)
		val bg = if (over) {
			ColorUtil.withAlpha(t.accent, if (t.lightTheme) 32 else 52)
		} else {
			ColorUtil.withAlpha(t.controlSurface, if (t.lightTheme) 150 else 108)
		}
		val fg = if (over) t.accent else t.textSecondary
		r.drawSquircleRect(rect.x, rect.y, rect.width, rect.height, 4.5f, bg)
		val lh = r.styledLineHeight(TextStyle.BODY)
		r.drawCenteredStyledText(glyph, rect.centerX, rect.y + (rect.height - lh) * 0.5f, TextStyle.BODY, fg)
	}

	override fun mouseClicked(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		if (!UiInput.isLeftButton(button) || !isInteractiveAt(ctx, mouseX, mouseY)) return false
		if (!upRect.isEmpty && upRect.contains(mouseX, mouseY)) {
			onMoveUp?.invoke()
			return true
		}
		if (!downRect.isEmpty && downRect.contains(mouseX, mouseY)) {
			onMoveDown?.invoke()
			return true
		}
		if (!actionRect.isEmpty && actionRect.contains(mouseX, mouseY)) {
			onTransfer()
			return true
		}
		val now = System.nanoTime()
		val isDouble = (now - lastClickNanos) in 1L..350_000_000L
		lastClickNanos = if (isDouble) 0L else now
		if (isDouble) {
			onTransfer()
		}
		return true
	}
}
