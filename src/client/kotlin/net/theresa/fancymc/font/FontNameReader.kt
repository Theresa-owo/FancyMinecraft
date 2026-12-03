package net.theresa.fancymc.font

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.nio.charset.StandardCharsets
import java.nio.file.Path
import java.nio.file.StandardOpenOption

/**
 * 极速无外部依赖 TrueType / OpenType / TTC 字体元数据（`name` 表）解析器。
 *
 * 仅按偏移读取文件头与几 KB 大小的 `name` 表（绝不加载整文件字形轮廓与 FreeType 面），
 * 扫描系统内数百个字体文件仅需十几毫秒，即可准确提取中英文字体家族名与子族名。
 */
object FontNameReader {
	data class ParsedFontNames(
		val zhDisplayName: String?,
		val enDisplayName: String?,
	) {
		val isEmpty: Boolean
			get() = zhDisplayName.isNullOrBlank() && enDisplayName.isNullOrBlank()
	}

	private const val TAG_TTCF = 0x74746366 // 'ttcf'
	private const val TAG_NAME = 0x6E616D65 // 'name'
	private const val TAG_OTTO = 0x4F54544F // 'OTTO'
	private const val TAG_TRUE = 0x74727565 // 'true'
	private const val TAG_SFNT_V1 = 0x00010000

	// 常见中文 Windows Language IDs：简中 (0x0804)、新加坡简中 (0x1004)、繁中 (0x0404/0x0C04/0x1404)
	private val ZH_SIMPLIFIED_LANGS = setOf(0x0804, 0x1004)
	private val ZH_TRADITIONAL_LANGS = setOf(0x0404, 0x0C04, 0x1404)
	private const val EN_US_LANG = 0x0409

	/** 从指定 `.ttf` / `.otf` / `.ttc` 文件极速读取本地化中英文展示名。 */
	fun readNames(path: Path): ParsedFontNames = runCatching {
		FileChannel.open(path, StandardOpenOption.READ).use { channel ->
			val fileSize = channel.size()
			if (fileSize < 12L) return ParsedFontNames(null, null)

			val header = readChunk(channel, 0L, minOf(fileSize, 64L).toInt())
			val magic = header.getInt(0)
			val sfntOffset = when (magic) {
				TAG_TTCF -> {
					if (header.limit() < 16) return ParsedFontNames(null, null)
					val numFonts = header.getInt(8)
					if (numFonts <= 0) return ParsedFontNames(null, null)
					header.getInt(12).toLong() and 0xFFFFFFFFL
				}
				TAG_SFNT_V1, TAG_OTTO, TAG_TRUE -> 0L
				else -> return ParsedFontNames(null, null)
			}

			if (sfntOffset + 12L > fileSize) return ParsedFontNames(null, null)
			val sfntHead = readChunk(channel, sfntOffset, 12)
			val numTables = sfntHead.getShort(4).toInt() and 0xFFFF
			if (numTables <= 0 || numTables > 256) return ParsedFontNames(null, null)

			val dirBytes = numTables * 16
			if (sfntOffset + 12L + dirBytes > fileSize) return ParsedFontNames(null, null)
			val tableDir = readChunk(channel, sfntOffset + 12L, dirBytes)

			var nameOffset = -1L
			var nameLength = 0
			for (i in 0 until numTables) {
				val base = i * 16
				if (tableDir.getInt(base) == TAG_NAME) {
					nameOffset = tableDir.getInt(base + 8).toLong() and 0xFFFFFFFFL
					nameLength = tableDir.getInt(base + 12)
					break
				}
			}
			if (nameOffset < 0L || nameLength < 6 || nameLength > 2 * 1024 * 1024) {
				return ParsedFontNames(null, null)
			}
			val safeLen = minOf(nameLength.toLong(), fileSize - nameOffset).toInt()
			if (safeLen < 6) return ParsedFontNames(null, null)

			parseNameTable(readChunk(channel, nameOffset, safeLen))
		}
	}.getOrElse { ParsedFontNames(null, null) }

	/** 纯内存解析 OpenType `name` 表字节（供文件读取与单元测试共用）。 */
	fun parseNameTable(buf: ByteBuffer): ParsedFontNames {
		buf.order(ByteOrder.BIG_ENDIAN)
		val limit = buf.limit()
		if (limit < 6) return ParsedFontNames(null, null)

		val count = buf.getShort(2).toInt() and 0xFFFF
		val stringOffset = buf.getShort(4).toInt() and 0xFFFF
		if (count <= 0 || stringOffset >= limit) return ParsedFontNames(null, null)

		var zhFull: String? = null
		var zhFullPriority = -1
		var zhFamily: String? = null
		var zhFamilyPriority = -1
		var zhSubfamily: String? = null
		var zhSubPriority = -1

		var enFull: String? = null
		var enFullPriority = -1
		var enFamily: String? = null
		var enFamilyPriority = -1
		var enSubfamily: String? = null
		var enSubPriority = -1

		val maxRecords = minOf(count, (limit - 6) / 12)
		for (i in 0 until maxRecords) {
			val recOff = 6 + i * 12
			val platformId = buf.getShort(recOff).toInt() and 0xFFFF
			val encodingId = buf.getShort(recOff + 2).toInt() and 0xFFFF
			val languageId = buf.getShort(recOff + 4).toInt() and 0xFFFF
			val nameId = buf.getShort(recOff + 6).toInt() and 0xFFFF
			val strLen = buf.getShort(recOff + 8).toInt() and 0xFFFF
			val strOff = buf.getShort(recOff + 10).toInt() and 0xFFFF

			if (nameId !in setOf(1, 2, 4, 16, 17) || strLen <= 0) continue
			val start = stringOffset + strOff
			if (start < 0 || start + strLen > limit) continue

			val decoded = decodeNameString(buf, start, strLen, platformId, encodingId)?.trim() ?: continue
			if (decoded.isEmpty()) continue

			val isWinUnicode = platformId == 3 && (encodingId == 1 || encodingId == 10)
			val isUnicode = platformId == 0
			val isMacRoman = platformId == 1 && encodingId == 0
			if (!isWinUnicode && !isUnicode && !isMacRoman) continue

			val isZh = isWinUnicode && (languageId in ZH_SIMPLIFIED_LANGS || languageId in ZH_TRADITIONAL_LANGS)
			val isEn = (isWinUnicode && (languageId == EN_US_LANG || (languageId and 0xFF) == 0x09)) ||
				isUnicode ||
				(isMacRoman && languageId == 0)

			if (isZh) {
				val langScore = if (languageId in ZH_SIMPLIFIED_LANGS) 20 else 10
				when (nameId) {
					4 -> if (langScore > zhFullPriority) {
						zhFull = decoded; zhFullPriority = langScore
					}
					16 -> if (langScore + 5 > zhFamilyPriority) {
						zhFamily = decoded; zhFamilyPriority = langScore + 5
					}
					1 -> if (langScore > zhFamilyPriority) {
						zhFamily = decoded; zhFamilyPriority = langScore
					}
					17 -> if (langScore + 5 > zhSubPriority) {
						zhSubfamily = decoded; zhSubPriority = langScore + 5
					}
					2 -> if (langScore > zhSubPriority) {
						zhSubfamily = decoded; zhSubPriority = langScore
					}
				}
			} else if (isEn) {
				val baseScore = when {
					isWinUnicode && languageId == EN_US_LANG -> 30
					isWinUnicode -> 20
					isUnicode -> 15
					else -> 10
				}
				when (nameId) {
					4 -> if (baseScore > enFullPriority) {
						enFull = decoded; enFullPriority = baseScore
					}
					16 -> if (baseScore + 5 > enFamilyPriority) {
						enFamily = decoded; enFamilyPriority = baseScore + 5
					}
					1 -> if (baseScore > enFamilyPriority) {
						enFamily = decoded; enFamilyPriority = baseScore
					}
					17 -> if (baseScore + 5 > enSubPriority) {
						enSubfamily = decoded; enSubPriority = baseScore + 5
					}
					2 -> if (baseScore > enSubPriority) {
						enSubfamily = decoded; enSubPriority = baseScore
					}
				}
			}
		}

		val finalZh = composeDisplayName(zhFamily, zhSubfamily, zhFull)
		val finalEn = composeDisplayName(enFamily, enSubfamily, enFull)
		return ParsedFontNames(finalZh, finalEn)
	}

	private fun composeDisplayName(family: String?, subfamily: String?, full: String?): String? {
		val fam = family?.trim().orEmpty()
		val sub = subfamily?.trim().orEmpty()
		val fullClean = full?.trim().orEmpty()
		if (fam.isNotEmpty()) {
			val isDefaultWeight = sub.isEmpty() ||
				sub.equals("Regular", ignoreCase = true) ||
				sub.equals("Normal", ignoreCase = true) ||
				sub.equals("Book", ignoreCase = true) ||
				sub == "常规" || sub == "标准"
			return if (isDefaultWeight || fam.endsWith(sub, ignoreCase = true)) {
				fam
			} else {
				"$fam $sub"
			}
		}
		return fullClean.ifEmpty { null }
	}

	private fun decodeNameString(
		buf: ByteBuffer,
		offset: Int,
		length: Int,
		platformId: Int,
		encodingId: Int,
	): String? {
		val bytes = ByteArray(length)
		val dup = buf.duplicate()
		dup.position(offset)
		dup.get(bytes)
		val charset = when {
			platformId == 3 && (encodingId == 1 || encodingId == 10) -> StandardCharsets.UTF_16BE
			platformId == 0 -> StandardCharsets.UTF_16BE
			platformId == 1 && encodingId == 0 -> StandardCharsets.ISO_8859_1
			else -> return null
		}
		val text = String(bytes, charset).replace("\u0000", "")
		// 过滤乱码或控制字符
		if (text.any { it < ' ' && it != '\t' }) return null
		return text
	}

	private fun readChunk(channel: FileChannel, offset: Long, length: Int): ByteBuffer {
		val buf = ByteBuffer.allocate(length)
		var pos = offset
		while (buf.hasRemaining()) {
			val n = channel.read(buf, pos)
			if (n <= 0) break
			pos += n
		}
		buf.flip()
		buf.order(ByteOrder.BIG_ENDIAN)
		return buf
	}
}
