package io.github.daqinshihuang.sesame.ui.theme.layouts

import io.github.daqinshihuang.sesame.ui.miuix.*

import android.content.Intent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.daqinshihuang.sesame.R

@Composable
internal fun CrystalIdentity(title: String, subtitle: String, action: String, update: Boolean, click: () -> Unit) {
    val scheme = CrystalTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(R.drawable.ic_launcher_sesame_f), null, Modifier.size(44.dp)
            .shadow(5.dp, CircleShape, spotColor = CrystalPalette.accent).clip(CircleShape)
            .border(2.dp, Color.White, CircleShape))
        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
            Text(title, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = scheme.onBackground)
            Text(subtitle, fontSize = 11.sp, color = scheme.onSurfaceVariantSummary)
        }
        Row(Modifier.heightIn(min = 44.dp).clip(CircleShape).clickable(role = Role.Button, onClick = click)
            .padding(vertical = 6.dp).background(CrystalPalette.warm, CircleShape)
            .padding(horizontal = 13.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (update) Icons.Rounded.SystemUpdate else Icons.Rounded.Refresh, null,
                tint = Color.White, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(4.dp))
            Text(action, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }
    }
}

@Composable
internal fun CrystalOverview(state: String, detail: String, onCheck: () -> Unit, accountCount: Int, metrics: List<Pair<String, String>>) {
    val scheme = CrystalTheme.colorScheme
    val motion = remember { Animatable(0f) }
    LaunchedEffect(state) { motion.snapTo(0f); motion.animateTo(1f, tween(850)) }
    val shape = RoundedCornerShape(22.dp)
    Column(Modifier.fillMaxWidth().shadow(13.dp, shape, spotColor = CrystalPalette.accent.copy(alpha = .48f))
        .clip(shape).background(CrystalPalette.hero).drawBehind {
            val x = (motion.value * 1.7f - .5f) * size.width
            if (x < size.width) drawRect(Brush.linearGradient(
                listOf(Color.Transparent, Color.White.copy(alpha = .22f), Color.Transparent),
                start = Offset(x, 0f), end = Offset(x + size.width * .42f, size.height * .24f)))
        }.padding(horizontal = 14.dp, vertical = 12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(state, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                    Spacer(Modifier.width(8.dp))
                    Row(Modifier.clip(CircleShape).clickable(role = Role.Button, onClickLabel = "重新检测支付宝连接", onClick = onCheck)
                        .heightIn(min = 44.dp).padding(vertical = 6.dp)
                        .background(Color.White.copy(alpha = .22f), CircleShape)
                        .padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Refresh, null, Modifier.size(14.dp), Color.White)
                        Spacer(Modifier.width(3.dp))
                        Text("检测", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Text(detail, fontSize = 12.sp, color = Color.White)
                Spacer(Modifier.height(4.dp))
                Text("今日统计 · $accountCount 个账号合计", fontSize = 12.sp, color = Color.White)
            }
            ThemeAssetImage("crystal_shield", Modifier.size(86.dp).graphicsLayer {
                translationY = -5.dp.toPx() * kotlin.math.sin(motion.value * Math.PI).toFloat()
            })
        }
        Spacer(Modifier.height(5.dp))
        val dark = scheme.surface.luminance() < .35f
        Row(Modifier.fillMaxWidth().background(
            if (dark) scheme.surfaceContainer else Color.White.copy(alpha = .92f),
            RoundedCornerShape(14.dp)
        ).padding(horizontal = 6.dp, vertical = 10.dp)) {
            metrics.forEach { (label, value) ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(value, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = if (dark) scheme.primary else CrystalPalette.link)
                    Spacer(Modifier.height(2.dp))
                    Text(label, fontSize = 11.sp, color = if (dark) scheme.onSurfaceVariantSummary else CrystalPalette.secondary)
                }
            }
        }
    }
}

private data class Entry(val name: String, val icon: ImageVector, val screen: Class<out MiuixBaseActivity>? = null, val tab: Int? = null)

private val quick = listOf(
    Entry("多号切换", Icons.Outlined.People, MiuixAccountSwitchActivity::class.java),
    Entry("定时任务", Icons.Outlined.Schedule, MiuixTaskScheduleActivity::class.java),
    Entry("好友统计", Icons.Outlined.BarChart, MiuixFriendStatsActivity::class.java),
    Entry("关于应用", Icons.Outlined.Info, MiuixAboutActivity::class.java)
)

private val services = listOf(
    quick[2], Entry("扩展功能", Icons.Outlined.Extension, MiuixExtensionsActivity::class.java),
    Entry("日志开关", Icons.Outlined.Description, MiuixLogSettingsActivity::class.java),
    Entry("AI 助手", Icons.Outlined.AutoAwesome, MiuixAIChatActivity::class.java),
    quick[0], quick[1], Entry("使用说明", Icons.Outlined.MenuBook, MiuixUserGuideActivity::class.java), quick[3]
)

private val homeServices = listOf(
    Entry("账号管理", Icons.Outlined.People, tab = 2),
    Entry("账号排序", Icons.Outlined.Sort, MiuixAccountOrderActivity::class.java),
    Entry("云备份", Icons.Outlined.Cloud, MiuixCloudBackupActivity::class.java),
    Entry("AI 助手", Icons.Outlined.AutoAwesome, MiuixAIChatActivity::class.java),
    Entry("默认配置", Icons.Outlined.Tune, MiuixSettingsActivity::class.java),
    Entry("今日概览", Icons.Outlined.Today, MiuixTodayActivity::class.java),
    Entry("运行日志", Icons.Outlined.Description, tab = 1),
    Entry("应用设置", Icons.Outlined.Settings, tab = 3)
)

@Composable
private fun ServiceRow(entries: List<Entry>, candy: Boolean, selectTab: ((Int) -> Unit)? = null) {
    val context = LocalContext.current
    val scheme = CrystalTheme.colorScheme
    Row(Modifier.fillMaxWidth()) {
        entries.forEachIndexed { index, entry ->
            Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).bounce {
                entry.screen?.let { context.startActivity(Intent(context, it)) }
                entry.tab?.let { selectTab?.invoke(it) }
            }.padding(vertical = if (candy) 10.dp else 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (candy) CrystalGlyph(entry.icon, index, size = 38.dp)
                else Icon(entry.icon, null, tint = scheme.onBackground, modifier = Modifier.size(20.dp))
                Spacer(Modifier.height(6.dp))
                Text(entry.name, color = scheme.onBackground, fontSize = 11.sp,
                    fontWeight = if (candy) FontWeight.SemiBold else FontWeight.Medium, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
internal fun CrystalShortcuts() {
    CardColumn { Box(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) { ServiceRow(quick, true) } }
}

@Composable
internal fun CrystalServiceGrid(selectTab: ((Int) -> Unit)? = null) {
    val style=LocalHomeStyle.current
    val context=LocalContext.current
    val entries = if (selectTab == null) services else homeServices
    if (style==HomeStyle.SEA || style==HomeStyle.DATE || style==HomeStyle.SUN) {
        var expanded by remember { mutableStateOf(false) }
        CardColumn {
            ArrowPreference("常用功能", if(expanded) "收起" else "展开全部工具") { expanded = !expanded }
            androidx.compose.animation.AnimatedVisibility(visible=expanded) {
                Column {
                    entries.forEach { entry -> ArrowPreference(entry.name) {
                        entry.screen?.let { context.startActivity(Intent(context,it)) }
                        entry.tab?.let { selectTab?.invoke(it) }
                    } }
                }
            }
        }
        return
    }
    CardColumn {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 10.dp)) {
            Text("常用功能", modifier = Modifier.padding(start = 5.dp, bottom = 4.dp), fontSize = 15.sp,
                fontWeight = FontWeight.Bold, color = CrystalTheme.colorScheme.onBackground)
            entries.chunked(if(style==HomeStyle.LILAC) 2 else 4).forEach { ServiceRow(it,style==HomeStyle.MINT,selectTab) }
        }
    }
}

@Composable
internal fun CrystalGuideBanner(open: () -> Unit) {
    val shape = RoundedCornerShape(CrystalPalette.radius)
    Box(Modifier.fillMaxWidth().shadow(10.dp, shape, spotColor = CrystalPalette.link.copy(alpha = .42f))
        .clip(shape).background(CrystalPalette.promotion).clickable(role = Role.Button, onClick = open)) {
        ThemeAssetImage("crystal_banner", Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        Row(Modifier.fillMaxWidth().heightIn(min = 74.dp)
            .background(Brush.horizontalGradient(listOf(CrystalPalette.navy.copy(alpha = .70f), Color.Transparent)))
            .padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("芝麻粒使用指南", fontSize = 16.sp, color = Color.White, fontWeight = FontWeight.Bold)
                Text("快速开始 · 账号配置 · 常见问题", fontSize = 11.sp, color = Color.White)
            }
            Text("GO", fontWeight = FontWeight.Black, color = CrystalPalette.link, fontSize = 13.sp,
                modifier = Modifier.background(Color.White, CircleShape).padding(horizontal = 15.dp, vertical = 7.dp))
        }
    }
}
