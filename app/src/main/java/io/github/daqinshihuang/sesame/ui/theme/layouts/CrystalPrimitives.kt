package io.github.daqinshihuang.sesame.ui.theme.layouts

import io.github.daqinshihuang.sesame.ui.miuix.*

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import kotlin.math.roundToInt

@Composable
internal fun CrystalScreen(
    topBar: @Composable () -> Unit = {},
    containerColor: Color = Color.Transparent,
    contentWindowInsets: WindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
    content: @Composable (PaddingValues) -> Unit
) {
    Column(Modifier.fillMaxSize().background(containerColor).windowInsetsPadding(contentWindowInsets)) {
        topBar()
        Box(Modifier.fillMaxWidth().weight(1f)) { content(PaddingValues(0.dp)) }
    }
}

@Composable
internal fun Text(
    text: String, modifier: Modifier = Modifier, color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified, fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null, lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Clip, softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE, style: TextStyle = TextStyle.Default
) {
    val size = fontSize.takeOrElse { style.fontSize.takeOrElse { 14.sp } }
    val line = lineHeight.takeOrElse {
        if (style.lineHeight.isSpecified && !fontSize.isSpecified) style.lineHeight else size * 1.4f
    }
    val ink = if (color.isSpecified) color else if (style.color.isSpecified) style.color else CrystalTheme.colorScheme.onBackground
    BasicText(text, modifier, style = style.copy(color = ink, fontSize = size, lineHeight = line,
        fontWeight = fontWeight ?: style.fontWeight, textAlign = textAlign ?: style.textAlign),
        overflow = overflow, softWrap = softWrap, maxLines = maxLines)
}

@Composable
internal fun Text(text: AnnotatedString, fontSize: TextUnit, lineHeight: TextUnit, color: Color) {
    BasicText(text, style = TextStyle(color = color, fontSize = fontSize, lineHeight = lineHeight))
}

@Composable
internal fun Icon(imageVector: ImageVector, contentDescription: String?, modifier: Modifier = Modifier,
                  tint: Color = CrystalTheme.colorScheme.primary) {
    Image(imageVector, contentDescription, modifier, colorFilter = if (tint.isSpecified) ColorFilter.tint(tint) else null)
}

@Composable
internal fun IconButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
                        content: @Composable () -> Unit) {
    val colors = CrystalTheme.colorScheme
    Box(modifier.size(44.dp).clip(CircleShape).background(colors.surfaceContainer.copy(alpha = .76f))
        .border(1.dp, Color.White.copy(alpha = if (colors.dark) .12f else .72f), CircleShape)
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        Box(Modifier.size(21.dp), contentAlignment = Alignment.Center) { content() }
    }
}

@Composable
internal fun CrystalInput(
    value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier,
    label: String = "", singleLine: Boolean = true, maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE, password: Boolean = false
) {
    val colors = CrystalTheme.colorScheme
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(CrystalPalette.input)
    val fill = if (colors.dark) colors.surface else if (focused) Color.White else CrystalPalette.haze
    BasicTextField(value, onValueChange,
        visualTransformation = if (password) androidx.compose.ui.text.input.PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        keyboardOptions = if (password) androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Password) else androidx.compose.foundation.text.KeyboardOptions.Default,
        modifier = modifier.onFocusChanged { focused = it.isFocused }.fillMaxWidth().heightIn(min = 46.dp)
            .clip(shape).background(fill).border(if (focused) 1.5.dp else 1.dp,
                colors.primary.copy(alpha = if (focused) .75f else .14f), shape)
            .padding(horizontal = 13.dp, vertical = 11.dp),
        singleLine = singleLine, maxLines = maxLines, cursorBrush = SolidColor(colors.primary),
        textStyle = TextStyle(color = colors.onBackground, fontSize = 14.sp, lineHeight = 21.sp),
        decorationBox = { inner ->
            Box(contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty() && label.isNotEmpty()) Text(label, color = colors.onSurfaceVariantSummary, fontSize = 13.sp)
                inner()
            }
        })
}

@Composable
internal fun CrystalSlider(
    title: String, summary: String?, value: Float, valueRange: ClosedFloatingPointRange<Float>,
    valueText: String?, onClick: () -> Unit, onValueChange: (Float) -> Unit, onValueChangeFinished: () -> Unit
) {
    val colors = CrystalTheme.colorScheme
    val change by rememberUpdatedState(onValueChange)
    val finish by rememberUpdatedState(onValueChangeFinished)
    val span = valueRange.endInclusive - valueRange.start
    val fraction = if (span > 0) ((value - valueRange.start) / span).coerceIn(0f, 1f) else 0f
    Column(Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold)
                if (!summary.isNullOrBlank()) Text(summary, color = colors.onSurfaceVariantSummary, fontSize = 12.sp)
            }
            Text(valueText ?: value.roundToInt().toString(), color = colors.primary, fontWeight = FontWeight.Bold,
                modifier = Modifier.background(colors.primary.copy(alpha = .1f), CircleShape)
                    .padding(horizontal = 11.dp, vertical = 5.dp))
        }
        Canvas(Modifier.fillMaxWidth().height(44.dp).progressSemantics(value.coerceIn(valueRange), valueRange)
            .semantics {
                contentDescription = title
                setProgress { change(it.coerceIn(valueRange)); finish(); true }
            }.pointerInput(valueRange) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val radius = 11.dp.toPx()
                    fun update(x: Float) {
                        val ratio = ((x - radius) / (size.width - radius * 2).coerceAtLeast(1f)).coerceIn(0f, 1f)
                        change(valueRange.start + ratio * span)
                    }
                    val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { event, _ -> event.consume() }
                    if (drag != null) {
                        update(drag.position.x)
                        horizontalDrag(drag.id) { update(it.position.x); it.consume() }
                        finish()
                    } else if (currentEvent.changes.all { !it.pressed && !it.isConsumed }) {
                        update(down.position.x)
                        finish()
                    }
                }
            }) {
            val r = 11.dp.toPx()
            val y = center.y
            val end = size.width - r
            val x = r + (end - r) * fraction
            val start = androidx.compose.ui.geometry.Offset(r, y)
            val knob = androidx.compose.ui.geometry.Offset(x, y)
            drawLine(colors.primary.copy(alpha = .14f), start, androidx.compose.ui.geometry.Offset(end, y), 7.dp.toPx(), StrokeCap.Round)
            drawLine(CrystalPalette.hero, start, knob, 7.dp.toPx(), StrokeCap.Round)
            drawCircle(colors.primary, r, knob)
            drawCircle(Color.White, 7.dp.toPx(), knob)
        }
    }
}
