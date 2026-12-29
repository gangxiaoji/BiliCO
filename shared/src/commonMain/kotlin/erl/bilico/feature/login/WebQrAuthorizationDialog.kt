package erl.bilico.feature.login

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import io.github.suqi8.coui.kmp.basic.CircularProgressIndicator
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.basic.TextButton
import io.github.suqi8.coui.kmp.layout.DialogButtonBar
import io.github.suqi8.coui.kmp.layout.DialogButtonBarAction
import io.github.suqi8.coui.kmp.overlay.OverlayDialog
import io.github.suqi8.coui.kmp.theme.COUITheme

@Composable
fun WebQrAuthorizationDialog(
    state: WebQrAuthUiState,
    viewModel: WebQrAuthorizationViewModel,
) {
    if (state.stage == WebQrAuthStage.IDLE) return

    val colors = COUITheme.colorScheme
    val textStyles = COUITheme.textStyles
    val dimens = COUITheme.dimens
    val title = when {
        state.locationConfirmationRequired -> "再次确认异地授权"
        state.stage == WebQrAuthStage.SUCCESS -> "授权完成"
        state.stage == WebQrAuthStage.ERROR -> "网页登录授权"
        else -> "网页登录授权预览"
    }
    val summary = when (state.stage) {
        WebQrAuthStage.LOADING -> state.statusMessage.orEmpty()
        WebQrAuthStage.CONFIRMING -> state.statusMessage.orEmpty()
        WebQrAuthStage.SUCCESS -> state.statusMessage.orEmpty()
        else -> "确认前请核对目标网页和当前账号。"
    }
    val canConfirm = state.stage == WebQrAuthStage.READY &&
        state.scene?.requiresPhoneVerification != true &&
        (!state.scene?.requiresEnvironment.orFalse() || state.selectedEnvironmentKey != null)

    OverlayDialog(
        show = true,
        title = title,
        summary = summary,
        outsideMargin = DpSize(16.dp, 8.dp),
        onDismissRequest = viewModel::dismiss,
    ) {
        COUITheme(colors = colors, textStyles = textStyles, dimens = dimens) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val scene = state.scene
                if (scene != null && state.stage != WebQrAuthStage.ERROR) {
                    Text(text = "网页登录目标：B 站网页端（account.bilibili.com）", style = textStyles.body1)
                    Text(text = "授权应用：${scene.targetTitle}", style = textStyles.body2)
                    scene.targetDescription?.let { description ->
                        Text(
                            text = description,
                            style = textStyles.footnote2,
                            color = colors.onSurfaceSecondary,
                        )
                    }
                    Text(text = "授权账号：${state.accountName}（UID ${state.accountMid}）", style = textStyles.body2)
                    if (!scene.location.isNullOrBlank()) {
                        Text(
                            text = "网页显示的位置：${scene.location}",
                            style = textStyles.footnote2,
                            color = colors.onSurfaceSecondary,
                        )
                    }
                    if (scene.requiresEnvironment) {
                        Text(text = "选择登录环境", style = textStyles.body2)
                        scene.environments.forEach { environment ->
                            TextButton(
                                text = if (state.selectedEnvironmentKey == environment.key) {
                                    "已选择 · ${environment.description}"
                                } else {
                                    environment.description
                                },
                                onClick = { viewModel.selectEnvironment(environment) },
                            )
                        }
                    }
                    if (scene.allowTransient) {
                        TextButton(
                            text = if (state.transient) "临时授权：已开启（点击切换）" else "临时授权：关闭（点击切换）",
                            onClick = viewModel::toggleTransient,
                        )
                    }
                    if (scene.requiresPhoneVerification) {
                        Text(
                            text = "此请求还需要额外手机号验证；此入口不会跳过验证或提交授权。请用 B 站官方客户端或网页完成此次授权。",
                            style = textStyles.footnote2,
                            color = colors.error,
                        )
                    }
                    if (state.locationConfirmationRequired) {
                        Text(
                            text = if (scene.location.isNullOrBlank()) {
                                "网页显示的登录地点与当前环境不同。请确认二维码来自你正在使用的 B 站网页登录页面，再继续。"
                            } else {
                                "检测到登录地点不同（${scene.location}）。请确认二维码来自你正在使用的 B 站网页登录页面；继续将允许该网页登录。"
                            },
                            style = textStyles.body2,
                            color = colors.error,
                        )
                    } else {
                        Text(
                            text = "确认后只授权该 B 站网页端；不会更改 BiliCO Cookie 登录状态。",
                            style = textStyles.footnote2,
                            color = colors.onSurfaceSecondary,
                        )
                    }
                }

                state.statusMessage?.takeIf {
                    state.stage == WebQrAuthStage.LOADING || state.stage == WebQrAuthStage.CONFIRMING
                }?.let { message ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(size = 20.dp)
                        Text(text = message, style = textStyles.body2)
                    }
                }
                state.errorMessage?.let { message ->
                    Text(text = message, style = textStyles.footnote2, color = colors.error)
                }
                if (state.stage == WebQrAuthStage.SUCCESS) {
                    Spacer(Modifier.height(2.dp))
                }

                DialogButtonBar(
                    negative = DialogButtonBarAction(
                        text = if (state.locationConfirmationRequired) "返回核对" else "取消",
                        enabled = state.stage != WebQrAuthStage.CONFIRMING,
                        onClick = {
                            if (state.locationConfirmationRequired) {
                                viewModel.backFromLocationConfirmation()
                            } else {
                                viewModel.dismiss()
                            }
                        },
                    ),
                    positive = DialogButtonBarAction(
                        text = when (state.stage) {
                            WebQrAuthStage.READY -> if (state.locationConfirmationRequired) "确认继续" else "确认授权"
                            WebQrAuthStage.SUCCESS -> "完成"
                            WebQrAuthStage.ERROR -> "关闭"
                            WebQrAuthStage.LOADING, WebQrAuthStage.CONFIRMING -> "处理中…"
                            WebQrAuthStage.IDLE -> "关闭"
                        },
                        enabled = when (state.stage) {
                            WebQrAuthStage.READY -> canConfirm
                            WebQrAuthStage.SUCCESS, WebQrAuthStage.ERROR -> true
                            else -> false
                        },
                        onClick = {
                            when (state.stage) {
                                WebQrAuthStage.READY -> viewModel.requestConfirmation()
                                WebQrAuthStage.SUCCESS, WebQrAuthStage.ERROR -> viewModel.dismiss()
                                else -> Unit
                            }
                        },
                    ),
                )
            }
        }
    }
}

private fun Boolean?.orFalse(): Boolean = this == true
