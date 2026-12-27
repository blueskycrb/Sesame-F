package io.github.daqinshihuang.sesame.ui.miuix

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import io.github.daqinshihuang.sesame.BuildConfig
import io.github.daqinshihuang.sesame.R
import io.github.daqinshihuang.sesame.data.Agreement
import io.github.daqinshihuang.sesame.data.ViewAppInfo
import io.github.daqinshihuang.sesame.ui.settings.SettingsFunctionPolicy
import io.github.daqinshihuang.sesame.ui.settings.SystemSettingsPolicy
import io.github.daqinshihuang.sesame.ui.settings.UpdateCheckPolicy
import io.github.daqinshihuang.sesame.update.AppUpdateManager
import io.github.daqinshihuang.sesame.update.UpdateChannel
import io.github.daqinshihuang.sesame.util.ToastUtil
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.RadioButtonPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 关于应用二级页:图标 + 项目名 + 版本 + 链接/维护者信息,与其它二级页统一风格(LogTopBar)。 */
class MiuixAboutActivity : MiuixBaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setAppContent {
            AboutScreen(this)
            UpdateDialogHost(this)
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun AboutScreen(activity: MiuixAboutActivity) {
    var updateChannel by remember { mutableStateOf(AppUpdateManager.getUpdateChannel(activity)) }
    var showChannelDialog by remember { mutableStateOf(false) }
    // 应用内只读协议页：返回后触发同意时间重新读取
    var showAgreement by rememberSaveable { mutableStateOf(false) }
    // 授权说明/免责说明/隐私政策/同类模块共用同一个只读说明页
    var infoDoc by rememberSaveable { mutableStateOf(InfoDoc.NONE) }
    val acceptedAt = remember(showAgreement) { Agreement.acceptedAtText() }
    // 上次检查更新的落点：让用户能区分「已是最新」和「没查成（网络/限流）」
    val lastCheck = AppUpdateManager.lastCheck.value
    val lastCheckText = remember(lastCheck) {
        lastCheck?.let { UpdateCheckPolicy.lastCheckText(it.atMillis, it.message) }
    }
    // 进程重启后把落盘的上次检查结果读回来
    LaunchedEffect(activity) { AppUpdateManager.loadLastCheck(activity) }
    if (showAgreement) {
        AgreementScreen(
            onAgree = { showAgreement = false },
            onExit = { showAgreement = false },
            readOnly = true
        )
        return
    }
    if (infoDoc != InfoDoc.NONE) {
        InfoDocScreen(doc = infoDoc, onBack = { infoDoc = InfoDoc.NONE })
        return
    }
    Scaffold(
        topBar = {
            LogTopBar(
                title = "关于",
                onBack = { activity.finish() }
            )
        },
        containerColor = glassPageContainerColor()
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                // 左右留白与其它页面保持一致，否则卡片会顶到屏幕两边
                .padding(horizontal = 16.dp)
                .padding(top = 24.dp, bottom = 16.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(96.dp)
                    .clip(CircleShape)
                    .background(MiuixTheme.colorScheme.primary)
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_launcher_sesame_f),
                    contentDescription = null,
                    modifier = Modifier.size(96.dp).clip(CircleShape)
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(
                // 用资源里的应用名：ViewAppInfo.getAppTitle() 自带版本号，会和下面的版本行重复
                text = activity.getString(R.string.app_name),
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = MiuixTheme.colorScheme.onBackground
            )
            Spacer(Modifier.height(4.dp))
            // 两行左对齐成一列：外层 Column 是居中对齐，这里靠内层 Start 保证「版本：」「更新：」上下对齐
            Column(horizontalAlignment = Alignment.Start) {
                Text(
                    // 版本号带构建号，便于用户反馈时定位到具体一次构建
                    text = "版本：${ViewAppInfo.getAppVersion()}(${BuildConfig.VERSION_CODE})",
                    fontSize = 13.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "更新：${buildTimeText()}",
                    fontSize = 13.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                )
            }
            Spacer(Modifier.height(24.dp))
            CardColumn {
                ArrowPreference(
                    title = "使用说明",
                    summary = "快速开始、界面与记录、功能描述、配置说明、更新日志与项目参与",
                    onClick = {
                        val started = SettingsFunctionPolicy.safeStart(Runnable {
                            activity.startActivity(Intent(activity, MiuixUserGuideActivity::class.java))
                        })
                        if (!started) ToastUtil.show(activity, SettingsFunctionPolicy.activityStartFailedText())
                    }
                )
                ArrowPreference(
                    title = "QQ 交流群",
                    summary = "$QQ_GROUP_NUMBER · 点击跳转 QQ 加群",
                    onClick = { joinQQGroup(activity) }
                )
                ArrowPreference(
                    title = "查看源码",
                    onClick = { openWebUrl(activity, "https://github.com/Daqinshihuang/Sesame-F") }
                )
                ArrowPreference(
                    title = "检查更新",
                    // 自动检查开关并在更新弹窗里（关于页不再单列一行），这里只提示入口
                    summary = lastCheckText ?: "检查 GitHub 最新版本，可设置自动检查",
                    onClick = { AppUpdateManager.openDialog(activity, recheck = true) }
                )
                ArrowPreference(
                    title = "更新渠道",
                    summary = when (updateChannel) {
                        UpdateChannel.STABLE -> "稳定版（仅正式版）"
                        UpdateChannel.BETA -> "测试版（含 beta / pre 版本）"
                    },
                    onClick = { showChannelDialog = true }
                )
                ArrowPreference(
                    title = InfoDoc.AUTHORIZATION.title,
                    summary = "开源许可证、上游来源与再分发义务",
                    onClick = { infoDoc = InfoDoc.AUTHORIZATION }
                )
                ArrowPreference(
                    title = InfoDoc.DISCLAIMER.title,
                    summary = "项目性质、使用风险与作者责任范围",
                    onClick = { infoDoc = InfoDoc.DISCLAIMER }
                )
                ArrowPreference(
                    title = InfoDoc.PRIVACY.title,
                    summary = "本机保存哪些数据、网络请求走哪条路径",
                    onClick = { infoDoc = InfoDoc.PRIVACY }
                )
                ArrowPreference(
                    title = InfoDoc.SIBLINGS.title,
                    summary = "芝麻粒-M / GR / XU / AG / Lovesky、VoltX-Next",
                    onClick = { infoDoc = InfoDoc.SIBLINGS }
                )
                ArrowPreference(
                    title = "用户协议",
                    // 同意时间只落在本机，这里回读展示，顺带说明「同意的是哪一版」
                    summary = "条款版本 ${Agreement.VERSION} · " +
                            (acceptedAt?.let { "同意于 $it" } ?: "未记录同意时间"),
                    onClick = { showAgreement = true }
                )
            }
            if (showChannelDialog) {
                Dialog(onDismissRequest = { showChannelDialog = false }) {
                    val scheme = MiuixTheme.colorScheme
                    GlassDialogCard(
                        shape = RoundedCornerShape(24.dp),
                        contentPadding = PaddingValues(vertical = 10.dp)
                    ) {
                        Text(
                            text = "更新渠道",
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium,
                            color = scheme.onBackground
                        )
                        UpdateChannel.entries.forEach { channel ->
                            RadioButtonPreference(
                                title = when (channel) {
                                    UpdateChannel.STABLE -> "稳定版"
                                    UpdateChannel.BETA -> "测试版"
                                },
                                summary = when (channel) {
                                    UpdateChannel.STABLE -> "只检查正式版，默认渠道"
                                    UpdateChannel.BETA -> "同时检查 beta / pre 预览版与正式版"
                                },
                                selected = updateChannel == channel,
                                onClick = {
                                    showChannelDialog = false
                                    if (updateChannel != channel) {
                                        updateChannel = channel
                                        AppUpdateManager.setUpdateChannel(activity, channel)
                                        hasUpdateState.value = false
                                        ToastUtil.show(activity, SystemSettingsPolicy.updateChannelSwitchedText(
                                            when (channel) {
                                                UpdateChannel.STABLE -> "稳定版"
                                                UpdateChannel.BETA -> "测试版"
                                            }
                                        ))
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 构建时间转成「2026.12.27.16:00」：BUILD_TIME 由构建脚本注入为 yyyy-MM-dd HH:mm:ss，
 * 取到分钟即可，秒对用户没有意义。
 */
private fun buildTimeText(): String {
    val raw = BuildConfig.BUILD_TIME
    if (raw.length < 16) return raw.ifBlank { "未知" }
    return raw.substring(0, 16).replace('-', '.').replace(' ', '.')
}

private fun openWebUrl(activity: MiuixBaseActivity, url: String) {
    try {
        activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (e: Exception) {
        ToastUtil.show(activity, "无法打开链接")
    }
}

/** Sesame-F 官方 QQ 交流群群号（与仓库 README 一致）。 */
private const val QQ_GROUP_NUMBER = "658552430"

/** 一键加 QQ 群：优先拉起 QQ 群名片，失败则复制群号并打开 QQ，便于手动搜索加群。 */
private fun joinQQGroup(activity: MiuixBaseActivity) {
    // 群名片 scheme（仅凭群号即可）；部分 QQ 版本不支持时走回退。
    val cardUri = "mqq://card/show_pslcard?src_type=internal&version=1" +
            "&uin=$QQ_GROUP_NUMBER&card_type=group&source=qrcode"
    try {
        activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(cardUri)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
        return
    } catch (e: Exception) {
        // 忽略，走回退
    }
    copyGroupNumberAndOpenQQ(activity)
}

private fun copyGroupNumberAndOpenQQ(activity: MiuixBaseActivity) {
    val clipboard = activity.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
            as? android.content.ClipboardManager
    // 剪贴板可能不可用（部分 ROM 后台限制）：写入失败时明确提示手动搜索，不再误报「已复制」
    val copied = try {
        clipboard?.setPrimaryClip(android.content.ClipData.newPlainText("QQ群号", QQ_GROUP_NUMBER))
        clipboard != null
    } catch (e: Exception) {
        false
    }
    val launched = try {
        val intent = activity.packageManager.getLaunchIntentForPackage("com.tencent.mobileqq")
        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            activity.startActivity(intent)
            true
        } else {
            false
        }
    } catch (e: Exception) {
        false
    }
    ToastUtil.show(
        activity,
        when {
            !copied -> SystemSettingsPolicy.clipboardUnavailableText(QQ_GROUP_NUMBER)
            launched -> "群号 $QQ_GROUP_NUMBER 已复制，请在 QQ 中搜索加群"
            else -> "未安装 QQ，群号 $QQ_GROUP_NUMBER 已复制"
        }
    )
}
