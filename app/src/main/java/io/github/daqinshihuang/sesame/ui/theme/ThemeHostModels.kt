package io.github.daqinshihuang.sesame.ui.theme

import androidx.activity.ComponentActivity
import androidx.compose.runtime.compositionLocalOf
import java.time.LocalDate

/** 模块状态文案（主题 UI 只读取语义值，不依赖业务枚举） */
enum class IllustratedStatus(val label: String) {
    DETECTING("检测中"),
    LOADED("已加载"),
    DISCONNECTED("未连接")
}

/** 三个日志入口语义 */
enum class IllustratedLogCategory(val tileTitle: String) {
    FOREST("森林记录"),
    FARM("庄园记录"),
    RUNTIME("运行记录"),
    OTHER("其他记录")
}

/** 某一天的历史值；null 表示当天没有该口径记录（区别于真实值 0） */
data class IllustratedDayValue(
    val collected: Int?,
    val fertilizer: Int?
)

/** 单个统计页（全部账号合计或某个账号）的展示快照，与业务层 Statistics 解耦 */
data class IllustratedStatPage(
    val uid: String?,
    val label: String,
    val yearCollected: Int,
    val yearHelped: Int,
    val yearWatered: Int,
    val monthCollected: Int,
    val monthHelped: Int,
    val monthWatered: Int,
    val dayCollected: Int,
    val dayHelped: Int,
    val dayWatered: Int,
    val dayWateredCount: Int,
    val monthWateredCount: Int,
    val yearWateredCount: Int,
    val dayWateringCount: Int,
    val monthWateringCount: Int,
    val yearWateringCount: Int,
    val history: Map<LocalDate, IllustratedDayValue> = emptyMap(),
    /** 按日获得的会员积分（仅新模块同步到积分流水后有值） */
    val memberEarnedByDay: Map<LocalDate, Int> = emptyMap(),
    /** 当前会员积分余额；未同步时为 null */
    val memberPointBalance: Int? = null
)

/** 主题主页/界面需要的宿主状态快照 */
data class IllustratedHomeState(
    val appTitle: String,
    val versionName: String,
    val status: IllustratedStatus,
    val hasPermission: Boolean,
    val statsLoaded: Boolean,
    val pages: List<IllustratedStatPage>,
    val darkTheme: Boolean,
    val fontScale: Float = 1f,
    val environmentRows: List<Pair<String, String>>,
    val memberPointsGained: Int? = null,
    val totalMemberPoints: Int? = null
)

/** 主题页面可用的宿主动作（与 UI 解耦，由桥接层实现） */
interface IllustratedHomeActions {
    fun refreshStatus()
    fun requestPermission()
    fun openLog(category: IllustratedLogCategory)
    fun openUpdates()
    fun openConfig()
    fun openSettings()
    /** 打开主题管理页，避免自定义了设置页的主题把用户困在主题内 */
    fun openTheme() {}
    fun openTab(index: Int) {
        when (index) {
            2 -> openConfig()
            3 -> openSettings()
        }
    }
}

/** 统计页在无数据时的占位快照，保证界面始终有可渲染的一页 */
fun emptyIllustratedPage(label: String = "全部账号合计"): IllustratedStatPage = IllustratedStatPage(
    uid = null,
    label = label,
    yearCollected = 0, yearHelped = 0, yearWatered = 0,
    monthCollected = 0, monthHelped = 0, monthWatered = 0,
    dayCollected = 0, dayHelped = 0, dayWatered = 0,
    dayWateredCount = 0, monthWateredCount = 0, yearWateredCount = 0,
    dayWateringCount = 0, monthWateringCount = 0, yearWateringCount = 0,
    history = emptyMap()
)

/** 当前宿主 Activity（由桥接层在声明式主题页面上方提供） */
val LocalThemeHostActivity = compositionLocalOf<ComponentActivity?> { null }
