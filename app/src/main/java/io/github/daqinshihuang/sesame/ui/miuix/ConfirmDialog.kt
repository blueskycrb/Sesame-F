package io.github.daqinshihuang.sesame.ui.miuix

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    // 需要「三选一」时用：例如导出配置可以选择含/不含任务黑名单，取消仍然是不导出
    confirmText: String = "确定",
    secondaryText: String? = null,
    onSecondary: (() -> Unit)? = null
) {
    Dialog(onDismissRequest = onDismiss) {
        GlassDialogCard(contentPadding = PaddingValues(18.dp)) {
            Text(title, color = MiuixTheme.colorScheme.onBackground, style = MiuixTheme.textStyles.headline1)
            Spacer(Modifier.height(8.dp))
            Text(text, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
            Spacer(Modifier.height(16.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlassPillButton(text = "取消", onClick = onDismiss)
                if (secondaryText != null && onSecondary != null) {
                    GlassPillButton(text = secondaryText, onClick = onSecondary)
                }
                GlassPillButton(text = confirmText, onClick = onConfirm, emphasized = true)
            }
        }
    }
}
