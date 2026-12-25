package io.github.daqinshihuang.sesame.ui.miuix

import androidx.activity.ComponentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import io.github.daqinshihuang.sesame.util.FileUtil
import org.json.JSONObject
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.daqinshihuang.sesame.util.RuntimeLogs
import kotlinx.coroutines.*
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal fun LogType.forAccount(group: String?) =
    if (this != LogType.RUNTIME || group == null) files
    else files.filter { RuntimeLogs.group(it.name) == group }

@Composable
internal fun rememberLogAccountNames(activity: ComponentActivity): LogAccountNames {
    var refresh by remember { mutableIntStateOf(0) }
    DisposableEffect(activity) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refresh++
        }
        activity.lifecycle.addObserver(observer)
        onDispose { activity.lifecycle.removeObserver(observer) }
    }
    var names by remember { mutableStateOf(LogAccountNames(emptyMap(), false)) }
    LaunchedEffect(activity, refresh) {
        val settings = AccountDisplaySettings(activity)
        val show = settings.showNumber
        val main = settings.visiblePrimaryUid
        names = withContext(Dispatchers.IO) {
            // 只读现有序号，查看旧日志不能为账号重新分配编号。
            val index = runCatching {
                val json = JSONObject(FileUtil.readFromFile(FileUtil.getAccountIndexFile()))
                json.keys().asSequence().associateWith { json.optInt(it, -1) }
            }.getOrDefault(emptyMap())
            LogAccountNames.build(configAccountRows(), index, show, main)
        }
    }
    return names
}

@Composable
private fun FilterChips(labels: List<String>, active: String, title: (String) -> String = { it }, select: (String) -> Unit) {
    val scheme = MiuixTheme.colorScheme
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(10.dp, 5.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        labels.forEach { label ->
            val selected = label == active
            Text(title(label), fontSize = 14.sp, color = if (selected) scheme.onPrimary else scheme.onSurface,
                modifier = Modifier.clip(RoundedCornerShape(50))
                    .background(if (selected) scheme.primary else scheme.onSurface.copy(alpha = .08f))
                    .clickable { select(label) }.padding(14.dp, 9.dp))
        }
    }
}

@Composable
internal fun RuntimeAccountBar(active: String, names: LogAccountNames, select: (String) -> Unit) {
    var groups by remember { mutableStateOf(listOf<String>()) }
    LaunchedEffect(active) {
        while (isActive) {
            groups = withContext(Dispatchers.IO) {
                LogType.RUNTIME.files.sortedByDescending { it.lastModified() }
                    .map { RuntimeLogs.group(it.name) }.distinct()
            }
            if (active.isEmpty() && groups.isNotEmpty()) {
                select(groups.firstOrNull { it != "legacy" } ?: "legacy")
                return@LaunchedEffect
            }
            delay(3000)
        }
    }
    // 只有一个分类（例如只有「公共及旧版」）时没有筛选意义，不再显示整行标签
    if (groups.size > 1) {
        FilterChips(groups, active, names::title, select)
    }
}
