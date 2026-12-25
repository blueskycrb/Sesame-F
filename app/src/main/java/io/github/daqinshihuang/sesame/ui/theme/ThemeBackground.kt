package io.github.daqinshihuang.sesame.ui.theme

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** 背景图缓存上限：按应用可用堆的 1/8 自适应，限制在 16–48MB，低内存机型不被缓存挤占 */
private val THEME_BG_CACHE_MAX_BYTES: Int
    get() = (Runtime.getRuntime().maxMemory() / 8)
        .coerceIn(16L * 1024 * 1024, 48L * 1024 * 1024)
        .toInt()

private val themeBackgroundCache = object : LruCache<String, Bitmap>(THEME_BG_CACHE_MAX_BYTES) {
    override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount.coerceAtLeast(1)
}

/** 全局主题背景（或预览图）：路径为空返回 null，由调用方决定底色 */
@Composable
fun ThemeBackgroundImage(
    filePath: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    maxDimension: Int = 2048,
    fallbackColor: Color = Color(0xFF0A2236)
) {
    if (filePath.isNullOrBlank()) {
        Box(modifier.background(fallbackColor))
        return
    }
    val bitmap = rememberThemeFileBitmap(filePath, maxDimension)
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = null,
            modifier = modifier,
            contentScale = contentScale
        )
    } else {
        Box(modifier.background(fallbackColor))
    }
}

/** 降采样加载主题图片文件；文件被覆盖导入后按 mtime/大小自动失效缓存 */
@Composable
fun rememberThemeFileBitmap(filePath: String, maxDimension: Int): ImageBitmap? {
    val cacheKey = remember(filePath, maxDimension) {
        val file = File(filePath)
        "${file.absolutePath}|${file.lastModified()}|${file.length()}|$maxDimension"
    }
    val state = produceState<ImageBitmap?>(
        initialValue = themeBackgroundCache.get(cacheKey)?.asImageBitmap(),
        cacheKey,
        maxDimension
    ) {
        val cached = themeBackgroundCache.get(cacheKey)
        if (cached != null) {
            value = cached.asImageBitmap()
            return@produceState
        }
        val bitmap = withContext(Dispatchers.IO) { decodeDownsampledBitmap(filePath, maxDimension) }
        if (bitmap != null) {
            themeBackgroundCache.put(cacheKey, bitmap)
            value = bitmap.asImageBitmap()
        } else {
            value = null
        }
    }
    return state.value
}

private fun decodeDownsampledBitmap(path: String, maxDimension: Int): Bitmap? {
    return try {
        if (!File(path).isFile) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val limit = maxDimension.coerceAtLeast(64)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > limit) sample *= 2
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        BitmapFactory.decodeFile(path, opts)
    } catch (t: Throwable) {
        null
    }
}

/** 按背景顶部区域亮度判断浅色模式下是否应使用深色状态栏图标 */
object ThemeBackgroundSampler {
    fun shouldUseDarkIcons(path: String?): Boolean {
        if (path.isNullOrBlank()) return true
        return try {
            if (!File(path).isFile) return true
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return true
            var sample = 1
            while (bounds.outWidth / sample > 64) sample *= 2
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val bmp = BitmapFactory.decodeFile(path, opts) ?: return true
            try {
                val w = bmp.width
                val h = bmp.height
                if (w <= 0 || h <= 0) return true
                val topH = maxOf(1, (h * 0.14f).toInt().coerceAtMost(h))
                val stepX = maxOf(1, w / 32)
                val stepY = maxOf(1, topH / 12)
                var sum = 0.0
                var count = 0
                var y = 0
                while (y < topH) {
                    var x = 0
                    while (x < w) {
                        val c = bmp.getPixel(x, y)
                        val r = ((c shr 16) and 0xFF) / 255.0
                        val g = ((c shr 8) and 0xFF) / 255.0
                        val b = (c and 0xFF) / 255.0
                        sum += 0.2126 * r + 0.7152 * g + 0.0722 * b
                        count++
                        x += stepX
                    }
                    y += stepY
                }
                // 顶部平均亮度 > 0.6 视为浅色背景 → 使用深色（黑色）状态栏图标
                count > 0 && sum / count > 0.6
            } finally {
                bmp.recycle()
            }
        } catch (t: Throwable) {
            true
        }
    }
}
