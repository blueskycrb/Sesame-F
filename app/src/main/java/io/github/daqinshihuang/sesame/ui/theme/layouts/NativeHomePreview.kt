package io.github.daqinshihuang.sesame.ui.theme.layouts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import io.github.daqinshihuang.sesame.ui.miuix.LiquidGlass as HostGlass
import io.github.daqinshihuang.sesame.ui.miuix.LogType
import io.github.daqinshihuang.sesame.ui.theme.ThemePackage
import io.github.daqinshihuang.sesame.ui.theme.previewSampleIllustratedPage
import io.github.daqinshihuang.sesame.ui.theme.resolveThemePalette
import java.time.LocalDate
import java.time.LocalTime

/**
 * 六套兼容布局的实时预览：复用真实首页内容，但使用示例数据与空操作回调，
 * 不触碰真实统计、日志文件、偏好或宿主 Activity。
 */
@Composable
internal fun NativeHomePreview(
    theme: ThemePackage,
    style: HomeStyle,
    dark: Boolean,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val today = remember { LocalDate.now() }
    val sample = remember(today) { previewSampleIllustratedPage(today) }
    val todayTotals = remember(sample) {
        DailyTotals(sample.dayCollected, sample.dayHelped, sample.dayWatered, sample.dayWateringCount)
    }
    val days = remember(sample, todayTotals, today) {
        (0..6).associate { offset ->
            val date = today.minusDays((6 - offset).toLong())
            date to DailyTotals(
                collected = 860 + offset * 95,
                helped = 220 + offset * 24,
                watered = 120 + offset * 12,
                times = 12 + offset * 2
            )
        } + (today to todayTotals)
    }
    val sampleEvents = remember {
        listOf(
            LogType.FARM to LocalTime.of(9, 18),
            LogType.FOREST to LocalTime.of(8, 42),
            LogType.OTHER to LocalTime.of(7, 55)
        )
    }
    val lightPalette = remember(theme) { resolveThemePalette(theme.tokens, false) }
    val currentPalette = remember(theme, dark) { resolveThemePalette(theme.tokens, dark) }
    val colors = remember(style, dark, currentPalette, lightPalette) {
        CrystalColors(
            dark = dark || style == HomeStyle.SEA,
            primary = currentPalette.selectedGreen,
            style = style,
            palette = currentPalette,
            lightPrimary = if (dark) lightPalette.selectedGreen else null
        )
    }
    val wash = run {
        val top = currentPalette.backgroundTop
        val bottom = currentPalette.backgroundBottom
        when {
            top != null && bottom != null -> Brush.verticalGradient(listOf(top, bottom))
            dark -> Aqua.wash(true)
            else -> style.wash
        }
    }
    val glass = remember(theme) { previewPackGlass(theme) }
    val backdrop = rememberLayerBackdrop()
    val useBackdrop = !compact && glass.level != GlassLevel.OFF && LiquidGlass.supported && HostGlass.backdropSampling

    CompositionLocalProvider(
        LocalHomeStyle provides style,
        LocalCrystal provides colors,
        LocalThemeAssetPackage provides theme,
        LocalPackGlass provides glass
    ) {
        Box(modifier.fillMaxSize().background(colors.surface)) {
            if (useBackdrop) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .layerBackdrop(backdrop)
                        .drawBehind { drawRect(wash) }
                )
            }
            CompositionLocalProvider(
                LocalLiquidGlassBackdrop provides if (useBackdrop) backdrop else null
            ) {
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize().drawBehind { drawRect(wash) })
                    Column(
                        Modifier
                            .fillMaxSize()
                            .then(if (compact) Modifier else Modifier.statusBarsPadding())
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = CrystalPalette.pad, vertical = CrystalPalette.gap)
                            .padding(bottom = 16.dp)
                    ) {
                        NativeHomeContent(
                            style = style,
                            state = "已激活",
                            versionKey = "preview-${style.name}",
                            today = today,
                            v = todayTotals,
                            days = days,
                            accountCount = 3,
                            previewGoals = listOf(1500, 500, 360),
                            logEventsOverride = sampleEvents,
                            onTool = {},
                            onRefresh = {},
                            onThemes = {},
                            onOpenLog = {}
                        )
                    }
                }
            }
        }
    }
}
