package erl.bilico.feature.settings

import erl.bilico.platform.PlatformContext
import erl.bilico.platform.copyToClipboard
import erl.bilico.platform.currentAppVersionCode
import erl.bilico.platform.currentAppVersionName
import erl.bilico.platform.openExternalUrl
import erl.bilico.platform.showToast
import bilico.shared.generated.resources.Res
import bilico.shared.generated.resources.app_icon
import org.jetbrains.compose.resources.painterResource
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import erl.bilico.platform.LocalPlatformContext
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import erl.bilico.di.AppContainer
import erl.bilico.ui.NavState
import erl.bilico.ui.Route
import erl.bilico.ui.components.PreferenceDivider
import erl.bilico.ui.components.SecondaryPage
import erl.bilico.ui.components.SectionTitle
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.CardDefaults
import io.github.suqi8.coui.kmp.basic.CardListPosition
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.preference.AppInfoPreference
import io.github.suqi8.coui.kmp.preference.ArrowPreference
import io.github.suqi8.coui.kmp.theme.COUITheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class UpstreamRef(
    val title: String,
    val summary: String,
    val status: String,
    val url: String,
)

private val UI_UPSTREAMS = listOf(
    UpstreamRef(
        title = "COUI 17",
        summary = "自维护 ColorOS 17 Compose 组件库 · Costben/coui17",
        status = "Apache-2.0",
        url = "https://github.com/Costben/coui17",
    ),
    UpstreamRef(
        title = "COUI Kit",
        summary = "io.github.itoseo:coui · Jetpack Compose 组件与视觉效果库",
        status = "MPL-2.0",
        url = "https://github.com/ItosEO/COUI-Kit",
    ),
    UpstreamRef(
        title = "COUI",
        summary = "suqi8/coui · ColorOS 16 跨平台 Compose UI 组件库上游",
        status = "Apache-2.0",
        url = "https://github.com/suqi8/coui",
    ),
    UpstreamRef(
        title = "Miuix",
        summary = "compose-miuix-ui/miuix · Compose Multiplatform 基础组件上游",
        status = "Apache-2.0",
        url = "https://github.com/compose-miuix-ui/miuix",
    ),
)

private val FEATURE_REFERENCES = listOf(
    UpstreamRef(
        title = "PiliPlus",
        summary = "bggRGjQaUbCoE/PiliPlus · 播放器、弹幕、功能逻辑与图标字体参考",
        status = "GPL-3.0",
        url = "https://github.com/bggRGjQaUbCoE/PiliPlus",
    ),
    UpstreamRef(
        title = "BiliPai",
        summary = "jay3-yy/BiliPai · 原生 Compose 客户端功能实现与接口协议参考",
        status = "GPL-3.0",
        url = "https://github.com/jay3-yy/BiliPai",
    ),
)

private val CORE_LIBRARIES = listOf(
    UpstreamRef(
        title = "AndroidX Media3",
        summary = "ExoPlayer DASH / HLS 音视频流与画中画播放引擎",
        status = "Apache-2.0",
        url = "https://github.com/androidx/media",
    ),
    UpstreamRef(
        title = "Coil 3",
        summary = "Kotlin Multiplatform 封面、头像与动图加载",
        status = "Apache-2.0",
        url = "https://github.com/coil-kt/coil",
    ),
    UpstreamRef(
        title = "OkHttp & Retrofit",
        summary = "HTTP/2 网络连接池、接口请求与序列化框架",
        status = "Apache-2.0",
        url = "https://github.com/square/okhttp",
    ),
    UpstreamRef(
        title = "ZXing & Brotli",
        summary = "扫码登录二维码生成与 Brotli 弹幕二进制解压",
        status = "Apache-2.0 / MIT",
        url = "https://github.com/zxing/zxing",
    ),
    UpstreamRef(
        title = "Anime4K",
        summary = "bloc97/Anime4K · 实时动漫超分与画面增强着色器",
        status = "MIT",
        url = "https://github.com/bloc97/Anime4K",
    ),
)

@Composable
fun AboutScreen(
    container: AppContainer,
    nav: NavState,
) {
    val context = LocalPlatformContext.current
    val scope = rememberCoroutineScope()
    val appIcon = rememberAppIconPainter()
    val versionName = remember { currentAppVersionName(context) }
    val versionText = "v$versionName (${currentAppVersionCode(context)})"
    var versionTapCount by remember { mutableIntStateOf(0) }

    LaunchedEffect(versionTapCount) {
        if (versionTapCount in 1..4) {
            delay(1600)
            versionTapCount = 0
        }
    }

    fun handleVersionTap() {
        versionTapCount += 1
        if (versionTapCount >= 5) {
            versionTapCount = 0
            container.settings.unlockBackup()
            showToast(context, "已开启完整备份与实验室")
        }
    }

    SecondaryPage(
        title = "关于",
        onBack = nav::pop,
    ) {
        item(key = "app-header") {
            Box(Modifier.fillMaxWidth()) {
                AppInfoPreference(
                    appName = "BiliCO",
                    appVersion = versionText,
                    modifier = Modifier.testTag("about_header"),
                    icon = appIcon,
                    onVersionLongClick = {
                        copyToClipboard(context, "BiliCO $versionText", "BiliCO")
                        showToast(context, "已复制版本信息")
                    },
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(26.dp)
                        .testTag("about_version")
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onTap = { handleVersionTap() },
                                onLongPress = {
                                    copyToClipboard(context, "BiliCO $versionText", "BiliCO")
                                    showToast(context, "已复制版本信息")
                                },
                            )
                        },
                )
            }
        }

        item(key = "project-title") { SectionTitle("项目", topPadding = 8.dp) }

        item(key = "project") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = CardDefaults.GroupCornerRadius,
                insideMargin = PaddingValues(0.dp),
                weight = CardDefaults.GroupWeight,
            ) {
                ArrowPreference(
                    title = "开源仓库",
                    summary = "https://github.com/gangxiaoji/BiliCO",
                    statusText = "GitHub",
                    modifier = Modifier.testTag("about_repo"),
                    cardListPosition = CardListPosition.Head,
                    onClick = { openExternalUrl(context, "https://github.com/gangxiaoji/BiliCO") },
                )
                PreferenceDivider()
                ArrowPreference(
                    title = "开源协议",
                    summary = "GNU General Public License v3.0",
                    statusText = "GPL-3.0",
                    modifier = Modifier.testTag("about_license"),
                    cardListPosition = CardListPosition.Middle,
                    onClick = { openExternalUrl(context, "https://github.com/gangxiaoji/BiliCO/blob/main/LICENSE") },
                )
                PreferenceDivider()
                ArrowPreference(
                    title = "检查更新",
                    summary = if (container.updater.checkingUpdate) "正在检查…" else "当前版本 $versionName",
                    modifier = Modifier.testTag("about_check_update"),
                    cardListPosition = CardListPosition.Middle,
                    onClick = { scope.launch { container.updater.checkUpdate(manual = true) } },
                )
                PreferenceDivider()
                ArrowPreference(
                    title = "更新日志",
                    summary = "查看历史版本与发布说明",
                    modifier = Modifier.testTag("about_changelog"),
                    cardListPosition = CardListPosition.Tail,
                    onClick = { nav.push(Route.Update) },
                )
            }
        }

        item(key = "ui-upstreams-title") { SectionTitle("前端界面库") }

        item(key = "ui-upstreams") {
            UpstreamGroupCard(
                items = UI_UPSTREAMS,
                tagPrefix = "about_ui",
                onOpen = { url -> openExternalUrl(context, url) },
            )
        }

        item(key = "feature-refs-title") { SectionTitle("功能实现参考") }

        item(key = "feature-refs") {
            UpstreamGroupCard(
                items = FEATURE_REFERENCES,
                tagPrefix = "about_ref",
                onOpen = { url -> openExternalUrl(context, url) },
            )
        }

        item(key = "core-libs-title") { SectionTitle("核心开源依赖") }

        item(key = "core-libs") {
            UpstreamGroupCard(
                items = CORE_LIBRARIES,
                tagPrefix = "about_lib",
                onOpen = { url -> openExternalUrl(context, url) },
            )
        }

        item(key = "disclaimer") {
            Text(
                text = "第三方哔哩哔哩客户端，仅用于个人学习与研究。所有内容、商标与版权归原平台及对应开源项目作者所有。",
                fontSize = 12.sp,
                lineHeight = 18.sp,
                color = COUITheme.colorScheme.onSurfaceSecondary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            )
        }
    }
}

@Composable
private fun UpstreamGroupCard(
    items: List<UpstreamRef>,
    tagPrefix: String,
    onOpen: (String) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = CardDefaults.GroupCornerRadius,
        insideMargin = PaddingValues(0.dp),
        weight = CardDefaults.GroupWeight,
    ) {
        items.forEachIndexed { index, item ->
            val position = when {
                items.size == 1 -> CardListPosition.None
                index == 0 -> CardListPosition.Head
                index == items.lastIndex -> CardListPosition.Tail
                else -> CardListPosition.Middle
            }
            if (index > 0) PreferenceDivider()
            ArrowPreference(
                title = item.title,
                summary = item.summary,
                statusText = item.status,
                modifier = Modifier.testTag("${tagPrefix}_$index"),
                cardListPosition = position,
                onClick = { onOpen(item.url) },
            )
        }
    }
}

@Composable
private fun rememberAppIconPainter(): Painter = painterResource(Res.drawable.app_icon)
