package io.github.daqinshihuang.sesame.ui.theme.layouts

import androidx.compose.runtime.*
import io.github.daqinshihuang.sesame.ui.theme.BINDING_GLASS_LEVEL
import io.github.daqinshihuang.sesame.ui.theme.BINDING_GLASS_REFRACTION
import io.github.daqinshihuang.sesame.ui.theme.ThemePackage
import io.github.daqinshihuang.sesame.ui.theme.ThemePrefs
import io.github.daqinshihuang.sesame.ui.theme.ThemeRenderEngines
import io.github.daqinshihuang.sesame.ui.miuix.LiquidGlass as HostGlass

// Schema 2 extensions select only compiled layouts. No executable content is loaded.
internal fun resolveNativeLayout(theme: ThemePackage): HomeStyle? {
    if (theme.renderEngine != ThemeRenderEngines.COMPAT_HOME) return null
    val key = theme.pages["home"]?.str("sesameLayout") ?: return null
    return HomeStyle.entries.firstOrNull { it.name == key }
}


/** 主题预览时使用的兼容层玻璃参数覆盖，不影响当前启用主题的全局状态 */
internal data class PackGlass(
    val level: GlassLevel,
    val refraction: GlassRefraction
)

internal val LocalPackGlass = compositionLocalOf<PackGlass?> { null }

internal val packLevel: GlassLevel @Composable get() {
    LocalPackGlass.current?.let { override ->
        return if (HostGlass.backdropSampling) override.level else GlassLevel.OFF
    }
    return if (HostGlass.backdropSampling) GlassLevel.valueOf(HostGlass.effectiveLevel.name) else GlassLevel.OFF
}
internal val packRefraction: GlassRefraction @Composable get() =
    LocalPackGlass.current?.refraction ?: GlassRefraction.valueOf(HostGlass.refraction.name)

/** 从某个主题自己的设置读取预览用的玻璃档位与折射强度（只读，不改全局偏好） */
internal fun previewPackGlass(theme: ThemePackage): PackGlass {
    val levelDef = theme.effectiveSettings().firstOrNull { it.binding == BINDING_GLASS_LEVEL }
    val levelValue = if (levelDef != null) {
        ThemePrefs.settingValueFor(theme, levelDef.key)
    } else {
        theme.fixedBindings[BINDING_GLASS_LEVEL] ?: "off"
    }
    val rawLevel = when (levelValue) {
        "enhanced" -> GlassLevel.ENHANCED
        "standard" -> GlassLevel.STANDARD
        else -> GlassLevel.OFF
    }
    val refractionDef = theme.effectiveSettings().firstOrNull { it.binding == BINDING_GLASS_REFRACTION }
    val refractionValue = if (refractionDef != null) {
        ThemePrefs.settingValueFor(theme, refractionDef.key)
    } else {
        theme.fixedBindings[BINDING_GLASS_REFRACTION] ?: "medium"
    }
    val refraction = when (refractionValue) {
        "weak" -> GlassRefraction.WEAK
        "strong" -> GlassRefraction.STRONG
        else -> GlassRefraction.MEDIUM
    }
    return PackGlass(level = LiquidGlass.resolve(rawLevel), refraction = refraction)
}
