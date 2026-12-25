package io.github.daqinshihuang.sesame.ui.theme

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as JavaTextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** 图表桶：单日或长区间合并后的一个数据点；null 表示该口径当天没有记录 */
data class IllustratedChartBucket(
    val date: LocalDate,
    val collected: Int?,
    val fertilizer: Int?
)

data class IllustratedChartSeries(
    val buckets: List<IllustratedChartBucket>,
    val totalCollected: Int,
    val totalFertilizer: Int,
    /** 是否存在非零的收取能量 / 肥料数据 */
    val hasCollected: Boolean,
    val hasFertilizer: Boolean
) {
    val hasData: Boolean get() = hasCollected || hasFertilizer
}

/**
 * 按日期范围把按日历史切成图表桶：区间超过 31 天时合并成约 30 桶（与 APK 原设计一致），
 * 避免 90/120 天自定义区间柱状图挤成一团。
 */
fun buildIllustratedChartSeries(
    history: Map<LocalDate, IllustratedDayValue>,
    start: LocalDate,
    end: LocalDate
): IllustratedChartSeries {
    val s = if (end.isBefore(start)) end else start
    val e = if (end.isBefore(start)) start else end
    val days = ChronoUnit.DAYS.between(s, e).toInt() + 1
    val bucketSize = if (days > 31) ceil(days / 30.0).toInt().coerceAtLeast(1) else 1
    val buckets = ArrayList<IllustratedChartBucket>()
    var totalCollected = 0
    var totalFertilizer = 0
    var anyCollected = false
    var anyFertilizer = false
    var i = 0
    while (i < days) {
        var cSum = 0
        var cAny = false
        var fSum = 0
        var fAny = false
        for (j in 0 until bucketSize) {
            val idx = i + j
            if (idx >= days) break
            val day = s.plusDays(idx.toLong())
            val value = history[day] ?: continue
            value.collected?.let {
                cSum += it
                cAny = true
                totalCollected += it
                if (it > 0) anyCollected = true
            }
            value.fertilizer?.let {
                fSum += it
                fAny = true
                totalFertilizer += it
                if (it > 0) anyFertilizer = true
            }
        }
        buckets.add(
            IllustratedChartBucket(
                date = s.plusDays(i.toLong()),
                collected = if (cAny) cSum else null,
                fertilizer = if (fAny) fSum else null
            )
        )
        i += bucketSize
    }
    return IllustratedChartSeries(
        buckets = buckets,
        totalCollected = totalCollected,
        totalFertilizer = totalFertilizer,
        hasCollected = anyCollected,
        hasFertilizer = anyFertilizer
    )
}

@Composable
fun IllustratedChartPanel(
    palette: ThemePalette,
    series: IllustratedChartSeries,
    modifier: Modifier = Modifier
) {
    val labelTypeface = remember { Typeface.create("sans-serif", Typeface.NORMAL) }
    val boldTypeface = remember { Typeface.create("sans-serif", Typeface.BOLD) }
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
    val typography = LocalThemeTypography.current

    Column(modifier.fillMaxWidth()) {
        // 图例放在画布右上方，避免和 y 轴标签抢空间
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(10.dp).clip(RoundedCornerShape(2.dp)).background(palette.green)
            )
            Spacer(Modifier.width(5.dp))
            BasicText(
                text = "获得",
                style = TextStyle(fontSize = typography.chartLegend, color = palette.textMuted)
            )
            Spacer(Modifier.width(14.dp))
            Canvas(Modifier.size(width = 26.dp, height = 10.dp)) {
                val cy = size.height / 2f
                drawLine(
                    color = palette.orange,
                    start = Offset(0f, cy),
                    end = Offset(size.width, cy),
                    strokeWidth = 1.6.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawCircle(Color.White, radius = 3.dp.toPx(), center = Offset(size.width / 2f, cy))
                drawCircle(
                    palette.orange,
                    radius = 3.dp.toPx(),
                    center = Offset(size.width / 2f, cy),
                    style = Stroke(width = 1.5.dp.toPx())
                )
            }
            Spacer(Modifier.width(5.dp))
            BasicText(
                text = "获取肥料",
                style = TextStyle(fontSize = typography.chartLegend, color = palette.textMuted)
            )
        }
        Spacer(Modifier.height(4.dp))
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(132.dp)
        ) {
            val labelSize = typography.chartAxis.toPx()
            val emptySize = typography.chartEmpty.toPx()
            val dateFormat = DateTimeFormatter.ofPattern("MM-dd", Locale.US)
            val chineseLocale = Locale.SIMPLIFIED_CHINESE

            paint.typeface = labelTypeface
            paint.textSize = labelSize
            val dateWidth = paint.measureText("12-31")
            val weekdayWidth = paint.measureText("（周五）")

            val count = series.buckets.size
            val collectedMax = series.buckets.maxOfOrNull { it.collected ?: 0 } ?: 0
            val fertilizerMax = series.buckets.maxOfOrNull { it.fertilizer ?: 0 } ?: 0
            // 双轴：两种口径量级差异很大（如 20g 能量 vs 31470g 肥料）时各用独立 Y 轴，避免小柱被压成 0 像素
            val dualAxis = series.hasCollected && series.hasFertilizer
            val onlyFertilizer = !series.hasCollected && series.hasFertilizer
            val leftAxisMax = when {
                !series.hasData -> 25000.0
                dualAxis || series.hasCollected -> niceAxisMax(collectedMax)
                else -> niceAxisMax(fertilizerMax)
            }
            val rightAxisMax = if (dualAxis) niceAxisMax(fertilizerMax) else leftAxisMax
            val leftMaxText = formatGramAxis(leftAxisMax.toLong())
            val rightMaxText = formatGramAxis(rightAxisMax.toLong())
            val yLabelWidth = paint.measureText(leftMaxText)
            val leftPad = max(40.dp.toPx(), yLabelWidth + 12.dp.toPx())
            val rightLabelWidth = if (dualAxis) paint.measureText(rightMaxText) + 12.dp.toPx() else 0f
            val rightPad = max(max(dateWidth, weekdayWidth) * 0.5f + 6.dp.toPx(), rightLabelWidth)
            val topPad = 15.dp.toPx()

            val plotLeft = leftPad
            val plotRight = size.width - rightPad
            val plotWidth = (plotRight - plotLeft).coerceAtLeast(1f)

            // x 轴是否放得下两行（日期 + 星期），放不下就只画单行日期
            paint.textSize = labelSize
            val stepForPair = if (count > 1) plotWidth / (count - 1) else plotWidth
            val showWeekday = count <= 10 && stepForPair >= max(dateWidth, weekdayWidth) + 6.dp.toPx()
            val bottomPad = if (showWeekday) labelSize * 2.75f + 8.dp.toPx() else labelSize * 1.8f + 8.dp.toPx()
            val plotBottom = (size.height - bottomPad).coerceAtLeast(topPad + 8.dp.toPx())
            val plotHeight = (plotBottom - topPad).coerceAtLeast(1f)

            paint.typeface = labelTypeface
            paint.textSize = labelSize
            paint.color = when {
                !series.hasData -> palette.textMuted.toArgb()
                onlyFertilizer -> palette.orange.toArgb()
                else -> palette.green.toArgb()
            }
            paint.textAlign = Paint.Align.LEFT
            drawContext.canvas.nativeCanvas.drawText(
                when {
                    !series.hasData -> "数量"
                    onlyFertilizer -> "肥料"
                    else -> "获得"
                },
                4.dp.toPx(), topPad - 6.dp.toPx(), paint
            )
            if (dualAxis) {
                paint.color = palette.orange.toArgb()
                paint.textAlign = Paint.Align.LEFT
                drawContext.canvas.nativeCanvas.drawText(
                    "肥料",
                    plotRight + 6.dp.toPx(), topPad - 6.dp.toPx(), paint
                )
            }

            for (k in 0..5) {
                val ratio = k / 5f
                val y = plotBottom - plotHeight * ratio
                drawLine(
                    color = palette.chartGrid,
                    start = Offset(plotLeft, y),
                    end = Offset(plotRight, y),
                    strokeWidth = 0.8.dp.toPx()
                )
                paint.typeface = labelTypeface
                paint.textSize = labelSize
                paint.textAlign = Paint.Align.RIGHT
                paint.color = if (onlyFertilizer) palette.orange.toArgb() else palette.textMuted.toArgb()
                drawContext.canvas.nativeCanvas.drawText(
                    formatGramAxis((leftAxisMax * ratio).toLong()),
                    plotLeft - 6.dp.toPx(),
                    y + labelSize * 0.34f,
                    paint
                )
                if (dualAxis) {
                    paint.textAlign = Paint.Align.LEFT
                    paint.color = palette.orange.toArgb()
                    drawContext.canvas.nativeCanvas.drawText(
                        formatGramAxis((rightAxisMax * ratio).toLong()),
                        plotRight + 6.dp.toPx(),
                        y + labelSize * 0.34f,
                        paint
                    )
                }
            }
            drawLine(
                color = palette.chartAxis,
                start = Offset(plotLeft, topPad),
                end = Offset(plotLeft, plotBottom),
                strokeWidth = 1.dp.toPx()
            )
            if (dualAxis) {
                drawLine(
                    color = palette.chartAxis,
                    start = Offset(plotRight, topPad),
                    end = Offset(plotRight, plotBottom),
                    strokeWidth = 1.dp.toPx()
                )
            }

            if (!series.hasData) {
                paint.textAlign = Paint.Align.CENTER
                paint.typeface = labelTypeface
                paint.textSize = emptySize
                paint.color = palette.textMuted.toArgb()
                drawContext.canvas.nativeCanvas.drawText(
                    "该时段暂无能量统计",
                    (plotLeft + plotRight) / 2f,
                    (topPad + plotBottom) / 2f + emptySize * 0.35f,
                    paint
                )
            } else {
                val xAt: (Int) -> Float = { index ->
                    if (count <= 1) {
                        (plotLeft + plotRight) / 2f
                    } else {
                        plotLeft + plotWidth * index / (count - 1)
                    }
                }
                val stepPx = if (count > 1) plotWidth / (count - 1) else plotWidth
                val barHalf = min(12.dp.toPx(), max(2.5.dp.toPx(), stepPx * 0.18f))

                // 收取能量柱状图
                for (index in series.buckets.indices) {
                    val value = series.buckets[index].collected ?: continue
                    if (value <= 0) continue
                    val cx = xAt(index)
                    val top = plotBottom - (value / leftAxisMax).toFloat() * plotHeight
                    val barHeight = (plotBottom - top).coerceAtLeast(1f)
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            listOf(palette.green.copy(alpha = 0.92f), palette.green.copy(alpha = 0.50f)),
                            startY = top,
                            endY = plotBottom
                        ),
                        topLeft = Offset(cx - barHalf, top),
                        size = Size(barHalf * 2f, barHeight),
                        cornerRadius = CornerRadius(min(barHalf, 5.dp.toPx()), min(barHalf, 5.dp.toPx()))
                    )
                }

                // 获取肥料折线
                if (series.hasFertilizer) {
                    val points = ArrayList<Offset>()
                    for (index in series.buckets.indices) {
                        val value = series.buckets[index].fertilizer ?: continue
                        val cx = xAt(index)
                        val y = plotBottom - (value / rightAxisMax).toFloat() * plotHeight
                        points.add(Offset(cx, y))
                    }
                    if (points.size > 1) {
                        val path = Path()
                        path.moveTo(points[0].x, points[0].y)
                        for (i in 1 until points.size) {
                            path.lineTo(points[i].x, points[i].y)
                        }
                        drawPath(
                            path = path,
                            color = palette.orange,
                            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                    for (p in points) {
                        drawCircle(Color.White, radius = 3.4.dp.toPx(), center = p)
                        drawCircle(
                            palette.orange,
                            radius = 3.4.dp.toPx(),
                            center = p,
                            style = Stroke(width = 1.6.dp.toPx())
                        )
                    }
                }
            }

            // x 轴日期标签：按可用宽度抽样，避免窄屏/大字号时重叠
            if (count > 0) {
                paint.textAlign = Paint.Align.CENTER
                paint.typeface = labelTypeface
                paint.textSize = labelSize
                paint.color = palette.textMuted.toArgb()
                val minGap = dateWidth + 10.dp.toPx()
                val maxLabels = max(2, floor(plotWidth / minGap).toInt())
                val indices = ArrayList<Int>()
                if (count <= maxLabels) {
                    for (i in 0 until count) indices.add(i)
                } else {
                    val step = ceil(count / maxLabels.toDouble()).toInt().coerceAtLeast(1)
                    var i = 0
                    while (i < count) {
                        indices.add(i)
                        i += step
                    }
                    if (indices.last() != count - 1) {
                        if (count - 1 - indices.last() < max(1, step / 2)) {
                            indices[indices.size - 1] = count - 1
                        } else {
                            indices.add(count - 1)
                        }
                    }
                }
                for (index in indices) {
                    val cx = if (count <= 1) {
                        (plotLeft + plotRight) / 2f
                    } else {
                        plotLeft + plotWidth * index / (count - 1)
                    }
                    val date = series.buckets[index].date
                    paint.color = palette.textSecondary.toArgb()
                    paint.typeface = boldTypeface
                    paint.textSize = labelSize
                    val dateText = dateFormat.format(date)
                    var baseline = plotBottom + labelSize * 1.35f + 2.dp.toPx()
                    drawContext.canvas.nativeCanvas.drawText(dateText, cx, baseline, paint)
                    if (showWeekday) {
                        paint.color = palette.textMuted.toArgb()
                        paint.typeface = labelTypeface
                        paint.textSize = labelSize * 0.92f
                        baseline += labelSize * 1.28f
                        val weekday = date.dayOfWeek.getDisplayName(JavaTextStyle.SHORT, chineseLocale)
                        drawContext.canvas.nativeCanvas.drawText("（$weekday）", cx, baseline, paint)
                    }
                }
            }
        }
    }
}

private fun niceAxisMax(maxValue: Int): Double {
    // 不再强制 5,000 起步：真实数据只有几十克时，旧算法会得到 25,000g 的坐标轴，
    // 柱子高度不足 1px，看起来像「图表空白」；这里按实际最大值向上取整到 1/2/5 档。
    val value = max(10, maxValue).toDouble()
    val base = value / 5.0
    val power = 10.0.pow(floor(log10(base)))
    val digit = base / power
    val nice = when {
        digit <= 1.0 -> 1.0
        digit <= 2.0 -> 2.0
        digit <= 5.0 -> 5.0
        else -> 10.0
    }
    return nice * power * 5.0
}

private fun formatGramAxis(value: Long): String =
    String.format(Locale.US, "%,dg", value)
