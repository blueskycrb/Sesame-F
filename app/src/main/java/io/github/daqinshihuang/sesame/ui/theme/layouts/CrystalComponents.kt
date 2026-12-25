package io.github.daqinshihuang.sesame.ui.theme.layouts

import io.github.daqinshihuang.sesame.ui.miuix.*

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import io.github.daqinshihuang.sesame.R
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun CrystalGlyph(icon: ImageVector, tone: Int = 0, large: Boolean = false, size: androidx.compose.ui.unit.Dp = if (large) 42.dp else 33.dp) {
    if(LocalHomeStyle.current!=HomeStyle.BLUE) { StyleGlyph(icon,size);return }
    val shape = RoundedCornerShape(size * .34f)
    val hues = CrystalPalette.actions[tone]
    Box(Modifier.size(size)
        .shadow(5.dp, shape, ambientColor = hues.last().copy(alpha = .15f), spotColor = hues.last().copy(alpha = .32f))
        .background(Brush.linearGradient(hues), shape)
        .border(.7.dp, Brush.verticalGradient(listOf(Aqua.rim, Color.Transparent)), shape),
        contentAlignment = Alignment.Center) {
        Icon(imageVector = icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(if (large) 23.dp else 18.dp))
    }
}

@Composable
internal fun CrystalHeader(title: String, caption: String, icon: ImageVector) {
    if(LocalHomeStyle.current!=HomeStyle.BLUE) { StyleHeader(title,caption,icon);return }
    val shape = RoundedCornerShape(22.dp)
    Row(Modifier.fillMaxWidth().padding(bottom = CrystalPalette.gap)
        .shadow(11.dp, shape, spotColor = CrystalPalette.accent.copy(alpha = .45f))
        .clip(shape).background(themeBrush).padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, Modifier.size(22.dp), Color.White)
                Spacer(Modifier.width(8.dp))
                Text(title, modifier = Modifier.semantics { heading() }, fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold, color = Color.White)
            }
            Spacer(Modifier.height(7.dp))
            Text(caption, fontSize = 12.sp, color = Color.White,
                modifier = Modifier.background(Color.White.copy(alpha = .16f), CircleShape)
                    .padding(horizontal = 10.dp, vertical = 4.dp))
        }
        ThemeAssetImage(if (icon == Icons.Rounded.Tune) "crystal_suitcase" else "crystal_shield",
            Modifier.size(74.dp))
    }
}

@Composable
internal fun SmallTitle(text: String, count: Int? = null, icon: ImageVector? = null) {
    val scheme = CrystalTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(start = 3.dp, end = 4.dp, top = 12.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) CrystalGlyph(icon, size = 30.dp)
        else Box(Modifier.size(4.dp, 15.dp).background(themeBrush, CircleShape))
        Text(text, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = scheme.onBackground,
            modifier = Modifier.weight(1f).padding(start = 8.dp).semantics { heading() })
        if (count != null) Text("$count 个账号", fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
            color = scheme.primary,
            modifier = Modifier.background(scheme.primary.copy(alpha = .12f), CircleShape).padding(horizontal = 10.dp, vertical = 3.dp))
    }
}

private fun rowSymbol(title: String) = with(Icons.Rounded) {
    when {
        title.contains("账号") || title.all { it.isDigit() } -> Person to 0
        title.contains("默认") -> Layers to 2
        title.contains("全局") -> Public to 0
        title.contains("多号") -> Group to 0
        title.contains("统计") || title.contains("榜") -> BarChart to 2
        title.contains("时间") || title.contains("定时") || title.contains("间隔") -> Schedule to 1
        title.contains("权限") || title.contains("安全") -> VerifiedUser to 2
        title.contains("关于") || title.contains("说明") -> Info to 0
        title.contains("日志") || title.contains("记录") -> Description to 1
        title.contains("好友") || title.contains("群") -> People to 0
        title.contains("森林") || title.contains("能量") -> Park to 2
        title.contains("玻璃") || title.contains("外观") -> Palette to 0
        title.contains("扩展") -> Extension to 3
        title.contains("导出") || title.contains("备份") -> CloudUpload to 2
        title.contains("导入") -> CloudDownload to 0
        title.contains("消息") || title.contains("提醒") -> Notifications to 1
        else -> Tune to 0
    }
}

@Composable
private fun RowScope.RowCopy(title: String, summary: String?) {
    val scheme = CrystalTheme.colorScheme
    Column(Modifier.weight(1f).padding(end = 10.dp)) {
        Text(title, fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold, color = scheme.onBackground)
        if (!summary.isNullOrBlank()) {
            Spacer(Modifier.height(3.dp))
            Text(summary, fontSize = 12.sp, lineHeight = 17.sp, color = scheme.onSurfaceVariantSummary)
        }
    }
}

@Composable
internal fun ArrowPreference(title: String, summary: String? = null, onClick: (() -> Unit)? = null) {
    val symbol = rowSymbol(title)
    Row(Modifier.fillMaxWidth().then(if (onClick == null) Modifier else Modifier.bounce(onClick))
        .padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        CrystalGlyph(symbol.first, symbol.second)
        Spacer(Modifier.width(11.dp))
        RowCopy(title, summary)
        if (onClick != null) Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null,
            tint = CrystalTheme.colorScheme.onSurfaceVariantSummary, modifier = Modifier.size(19.dp))
    }
}

@Composable
internal fun SwitchPreference(
    title: String, checked: Boolean, summary: String? = null,
    insideMargin: PaddingValues = PaddingValues(horizontal = 15.dp, vertical = 12.dp),
    onCheckedChange: (Boolean) -> Unit
) {
    val scheme = CrystalTheme.colorScheme
    val offset by animateDpAsState(if (checked) 21.dp else 3.dp, tween(250), label = "开关位置")
    val track by animateColorAsState(if (checked) scheme.primary else scheme.onSurface.copy(alpha = .18f),
        tween(250), label = "开关颜色")
    Row(Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onCheckedChange)
        .heightIn(min = 48.dp).padding(insideMargin), verticalAlignment = Alignment.CenterVertically) {
        RowCopy(title, summary)
        if(LocalHomeStyle.current!=HomeStyle.BLUE) StyleSwitch(checked) else Box(Modifier.size(48.dp, 30.dp).background(Brush.linearGradient(if (checked) listOf(CrystalPalette.actions[0].first(), track) else listOf(track, track)), CircleShape)
            .border(.7.dp, Aqua.rim, CircleShape)) {
            Box(Modifier.offset(x = offset, y = 3.dp).size(24.dp).shadow(2.dp, CircleShape).background(Color.White, CircleShape))
        }
    }
}

@Composable
internal fun CrystalEmpty(message: String) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).clip(GlassCardShape)
        .background(liquidGlassCardBrush()).border(.8.dp, Aqua.rim, GlassCardShape).padding(26.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        CrystalGlyph(Icons.Rounded.Description, large = true)
        Spacer(Modifier.height(12.dp))
        Text(message, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = CrystalTheme.colorScheme.onBackground)
    }
}


@Composable
internal fun TextButton(
    text: String, modifier: Modifier = Modifier, enabled: Boolean = true,
    primary: Boolean = text in setOf("同意并继续", "保存", "确定", "添加", "发送", "搜索", "去授权"),
    onClick: () -> Unit
) {
    val scheme = CrystalTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .96f else 1f, tween(150), label = "按钮反馈")
    val danger = text == "删除" || text == "清空队列"
    val ink = when {
        !enabled -> scheme.onSurfaceVariantSummary
        danger -> scheme.error
        primary -> Color.White
        else -> scheme.onBackground
    }
    val fill = when {
        primary && enabled -> Modifier.background(themeBrush, CircleShape)
        danger -> Modifier.background(scheme.error.copy(alpha = .09f), CircleShape)
        else -> Modifier.background(scheme.primary.copy(alpha = if (enabled) .09f else .045f), CircleShape)
    }
    Box(modifier.heightIn(min = 48.dp).graphicsLayer { scaleX = scale; scaleY = scale }
        .clip(CircleShape).clickable(interactionSource = interaction, indication = null, enabled = enabled,
            role = Role.Button, onClick = onClick).padding(2.dp).then(fill).padding(horizontal = 13.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center) {
        Text(text, color = ink, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center)
    }
}

@Composable
private fun ChoiceRow(title: String, summary: String?, checked: Boolean, radio: Boolean, modifier: Modifier) {
    val scheme = CrystalTheme.colorScheme
    val shape = if (radio) CircleShape else RoundedCornerShape(7.dp)
    Row(modifier.fillMaxWidth().heightIn(min = 50.dp)
        .background(if (checked) scheme.primary.copy(alpha = .075f) else Color.Transparent, RoundedCornerShape(15.dp))
        .padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        RowCopy(title, summary)
        Box(Modifier.size(23.dp).clip(shape)
            .then(if (checked) Modifier.background(themeBrush) else Modifier)
            .border(1.dp, if (checked) Aqua.rim else scheme.onSurfaceVariantSummary.copy(alpha = .44f), shape),
            contentAlignment = Alignment.Center) {
            if (checked && radio) Box(Modifier.size(9.dp).background(Color.White, CircleShape))
            else if (checked) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(17.dp))
        }
    }
}

@Composable
internal fun RadioButtonPreference(title: String, selected: Boolean, summary: String? = null, onClick: () -> Unit) {
    ChoiceRow(title, summary, selected, true, Modifier.selectable(selected, role = Role.RadioButton, onClick = onClick))
}

@Composable
internal fun CheckboxPreference(title: String, checked: Boolean, modifier: Modifier = Modifier, onCheckedChange: (Boolean) -> Unit) {
    ChoiceRow(title, null, checked, false, modifier.toggleable(checked, role = Role.Checkbox, onValueChange = onCheckedChange))
}

@Composable
internal fun Modifier.crystalDialog(): Modifier {
    val scheme = CrystalTheme.colorScheme
    val dark = scheme.dark
    val shape = RoundedCornerShape(24.dp)
    return shadow(12.dp, shape, ambientColor = Aqua.ink.copy(alpha = .18f), spotColor = Aqua.ink.copy(alpha = .24f))
        .clip(shape).background(Brush.verticalGradient(
            if (dark) listOf(scheme.surfaceContainer, scheme.surface)
            else listOf(Color(0xFFF1FBFF), Color.White)))
        .border(.8.dp, if (dark) scheme.primary.copy(alpha = .28f) else Aqua.rim, shape)
}

private fun groupGlyph(label: String) = with(Icons.Rounded) {
    when (label) {
        "基础" -> Tune
        "森林" -> Park
        "好友" -> People
        "保护" -> VerifiedUser
        "物种" -> Pets
        "海洋" -> Waves
        "庄园" -> Cottage
        "新村" -> Storefront
        "农场" -> Spa
        "金豆" -> Paid
        "运动" -> DirectionsRun
        "会员" -> WorkspacePremium
        "经营" -> BarChart
        "AI答" -> AutoAwesome
        "提醒" -> Notifications
        "浇水" -> WaterDrop
        "盲贴" -> Shuffle
        "互贴" -> SwapHoriz
        "核贴" -> FactCheck
        "贴情" -> Favorite
        "应贴" -> TaskAlt
        "要情" -> Campaign
        "记录" -> Description
        "运行" -> PlayCircle
        "抓包" -> Code
        else -> MoreHoriz
    }
}

@Composable
internal fun <T> CrystalDirectory(entries: List<T>, label: (T) -> String, open: (T) -> Unit) {
    CardColumn {
        Column(Modifier.fillMaxWidth().padding(8.dp)) {
            entries.chunked(4).forEachIndexed { line, chunk ->
                Row(Modifier.fillMaxWidth()) {
                    chunk.forEachIndexed { column, item ->
                        val name = label(item)
                        Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                            .clickable(role = Role.Button) { open(item) }.padding(vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            CrystalGlyph(groupGlyph(name), (line + column) % 4)
                            Spacer(Modifier.height(7.dp))
                            Text(name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                color = CrystalTheme.colorScheme.onBackground, textAlign = TextAlign.Center)
                        }
                    }
                    repeat(4 - chunk.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
internal fun MetricStrip(values: List<Pair<String, String>>) {
    val scheme = CrystalTheme.colorScheme
    Row(Modifier.fillMaxWidth().background(scheme.primary.copy(alpha = .065f), RoundedCornerShape(14.dp))
        .padding(vertical = 10.dp)) {
        values.forEach { (name, value) ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(value, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = scheme.primary, textAlign = TextAlign.Center)
                Spacer(Modifier.height(3.dp))
                Text(name, fontSize = 11.sp, color = scheme.onSurfaceVariantSummary)
            }
        }
    }
}

@Composable
internal fun RowScope.AccountTool(title: String, summary: String, icon: ImageVector, tone: Int, open: () -> Unit) {
    val scheme = CrystalTheme.colorScheme
    val dark = scheme.surface.luminance() < .35f
    val warm = tone == 1
    val colors = when {
        LocalHomeStyle.current != HomeStyle.BLUE -> listOf(scheme.surfaceContainer,scheme.primary.copy(.11f))
        dark -> listOf(CrystalPalette.nightPanel, CrystalPalette.actions[tone].first().copy(alpha = .18f))
        warm -> CrystalPalette.peach
        else -> CrystalPalette.ice
    }
    val ink = if(LocalHomeStyle.current!=HomeStyle.BLUE) scheme.onBackground else if (dark) CrystalPalette.nightInk else if (warm) CrystalPalette.caramel else CrystalPalette.navy
    Row(Modifier.weight(1f).clip(GlassCardShape)
        .background(Brush.linearGradient(colors))
        .border(.8.dp, if (dark) Color.White.copy(alpha = .12f) else Aqua.rim, GlassCardShape)
        .bounce(open)
        .heightIn(min = 88.dp).padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = ink)
            Spacer(Modifier.height(4.dp))
            Text(summary, fontSize = 12.sp, lineHeight = 17.sp, color = ink.copy(alpha = .80f))
        }
        Spacer(Modifier.width(4.dp))
        if (icon == Icons.Rounded.Extension || icon == Icons.Rounded.Article) {
            ThemeAssetImage(if (warm) "crystal_suitcase" else "crystal_shield",
                Modifier.size(42.dp))
        } else CrystalGlyph(icon, tone, size = 36.dp)
    }
}
