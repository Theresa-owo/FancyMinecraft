package net.theresa.fancymc.feature.gui.ingame

import com.google.common.hash.Hashing
import com.mojang.blaze3d.platform.NativeImage
import net.minecraft.client.renderer.texture.DynamicTexture
import net.minecraft.client.renderer.texture.TextureManager
import net.minecraft.resources.Identifier
import net.minecraft.server.packs.repository.Pack
import net.minecraft.server.packs.repository.PackDetector
import net.minecraft.util.Util
import net.minecraft.world.level.validation.DirectoryValidator
import net.minecraft.world.level.validation.ForbiddenSymlinkInfo
import org.slf4j.LoggerFactory
import java.io.IOException
import java.nio.file.FileSystems
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardWatchEventKinds
import java.nio.file.WatchService

/**
 * 资源包动态图标加载与释放缓存。
 *
 * 独立托管每个资源包的 `pack.png` 动态纹理，避免调用原版未初始化 `PackSelectionScreen` 的 `iconGetter` 引发 NPE，
 * 并在界面关闭时统一释放所有动态注册的 GPU 纹理，防止显存泄漏。
 */
internal class PackIconLoader {
	private val cachedIcons = HashMap<String, Identifier>()
	private val dynamicTextureIds = LinkedHashSet<Identifier>()

	fun getOrLoad(textureManager: TextureManager, pack: Pack): Identifier =
		cachedIcons.computeIfAbsent(pack.id) { loadIconInternal(textureManager, pack) }

	private fun loadIconInternal(textureManager: TextureManager, pack: Pack): Identifier {
		return try {
			pack.openMetadata().use { metadata ->
				val supplier = metadata.getRootResource("pack.png") ?: return DEFAULT_ICON
				val sanitized = Util.sanitizeName(pack.id, Identifier::validPathChar)
				val hash = Hashing.sha256().hashUnencodedChars(pack.id).toString().take(32)
				val iconId = Identifier.withDefaultNamespace("pack/$sanitized/$hash/icon")
				supplier.get().use { input ->
					val image = NativeImage.read(input)
					try {
						textureManager.register(iconId, DynamicTexture({ iconId.toString() }, image))
						dynamicTextureIds.add(iconId)
					} catch (t: Throwable) {
						runCatching { image.close() }
						throw t
					}
				}
				iconId
			}
		} catch (e: Exception) {
			LOGGER.warn("读取资源包图标失败：{}", pack.id, e)
			DEFAULT_ICON
		}
	}

	/** 释放所有由本加载器注册的动态图标纹理并清空内存缓存。 */
	fun releaseAll(textureManager: TextureManager) {
		for (id in dynamicTextureIds) {
			runCatching { textureManager.release(id) }
		}
		dynamicTextureIds.clear()
		cachedIcons.clear()
	}

	companion object {
		private val LOGGER = LoggerFactory.getLogger("FancyMinecraft/PackIcons")
		val DEFAULT_ICON: Identifier = Identifier.withDefaultNamespace("textures/misc/unknown_pack.png")
	}
}

/**
 * 资源包目录文件变更监听器（封装 JDK [WatchService]，确保在 `removed()` 中彻底关闭释放句柄）。
 */
internal class PackDirectoryWatcher private constructor(
	private val watchService: WatchService,
	private val rootDir: Path,
) : AutoCloseable {

	private fun registerDirectory(dir: Path) {
		dir.register(
			watchService,
			StandardWatchEventKinds.ENTRY_CREATE,
			StandardWatchEventKinds.ENTRY_DELETE,
			StandardWatchEventKinds.ENTRY_MODIFY,
		)
	}

	fun pollChanged(): Boolean {
		var changed = false
		while (true) {
			val key = watchService.poll() ?: break
			for (event in key.pollEvents()) {
				changed = true
				if (key.watchable() == rootDir && event.kind() == StandardWatchEventKinds.ENTRY_CREATE) {
					val ctx = event.context() as? Path
					if (ctx != null) {
						val sub = rootDir.resolve(ctx)
						if (Files.isDirectory(sub)) {
							runCatching { registerDirectory(sub) }
						}
					}
				}
			}
			key.reset()
		}
		return changed
	}

	override fun close() {
		runCatching { watchService.close() }
	}

	companion object {
		private val LOGGER = LoggerFactory.getLogger("FancyMinecraft/PackWatcher")

		fun create(packDir: Path): PackDirectoryWatcher? {
			var service: WatchService? = null
			return try {
				Files.createDirectories(packDir)
				service = FileSystems.getDefault().newWatchService()
				val watcher = PackDirectoryWatcher(service, packDir)
				watcher.registerDirectory(packDir)
				Files.newDirectoryStream(packDir).use { stream ->
					for (child in stream) {
						if (Files.isDirectory(child)) {
							runCatching { watcher.registerDirectory(child) }
						}
					}
				}
				watcher
			} catch (e: IOException) {
				runCatching { service?.close() }
				LOGGER.warn("初始化资源包目录监听失败：{}", packDir, e)
				null
			}
		}
	}
}

/**
 * 拖入资源包路径合法性与符号链接安全校验器（复刻原版 [PackDetector] 规则）。
 */
internal class PackDropValidator(
	directoryValidator: DirectoryValidator,
) : PackDetector<Path>(directoryValidator) {

	data class Result(
		val validPacks: List<Path>,
		val rejectedPaths: List<Path>,
		val symlinkIssues: List<ForbiddenSymlinkInfo>,
	)

	override fun createZipPack(path: Path): Path = path

	override fun createDirectoryPack(path: Path): Path = path

	fun validate(paths: List<Path>): Result {
		val valid = ArrayList<Path>(paths.size)
		val rejected = ArrayList<Path>()
		val symlinks = ArrayList<ForbiddenSymlinkInfo>()
		for (path in paths) {
			try {
				val detected = detectPackResources(path, symlinks)
				if (detected != null) {
					valid.add(detected)
				} else {
					rejected.add(path)
				}
			} catch (e: IOException) {
				LOGGER.warn("校验拖入资源包失败：{}", path, e)
				rejected.add(path)
			}
		}
		return Result(valid, rejected, symlinks)
	}

	companion object {
		private val LOGGER = LoggerFactory.getLogger("FancyMinecraft/PackDrop")
	}
}
