package io.github.daqinshihuang.sesame.ui.miuix

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 只输入一段口令的弹窗：与 ConfirmDialog 同一套玻璃弹窗外观（圆角、描边、胶囊按钮）。
 */
@Composable
fun InputCodeDialog(
    title: String,
    hint: String,
    confirmText: String = "解除",
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember { mutableStateOf("") }
    Dialog(onDismissRequest = onDismiss) {
        GlassDialogCard(contentPadding = PaddingValues(18.dp)) {
            Text(title, color = MiuixTheme.colorScheme.onBackground, style = MiuixTheme.textStyles.headline1)
            Spacer(Modifier.height(10.dp))
            TextField(
                value = text,
                onValueChange = { text = it },
                label = hint,
                colors = liquidTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(16.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlassPillButton(text = "取消", onClick = onDismiss)
                GlassPillButton(text = confirmText, onClick = { onConfirm(text) }, emphasized = true)
            }
        }
    }
}
