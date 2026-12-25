package io.github.daqinshihuang.sesame.ui.theme.layouts

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import io.github.daqinshihuang.sesame.ui.theme.ThemePackage
import io.github.daqinshihuang.sesame.ui.theme.ThemePrefs
import io.github.daqinshihuang.sesame.ui.theme.rememberThemeFileBitmap

/** 预览指定非当前主题时，主题资源从该主题包读取；为空时沿用当前启用主题 */
internal val LocalThemeAssetPackage = compositionLocalOf<ThemePackage?> { null }

/**
 * 主题包内的可选插画资源：图片由主题包自带（crystal_shield / crystal_suitcase / crystal_banner），
 * 宿主 APK 不内置任何主题图片；旧包没有对应图片时静默留空。
 */
@Composable
internal fun ThemeAssetImage(
    name: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit
) {
    val theme = LocalThemeAssetPackage.current ?: ThemePrefs.activeTheme
    val file = listOf("$name.webp", "$name.png", "$name.jpg", "$name.jpeg")
        .asSequence()
        .mapNotNull { theme.resolveFile(it) }
        .firstOrNull { it.isFile }
    val bitmap = file?.let { rememberThemeFileBitmap(it.absolutePath, 1024) }
    if (bitmap != null) {
        Image(bitmap = bitmap, contentDescription = null, modifier = modifier, contentScale = contentScale)
    } else {
        Box(modifier)
    }
}
