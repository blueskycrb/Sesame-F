package io.github.daqinshihuang.sesame.ui.miuix

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.daqinshihuang.sesame.util.ToastUtil
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 关于页内的只读说明页；NONE 表示未打开任何一页 */
internal enum class InfoDoc(val title: String) {
    NONE(""),
    AUTHORIZATION("授权说明"),
    DISCLAIMER("免责说明"),
    PRIVACY("隐私政策"),
    SIBLINGS("同类模块"),
}

/** 说明页的一段：标题 + 正文 */
internal data class InfoSection(val title: String, val body: String)

/** 说明页底部的跳转项：点击打开外部链接 */
internal data class InfoLink(val title: String, val summary: String, val url: String)

/** 授权说明：许可证、上游来源与再分发义务，内容与 docs/授权与协议.md 对齐 */
private val AUTHORIZATION_SECTIONS = listOf(
    InfoSection(
        "授权方式",
        "本项目是个人开源的修改版本，整体以 GPL-3.0 发布：你可以自由使用、修改和再分发，但再分发时必须继续遵循 GPL-3.0 并保留原作者与来源信息。"
    ),
    InfoSection(
        "上游来源",
        "主体骨架、任务体系、界面与 RPC 来自 aw1y2z/Sesame-M，并融合了 byff/Sesame-M、yu1989324402/Xu、Dragon813/Sesame-GR、Loveskyfullmoon/Sesame-Lovesky 与 aakk007/VoltX-Next 的部分实现。它们均为 GPL-3.0，版权声明、许可证原文与来源注释都保留在仓库中，不因合并或改名而删除。"
    ),
    InfoSection(
        "第三方组件",
        "界面库 Miuix、libxposed/api 与早期实现参考的 XQuickEnergy 系列为 Apache-2.0，各自保持原有许可，不改变本项目整体许可证。"
    ),
    InfoSection(
        "再分发义务",
        "分发本项目（含 APK）时需要：附带 GPL-3.0 原文与版权声明；显著说明本作品已被修改；向接收者提供对应的完整源代码或可获取源码的书面承诺；不得附加 GPL-3.0 之外的额外限制。仅分发安装包而不提供源码，不符合 GPL-3.0 的要求。"
    ),
    InfoSection(
        "作者意愿",
        "作者不建议将本项目用于商业用途，不接受以获利为目的的功能贡献，也反对任何未开放源代码的修改版分发。该表述是作者意愿，依 GPL-3.0 并不构成对许可证所授权利的额外限制。"
    ),
    InfoSection(
        "名称与标识",
        "「支付宝」「蚂蚁森林」「芝麻粒」等名称与标识归其权利人所有。本项目为非官方项目，与蚂蚁集团、支付宝及其关联方无任何隶属、合作、授权或背书关系；上游项目名称仅用于说明代码来源。"
    ),
)

/** 免责说明：与 docs/合规与免责.md 对齐 */
private val DISCLAIMER_SECTIONS = listOf(
    InfoSection(
        "项目性质",
        "本项目是非官方的个人开源项目，仅用于学习与技术研究，不是支付宝官方客户端，也不代表官方立场或功能规划。"
    ),
    InfoSection(
        "使用风险",
        "模块通过注入方式改变支付宝的行为，可能违反平台用户协议，并可能导致账号功能受限、已获能量与权益被回收、账号被临时或永久封禁；注入依赖 root 与第三方框架，也可能出现闪退、卡顿与异常耗电。支付宝更新后模块可能失效或产生非预期行为。上述后果由使用者自行承担。"
    ),
    InfoSection(
        "使用义务",
        "仅在自己的账号上使用，不代他人操作、不批量控制账号、不出租出借账号；不用于营销薅羊毛、代挂或付费代做任务；不用于规避平台安全机制。"
    ),
    InfoSection(
        "责任范围",
        "本项目按「现状」提供，不附带任何明示或默示的担保，不保证可用性、正确性与连续性。在适用法律允许的最大范围内，作者不对因使用或无法使用本项目产生的任何直接或间接损失承担责任；依法不能排除的责任不受本段限制。"
    ),
    InfoSection(
        "权利通知",
        "如认为本项目内容侵犯了你的合法权益，请通过项目 Issues 提交权利通知并说明具体内容与依据，核实后将及时删除或修改。"
    ),
)

/** 隐私政策：只写「存了什么、走哪条路、怎么删」这类事实，责任约定留给用户协议 */
private val PRIVACY_SECTIONS = listOf(
    InfoSection(
        "适用范围",
        "本节只说明模块在你的设备上写入什么、请求经由哪条路径发出、你可以怎样清除；与风险和责任相关的约定见用户协议。"
    ),
    InfoSection(
        "本机数据",
        "配置、运行日志、统计信息、上次检查更新的时间与协议同意时间只写到设备本地：应用私有目录，以及 Android/media/com.eg.android.AlipayGphone/sesame-F/。这些文件不参与上传，卸载应用或在模块内清空即删除。"
    ),
    InfoSection(
        "网络行为",
        "模块应用自身未申请网络权限。注入后代码运行在支付宝进程内，请求经由支付宝的网络权限发出，仅用于完成你在模块中开启的操作（收取能量、签到、执行任务等）。检查更新只访问 GitHub Releases 接口读取版本号与安装包地址，不携带账号数据。"
    ),
    InfoSection(
        "AI 答题",
        "启用该功能后，答题所需的题目文本会发送至你自行填写的第三方接口。该接口的服务商、数据留存与使用规则由你与服务商之间的条款约束，作者不参与、不控制、不代收。"
    ),
    InfoSection(
        "剪贴板与文件权限",
        "仅在「QQ 交流群」跳转失败时向剪贴板写入群号，不读取剪贴板内容。文件访问权限只用于读写上面提到的本机配置与日志，不扫描其他目录。"
    ),
    InfoSection(
        "日志提醒",
        "日志可能包含账号标识与好友昵称，分享前请自行检查并遮蔽敏感信息。"
    ),
)

/** 同类模块：按用户习惯的模块简称列出入口，点击直接跳对应仓库 */
private val SIBLING_LINKS = listOf(
    InfoLink(
        "芝麻粒-M",
        "主体骨架、任务体系、界面与 RPC 基础",
        "https://github.com/aw1y2z/Sesame-M"
    ),
    InfoLink(
        "芝麻粒-GR",
        "拼图与账号限制处理、金豆夺宝、包裹游历、芝麻炼金",
        "https://github.com/Dragon813/Sesame-GR"
    ),
    InfoLink(
        "芝麻粒-XU",
        "独立任务模块、MTOP 实例捕获、自动切号",
        "https://github.com/yu1989324402/Xu"
    ),
    InfoLink(
        "芝麻粒-AG",
        "青春特权、会员游戏中心与小游戏上报",
        "https://github.com/Sesame-AG/Sesame-AG"
    ),
    InfoLink(
        "芝麻粒-Lovesky",
        "游乐记自动完成、加好友增强、好友清理避让与限流修复",
        "https://github.com/Loveskyfullmoon/Sesame-Lovesky"
    ),
    InfoLink(
        "VoltX-Next",
        "接口级限流与风控处置（集中限流闸 + 退避重试）",
        "https://github.com/aakk007/VoltX-Next"
    ),
)

private val SIBLING_SECTIONS = listOf(
    InfoSection(
        "说明",
        "点击任意一项可跳转对应仓库。这些都是独立的开源项目，与本项目没有隶属、合作或授权关系；本项目只合并了其中部分实现，并按要求保留各自的版权与许可证信息。"
    ),
)

/** 说明页正文：按文档类型返回分段内容 */
private fun InfoDoc.sections(): List<InfoSection> = when (this) {
    InfoDoc.AUTHORIZATION -> AUTHORIZATION_SECTIONS
    InfoDoc.DISCLAIMER -> DISCLAIMER_SECTIONS
    InfoDoc.PRIVACY -> PRIVACY_SECTIONS
    InfoDoc.SIBLINGS -> SIBLING_SECTIONS
    InfoDoc.NONE -> emptyList()
}

/** 说明页外链：目前只有「同类模块」需要 */
private fun InfoDoc.links(): List<InfoLink> =
    if (this == InfoDoc.SIBLINGS) SIBLING_LINKS else emptyList()

/** 只读说明页整页：顶栏返回 + 玻璃卡片正文，样式与用户协议只读页一致 */
@Composable
internal fun InfoDocScreen(doc: InfoDoc, onBack: () -> Unit) {
    val context = LocalContext.current
    // 返回键先回关于页，不要直接退出整个关于页
    BackHandler(onBack = onBack)
    Scaffold(
        topBar = { LogTopBar(title = doc.title, onBack = onBack) },
        containerColor = glassPageContainerColor()
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(top = 12.dp, bottom = 24.dp)
        ) {
            val sections = doc.sections()
            if (sections.isNotEmpty()) {
                CardColumn {
                    sections.forEach { section ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            Text(
                                text = section.title,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                color = MiuixTheme.colorScheme.onBackground
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = section.body,
                                fontSize = 13.sp,
                                lineHeight = 21.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
                    }
                }
            }
            val links = doc.links()
            if (links.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                CardColumn {
                    links.forEach { link ->
                        ArrowPreference(
                            title = link.title,
                            summary = link.summary,
                            onClick = {
                                try {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link.url)))
                                } catch (e: Exception) {
                                    ToastUtil.show(context, "无法打开链接")
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}
