package io.github.daqinshihuang.sesame.ui.theme

import java.time.LocalDate

/**
 * 主题实时预览统一使用的示例数据。
 *
 * 只用于主题列表/设置页的缩略图与放大预览，不读取真实账号或统计文件，
 * 也不写入任何业务偏好；内置主题、声明式主题与六套兼容布局共用同一份数据。
 */
internal fun previewSampleIllustratedPage(today: LocalDate = LocalDate.now()): IllustratedStatPage {
    val history = (0..6).associate { offset ->
        val date = today.minusDays((6 - offset).toLong())
        date to IllustratedDayValue(
            collected = 860 + offset * 95,
            fertilizer = 420 + offset * 40
        )
    }
    val memberEarned = (0..6).associate { offset ->
        today.minusDays((6 - offset).toLong()) to 20 + offset * 4
    }
    return IllustratedStatPage(
        uid = null,
        label = "全部账号合计",
        yearCollected = 12860, yearHelped = 3260, yearWatered = 1800,
        monthCollected = 3860, monthHelped = 1326, monthWatered = 480,
        dayCollected = 1286, dayHelped = 326, dayWatered = 180,
        dayWateredCount = 6, monthWateredCount = 48, yearWateredCount = 180,
        dayWateringCount = 18, monthWateringCount = 140, yearWateringCount = 860,
        history = history,
        memberEarnedByDay = memberEarned,
        memberPointBalance = 1280
    )
}
