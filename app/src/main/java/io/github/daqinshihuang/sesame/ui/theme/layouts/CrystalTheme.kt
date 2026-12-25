package io.github.daqinshihuang.sesame.ui.theme.layouts

import io.github.daqinshihuang.sesame.ui.miuix.*

import androidx.compose.runtime.*
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import io.github.daqinshihuang.sesame.ui.theme.ThemePalette
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 卡片圆角：全项目统一，改这一处即可全局对齐 */
internal object CrystalPalette {
    val accent = Color(0xFF2B6EFF)
    val ink = Color(0xFF172033)
    val secondary = Color(0xFF52607A)
    val base = Color(0xFFF6F7FB)

    val hero = Brush.linearGradient(0f to Color(0xFF4F9CFF), .54f to Color(0xFF2C6EFF), 1f to Color(0xFF6A7CFF))
    val actions = listOf(
        listOf(Color(0xFF78B8FF), Color(0xFF2667FF)),
        listOf(Color(0xFFFFCF66), Color(0xFFFF8C1A)),
        listOf(Color(0xFF66E6A8), Color(0xFF16B376)),
        listOf(Color(0xFFFFE066), Color(0xFFF59E0B))
    )
    val radius = 20.dp
    val card = 18.dp
    val input = 14.dp
    val pad = 14.dp
    val gap = 12.dp
    val top = Color(0xFFDCEEFF)
    val haze = Color(0xFFEFF6FF)
    val soft = Color(0xFFE6F0FF)
    val link = Color(0xFF1F5BE0)
    val muted = Color(0xFF8A96AD)
    val surface2 = Color(0xFFEEF4FC)
    val deep = Color(0xFF101A2D)
    val nightPanel = Color(0xFF1C2A43)
    val nightInk = Color(0xFFF1F6FF)
    val nightSummary = Color(0xFFB5C6E1)
    val warm = Brush.linearGradient(listOf(Color(0xFFFFBA3B), Color(0xFFFF9326)))
    val promotion = Brush.linearGradient(listOf(Color(0xFF2A6BFF), Color(0xFF4B9EFF), Color(0xFF2959F2)))
    val success = Color(0xFF18B87E)
    val peach = listOf(Color(0xFFFFF6E3), Color(0xFFFFECC7))
    val ice = listOf(Color(0xFFEAF4FF), Color(0xFFD8E9FF))
    val caramel = Color(0xFF704511)
    val navy = Color(0xFF143266)
}


internal object Aqua {
    val tint = CrystalPalette.top
    val canvas = CrystalPalette.surface2
    val accent = CrystalPalette.accent
    val ink = CrystalPalette.link
    val night = CrystalPalette.deep
    val mint = Color(0xFF9EC9FF)
    val secondary = CrystalPalette.secondary
    val divider = Color(0x12172033)
    val rim = Color.White.copy(alpha = .62f)
    fun surface(dark: Boolean) = if (dark) night.copy(alpha = .58f) else Color.White.copy(alpha = .42f)
    fun label(dark: Boolean) = if (dark) mint else ink
    fun wash(dark: Boolean) = if (dark) Brush.verticalGradient(
        listOf(Color(0xFF193962), night, night)
    ) else Brush.verticalGradient(0f to tint, .22f to CrystalPalette.haze, .46f to CrystalPalette.base, 1f to CrystalPalette.base)
}


@Immutable
internal data class CrystalColors(
    val dark: Boolean,
    val primary: Color,
    val style: HomeStyle? = null,
    /** 当前生效的主题包调色板（浅色或深色，由宿主按模式解析） */
    val palette: ThemePalette? = null,
    /** 深色下实心填充主色：取主题包浅色 tokens 的品牌主色，避免浅色强调色配白字 */
    val lightPrimary: Color? = null
) {
    val surface = palette?.background
        ?: style?.bottom ?: if (dark) CrystalPalette.deep else CrystalPalette.base
    val surfaceContainer = palette?.let { if (dark) it.cardTop else it.surface }
        ?: if (dark) CrystalPalette.nightPanel else Color.White
    val onBackground = palette?.textPrimary
        ?: style?.ink ?: if (dark) CrystalPalette.nightInk else CrystalPalette.ink
    val onSurface = onBackground
    val onSurfaceVariantSummary = palette?.textSecondary
        ?: style?.ink?.copy(alpha = .72f) ?: if (dark) CrystalPalette.nightSummary else CrystalPalette.secondary
    val error = palette?.error
        ?: if (dark) Color(0xFFFF989D) else Color(0xFFCB3349)
    /** 实心填充（日历表头、选中日期等）沿用主题包浅色模式品牌主色 */
    val primaryFill = if (dark && lightPrimary != null) lightPrimary else primary
    val onPrimaryFill = if (primaryFill.luminance() > 0.55f) Color(0xFF17110E) else Color.White
}

internal val LocalCrystal = staticCompositionLocalOf { CrystalColors(false, CrystalPalette.accent) }

internal object CrystalTheme {
    val colorScheme: CrystalColors @Composable get() = LocalCrystal.current
    object textStyles {
        val body2 = TextStyle(fontSize = 13.sp, lineHeight = 19.sp)
        val headline1 = TextStyle(fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
internal fun ProvideCrystalTheme(dark: Boolean, monet: Boolean, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val brand = if (monet && android.os.Build.VERSION.SDK_INT >= 31) {
        Color(context.getColor(if (dark) android.R.color.system_accent1_200 else android.R.color.system_accent1_600))
    } else if (dark) Aqua.mint else CrystalPalette.accent
    CompositionLocalProvider(LocalCrystal provides remember(dark, brand) { CrystalColors(dark, brand) }, content = content)
}
internal object GlassMaterial {
    const val light=.42f
    const val dense=.62f
    const val dark=.58f
    const val fallback=.74f
    val rim=Color.White.copy(alpha=.62f)
    val blur=12.dp
}
