package io.github.daqinshihuang.sesame.ui.theme

import android.app.DatePickerDialog
import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Image
import io.github.daqinshihuang.sesame.ui.miuix.LogScreen
import io.github.daqinshihuang.sesame.ui.miuix.LiquidGlass
import io.github.daqinshihuang.sesame.ui.miuix.LogType
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Egg
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Forest
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LocalFlorist
import androidx.compose.material.icons.filled.Opacity
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Water
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import io.github.daqinshihuang.sesame.R
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import io.github.daqinshihuang.sesame.ui.miuix.LocalLiquidGlassBackdrop
import io.github.daqinshihuang.sesame.util.DailyStatsHistory
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Calendar

private val ZONE_SHANGHAI: ZoneId = ZoneId.of("Asia/Shanghai")

/**
 * 首页语义字号表：所有组件只引用这里的语义字段，不在各组件里散写 sp。
 * 主题字体比例 / 分界面字体比例由外层 LocalDensity 的 fontScale 统一缩放，
 * UI 比例由 density 统一缩放，因此所有文字始终保持同一比例体系。
 */
class ThemeTypography {
    val appTitle = 28.sp
    val versionLabel = 16.sp
    val statusPill = 13.sp
    /** 卡片大标题（今年数据 / 账号统计） */
    val sectionTitle = 18.sp
    /** 中小卡片标题（本月/今日/被水/浇水） */
    val cardTitle = 15.sp
    val metricLabel = 12.sp
    val metricValue = 20.sp
    val detailLabel = 10.5.sp
    val detailValue = 15.sp
    val countLabel = 11.sp
    val countValue = 15.sp
    val body = 13.sp
    val rangeLabel = 11.5.sp
    val chipLabel = 12.sp
    val footerLabel = 10.5.sp
    val footerLabelLineHeight = 12.sp
    val footerValue = 16.sp
    val footerSubLabel = 10.sp
    val tileTitle = 15.sp
    val tileSubtitle = 10.5.sp
    val dialogTitle = 16.sp
    val dialogOption = 14.sp
    val dialogBody = 13.sp
    val dialogAction = 14.sp
    val chartAxis = 11.sp
    val chartLegend = 11.sp
    val chartTitle = 11.sp
    val chartEmpty = 14.sp
}

val LocalThemeTypography = staticCompositionLocalOf { ThemeTypography() }
private const val MAX_CUSTOM_RANGE_DAYS = 366L

private enum class RangePreset(val label: String) {
    LAST_7("最近7天"),
    LAST_30("最近30天"),
    CUSTOM("自定义")
}

private data class FooterMetricData(
    val icon: ImageVector,
    val label: String,
    val value: String,
    val color: Color,
    val subLabel: String? = null
)

private data class ShortcutTileData(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val tint: Color,
    val onClick: () -> Unit
)

/**
 * 插画主题主页：纯 UI 皮肤层。
 * 只消费 [IllustratedHomeState] 和 [IllustratedHomeActions]，不 import 主包任何业务/Activity 类型；
 * 布局全部使用自适应 Compose 约束 + 纵向滚动，适配不同分辨率、DPI 与系统/主题字号。
 */
/** 声明式主题页面渲染入口：按主题 JSON 的页面 UI 树绘制，所有样式来自主题 tokens/调色板 */
@Composable
fun ThemeDeclarativePage(
    theme: ThemePackage,
    page: ThemeNode,
    state: IllustratedHomeState,
    actions: IllustratedHomeActions,
    modifier: Modifier = Modifier
) {
    val palette = remember(theme, state.darkTheme) { resolveThemePalette(theme.tokens, state.darkTheme) }
    val pageBackdrop = rememberLayerBackdrop(backgroundColor = palette.background)
    val typography = remember { ThemeTypography() }
    CompositionLocalProvider(
        LocalThemePalette provides palette,
        LocalThemeTokens provides theme.tokens,
        LocalThemeTypography provides typography,
        LocalLiquidGlassBackdrop provides pageBackdrop
    ) {
        Box(modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().layerBackdrop(pageBackdrop)) {
                val backgroundMode = page.str("background") ?: "image"
                if (backgroundMode != "none") {
                    val bgPath = remember(theme, state.darkTheme) {
                        theme.backgroundFile(state.darkTheme)?.absolutePath
                    }
                    if (bgPath != null) {
                        ThemeBackgroundImage(
                            filePath = bgPath,
                            modifier = Modifier.fillMaxSize(),
                            fallbackColor = palette.background
                        )
                        if (state.darkTheme) {
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(theme.tokens.darkScrimTop, theme.tokens.darkScrimBottom)
                                        )
                                    )
                            )
                        }
                    } else {
                        Box(Modifier.fillMaxSize().background(palette.background))
                    }
                } else {
                    Box(Modifier.fillMaxSize().background(palette.background))
                }
            }
            val pinShortcut = theme.navHideOn.contains("home") && page == theme.pages["home"]
            val pinnedShortcut = remember(page, pinShortcut) {
                if (!pinShortcut) {
                    page to null
                } else {
                    val extracted = ArrayList<ThemeNode>()
                    val rest = extractPinnedShortcut(node = page, pinned = extracted)
                    rest to extracted.firstOrNull()
                }
            }
            val scrollNode = pinnedShortcut.first
            val bottomShortcut = pinnedShortcut.second
            if (scrollNode != null && bottomShortcut != null) {
                // 首页六个快捷入口固定在底部，其余内容在上方滚动（与参考图布局一致）
                Column(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxWidth().weight(1f)) {
                        RenderThemeNode(
                            node = scrollNode,
                            state = state,
                            actions = actions,
                            palette = palette,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    val pagePadH = page.dpProp("paddingHorizontal") ?: 12.dp
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = pagePadH)
                            .padding(top = 4.dp, bottom = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(Modifier.fillMaxWidth().widthIn(max = 560.dp)) {
                            RenderThemeNode(
                                node = bottomShortcut,
                                state = state,
                                actions = actions,
                                palette = palette,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            } else {
                RenderThemeNode(
                    node = page,
                    state = state,
                    actions = actions,
                    palette = palette,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

/** 递归摘出首页的 shortcutGrid 节点，返回剩余页面树；快捷入口由外层固定渲染在底部 */
private fun extractPinnedShortcut(node: ThemeNode, pinned: MutableList<ThemeNode>): ThemeNode? {
    if (node.type == "shortcutGrid") {
        pinned.add(node)
        return null
    }
    if (node.children.isEmpty()) return node
    var changed = false
    val remaining = ArrayList<ThemeNode>(node.children.size)
    for (child in node.children) {
        val kept = extractPinnedShortcut(child, pinned)
        if (kept === null) {
            changed = true
        } else {
            if (kept !== child) changed = true
            remaining.add(kept)
        }
    }
    if (!changed) return node
    if (remaining.isEmpty()) return null
    return node.copy(children = remaining)
}

private fun ThemeNode.dpProp(key: String): Dp? = number(key)?.toFloat()?.dp

private fun ThemeNode.paddingModifier(): Modifier {
    var m: Modifier = Modifier
    val all = dpProp("padding")
    val h = dpProp("paddingHorizontal")
    val v = dpProp("paddingVertical")
    val top = dpProp("paddingTop")
    val bottom = dpProp("paddingBottom")
    val start = dpProp("paddingStart")
    val end = dpProp("paddingEnd")
    if (all != null) m = m.padding(all)
    if (h != null) m = m.padding(horizontal = h)
    if (v != null) m = m.padding(vertical = v)
    if (top != null) m = m.padding(top = top)
    if (bottom != null) m = m.padding(bottom = bottom)
    if (start != null) m = m.padding(start = start)
    if (end != null) m = m.padding(end = end)
    return m
}

private fun resolveThemeIcon(name: String?): ImageVector = when (name) {
    "barChart" -> Icons.Filled.BarChart
    "calendarMonth" -> Icons.Filled.CalendarMonth
    "today" -> Icons.Filled.Today
    "eco" -> Icons.Filled.Eco
    "favorite" -> Icons.Filled.Favorite
    "waterDrop" -> Icons.Filled.WaterDrop
    "opacity" -> Icons.Filled.Opacity
    "water" -> Icons.Filled.Water
    "forest" -> Icons.Filled.Forest
    "egg" -> Icons.Filled.Egg
    "checklist" -> Icons.Filled.Checklist
    "history" -> Icons.Filled.History
    "tune" -> Icons.Filled.Tune
    "settings" -> Icons.Filled.Settings
    "chevronRight" -> Icons.Filled.ChevronRight
    "powerSettingsNew" -> Icons.Filled.PowerSettingsNew
    "localFlorist" -> Icons.Filled.LocalFlorist
    "workspacePremium" -> Icons.Filled.WorkspacePremium
    "layers" -> Icons.Filled.Layers
    else -> Icons.Filled.ChevronRight
}

private fun dispatchThemeAction(action: String?, actions: IllustratedHomeActions) {
    if (action.isNullOrBlank()) return
    when {
        action == "refreshStatus" -> actions.refreshStatus()
        action == "requestPermission" -> actions.requestPermission()
        action == "openUpdates" -> actions.openUpdates()
        action == "openConfig" -> actions.openConfig()
        action == "openSettings" -> actions.openSettings()
        action == "openTheme" -> actions.openTheme()
        action.startsWith("openTab:") -> {
            action.removePrefix("openTab:").trim().toIntOrNull()?.let { actions.openTab(it) }
        }
        action.startsWith("openLog:") -> {
            when (action.removePrefix("openLog:").trim().uppercase()) {
                "FOREST" -> actions.openLog(IllustratedLogCategory.FOREST)
                "FARM" -> actions.openLog(IllustratedLogCategory.FARM)
                "RUNTIME" -> actions.openLog(IllustratedLogCategory.RUNTIME)
                "OTHER" -> actions.openLog(IllustratedLogCategory.OTHER)
            }
        }
    }
}

private fun resolveTemplateText(text: String, state: IllustratedHomeState): String = text
    .replace("{appName}", state.appTitle)
    .replace("{version}", state.versionName)
    .replace("{status}", state.status.label)

@Composable
private fun RenderThemeNode(
    node: ThemeNode,
    state: IllustratedHomeState,
    actions: IllustratedHomeActions,
    palette: ThemePalette,
    modifier: Modifier = Modifier
) {
    when (node.type) {
        "column" -> {
            val scroll = node.bool("scroll")
            val gap = node.number("gap")?.toFloat() ?: 0f
            val align = when (node.str("align")) {
                "center" -> Alignment.CenterHorizontally
                "end" -> Alignment.End
                else -> Alignment.Start
            }
            var base: Modifier = if (scroll) modifier.fillMaxSize() else modifier.fillMaxWidth()
            if (scroll) base = base.verticalScroll(rememberScrollState())
            if (node.bool("statusBarsPadding")) base = base.statusBarsPadding()
            if (node.bool("navigationBarsPadding")) base = base.navigationBarsPadding()
            base = base.then(node.paddingModifier())
            node.dpProp("maxWidth")?.let { base = base.widthIn(max = it) }
            Column(
                modifier = base,
                horizontalAlignment = align,
                verticalArrangement = if (gap > 0f) Arrangement.spacedBy(gap.dp) else Arrangement.Top
            ) {
                node.children.forEach { child ->
                    val weight = child.number("weight")?.toFloat()
                    val childModifier = if (weight != null) Modifier.weight(weight) else Modifier
                    RenderThemeNode(child, state, actions, palette, childModifier)
                }
            }
        }
        "row" -> {
            val gap = node.number("gap")?.toFloat() ?: 0f
            val hAlign = when (node.str("justify")) {
                "center" -> Arrangement.Center
                "end" -> Arrangement.End
                "between" -> Arrangement.SpaceBetween
                else -> Arrangement.Start
            }
            val vAlign = when (node.str("verticalAlign")) {
                "center" -> Alignment.CenterVertically
                "bottom" -> Alignment.Bottom
                else -> Alignment.Top
            }
            val base = modifier.fillMaxWidth().then(node.paddingModifier())
            Row(
                modifier = base,
                horizontalArrangement = if (gap > 0f) Arrangement.spacedBy(gap.dp) else hAlign,
                verticalAlignment = vAlign
            ) {
                node.children.forEach { child ->
                    val weight = child.number("weight")?.toFloat()
                    val childModifier = if (weight != null) Modifier.weight(weight) else Modifier
                    RenderThemeNode(child, state, actions, palette, childModifier)
                }
            }
        }
        "card" -> {
            val color = node.str("color")?.let { resolveThemeColor(it, palette, palette.surface) }
            val borderColor = node.str("borderColor")?.let { resolveThemeColor(it, palette, palette.cardBorder) }
            val radius = node.dpProp("radius")
            val padding = node.dpProp("padding") ?: 14.dp
            ThemeCard(
                modifier = modifier,
                radiusOverride = radius,
                padding = padding,
                color = color,
                borderColor = borderColor
            ) {
                val gap = node.number("gap")?.toFloat() ?: 0f
                Column(
                    Modifier.fillMaxWidth(),
                    verticalArrangement = if (gap > 0f) Arrangement.spacedBy(gap.dp) else Arrangement.Top
                ) {
                    node.children.forEach { child ->
                        RenderThemeNode(child, state, actions, palette, Modifier.fillMaxWidth())
                    }
                }
            }
        }
        "text" -> {
            val text = resolveTemplateText(node.str("text") ?: "", state)
            val color = resolveThemeColor(node.str("color"), palette, palette.textPrimary)
            val size = (node.number("sizeSp") ?: 14.0).sp
            val weight = when (node.str("weight")) {
                "bold" -> FontWeight.Bold
                "semibold" -> FontWeight.SemiBold
                "medium" -> FontWeight.Medium
                else -> FontWeight.Normal
            }
            BasicText(
                text = text,
                modifier = modifier.then(node.paddingModifier()),
                style = TextStyle(fontSize = size, color = color, fontWeight = weight),
                maxLines = node.int("maxLines", Int.MAX_VALUE),
                overflow = TextOverflow.Ellipsis
            )
        }
        "icon" -> {
            val color = resolveThemeColor(node.str("color"), palette, palette.textPrimary)
            val size = (node.number("sizeDp") ?: 18.0).dp
            top.yukonga.miuix.kmp.basic.Icon(
                imageVector = resolveThemeIcon(node.str("name")),
                contentDescription = null,
                tint = color,
                modifier = modifier.then(node.paddingModifier()).size(size)
            )
        }
        "spacer" -> {
            val h = node.dpProp("height") ?: 0.dp
            val w = node.dpProp("width") ?: 0.dp
            Spacer(modifier.then(if (h > 0.dp) Modifier.height(h) else Modifier.width(w)))
        }
        "divider" -> {
            val h = node.dpProp("height") ?: 1.dp
            Box(modifier.fillMaxWidth().padding(vertical = 2.dp).height(h).background(palette.divider))
        }
        "button", "pill" -> {
            val shape = RoundedCornerShape(node.dpProp("radius") ?: if (node.type == "pill") 50.dp else LocalThemeTokens.current.smallCardRadiusDp.dp)
            val bg = resolveThemeColor(node.str("color"), palette, if (node.type == "pill") palette.pillBackground else palette.green)
            val fg = resolveThemeColor(node.str("textColor"), palette, if (node.type == "pill") palette.pillText else Color.White)
            Box(
                modifier
                    .clip(shape)
                    .background(bg)
                    .clickable(role = Role.Button) { dispatchThemeAction(node.str("action"), actions) }
                    .then(node.paddingModifier())
                    .padding(horizontal = if (node.number("paddingHorizontal") == null) 12.dp else 0.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                BasicText(
                    text = resolveTemplateText(node.str("text") ?: "", state),
                    style = themeStyle((node.number("sizeSp") ?: 13.0).sp, fg, FontWeight.Medium),
                    maxLines = 1
                )
            }
        }
        "illustratedHeader" -> {
            var showEnvironment by remember { mutableStateOf(false) }
            IllustratedHeader(
                state = state,
                palette = palette,
                onStatusClick = { actions.refreshStatus() },
                onVersionClick = { showEnvironment = true }
            )
            if (showEnvironment) {
                EnvironmentDialog(state = state, palette = palette, onDismiss = { showEnvironment = false })
            }
        }
        "statsOverview" -> {
            val pages = state.pages.ifEmpty { listOf(emptyIllustratedPage()) }
            TopStatsSection(
                state = state,
                pages = pages,
                palette = palette,
                onRequestPermission = { actions.requestPermission() }
            )
        }
        "accountStatsCard" -> {
            val pages = state.pages.ifEmpty { listOf(emptyIllustratedPage()) }
            val today = remember { LocalDate.now(ZONE_SHANGHAI) }
            AccountStatsCard(
                state = state,
                pages = pages,
                palette = palette,
                today = today
            )
        }
        "shortcutGrid" -> {
            val tiles = node.list("items").mapNotNull { raw ->
                val item = raw as? Map<*, *> ?: return@mapNotNull null
                val title = item["title"]?.toString() ?: return@mapNotNull null
                val subtitle = item["subtitle"]?.toString() ?: ""
                val icon = resolveThemeIcon(item["icon"]?.toString())
                val tint = resolveThemeColor(item["color"]?.toString(), palette, palette.green)
                val action = item["action"]?.toString()
                ShortcutTileData(title, subtitle, icon, tint) {
                    dispatchThemeAction(action, actions)
                }
            }
            ShortcutGrid(tiles = tiles, palette = palette, dark = state.darkTheme, columns = node.int("columns", 0))
        }
        "logsPage" -> {
            val activity = LocalThemeHostActivity.current
            if (activity != null) {
                val navBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                Box(modifier.fillMaxSize().statusBarsPadding()) {
                    LogScreen(
                        activity = activity,
                        initialLogType = LogType.RUNTIME,
                        embedded = true,
                        categoryDropdown = ThemePrefs.logCategoryDropdown(node.bool("categoryDropdown") != false),
                        bottomInset = (if (LiquidGlass.floatingNavEnabled) 88.dp else 96.dp) + navBarInset
                    )
                }
            } else {
                ThemeDeclarativeLogsPlaceholder(state, palette)
            }
        }
    }
}

@Composable
private fun ThemeDeclarativeLogsPlaceholder(state: IllustratedHomeState, palette: ThemePalette) {
    BasicText(
        text = "日志页面",
        style = themeStyle(14.sp, palette.textPrimary),
        modifier = Modifier.padding(16.dp)
    )
}

@Composable
private fun IllustratedHeader(
    state: IllustratedHomeState,
    palette: ThemePalette,
    onStatusClick: () -> Unit,
    onVersionClick: () -> Unit
) {
    val typography = LocalThemeTypography.current
    val titleShadow = Shadow(
        color = LocalThemeTokens.current.titleShadow,
        offset = Offset(0f, 1.5f),
        blurRadius = 4f
    )
    val statusColor = when (state.status) {
        IllustratedStatus.LOADED -> palette.green
        IllustratedStatus.DETECTING -> palette.pillText
        IllustratedStatus.DISCONNECTED -> palette.orange
    }
    Column(Modifier.fillMaxWidth().padding(top = 2.dp)) {
        BasicText(
            text = state.appTitle,
            style = themeStyle(typography.appTitle, palette.titleOnBackdrop, FontWeight.Bold, shadow = titleShadow),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(palette.pillBackground)
                    .clickable(role = Role.Button, onClick = onStatusClick)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(statusColor.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    top.yukonga.miuix.kmp.basic.Icon(
                        imageVector = Icons.Filled.PowerSettingsNew,
                        contentDescription = null,
                        tint = statusColor,
                        modifier = Modifier.size(11.dp)
                    )
                }
                Spacer(Modifier.width(4.dp))
                BasicText(
                    text = state.status.label,
                    style = themeStyle(typography.statusPill, statusColor, FontWeight.Medium),
                    maxLines = 1
                )
            }
            Spacer(Modifier.width(10.dp))
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable(role = Role.Button, onClick = onVersionClick)
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BasicText(
                    text = "V" + state.versionName.trimStart('v', 'V'),
                    style = themeStyle(
                        typography.versionLabel, palette.titleOnBackdrop, FontWeight.Medium, shadow = titleShadow
                    ),
                    maxLines = 1
                )
                Spacer(Modifier.width(2.dp))
                top.yukonga.miuix.kmp.basic.Icon(
                    imageVector = Icons.Filled.ChevronRight,
                    contentDescription = "查看运行环境",
                    tint = palette.titleOnBackdrop,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun TopStatsSection(
    state: IllustratedHomeState,
    pages: List<IllustratedStatPage>,
    palette: ThemePalette,
    onRequestPermission: () -> Unit
) {
    var topPage by remember(pages.map { it.uid }) { mutableIntStateOf(0) }
    val topIndex = topPage.coerceIn(0, pages.lastIndex)
    val page = pages[topIndex]
    val canSwipe = pages.size > 1
    var dragAccum by remember { mutableFloatStateOf(0f) }

    val yearSubtitle = when {
        !state.hasPermission -> "点此授权读取统计"
        !state.statsLoaded -> "正在读取统计…"
        else -> page.label
    }
    val typography = LocalThemeTypography.current
    val yearValues = listOf(
        formatGrams(page.yearCollected),
        formatGrams(page.yearHelped),
        formatGrams(page.yearWatered)
    )

    ThemeCard(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (state.hasPermission) Modifier else Modifier.clickable(
                    role = Role.Button,
                    onClick = onRequestPermission
                )
            )
            .then(
                if (canSwipe) Modifier.pointerInput(pages.map { it.uid }) {
                    detectHorizontalDragGestures(
                        onDragStart = { dragAccum = 0f },
                        onDragCancel = { dragAccum = 0f },
                        onDragEnd = {
                            if (dragAccum < -48.dp.toPx() && topPage < pages.lastIndex) {
                                topPage += 1
                            } else if (dragAccum > 48.dp.toPx() && topPage > 0) {
                                topPage -= 1
                            }
                            dragAccum = 0f
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            dragAccum += dragAmount
                        }
                    )
                } else Modifier
            ),
        padding = 10.dp
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            top.yukonga.miuix.kmp.basic.Icon(
                imageVector = Icons.Filled.BarChart,
                contentDescription = null,
                tint = palette.green,
                modifier = Modifier.size(17.dp)
            )
            Spacer(Modifier.width(5.dp))
            BasicText(
                text = "今年数据",
                style = themeStyle(typography.sectionTitle, palette.textPrimary, FontWeight.Bold),
                maxLines = 1
            )
            Spacer(Modifier.width(10.dp))
            BasicText(
                text = yearSubtitle,
                style = themeStyle(typography.chipLabel, palette.textSecondary, FontWeight.Medium),
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (pages.size > 1) {
                Spacer(Modifier.width(6.dp))
                BasicText(
                    text = "${topIndex + 1}/${pages.size}",
                    style = themeStyle(typography.chipLabel, palette.textMuted),
                    maxLines = 1
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val fitted = sharedFitSize(
                texts = yearValues,
                base = typography.metricValue,
                availableWidth = (maxWidth - 18.dp) / 3 - 34.dp,
                minSp = 12f
            )
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
            TopMetric(
                modifier = Modifier.weight(1f),
                label = "收获",
                value = formatGrams(page.yearCollected),
                valueSize = fitted,
                icon = Icons.Filled.Eco,
                color = palette.green,
                palette = palette
            )
            VerticalDivider(palette)
            TopMetric(
                modifier = Modifier.weight(1f),
                label = "帮助",
                value = formatGrams(page.yearHelped),
                valueSize = fitted,
                icon = Icons.Filled.Favorite,
                color = palette.orange,
                palette = palette
            )
            VerticalDivider(palette)
            TopMetric(
                modifier = Modifier.weight(1f),
                label = "浇水",
                value = formatGrams(page.yearWatered),
                valueSize = fitted,
                icon = Icons.Filled.WaterDrop,
                color = palette.blue,
                palette = palette
            )
            }
        }
    }
    Spacer(Modifier.height(6.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PeriodCard(
            modifier = Modifier.weight(1f),
            title = "本月数据",
            icon = Icons.Filled.CalendarMonth,
            iconColor = palette.green,
            collected = page.monthCollected,
            helped = page.monthHelped,
            watered = page.monthWatered,
            palette = palette
        )
        PeriodCard(
            modifier = Modifier.weight(1f),
            title = "今日数据",
            icon = Icons.Filled.Today,
            iconColor = palette.blue,
            collected = page.dayCollected,
            helped = page.dayHelped,
            watered = page.dayWatered,
            palette = palette
        )
    }
    Spacer(Modifier.height(6.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CountCard(
            modifier = Modifier.weight(1f),
            title = "被水次数",
            icon = Icons.Filled.Opacity,
            iconColor = palette.blue,
            day = page.dayWateredCount,
            month = page.monthWateredCount,
            year = page.yearWateredCount,
            palette = palette
        )
        CountCard(
            modifier = Modifier.weight(1f),
            title = "浇水次数",
            icon = Icons.Filled.Water,
            iconColor = palette.blue,
            day = page.dayWateringCount,
            month = page.monthWateringCount,
            year = page.yearWateringCount,
            palette = palette
        )
    }
}

@Composable
private fun TopMetric(
    modifier: Modifier,
    label: String,
    value: String,
    valueSize: TextUnit,
    icon: ImageVector,
    color: Color,
    palette: ThemePalette
) {
    Row(
        modifier = modifier.padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val typography = LocalThemeTypography.current
        Box(
            Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(color.copy(alpha = if (palette.cardTop.luminanceLow()) 0.16f else 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            top.yukonga.miuix.kmp.basic.Icon(
                imageVector = icon,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(16.dp)
            )
        }
        Spacer(Modifier.width(4.dp))
        Column(Modifier.weight(1f)) {
            BasicText(
                text = label,
                style = themeStyle(typography.metricLabel, palette.textSecondary, FontWeight.Medium),
                maxLines = 1
            )
            BasicText(
                text = value,
                style = themeStyle(valueSize, color, FontWeight.Bold),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun PeriodCard(
    modifier: Modifier,
    title: String,
    icon: ImageVector,
    iconColor: Color,
    collected: Int,
    helped: Int,
    watered: Int,
    palette: ThemePalette
) {
    val typography = LocalThemeTypography.current
    val values = listOf(formatGrams(collected), formatGrams(helped), formatGrams(watered))
    ThemeCard(
        modifier = modifier,
        corner = 16.dp,
        padding = 7.dp
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            top.yukonga.miuix.kmp.basic.Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconColor,
                modifier = Modifier.size(15.dp)
            )
            Spacer(Modifier.width(4.dp))
            BasicText(
                text = title,
                style = themeStyle(typography.cardTitle, palette.textPrimary, FontWeight.Bold),
                maxLines = 1
            )
        }
        Spacer(Modifier.height(5.dp))
        BoxWithConstraints(Modifier.fillMaxWidth()) {
        val valueSize = sharedFitSize(
            texts = values,
            base = typography.detailValue,
            availableWidth = maxWidth / 3,
            minSp = 10f
        )
        Row(Modifier.fillMaxWidth()) {
            SmallMetric(
                modifier = Modifier.weight(1f),
                label = "收获",
                value = values[0],
                valueSize = valueSize,
                icon = Icons.Filled.Eco,
                color = palette.green,
                palette = palette
            )
            SmallMetric(
                modifier = Modifier.weight(1f),
                label = "帮助",
                value = values[1],
                valueSize = valueSize,
                icon = Icons.Filled.Favorite,
                color = palette.orange,
                palette = palette
            )
            SmallMetric(
                modifier = Modifier.weight(1f),
                label = "浇水",
                value = values[2],
                valueSize = valueSize,
                icon = Icons.Filled.WaterDrop,
                color = palette.blue,
                palette = palette
            )
        }
        }
    }
}

@Composable
private fun SmallMetric(
    modifier: Modifier,
    label: String,
    value: String,
    valueSize: TextUnit,
    icon: ImageVector,
    color: Color,
    palette: ThemePalette
) {
    val typography = LocalThemeTypography.current
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            top.yukonga.miuix.kmp.basic.Icon(
                imageVector = icon,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(11.dp)
            )
            Spacer(Modifier.width(2.dp))
            BasicText(
                text = label,
                style = themeStyle(typography.detailLabel, palette.textSecondary),
                maxLines = 1
            )
        }
        Spacer(Modifier.height(1.dp))
        BasicText(
            text = value,
            style = themeStyle(valueSize, color, FontWeight.Bold),
            maxLines = 1
        )
    }
}

@Composable
private fun CountCard(
    modifier: Modifier,
    title: String,
    icon: ImageVector,
    iconColor: Color,
    day: Int,
    month: Int,
    year: Int,
    palette: ThemePalette
) {
    val typography = LocalThemeTypography.current
    val values = listOf(day.toString(), month.toString(), year.toString())
    ThemeCard(
        modifier = modifier,
        corner = 16.dp,
        padding = 7.dp
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            top.yukonga.miuix.kmp.basic.Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconColor,
                modifier = Modifier.size(15.dp)
            )
            Spacer(Modifier.width(4.dp))
            BasicText(
                text = title,
                style = themeStyle(typography.cardTitle, palette.textPrimary, FontWeight.Bold),
                maxLines = 1
            )
        }
        Spacer(Modifier.height(5.dp))
        BoxWithConstraints(Modifier.fillMaxWidth()) {
        val valueSize = sharedFitSize(
            texts = values,
            base = typography.countValue,
            availableWidth = maxWidth / 3,
            minSp = 10f
        )
        Row(Modifier.fillMaxWidth()) {
            CountMetric("日", day, valueSize, Modifier.weight(1f), palette)
            VerticalDivider(palette, height = 23.dp)
            CountMetric("月", month, valueSize, Modifier.weight(1f), palette)
            VerticalDivider(palette, height = 23.dp)
            CountMetric("年", year, valueSize, Modifier.weight(1f), palette)
        }
        }
    }
}

@Composable
private fun CountMetric(label: String, value: Int, valueSize: TextUnit, modifier: Modifier, palette: ThemePalette) {
    Column(
        modifier.padding(vertical = 1.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val typography = LocalThemeTypography.current
        BasicText(
            text = label,
            style = themeStyle(typography.countLabel, palette.textSecondary),
            maxLines = 1
        )
        BasicText(
            text = value.toString(),
            style = themeStyle(valueSize, palette.blue, FontWeight.Bold),
            maxLines = 1
        )
    }
}

@Composable
private fun VerticalDivider(palette: ThemePalette, height: Dp = 40.dp) {
    Box(
        Modifier
            .padding(horizontal = 4.dp)
            .width(1.dp)
            .height(height)
            .background(palette.divider)
    )
}

@Composable
private fun AccountStatsCard(
    state: IllustratedHomeState,
    pages: List<IllustratedStatPage>,
    palette: ThemePalette,
    today: LocalDate
) {
    val context = LocalContext.current
    var pickedIndex by remember(pages.map { it.uid }) { mutableIntStateOf(-1) }
    // 与顶部使用相同的登录账号优先顺序。
    val defaultAccountIndex = 0
    val pageIndex = if (pickedIndex in pages.indices) pickedIndex else defaultAccountIndex.coerceIn(0, pages.lastIndex)
    val page = pages[pageIndex]
    var preset by remember { mutableStateOf(RangePreset.LAST_7) }
    var customStart by remember { mutableStateOf(today.minusDays(6)) }
    var customEnd by remember { mutableStateOf(today) }
    var showAccountPicker by remember { mutableStateOf(false) }

    val rangeStart = when (preset) {
        RangePreset.LAST_7 -> today.minusDays(6)
        RangePreset.LAST_30 -> today.minusDays(29)
        RangePreset.CUSTOM -> if (customEnd.isBefore(customStart)) customEnd else customStart
    }
    val rangeEnd = when (preset) {
        RangePreset.LAST_7, RangePreset.LAST_30 -> today
        RangePreset.CUSTOM -> if (customEnd.isBefore(customStart)) customStart else customEnd
    }
    val series = remember(page.history, rangeStart, rangeEnd) {
        buildIllustratedChartSeries(page.history, rangeStart, rangeEnd)
    }

    ThemeCard(
        modifier = Modifier.fillMaxWidth(),
        padding = 8.dp
    ) {
        // 标题 + 时间范围选择；仅在极窄屏纵向排
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val narrow = maxWidth < 280.dp
            if (narrow) {
                Column {
                    AccountStatsTitle(palette)
                    Spacer(Modifier.height(6.dp))
                    RangePresetSelector(
                        preset = preset,
                        palette = palette,
                        onSelect = { selected ->
                            preset = selected
                            if (selected == RangePreset.CUSTOM) {
                                if (customEnd.isAfter(today)) customEnd = today
                                if (customStart.isAfter(customEnd)) customStart = customEnd.minusDays(6)
                            }
                        }
                    )
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AccountStatsTitle(palette, Modifier.weight(1f))
                    RangePresetSelector(
                        preset = preset,
                        palette = palette,
                        onSelect = { selected ->
                            preset = selected
                            if (selected == RangePreset.CUSTOM) {
                                if (customEnd.isAfter(today)) customEnd = today
                                if (customStart.isAfter(customEnd)) customStart = customEnd.minusDays(6)
                            }
                        }
                    )
                }
            }
        }
        Spacer(Modifier.height(5.dp))

        // 账号选择 + 日期范围：窄屏纵向排，宽屏一行两端对齐
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val narrow = maxWidth < 300.dp
            if (narrow) {
                Column {
                    AccountDropdown(
                        modifier = Modifier.fillMaxWidth(),
                        label = accountButtonLabel(state, page),
                        palette = palette,
                        onClick = { showAccountPicker = true }
                    )
                    Spacer(Modifier.height(8.dp))
                    DateRangePill(
                        modifier = Modifier.fillMaxWidth(),
                        start = rangeStart,
                        end = rangeEnd,
                        palette = palette,
                        onClick = {
                            if (preset != RangePreset.CUSTOM) {
                                preset = RangePreset.CUSTOM
                                customStart = rangeStart
                                customEnd = rangeEnd
                            }
                            pickDateRange(context, today, rangeStart, rangeEnd) { pickedStart, pickedEnd ->
                                preset = RangePreset.CUSTOM
                                customStart = pickedStart
                                customEnd = pickedEnd
                            }
                        }
                    )
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AccountDropdown(
                        modifier = Modifier.weight(1f),
                        label = accountButtonLabel(state, page),
                        palette = palette,
                        onClick = { if (state.hasPermission) showAccountPicker = true }
                    )
                    Spacer(Modifier.width(10.dp))
                    DateRangePill(
                        modifier = Modifier.widthIn(max = 230.dp),
                        start = rangeStart,
                        end = rangeEnd,
                        palette = palette,
                        onClick = {
                            if (preset != RangePreset.CUSTOM) {
                                preset = RangePreset.CUSTOM
                                customStart = rangeStart
                                customEnd = rangeEnd
                            }
                            pickDateRange(context, today, rangeStart, rangeEnd) { pickedStart, pickedEnd ->
                                preset = RangePreset.CUSTOM
                                customStart = pickedStart
                                customEnd = pickedEnd
                            }
                        }
                    )
                }
            }
        }
        Spacer(Modifier.height(5.dp))

        // 图表内嵌面板
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(palette.innerCard)
                .padding(horizontal = 6.dp, vertical = 6.dp)
        ) {
            IllustratedChartPanel(
                palette = palette,
                series = series
            )
        }
        Spacer(Modifier.height(5.dp))

        // 底部四项汇总指标：始终一行 4 项，窄屏用自适应字号避免换行挤占高度
        val collectedText = if (series.hasCollected && series.totalCollected > 0) formatGrams(series.totalCollected) else "—"
        val fertilizerText = if (series.hasFertilizer && series.totalFertilizer > 0) formatGrams(series.totalFertilizer) else "—"
        val rangeMemberEarned = page.memberEarnedByDay
            .filterKeys { !it.isBefore(rangeStart) && !it.isAfter(rangeEnd) }
            .values.sum()
        val hasMemberData = page.memberPointBalance != null || page.memberEarnedByDay.isNotEmpty()
        val memberGainedValue = when {
            state.memberPointsGained != null -> state.memberPointsGained
            hasMemberData -> rangeMemberEarned
            else -> null
        }
        val totalPointsValue = page.memberPointBalance ?: state.totalMemberPoints
        val memberGainedText = memberGainedValue?.let { formatPointNumber(it) } ?: "—"
        val totalPointsText = totalPointsValue?.let { formatPointNumber(it) } ?: "—"
        val footerMetrics = listOf(
            FooterMetricData(Icons.Filled.Eco, "总获得", collectedText, palette.green),
            FooterMetricData(Icons.Filled.LocalFlorist, "获取肥料", fertilizerText, palette.orange),
            FooterMetricData(Icons.Filled.WorkspacePremium, "会员积分", memberGainedText, palette.blue, "获得"),
            FooterMetricData(Icons.Filled.Layers, "当前总积分", totalPointsText, palette.purple)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            footerMetrics.forEach { metric ->
                FooterMetricTile(metric, Modifier.weight(1f), palette)
            }
        }
    }

    if (showAccountPicker) {
        AccountPickerDialog(
            pages = pages,
            selectedIndex = pageIndex,
            palette = palette,
            dark = state.darkTheme,
            onSelect = { index ->
                pickedIndex = index
                showAccountPicker = false
            },
            onDismiss = { showAccountPicker = false }
        )
    }
}

@Composable
private fun AccountStatsTitle(palette: ThemePalette, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        top.yukonga.miuix.kmp.basic.Icon(
            imageVector = Icons.Filled.BarChart,
            contentDescription = null,
            tint = palette.green,
            modifier = Modifier.size(17.dp)
        )
        Spacer(Modifier.width(5.dp))
        val typography = LocalThemeTypography.current
        BasicText(
            text = "账号统计",
            style = themeStyle(typography.sectionTitle, palette.textPrimary, FontWeight.Bold),
            maxLines = 1
        )
    }
}

@Composable
private fun RangePresetSelector(
    preset: RangePreset,
    palette: ThemePalette,
    onSelect: (RangePreset) -> Unit
) {
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (palette.cardTop.luminanceLow()) Color(0x33000000) else Color(0x33FFFFFF))
            .padding(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RangePreset.entries.forEach { item ->
            val selected = item == preset
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (selected) palette.selectedGreen else Color.Transparent)
                    .clickable(role = Role.Tab) { onSelect(item) }
                    .padding(horizontal = 7.dp, vertical = 4.dp)
            ) {
                val typography = LocalThemeTypography.current
                BasicText(
                    text = item.label,
                    style = themeStyle(
                        typography.chipLabel,
                        if (selected) Color.White else palette.textSecondary,
                        if (selected) FontWeight.SemiBold else FontWeight.Normal
                    ),
                    maxLines = 1
                )
            }
        }
    }
}

private fun accountButtonLabel(state: IllustratedHomeState, page: IllustratedStatPage): String = when {
    !state.hasPermission -> "点此授权"
    !state.statsLoaded && state.pages.isEmpty() -> "选择账号"
    page.uid == null && page.label == "全部账号合计" -> "全部账号合计"
    else -> page.label
}

@Composable
private fun AccountDropdown(
    modifier: Modifier,
    label: String,
    palette: ThemePalette,
    onClick: () -> Unit
) {
    Row(
        modifier
            .clip(RoundedCornerShape(50))
            .background(palette.innerCard)
            .border(1.dp, palette.cardBorder, RoundedCornerShape(50))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val typography = LocalThemeTypography.current
        BasicText(
            text = label,
            style = themeStyle(typography.body, palette.textPrimary, FontWeight.Medium),
            modifier = Modifier.weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.width(4.dp))
        top.yukonga.miuix.kmp.basic.Icon(
            imageVector = Icons.Filled.ChevronRight,
            contentDescription = "选择账号",
            tint = palette.textSecondary,
            modifier = Modifier.size(16.dp).rotate(90f)
        )
    }
}

@Composable
private fun DateRangePill(
    modifier: Modifier,
    start: LocalDate,
    end: LocalDate,
    palette: ThemePalette,
    onClick: () -> Unit
) {
    Row(
        modifier
            .clip(RoundedCornerShape(50))
            .background(palette.innerCard)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        top.yukonga.miuix.kmp.basic.Icon(
            imageVector = Icons.Filled.CalendarMonth,
            contentDescription = null,
            tint = palette.textSecondary,
            modifier = Modifier.size(14.dp)
        )
        Spacer(Modifier.width(4.dp))
        val typography = LocalThemeTypography.current
        BasicText(
            text = "$start ~ $end",
            style = themeStyle(typography.rangeLabel, palette.textPrimary, FontWeight.Medium),
            modifier = Modifier.weight(1f, fill = false),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.width(2.dp))
        top.yukonga.miuix.kmp.basic.Icon(
            imageVector = Icons.Filled.ChevronRight,
            contentDescription = "选择日期范围",
            tint = palette.textMuted,
            modifier = Modifier.size(14.dp).rotate(90f)
        )
    }
}

@Composable
private fun FooterMetricTile(
    data: FooterMetricData,
    modifier: Modifier,
    palette: ThemePalette
) {
    val typography = LocalThemeTypography.current
    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(data.color.copy(alpha = if (palette.cardTop.luminanceLow()) 0.14f else 0.10f))
            .padding(horizontal = 5.dp, vertical = 6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            top.yukonga.miuix.kmp.basic.Icon(
                imageVector = data.icon,
                contentDescription = null,
                tint = data.color,
                modifier = Modifier.size(11.dp)
            )
            Spacer(Modifier.width(2.dp))
            BasicText(
                text = data.label,
                style = themeStyle(typography.footerLabel, palette.textSecondary, FontWeight.Medium, lineHeight = typography.footerLabelLineHeight),
                modifier = Modifier.weight(1f),
                maxLines = 1
            )
        }
        Spacer(Modifier.height(3.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            if (data.subLabel != null) {
                BasicText(
                    text = data.subLabel,
                    style = themeStyle(typography.footerSubLabel, palette.textMuted),
                    modifier = Modifier.padding(bottom = 1.dp),
                    maxLines = 1
                )
                Spacer(Modifier.width(2.dp))
            }
            BasicText(
                text = data.value,
                style = themeStyle(typography.footerValue, data.color, FontWeight.Bold),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ShortcutGrid(
    tiles: List<ShortcutTileData>,
    palette: ThemePalette,
    dark: Boolean,
    columns: Int = 0
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cols = when {
            columns > 0 -> columns
            maxWidth < 340.dp -> 2
            else -> 3
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            tiles.chunked(cols).forEach { rowTiles ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    rowTiles.forEach { tile ->
                        ShortcutTile(
                            data = tile,
                            palette = palette,
                            dark = dark,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    repeat(cols - rowTiles.size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun ShortcutTile(
    data: ShortcutTileData,
    palette: ThemePalette,
    dark: Boolean,
    modifier: Modifier
) {
    val typography = LocalThemeTypography.current
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier
            .heightIn(min = 58.dp)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(palette.cardTop, palette.cardBottom)))
            .border(1.dp, palette.cardBorder, shape)
            .clickable(role = Role.Button, onClick = data.onClick)
            .padding(horizontal = 7.dp, vertical = 5.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(data.tint.copy(alpha = if (dark) 0.20f else 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                top.yukonga.miuix.kmp.basic.Icon(
                    imageVector = data.icon,
                    contentDescription = null,
                    tint = data.tint,
                    modifier = Modifier.size(14.dp)
                )
            }
            Spacer(Modifier.weight(1f))
            Box(
                Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(palette.pillBackground.copy(alpha = if (dark) 0.35f else 0.75f)),
                contentAlignment = Alignment.Center
            ) {
                top.yukonga.miuix.kmp.basic.Icon(
                    imageVector = Icons.Filled.ChevronRight,
                    contentDescription = null,
                    tint = data.tint,
                    modifier = Modifier.size(10.dp)
                )
            }
        }
        Spacer(Modifier.height(3.dp))
        BasicText(
            text = data.title,
            style = themeStyle(typography.tileTitle, palette.textPrimary, FontWeight.Bold),
            maxLines = 1
        )
        BasicText(
            text = data.subtitle,
            style = themeStyle(typography.tileSubtitle, palette.textMuted),
            maxLines = 1
        )
    }
}

@Composable
private fun AccountPickerDialog(
    pages: List<IllustratedStatPage>,
    selectedIndex: Int,
    palette: ThemePalette,
    dark: Boolean,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val dialogBg = if (dark) LocalThemePalette.current.dialogDark else LocalThemePalette.current.dialogLight
    Dialog(onDismissRequest = onDismiss) {
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(dialogBg)
                .border(1.dp, palette.cardBorder, RoundedCornerShape(20.dp))
                .padding(vertical = 10.dp)
        ) {
            Column(Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                val typography = LocalThemeTypography.current
                BasicText(
                    text = "选择账号",
                    style = themeStyle(typography.dialogTitle, palette.textPrimary, FontWeight.Bold),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
                pages.forEachIndexed { index, page ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(index) }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier
                                .size(16.dp)
                                .clip(CircleShape)
                                .border(
                                    1.5.dp,
                                    if (index == selectedIndex) palette.selectedGreen else palette.textMuted,
                                    CircleShape
                                )
                                .padding(3.dp)
                        ) {
                            if (index == selectedIndex) {
                                Box(Modifier.fillMaxSize().clip(CircleShape).background(palette.selectedGreen))
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        BasicText(
                            text = page.label,
                            style = themeStyle(
                                typography.dialogOption,
                                if (index == selectedIndex) palette.selectedGreen else palette.textPrimary,
                                if (index == selectedIndex) FontWeight.SemiBold else FontWeight.Normal
                            ),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EnvironmentDialog(
    state: IllustratedHomeState,
    palette: ThemePalette,
    onDismiss: () -> Unit
) {
    val dialogBg = if (state.darkTheme) LocalThemePalette.current.dialogDark else LocalThemePalette.current.dialogLight
    val typography = LocalThemeTypography.current
    Dialog(onDismissRequest = onDismiss) {
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(dialogBg)
                .border(1.dp, palette.cardBorder, RoundedCornerShape(20.dp))
                .padding(16.dp)
        ) {
            Column(Modifier.fillMaxWidth()) {
                BasicText(
                    text = "运行环境",
                    style = themeStyle(typography.dialogTitle, palette.textPrimary, FontWeight.Bold)
                )
                Spacer(Modifier.height(10.dp))
                state.environmentRows.forEach { (label, value) ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BasicText(
                            text = label,
                            style = themeStyle(typography.dialogBody, palette.textSecondary),
                            modifier = Modifier.weight(1f, fill = false),
                            maxLines = 1
                        )
                        Spacer(Modifier.width(12.dp))
                        BasicText(
                            text = value,
                            style = themeStyle(typography.body, palette.textPrimary, FontWeight.Medium),
                            modifier = Modifier.weight(1f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    BasicText(
                        text = "完成",
                        style = themeStyle(typography.dialogAction, palette.selectedGreen, FontWeight.SemiBold),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable(role = Role.Button, onClick = onDismiss)
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}

private fun pickDateRange(
    context: Context,
    today: LocalDate,
    start: LocalDate,
    end: LocalDate,
    onPicked: (LocalDate, LocalDate) -> Unit
) {
    fun openPicker(
        initial: LocalDate,
        minDate: LocalDate,
        maxDate: LocalDate,
        title: String,
        onPick: (LocalDate) -> Unit
    ) {
        val dialog = DatePickerDialog(
            context,
            { _, year, month, day ->
                var picked = LocalDate.of(year, month + 1, day)
                if (picked.isBefore(minDate)) picked = minDate
                if (picked.isAfter(maxDate)) picked = maxDate
                onPick(picked)
            },
            initial.year,
            initial.monthValue - 1,
            initial.dayOfMonth
        )
        val minCal = Calendar.getInstance().apply {
            clear()
            set(minDate.year, minDate.monthValue - 1, minDate.dayOfMonth)
        }
        val maxCal = Calendar.getInstance().apply {
            clear()
            set(maxDate.year, maxDate.monthValue - 1, maxDate.dayOfMonth, 23, 59, 59)
        }
        dialog.datePicker.minDate = minCal.timeInMillis
        dialog.datePicker.maxDate = maxCal.timeInMillis
        dialog.setTitle(title)
        dialog.show()
    }

    val earliest = today.minusDays(MAX_CUSTOM_RANGE_DAYS - 1)
    openPicker(start.coerceIn(earliest, today), earliest, end.coerceIn(earliest, today), "选择开始日期") { pickedStart ->
        openPicker(
            initial = end.coerceIn(pickedStart, today),
            minDate = pickedStart,
            maxDate = today,
            title = "选择结束日期"
        ) { pickedEnd ->
            val s = if (pickedEnd.isBefore(pickedStart)) pickedEnd else pickedStart
            val e = if (pickedEnd.isBefore(pickedStart)) pickedStart else pickedEnd
            onPicked(s, e)
        }
    }
}

private fun LocalDate.coerceIn(min: LocalDate, max: LocalDate): LocalDate = when {
    isBefore(min) -> min
    isAfter(max) -> max
    else -> this
}

private fun formatGrams(value: Int): String = "${value}g"

private fun formatPointNumber(value: Int): String = String.format(java.util.Locale.US, "%,d", value)

private fun Color.luminanceLow(): Boolean {
    val r = red
    val g = green
    val b = blue
    return 0.2126f * r + 0.7152f * g + 0.0722f * b < 0.35f
}

/**
 * 同一指标行的数值共用同一字号：默认使用语义字号表基准值，
 * 只有最长数值在当前列宽放不下时才整行按同一比例缩小，保证同组数字大小一致且不截断。
 */
@Composable
private fun sharedFitSize(
    texts: List<String>,
    base: TextUnit,
    availableWidth: Dp,
    minSp: Float
): TextUnit {
    val density = LocalDensity.current
    return remember(texts, base, availableWidth, minSp, density) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
        }
        val basePx = with(density) { base.toPx() }
        val availablePx = with(density) { availableWidth.toPx() } * 0.96f
        val widest = texts.maxOfOrNull { text ->
            paint.textSize = basePx
            paint.measureText(text)
        } ?: 0f
        if (widest <= availablePx || widest <= 0f) {
            base
        } else {
            (base.value * availablePx / widest).coerceAtLeast(minSp).sp
        }
    }
}

private fun themeStyle(
    fontSize: TextUnit,
    color: Color,
    fontWeight: FontWeight = FontWeight.Normal,
    lineHeight: TextUnit = TextUnit.Unspecified,
    shadow: Shadow? = null
): TextStyle {
    var style = TextStyle(fontSize = fontSize, color = color, fontWeight = fontWeight)
    if (lineHeight != TextUnit.Unspecified) style = style.copy(lineHeight = lineHeight)
    if (shadow != null) style = style.copy(shadow = shadow)
    return style
}
