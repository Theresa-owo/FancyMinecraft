package net.theresa.fancymc

import net.theresa.fancymc.render.UiMegaAtlasLayout
import net.theresa.fancymc.ui.GuiTakeoverRouter
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

/**
 * 架构分层边界与基础容量契约守卫测试。
 *
 * 将「零反向依赖」「图集扩容不越界/不重叠」「路由网关隔离」固化为自动化断言，
 * 确保后续大规模接入新功能模块与原版 GUI 接管时不会发生架构退化。
 */
class ArchitectureGuardTest {

	@Test
	fun megaAtlasSupports126NonOverlappingIconSlotsWithin1024Texture() {
		assertEquals(1024, UiMegaAtlasLayout.ATLAS_W)
		assertEquals(1024, UiMegaAtlasLayout.ATLAS_H)
		assertEquals(126, UiMegaAtlasLayout.MAX_ICON_SLOTS)

		val baseRegions = listOf(
			UiMegaAtlasLayout.SQUIRCLE_FILLED,
			UiMegaAtlasLayout.SQUIRCLE_BORDER,
			UiMegaAtlasLayout.SOFT_SHADOW,
			UiMegaAtlasLayout.ROUNDED_FILLED,
			UiMegaAtlasLayout.ROUNDED_BORDER,
			UiMegaAtlasLayout.CIRCLE,
			UiMegaAtlasLayout.RING,
			UiMegaAtlasLayout.CIRCLE_SHADOW,
			UiMegaAtlasLayout.MULTICOLOR_RING,
		)
		val fullSlotRegions = (0 until UiMegaAtlasLayout.MAX_ICON_SLOTS).map { slot ->
			UiMegaAtlasLayout.iconRegionForSlot(slot)
		}
		val all = baseRegions + fullSlotRegions

		// 校验全部 9 基础图块 + 126 图标槽位严格在 1024×1024 纹理边界内，且保持 >= 4px 保护边防止双线性采样渗色
		for ((idx, reg) in all.withIndex()) {
			assertTrue(reg.px >= 4, "槽位 $idx 左边距不足 4px: $reg")
			assertTrue(reg.py >= 4, "槽位 $idx 顶边距不足 4px: $reg")
			assertTrue(reg.px + reg.w <= UiMegaAtlasLayout.ATLAS_W - 4, "槽位 $idx 右边界溢出: $reg")
			assertTrue(reg.py + reg.h <= UiMegaAtlasLayout.ATLAS_H - 4, "槽位 $idx 底边界溢出: $reg")
		}
		for (i in all.indices) {
			val a = all[i]
			for (j in i + 1 until all.size) {
				val b = all[j]
				val separatedX = a.px + a.w + 4 <= b.px || b.px + b.w + 4 <= a.px
				val separatedY = a.py + a.h + 4 <= b.py || b.py + b.h + 4 <= a.py
				assertTrue(separatedX || separatedY, "图集槽位 $i ($a) 与 $j ($b) 保护边重叠或间距不足 4px")
			}
		}
	}

	@Test
	fun guiTakeoverRouterDecouplesTitleReplacementQuery() {
		try {
			GuiTakeoverRouter.setTitleScreenReplacedSupplier { false }
			assertFalse(GuiTakeoverRouter.isTitleScreenReplaced())

			GuiTakeoverRouter.setTitleScreenReplacedSupplier { true }
			assertTrue(GuiTakeoverRouter.isTitleScreenReplaced())
		} finally {
			GuiTakeoverRouter.setTitleScreenReplacedSupplier { false }
		}
	}

	@Test
	fun packageDependencyBoundariesHaveZeroReverseCoupling() {
		val ktRoot = Paths.get("src/client/kotlin/net/theresa/fancymc")
		val javaRoot = Paths.get("src/client/java/net/theresa/fancymc")
		assertTrue(Files.isDirectory(ktRoot), "未找到客户端 Kotlin 源码目录: $ktRoot")

		val violations = mutableListOf<String>()

		// 1. hub/ 仅允许引用 feature 顶层契约，严禁 import 具体业务功能子包 feature.<subpkg>.*
		val featureSubpkgRegex = Regex("""^\s*import\s+net\.theresa\.fancymc\.feature\.([a-z0-9_]+)\.""")
		scanImports(ktRoot.resolve("hub")) { file, line ->
			if (featureSubpkgRegex.containsMatchIn(line)) {
				violations += "[hub -> feature 子包] $file : ${line.trim()}"
			}
		}

		// 2. config/ 仅允许引用 feature 顶层抽象注册表，严禁依赖具体 feature.<subpkg>.* 或 hub.*
		val hubRegex = Regex("""^\s*import\s+net\.theresa\.fancymc\.hub\.""")
		scanImports(ktRoot.resolve("config")) { file, line ->
			if (featureSubpkgRegex.containsMatchIn(line) || hubRegex.containsMatchIn(line)) {
				violations += "[config -> feature 子包/hub] $file : ${line.trim()}"
			}
		}

		// 3. UI 底层组件与布局框架（core / animation / theme / layout / components / dsl / ui）严禁反向依赖 feature.* 或 hub.*
		val featureOrHubRegex = Regex("""^\s*import\s+net\.theresa\.fancymc\.(feature|hub)\.""")
		for (infraPkg in listOf("core", "animation", "theme", "layout", "components", "dsl", "ui")) {
			scanImports(ktRoot.resolve(infraPkg)) { file, line ->
				if (featureOrHubRegex.containsMatchIn(line)) {
					violations += "[$infraPkg -> feature/hub] $file : ${line.trim()}"
				}
			}
		}

		// 4. mixin/ 注入层严禁直连 feature.* 或 hub.*（须统一经由 ui.GuiTakeoverRouter 等解耦网关）
		scanImports(javaRoot.resolve("mixin")) { file, line ->
			if (featureOrHubRegex.containsMatchIn(line)) {
				violations += "[mixin -> feature/hub] $file : ${line.trim()}"
			}
		}

		// 5. 各业务功能子包 feature/<A> 之间保持垂直解耦，禁止跨子包直接 import 其他 feature/<B>
		val featureDir = ktRoot.resolve("feature")
		if (Files.isDirectory(featureDir)) {
			Files.list(featureDir).use { subDirs ->
				subDirs.filter { Files.isDirectory(it) }.forEach { subDir ->
					val selfPkg = subDir.fileName.toString()
					scanImports(subDir) { file, line ->
						val match = featureSubpkgRegex.find(line)
						val targetPkg = match?.groupValues?.getOrNull(1)
						if (targetPkg != null && targetPkg != selfPkg) {
							violations += "[feature.$selfPkg -> feature.$targetPkg 跨功能直连] $file : ${line.trim()}"
						}
					}
				}
			}
		}

		assertTrue(
			violations.isEmpty(),
			"检测到破坏分层解耦的反向 import（请通过契约接口或 GuiTakeoverRouter 路由解耦）:\n" + violations.joinToString("\n"),
		)
	}

	private fun scanImports(dir: Path, onImportLine: (Path, String) -> Unit) {
		if (!Files.isDirectory(dir)) return
		Files.walk(dir).use { stream ->
			stream.filter { p ->
				Files.isRegularFile(p) && (p.toString().endsWith(".kt") || p.toString().endsWith(".java"))
			}.forEach { file ->
				for (line in Files.readAllLines(file)) {
					if (line.trimStart().startsWith("import ")) {
						onImportLine(file, line)
					}
				}
			}
		}
	}
}
