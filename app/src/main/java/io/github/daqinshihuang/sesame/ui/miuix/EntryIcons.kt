package io.github.daqinshihuang.sesame.ui.miuix

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * 「打开支付宝」入口图标：圆角方框 + 框内向上的箭头。
 *
 * <p>Material 的 OpenInNew 是斜向出框的箭头，和设计稿不一致；
 * miuix 自带的同名符号图标要额外引入 miuix-icons-symbol 依赖，这里直接画一个，
 * 只用到项目已有的 compose-ui，不新增依赖。
 *
 * <p>边框用「实心大块 + 内部挖空」画出来，不用细描边：
 * 24 视口的 2dp 描边在状态栏这种小尺寸下会因半像素抗锯齿显得发虚、起毛边。
 */
internal val OpenInAppIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "OpenInApp",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        // 方框：实心圆角矩形，用 EvenOdd 挖掉内部，留下一圈厚实的边框
        path(fill = SolidColor(Color.Black), pathFillType = PathFillType.EvenOdd) {
            // 外圈 4..20，圆角 4
            moveTo(8f, 4f)
            lineTo(16f, 4f)
            arcTo(4f, 4f, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 20f, y1 = 8f)
            lineTo(20f, 16f)
            arcTo(4f, 4f, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 16f, y1 = 20f)
            lineTo(8f, 20f)
            arcTo(4f, 4f, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 4f, y1 = 16f)
            lineTo(4f, 8f)
            arcTo(4f, 4f, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 8f, y1 = 4f)
            close()
            // 内圈 6.6..17.4，圆角 2.4
            moveTo(9f, 6.6f)
            lineTo(15f, 6.6f)
            arcTo(2.4f, 2.4f, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 17.4f, y1 = 9f)
            lineTo(17.4f, 15f)
            arcTo(2.4f, 2.4f, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 15f, y1 = 17.4f)
            lineTo(9f, 17.4f)
            arcTo(2.4f, 2.4f, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 6.6f, y1 = 15f)
            lineTo(6.6f, 9f)
            arcTo(2.4f, 2.4f, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 9f, y1 = 6.6f)
            close()
        }
        // 箭头：框内向上，实心箭头 + 竖杆
        path(fill = SolidColor(Color.Black)) {
            moveTo(12f, 7.6f)
            lineTo(15.5f, 11.4f)
            lineTo(13.15f, 11.4f)
            lineTo(13.15f, 16.9f)
            lineTo(10.85f, 16.9f)
            lineTo(10.85f, 11.4f)
            lineTo(8.5f, 11.4f)
            close()
        }
    }.build()
}
