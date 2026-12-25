package io.github.daqinshihuang.sesame.ui.theme.online

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.zip.Inflater

/**
 * 远程主题包的最小 zip 读取器：只通过 HTTP Range 读取中央目录和指定条目，
 * 不需要下载完整主题包即可拿到 theme.json / 预览背景图等资源。
 * 遇到不支持 Range 的源或 zip64 时抛出 [RangeUnsupportedException] / [ThemeOnlineException]，由调用方整包回退。
 */
internal class RemoteZip private constructor(
    private val url: String,
    val entries: Map<String, Entry>,
    val totalSize: Long
) {
    data class Entry(
        val name: String,
        val method: Int,
        val flags: Int,
        val compressedSize: Long,
        val uncompressedSize: Long,
        val localHeaderOffset: Long
    )

    suspend fun readEntry(name: String, maxBytes: Long): ByteArray = withContext(Dispatchers.IO) {
        val entry = entries[name] ?: throw ThemeOnlineException("主题包缺少 $name")
        if ((entry.flags and 1) != 0) throw ThemeOnlineException("不支持加密的主题包")
        if (entry.uncompressedSize > maxBytes) throw ThemeOnlineException("$name 超过大小上限")
        if (entry.compressedSize > MAX_COMPRESSED_BYTES) throw ThemeOnlineException("$name 压缩数据过大")
        if (entry.localHeaderOffset < 0 || entry.localHeaderOffset + 30 > totalSize) {
            throw ThemeOnlineException("主题包目录损坏")
        }
        val local = ThemeOnlineNetwork.fetchRange(url, entry.localHeaderOffset, entry.localHeaderOffset + 29, 64)
        if (local.size < 30 || u32(local, 0) != 0x04034b50L) throw ThemeOnlineException("主题包文件头损坏")
        val nameLen = u16(local, 26)
        val extraLen = u16(local, 28)
        val dataStart = entry.localHeaderOffset + 30 + nameLen + extraLen
        if (dataStart < 0 || dataStart + entry.compressedSize > totalSize) {
            throw ThemeOnlineException("主题包数据范围损坏")
        }
        val compressed = if (entry.compressedSize <= 0L) {
            ByteArray(0)
        } else {
            ThemeOnlineNetwork.fetchRange(
                url,
                dataStart,
                dataStart + entry.compressedSize - 1,
                maxBytes = MAX_COMPRESSED_BYTES
            )
        }
        val data = when (entry.method) {
            0 -> {
                if (compressed.size.toLong() > maxBytes) throw ThemeOnlineException("$name 超过大小上限")
                compressed
            }
            8 -> inflate(compressed, maxBytes, name)
            else -> throw ThemeOnlineException("不支持的压缩方式（${entry.method}）")
        }
        if (entry.uncompressedSize > 0L && data.size.toLong() != entry.uncompressedSize) {
            throw ThemeOnlineException("$name 大小与目录记录不一致")
        }
        data
    }

    fun close() = Unit

    companion object {
        private const val MAX_CENTRAL_DIR_BYTES = 4L * 1024 * 1024
        private const val MAX_COMPRESSED_BYTES = 16L * 1024 * 1024
        private const val MAX_ENTRIES = 128

        suspend fun open(url: String): RemoteZip = withContext(Dispatchers.IO) {
            val totalSize = ThemeOnlineNetwork.probeTotalSize(url)
            if (totalSize < 22L) throw ThemeOnlineException("不是有效的主题包")
            val tailLen = minOf(totalSize, 22L + 65535L).toInt()
            val tailStart = totalSize - tailLen
            val tail = ThemeOnlineNetwork.fetchRange(url, tailStart, totalSize - 1, tailLen + 16L)
            if (tail.size < 22) throw ThemeOnlineException("主题包目录不完整")

            var eocd = -1
            var fallback = -1
            for (i in tail.size - 22 downTo 0) {
                if (u32(tail, i) == 0x06054b50L) {
                    if (fallback < 0) fallback = i
                    val commentLen = u16(tail, i + 20)
                    if (i + 22 + commentLen == tail.size) {
                        eocd = i
                        break
                    }
                }
            }
            if (eocd < 0) eocd = fallback
            if (eocd < 0) throw ThemeOnlineException("不是有效的 zip 主题包")

            val entriesTotal = u16(tail, eocd + 10)
            val cdSize = u32(tail, eocd + 12)
            val cdOffset = u32(tail, eocd + 16)
            if (entriesTotal == 0xFFFF || cdSize == 0xFFFFFFFFL || cdOffset == 0xFFFFFFFFL) {
                throw ThemeOnlineException("不支持 zip64 主题包")
            }
            if (cdSize <= 0L || cdSize > MAX_CENTRAL_DIR_BYTES) throw ThemeOnlineException("主题包目录过大")
            if (cdOffset < 0 || cdOffset + cdSize > totalSize) throw ThemeOnlineException("主题包目录偏移无效")
            val cd = ThemeOnlineNetwork.fetchRange(url, cdOffset, cdOffset + cdSize - 1, MAX_CENTRAL_DIR_BYTES + 16L)

            val entries = LinkedHashMap<String, Entry>()
            var pos = 0
            while (pos + 46 <= cd.size) {
                if (u32(cd, pos) != 0x02014b50L) break
                val flags = u16(cd, pos + 8)
                val method = u16(cd, pos + 10)
                val compressed = u32(cd, pos + 20)
                val uncompressed = u32(cd, pos + 24)
                val nameLen = u16(cd, pos + 28)
                val extraLen = u16(cd, pos + 30)
                val commentLen = u16(cd, pos + 32)
                val localOffset = u32(cd, pos + 42)
                val recordLen = 46 + nameLen + extraLen + commentLen
                if (nameLen <= 0 || pos + recordLen > cd.size) break
                if (compressed == 0xFFFFFFFFL || uncompressed == 0xFFFFFFFFL || localOffset == 0xFFFFFFFFL) {
                    throw ThemeOnlineException("不支持 zip64 主题包")
                }
                val name = String(cd, pos + 46, nameLen, Charsets.UTF_8)
                if (!name.endsWith("/") && name.isNotEmpty()) {
                    entries[name] = Entry(name, method, flags, compressed, uncompressed, localOffset)
                    if (entries.size > MAX_ENTRIES) throw ThemeOnlineException("主题包文件数量过多")
                }
                pos += recordLen
            }
            if (entries.isEmpty()) throw ThemeOnlineException("主题包为空")
            RemoteZip(url, entries, totalSize)
        }

        private fun inflate(compressed: ByteArray, maxBytes: Long, name: String): ByteArray {
            val inflater = Inflater(true)
            try {
                inflater.setInput(compressed)
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(8 * 1024)
                var total = 0L
                while (!inflater.finished()) {
                    val count = inflater.inflate(buffer)
                    if (count > 0) {
                        total += count
                        if (total > maxBytes) throw ThemeOnlineException("$name 解压后超过大小上限")
                        out.write(buffer, 0, count)
                    } else if (inflater.needsInput() || inflater.needsDictionary()) {
                        break
                    }
                }
                if (!inflater.finished()) throw ThemeOnlineException("$name 解压失败")
                return out.toByteArray()
            } finally {
                inflater.end()
            }
        }

        private fun u16(bytes: ByteArray, offset: Int): Int =
            (bytes[offset].toInt() and 0xFF) or ((bytes[offset + 1].toInt() and 0xFF) shl 8)

        private fun u32(bytes: ByteArray, offset: Int): Long =
            (bytes[offset].toLong() and 0xFF) or
                ((bytes[offset + 1].toLong() and 0xFF) shl 8) or
                ((bytes[offset + 2].toLong() and 0xFF) shl 16) or
                ((bytes[offset + 3].toLong() and 0xFF) shl 24)
    }
}
