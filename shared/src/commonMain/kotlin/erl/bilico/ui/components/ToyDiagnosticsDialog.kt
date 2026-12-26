package erl.bilico.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import erl.bilico.platform.LocalPlatformContext
import erl.bilico.platform.copyToClipboard
import erl.bilico.platform.showToast
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.basic.TextButton
import io.github.suqi8.coui.kmp.layout.DialogButtonBar
import io.github.suqi8.coui.kmp.layout.DialogButtonBarAction
import io.github.suqi8.coui.kmp.overlay.OverlayDialog
import io.github.suqi8.coui.kmp.theme.COUITheme

@Composable
internal fun ToyDiagnosticsDialog(
    logs: List<String>,
    onDismiss: () -> Unit,
    onClear: () -> Unit,
) {
    val context = LocalPlatformContext.current
    val scheme = COUITheme.colorScheme
    var show by remember { mutableStateOf(false) }
    var settled by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { show = true }

    OverlayDialog(
        show = show,
        title = "Toy 诊断日志",
        summary = "复现超时后复制日志发回。日志只保存在当前页面，不会自动上传；不会记录 Cookie、请求参数或页面内容。",
        outsideMargin = DpSize(16.dp, 8.dp),
        onDismissRequest = { show = false },
        onDismissFinished = {
            if (!settled) {
                settled = true
                onDismiss()
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(text = "清空", onClick = onClear)
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 150.dp, max = 360.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(scheme.surfaceContainerHigh)
                    .verticalScroll(rememberScrollState())
                    .padding(10.dp),
            ) {
                Text(
                    text = logs.takeLast(200).joinToString("\n").ifBlank { "尚无日志。保持此页面，重新打开 Toy 并复现一次后再查看。" },
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    fontFamily = FontFamily.Monospace,
                    color = scheme.onSurfaceSecondary,
                )
            }
            DialogButtonBar(
                negative = DialogButtonBarAction(text = "关闭", onClick = { show = false }),
                positive = DialogButtonBarAction(
                    text = "复制日志",
                    onClick = {
                        val text = logs.joinToString("\n").ifBlank { "尚无 Toy 诊断日志。" }
                        copyToClipboard(context, text, "BiliCO Toy 诊断日志")
                        showToast(context, "已复制 Toy 诊断日志")
                        show = false
                    },
                ),
            )
        }
    }
}
