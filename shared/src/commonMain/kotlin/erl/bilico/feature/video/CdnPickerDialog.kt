package erl.bilico.feature.video

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import erl.bilico.data.repository.CdnOption
import erl.bilico.data.repository.CdnSpeedResult
import erl.bilico.data.repository.CdnSpeedTestStatus
import erl.bilico.data.repository.CdnSpeedTester
import erl.bilico.data.repository.VideoRepository
import erl.bilico.data.repository.findFastestCdn
import erl.bilico.data.repository.formatCdnSpeed
import erl.bilico.platform.LocalScreenConfig
import io.github.suqi8.coui.kmp.basic.DropdownImpl
import io.github.suqi8.coui.kmp.basic.DropdownItem
import io.github.suqi8.coui.kmp.basic.ListPopupColumn
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.layout.DialogButtonBar
import io.github.suqi8.coui.kmp.layout.DialogButtonBarAction
import io.github.suqi8.coui.kmp.layout.DialogDefaults
import io.github.suqi8.coui.kmp.overlay.OverlayDialog
import io.github.suqi8.coui.kmp.squircle.SquircleShape
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.theme.LocalDismissState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * CDN 测速状态控制器：被播放器「更多 → 切换 CDN」二级菜单与设置页弹窗共同复用。
 */
@Stable
internal class CdnSpeedTestState(
    private val scope: CoroutineScope,
    private val videoRepositoryProvider: () -> VideoRepository?,
    private val sampleUrlsProvider: () -> List<String>,
) {
    val results = mutableStateMapOf<CdnOption, CdnSpeedResult>()

    var isTesting by mutableStateOf(false)
        private set
    var fetchingSample by mutableStateOf(false)
        private set
    var sampleError by mutableStateOf<String?>(null)
        private set
    var stoppedByUser by mutableStateOf(false)
        private set

    private var speedTestJob: Job? = null

    val options: List<CdnOption> = CdnOption.entries

    val completedCount: Int
        get() = options.count { option ->
            val status = results[option]?.status
            status == CdnSpeedTestStatus.Success || status == CdnSpeedTestStatus.Error
        }

    val hasAnyResult: Boolean
        get() = results.isNotEmpty()

    val fastest: Pair<CdnOption, Double>?
        get() = findFastestCdn(results)

    val fastestOption: CdnOption?
        get() = fastest?.first?.takeIf { completedCount >= 2 || (!isTesting && completedCount >= 1) }

    val canStart: Boolean
        get() = sampleUrlsProvider().any { it.isNotBlank() } || videoRepositoryProvider() != null

    val statusSummary: String
        get() = buildCdnPickerStatusSummary(
            sampleError = sampleError,
            fetchingSample = fetchingSample,
            isTesting = isTesting,
            stoppedByUser = stoppedByUser,
            completedCount = completedCount,
            totalCount = options.size,
            hasAnyResult = hasAnyResult,
            fastest = fastest,
        )

    fun start() {
        speedTestJob?.cancel()
        sampleError = null
        stoppedByUser = false
        results.clear()
        options.forEach { results[it] = CdnSpeedResult(status = CdnSpeedTestStatus.Queued) }
        isTesting = true
        speedTestJob = scope.launch {
            val uiContext = coroutineContext
            try {
                val resolvedSampleUrls = sampleUrlsProvider().filter { it.isNotBlank() }.ifEmpty {
                    val repo = videoRepositoryProvider()
                    if (repo == null) {
                        results.clear()
                        sampleError = "当前无法获取测速视频流"
                        return@launch
                    }
                    fetchingSample = true
                    val fetched = repo.cdnTestSampleUrls()
                    fetchingSample = false
                    fetched.getOrElse { err ->
                        results.clear()
                        sampleError = "获取测速视频流失败：${err.message ?: "请检查网络"}"
                        return@launch
                    }
                }
                CdnSpeedTester.testAll(
                    sampleUrls = resolvedSampleUrls,
                    options = options,
                ) { option, result ->
                    withContext(uiContext) {
                        results[option] = result
                    }
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (t: Throwable) {
                sampleError = "测速异常：${t.message ?: "请稍后重试"}"
            } finally {
                fetchingSample = false
                isTesting = false
            }
        }
    }

    fun stop(userInitiated: Boolean) {
        speedTestJob?.cancel()
        speedTestJob = null
        isTesting = false
        fetchingSample = false
        if (userInitiated) {
            stoppedByUser = true
        }
        options.forEach { option ->
            val status = results[option]?.status
            if (status == CdnSpeedTestStatus.Queued || status == CdnSpeedTestStatus.Testing) {
                results.remove(option)
            }
        }
    }

    fun toggle() {
        if (isTesting) {
            stop(userInitiated = true)
        } else if (canStart) {
            start()
        }
    }

    fun reset() {
        stop(userInitiated = false)
        results.clear()
        sampleError = null
        stoppedByUser = false
    }
}

@Composable
internal fun rememberCdnSpeedTestState(
    videoRepository: VideoRepository?,
    sampleUrls: List<String> = emptyList(),
): CdnSpeedTestState {
    val scope = rememberCoroutineScope()
    val repoState by rememberUpdatedState(videoRepository)
    val urlsState by rememberUpdatedState(sampleUrls)
    val state = remember(scope) {
        CdnSpeedTestState(
            scope = scope,
            videoRepositoryProvider = { repoState },
            sampleUrlsProvider = { urlsState },
        )
    }
    DisposableEffect(state) {
        onDispose { state.stop(userInitiated = false) }
    }
    return state
}

/**
 * 播放线路（CDN）选择弹窗（供设置页使用）：
 * 底部提供「测速 / 停止测速 / 重新测速」按钮，参考 PiliPlus 串行 8 MiB / 15s 有界 Range 测速，
 * 可随时点选任意线路并自动中止正在进行的测速。
 */
@Composable
internal fun CdnPickerDialog(
    selectedCdnId: String,
    videoRepository: VideoRepository?,
    sampleUrls: List<String> = emptyList(),
    inlineInStage: Boolean = false,
    portraitFullscreen: Boolean = false,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val speedTest = rememberCdnSpeedTestState(
        videoRepository = videoRepository,
        sampleUrls = sampleUrls,
    )
    val options = speedTest.options
    val selectedIndex = options.indexOfFirst { it.id == selectedCdnId }.coerceAtLeast(0)
    val statusSummary = speedTest.statusSummary
    val speedButtonText = when {
        speedTest.isTesting -> "停止测速"
        speedTest.hasAnyResult -> "重新测速"
        else -> "测速"
    }

    if (!inlineInStage) {
        var show by remember { mutableStateOf(false) }
        var pickedId by remember { mutableStateOf<String?>(null) }
        var settled by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { show = true }

        OverlayDialog(
            show = show,
            title = "播放线路",
            summary = statusSummary,
            messageBottomPadding = DialogDefaults.MessageBottomPaddingWithCustomContent,
            outsideMargin = DpSize(16.dp, 8.dp),
            onDismissRequest = {
                speedTest.stop(userInitiated = false)
                show = false
            },
            onDismissFinished = {
                if (!settled) {
                    settled = true
                    speedTest.stop(userInitiated = false)
                    pickedId?.let(onSelect)
                    onDismiss()
                }
            },
        ) {
            CdnPickerBody(
                options = options,
                selectedIndex = selectedIndex,
                results = speedTest.results,
                fastestOption = speedTest.fastestOption,
                listMaxHeight = 400.dp,
                speedButtonText = speedButtonText,
                speedButtonEnabled = speedTest.isTesting || speedTest.canStart,
                onPick = { index ->
                    speedTest.stop(userInitiated = false)
                    pickedId = options[index].id
                    show = false
                },
                onCancel = {
                    speedTest.stop(userInitiated = false)
                    show = false
                },
                onToggleSpeedTest = speedTest::toggle,
            )
        }
    } else {
        var pickedId by remember { mutableStateOf<String?>(null) }
        var settled by remember { mutableStateOf(false) }
        val screenHeight = LocalScreenConfig.current.screenHeightDp.dp
        val stageListMaxHeight = if (portraitFullscreen) {
            (screenHeight - 240.dp).coerceIn(260.dp, 500.dp)
        } else {
            (screenHeight - 170.dp).coerceIn(180.dp, 300.dp)
        }
        PlayerModalHost(
            inlineInStage = true,
            onDismiss = {
                if (!settled) {
                    settled = true
                    speedTest.stop(userInitiated = false)
                    pickedId?.let(onSelect)
                    onDismiss()
                }
            },
            horizontalPadding = 16.dp,
            cornerRadius = 24.dp,
            maxWidth = 420.dp,
        ) {
            val dismiss = LocalDismissState.current ?: onDismiss
            val scheme = COUITheme.colorScheme
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cdn_picker_dialog"),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "播放线路",
                        style = COUITheme.textStyles.title3,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (statusSummary.isNotBlank()) {
                        Text(
                            text = statusSummary,
                            style = COUITheme.textStyles.footnote1,
                            color = if (speedTest.sampleError != null) scheme.error else scheme.onSurfaceSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
                CdnPickerBody(
                    options = options,
                    selectedIndex = selectedIndex,
                    results = speedTest.results,
                    fastestOption = speedTest.fastestOption,
                    listMaxHeight = stageListMaxHeight,
                    speedButtonText = speedButtonText,
                    speedButtonEnabled = speedTest.isTesting || speedTest.canStart,
                    onPick = { index ->
                        speedTest.stop(userInitiated = false)
                        pickedId = options[index].id
                        dismiss()
                    },
                    onCancel = {
                        speedTest.stop(userInitiated = false)
                        dismiss()
                    },
                    onToggleSpeedTest = speedTest::toggle,
                )
            }
        }
    }
}

@Composable
private fun CdnPickerBody(
    options: List<CdnOption>,
    selectedIndex: Int,
    results: Map<CdnOption, CdnSpeedResult>,
    fastestOption: CdnOption?,
    listMaxHeight: Dp,
    speedButtonText: String,
    speedButtonEnabled: Boolean,
    onPick: (Int) -> Unit,
    onCancel: () -> Unit,
    onToggleSpeedTest: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = listMaxHeight),
            propagateMinConstraints = true,
        ) {
            ListPopupColumn {
                options.forEachIndexed { index, option ->
                    val result = results[option]
                    val isFastest = fastestOption == option
                    DropdownImpl(
                        item = DropdownItem(
                            text = option.label,
                            summary = formatCdnResultSummary(result),
                            hint = if (isFastest) {
                                { FastestCdnBadge() }
                            } else {
                                null
                            },
                        ),
                        optionSize = options.size,
                        isSelected = index == selectedIndex,
                        index = index,
                        groupKey = "cdn-option",
                        onSelectedIndexChange = onPick,
                    )
                }
            }
        }
        DialogButtonBar(
            negative = DialogButtonBarAction(text = "取消", onClick = onCancel),
            positive = DialogButtonBarAction(
                text = speedButtonText,
                enabled = speedButtonEnabled,
                onClick = onToggleSpeedTest,
            ),
        )
    }
}

@Composable
internal fun FastestCdnBadge() {
    val scheme = COUITheme.colorScheme
    Box(
        modifier = Modifier
            .clip(SquircleShape(6.dp))
            .background(scheme.primary.copy(alpha = 0.12f))
            .padding(horizontal = 6.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "最快",
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = scheme.primary,
            maxLines = 1,
            softWrap = false,
        )
    }
}

internal fun formatCdnResultSummary(result: CdnSpeedResult?): String? {
    if (result == null) return null
    return when (result.status) {
        CdnSpeedTestStatus.Idle -> null
        CdnSpeedTestStatus.Queued -> "等待测速..."
        CdnSpeedTestStatus.Testing -> {
            val live = result.speedMbPerSec?.takeIf { it > 0.0 }
            if (live != null) "测速中 · ${formatCdnSpeed(live)}" else "测速中..."
        }
        CdnSpeedTestStatus.Success -> {
            result.speedMbPerSec?.let(::formatCdnSpeed) ?: "测速完成"
        }
        CdnSpeedTestStatus.Error -> {
            result.errorMessage?.takeIf { it.isNotBlank() } ?: "测速失败"
        }
    }
}

internal fun buildCdnSubmenuHeaderSubtitle(
    currentCdnLabel: String,
    sampleError: String?,
    fetchingSample: Boolean,
    isTesting: Boolean,
    stoppedByUser: Boolean,
    completedCount: Int,
    totalCount: Int,
    hasAnyResult: Boolean,
    fastest: Pair<CdnOption, Double>?,
): String = when {
    !sampleError.isNullOrBlank() -> sampleError
    fetchingSample -> "正在获取测速视频流..."
    isTesting -> "正在测速 ($completedCount/$totalCount)..."
    stoppedByUser && hasAnyResult -> {
        if (fastest != null) {
            "最快：${fastest.first.id} (${formatCdnSpeed(fastest.second)})"
        } else {
            "已停止测速"
        }
    }
    completedCount >= totalCount && totalCount > 0 -> {
        if (fastest != null) {
            "最快：${fastest.first.id} (${formatCdnSpeed(fastest.second)})"
        } else {
            "测速完成"
        }
    }
    else -> currentCdnLabel
}

internal fun buildCdnPickerStatusSummary(
    sampleError: String?,
    fetchingSample: Boolean,
    isTesting: Boolean,
    stoppedByUser: Boolean,
    completedCount: Int,
    totalCount: Int,
    hasAnyResult: Boolean,
    fastest: Pair<CdnOption, Double>?,
): String = when {
    !sampleError.isNullOrBlank() -> sampleError
    fetchingSample -> "正在获取测速视频流..."
    isTesting -> "正在测速 ($completedCount/$totalCount)..."
    stoppedByUser && hasAnyResult -> {
        if (fastest != null) {
            "已停止测速 · 当前最快：${fastest.first.label} (${formatCdnSpeed(fastest.second)})"
        } else {
            "已停止测速"
        }
    }
    completedCount >= totalCount && totalCount > 0 -> {
        if (fastest != null) {
            "测速完成 · 最快：${fastest.first.label} (${formatCdnSpeed(fastest.second)})"
        } else {
            "测速完成"
        }
    }
    else -> "点击「测速」测试各线路下载速度"
}
