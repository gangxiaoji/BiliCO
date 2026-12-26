package erl.bilico.feature.toy

import androidx.compose.runtime.Composable
import erl.bilico.di.AppContainer
import erl.bilico.ui.NavState
import erl.bilico.ui.components.InAppWebScreen

/**
 * Toy 收藏和近期游玩由 Bilibili 官方账号页统一管理，直接复用应用内 WebView 的登录 Cookie。
 * 不读取或清除此前存下来的本地 Toy 列表。
 */
@Composable
fun ToyLibraryScreen(
    container: AppContainer,
    nav: NavState,
) {
    InAppWebScreen(
        container = container,
        nav = nav,
        url = TOY_OFFICIAL_MY_URL,
        defaultTitle = "Toy 官方收藏与历史",
        // Keep the official H5 page in its ordinary mobile-WebView mode, not BiliApp UA mode.
        impersonateBiliApp = false,
    )
}

private const val TOY_OFFICIAL_MY_URL = "https://www.bilibili.com/h5/btoy/square/mine"
