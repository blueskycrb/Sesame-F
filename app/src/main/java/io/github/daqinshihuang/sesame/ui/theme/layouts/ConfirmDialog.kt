package io.github.daqinshihuang.sesame.ui.theme.layouts

import io.github.daqinshihuang.sesame.ui.miuix.*

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.window.Dialog
import androidx.compose.runtime.Composable

@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    confirmLabel: String = "确定"
) {
    Dialog(onDismissRequest = onDismiss) {

        Box(
            Modifier
                .fillMaxWidth()
                .crystalDialog()
                .padding(16.dp)
        ) {
            Column {
                Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = CrystalTheme.colorScheme.onBackground)
                Spacer(Modifier.height(8.dp))
                Text(text, fontSize = 14.sp, lineHeight = 22.sp, color = CrystalTheme.colorScheme.onSurfaceVariantSummary)
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(text = "取消", onClick = onDismiss)
                    Spacer(Modifier.width(8.dp))
                    TextButton(text = confirmLabel, onClick = onConfirm)
                }
            }
        }
    }
}


@Composable
internal fun CrystalActionMenu(
    title: String,
    items: List<String>,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().crystalDialog().padding(16.dp)) {
            val colors = CrystalTheme.colorScheme
            Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = colors.onBackground)
            Spacer(Modifier.height(10.dp))
            items.forEachIndexed { index, label ->
                Row(Modifier.fillMaxWidth().clickable {
                    onDismiss()
                    onSelect(index)
                }.heightIn(min = 48.dp).padding(horizontal = 4.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text(label, fontSize = 15.sp,
                        color = if (label == "删除好友") colors.error else colors.onBackground)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(text = "取消", onClick = onDismiss)
            }
        }
    }
}
