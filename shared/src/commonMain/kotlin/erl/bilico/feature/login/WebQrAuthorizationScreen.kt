package erl.bilico.feature.login

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import erl.bilico.di.AppContainer
import erl.bilico.ui.NavState
import erl.bilico.ui.Route
import erl.bilico.ui.components.SecondaryPage
import io.github.suqi8.coui.kmp.basic.Button
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.theme.COUITheme

@Composable
fun WebQrAuthorizationScreen(
    container: AppContainer,
    nav: NavState,
    launchWebQrScanner: (() -> Unit)?,
    pendingWebQrScan: String?,
    pendingWebQrScanId: Long,
    onPendingWebQrScanHandled: () -> Unit,
) {
    val account by container.session.account.collectAsStateWithLifecycle()
    val appCredentialSupported = container.appCredentials.supportsAppCredentialLogin()
    val hasAppCredential = rememberSaveable { mutableStateOf(false) }
    val checkingAppCredential = remember { mutableStateOf(true) }
    val autoScanStarted = rememberSaveable { mutableStateOf(false) }
    val viewModel: WebQrAuthorizationViewModel = viewModel {
        WebQrAuthorizationViewModel(
            container.session,
            container.client.webQrAuthApi,
            container.appCredentials,
        )
    }
    val state by viewModel.state.collectAsStateWithLifecycle()

    DisposableEffect(viewModel) {
        onDispose { viewModel.stop() }
    }
    LaunchedEffect(account?.mid, nav.stack.size) {
        checkingAppCredential.value = true
        hasAppCredential.value = appCredentialSupported && container.appCredentials.hasCredentialForAuthorization()
        checkingAppCredential.value = false
    }
    LaunchedEffect(account?.mid, hasAppCredential.value, launchWebQrScanner) {
        if (
            !autoScanStarted.value &&
            hasAppCredential.value &&
            launchWebQrScanner != null
        ) {
            autoScanStarted.value = true
            launchWebQrScanner()
        }
    }
    LaunchedEffect(pendingWebQrScanId, pendingWebQrScan) {
        val scannedValue = pendingWebQrScan ?: return@LaunchedEffect
        viewModel.acceptScannedValue(scannedValue)
        onPendingWebQrScanHandled()
    }

    WebQrAuthorizationDialog(state = state, viewModel = viewModel)

    SecondaryPage(title = "扫一扫", onBack = nav::pop) {
        item(key = "web-qr-authorization-instructions") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 18.dp,
                insideMargin = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "用 App 授权账号登录其他网页",
                        style = COUITheme.textStyles.title3,
                    )
                    Text(
                        text = "进入后会打开相机；也可以在扫码界面选择相册中的二维码图片。仅支持 B 站网页登录二维码。",
                        style = COUITheme.textStyles.body1,
                        color = COUITheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "先在普通登录页使用 App 账号登录，凭证会按 UID 自动保存；也可绑定当前 BiliCO 账号的 App 凭证。扫描后会展示目标网页、应用和授权 UID，只有你确认后才会授权。此操作不会替换 BiliCO 的 Cookie 登录态。",
                        style = COUITheme.textStyles.footnote2,
                        color = COUITheme.colorScheme.onSurfaceSecondary,
                    )
                    if (checkingAppCredential.value) {
                        Text(
                            text = "正在检查已保存的 App 授权凭证…",
                            style = COUITheme.textStyles.footnote2,
                            color = COUITheme.colorScheme.onSurfaceSecondary,
                        )
                    } else if (!appCredentialSupported) {
                        Text(
                            text = "App 授权登录仅支持 Android。",
                            style = COUITheme.textStyles.footnote2,
                            color = COUITheme.colorScheme.error,
                        )
                    } else if (!hasAppCredential.value) {
                        Text(
                            text = "尚无可用的 App 授权凭证，请先登录 App 账号或绑定当前账号。",
                            style = COUITheme.textStyles.footnote2,
                            color = COUITheme.colorScheme.error,
                        )
                    }
                    if (appCredentialSupported) {
                        Button(onClick = { nav.push(Route.AppCredentialAccountLogin) }) {
                            Text(if (hasAppCredential.value) "切换 App 授权账号" else "登录 App 账号")
                        }
                        if (account != null && container.session.isLoggedIn()) {
                            Button(onClick = { nav.push(Route.AppCredentialLogin) }) {
                                Text("绑定当前 BiliCO 账号 App 凭证")
                            }
                        }
                    }
                    Button(
                        onClick = {
                            if (hasAppCredential.value) {
                                launchWebQrScanner?.invoke()
                            }
                        },
                        enabled = !checkingAppCredential.value && hasAppCredential.value,
                    ) {
                        Text(if (autoScanStarted.value) "重新扫描" else "开始扫描")
                    }
                }
            }
        }
    }
}
