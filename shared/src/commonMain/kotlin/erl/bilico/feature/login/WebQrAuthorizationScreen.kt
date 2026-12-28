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
    val hasAppCredential = container.appCredentials.hasCredentialForCurrentAccount()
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
    LaunchedEffect(account?.mid, launchWebQrScanner) {
        if (
            !autoScanStarted.value &&
            account != null &&
            container.session.isLoggedIn() &&
            hasAppCredential &&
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
                        text = "用当前账号授权其他网页",
                        style = COUITheme.textStyles.title3,
                    )
                    Text(
                        text = "进入后会打开相机；也可以在扫码界面选择相册中的二维码图片。仅支持 B 站网页登录二维码。",
                        style = COUITheme.textStyles.body1,
                        color = COUITheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "需先绑定与当前账号匹配的独立 App 凭证。扫描后会先展示授权网页、应用和账号信息；只有你确认后才会授权，不会更改 BiliCO 当前登录账号。",
                        style = COUITheme.textStyles.footnote2,
                        color = COUITheme.colorScheme.onSurfaceSecondary,
                    )
                    if (account == null || !container.session.isLoggedIn()) {
                        Text(
                            text = "请先登录 BiliCO，再使用当前账号授权网页。",
                            style = COUITheme.textStyles.footnote2,
                            color = COUITheme.colorScheme.error,
                        )
                    }
                    Button(onClick = { nav.push(Route.AppCredentialLogin) }) {
                        Text(if (hasAppCredential) "重新绑定独立 App 凭证" else "绑定独立 App 凭证")
                    }
                    Button(
                        onClick = {
                            if (account != null && container.session.isLoggedIn() && hasAppCredential) {
                                launchWebQrScanner?.invoke()
                            }
                        },
                        enabled = account != null && container.session.isLoggedIn() && hasAppCredential,
                    ) {
                        Text(if (autoScanStarted.value) "重新扫描" else "开始扫描")
                    }
                }
            }
        }
    }
}
