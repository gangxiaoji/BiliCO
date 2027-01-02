package erl.bilico.feature.video

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import erl.bilico.data.model.PlaybackEndMode
import erl.bilico.data.model.QualityOption
import erl.bilico.data.model.SubtitleTrack
import erl.bilico.data.repository.CdnOption
import erl.bilico.feature.live.PlayerSuperChatButton
import erl.bilico.platform.LocalScreenConfig
import erl.bilico.player.VideoResizeMode
import erl.bilico.ui.BlurEffectsEnabled
import erl.bilico.ui.components.CouiMenuItem
import erl.bilico.ui.components.CouiPopupMenu
import erl.bilico.ui.components.CouiStagePopupMenu
import erl.bilico.ui.components.FullscreenExitIcon
import erl.bilico.ui.components.FullscreenIcon
import erl.bilico.ui.components.MenuAspectRatioIcon
import erl.bilico.ui.components.MenuAudioOnlyIcon
import erl.bilico.ui.components.MenuCastIcon
import erl.bilico.ui.components.MenuCdnIcon
import erl.bilico.ui.components.MenuDetailAutoPlayIcon
import erl.bilico.ui.components.MenuDownloadIcon
import erl.bilico.ui.components.MenuExitAudioOnlyIcon
import erl.bilico.ui.components.MenuLoopPlayIcon
import erl.bilico.ui.components.MenuReportIcon
import erl.bilico.ui.components.MenuShareIcon
import erl.bilico.ui.components.MenuSleepTimerIcon
import erl.bilico.ui.components.MenuSpeedTestIcon
import erl.bilico.ui.components.MenuSpeedTestRefreshIcon
import erl.bilico.ui.components.MenuSpeedTestStopIcon
import erl.bilico.ui.components.MenuStatsIcon
import erl.bilico.ui.components.MenuSubmitSponsorIcon
import erl.bilico.ui.components.MenuSwitchLineIcon
import erl.bilico.ui.components.MenuTopBarSettingsIcon
import erl.bilico.ui.components.PlayerScrim
import erl.bilico.ui.components.SuperResolutionIcon
import erl.bilico.ui.components.TopBarMoreIcon
import erl.bilico.ui.components.menuIcon
import io.github.suqi8.coui.kmp.basic.DropdownDefaults
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.ListPopupDefaults
import io.github.suqi8.coui.kmp.basic.PopupPositionProvider
import io.github.suqi8.coui.kmp.basic.Switch
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.blur.LayerBackdrop
import io.github.suqi8.coui.kmp.blur.LocalBackdrop
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.More
import io.github.suqi8.coui.kmp.squircle.SquircleShape
import io.github.suqi8.coui.kmp.theme.COUITheme

/** 播放器顶栏与底栏的图标按钮：默认 40dp 触摸区，字形四周留 9dp；竖屏底栏可收紧外圈留白保持 22dp 图标大小。 */
@Composable
internal fun PlayerIconButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    tint: Color = Color.White,
    buttonSize: Dp = 40.dp,
    iconPadding: Dp = 9.dp,
) {
    Icon(
        imageVector = icon,
        contentDescription = label,
        modifier = Modifier
            .size(buttonSize)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .padding(iconPadding),
        tint = tint,
    )
}

/**
 * 组装播放器「更多」菜单项，含「自动连播」二级菜单，并缓存列表实例以防播放进度刷新时闪烁。
 */
@Composable
internal fun rememberPlayerMoreMenuItems(
    playbackEndMode: PlaybackEndMode,
    onSelectPlaybackEndMode: ((PlaybackEndMode) -> Unit)?,
    onShare: (() -> Unit)?,
    onCast: (() -> Unit)? = null,
    onDownload: (() -> Unit)? = null,
    onSelectLine: (() -> Unit)? = null,
    activeCdnId: String? = null,
    onSelectCdn: ((String) -> Unit)? = null,
    cdnSpeedTest: CdnSpeedTestState? = null,
    audioOnly: Boolean = false,
    onToggleAudioOnly: (() -> Unit)? = null,
    onReportVideo: (() -> Unit)? = null,
    onSubmitSponsor: (() -> Unit)? = null,
    onShowStats: (() -> Unit)? = null,
    onOpenTopBarSettings: (() -> Unit)? = null,
    sleepTimerSummary: String? = null,
    onOpenSleepTimer: (() -> Unit)? = null,
    detailAutoPlay: Boolean = true,
    onToggleDetailAutoPlay: (() -> Unit)? = null,
    resizeMode: VideoResizeMode = VideoResizeMode.FIT,
    onSelectResizeMode: ((VideoResizeMode) -> Unit)? = null,
): List<CouiMenuItem> {
    val selectModeState by rememberUpdatedState(onSelectPlaybackEndMode)
    val shareState by rememberUpdatedState(onShare)
    val castState by rememberUpdatedState(onCast)
    val downloadState by rememberUpdatedState(onDownload)
    val selectLineState by rememberUpdatedState(onSelectLine)
    val selectCdnState by rememberUpdatedState(onSelectCdn)
    val toggleAudioState by rememberUpdatedState(onToggleAudioOnly)
    val reportVideoState by rememberUpdatedState(onReportVideo)
    val submitSponsorState by rememberUpdatedState(onSubmitSponsor)
    val statsState by rememberUpdatedState(onShowStats)
    val topBarSettingsState by rememberUpdatedState(onOpenTopBarSettings)
    val sleepTimerState by rememberUpdatedState(onOpenSleepTimer)
    val toggleAutoPlayState by rememberUpdatedState(onToggleDetailAutoPlay)
    val selectResizeModeState by rememberUpdatedState(onSelectResizeMode)
    val hasPlaybackEnd = onSelectPlaybackEndMode != null
    val hasShare = onShare != null
    val hasCast = onCast != null
    val hasDownload = onDownload != null
    val hasSelectLine = onSelectLine != null
    val hasSelectCdn = onSelectCdn != null
    val hasToggleAudio = onToggleAudioOnly != null
    val hasReportVideo = onReportVideo != null
    val hasSubmitSponsor = onSubmitSponsor != null
    val hasStats = onShowStats != null
    val hasTopBarSettings = onOpenTopBarSettings != null
    val hasSleepTimer = onOpenSleepTimer != null
    val hasDetailAutoPlay = onToggleDetailAutoPlay != null
    val hasResizeMode = onSelectResizeMode != null
    val cdnResultsSnapshot = cdnSpeedTest?.results?.toMap()
    val cdnFastestOption = cdnSpeedTest?.fastestOption
    val cdnIsTesting = cdnSpeedTest?.isTesting == true
    val cdnFetchingSample = cdnSpeedTest?.fetchingSample == true
    val cdnSampleError = cdnSpeedTest?.sampleError
    val cdnStoppedByUser = cdnSpeedTest?.stoppedByUser == true
    val cdnCompletedCount = cdnSpeedTest?.completedCount ?: 0
    val cdnHasAnyResult = cdnSpeedTest?.hasAnyResult == true
    val cdnFastest = cdnSpeedTest?.fastest
    val cdnCanStart = cdnSpeedTest?.canStart == true
    return remember(
        playbackEndMode, hasPlaybackEnd, hasShare, hasCast, hasDownload,
        hasSelectLine, activeCdnId, hasSelectCdn, cdnSpeedTest, cdnResultsSnapshot, cdnFastestOption,
        cdnIsTesting, cdnFetchingSample, cdnSampleError, cdnStoppedByUser, cdnCompletedCount, cdnHasAnyResult, cdnFastest, cdnCanStart,
        audioOnly, hasToggleAudio, hasReportVideo, hasSubmitSponsor, hasStats,
        hasTopBarSettings, sleepTimerSummary, hasSleepTimer, detailAutoPlay, hasDetailAutoPlay,
        resizeMode, hasResizeMode,
    ) {
        buildList {
            if (hasSelectLine) {
                add(
                    CouiMenuItem(
                        label = "切换线路",
                        icon = menuIcon(MenuSwitchLineIcon),
                        onClick = { selectLineState?.invoke() },
                        group = 0,
                    ),
                )
            }
            if (hasSelectCdn) {
                val currentCdn = CdnOption.fromId(activeCdnId)
                val cdnHeaderSummary = if (cdnSpeedTest != null) {
                    buildCdnSubmenuHeaderSubtitle(
                        currentCdnLabel = currentCdn.label,
                        sampleError = cdnSampleError,
                        fetchingSample = cdnFetchingSample,
                        isTesting = cdnIsTesting,
                        stoppedByUser = cdnStoppedByUser,
                        completedCount = cdnCompletedCount,
                        totalCount = CdnOption.entries.size,
                        hasAnyResult = cdnHasAnyResult,
                        fastest = cdnFastest,
                    )
                } else {
                    currentCdn.label
                }
                add(
                    CouiMenuItem(
                        label = "切换 CDN",
                        icon = menuIcon(MenuCdnIcon),
                        summary = cdnHeaderSummary,
                        onClick = {},
                        group = 0,
                        submenuMinWidth = if (cdnSpeedTest != null) ListPopupDefaults.MaxWidth else null,
                        submenuHeaderTrailing = if (cdnSpeedTest != null) {
                            {
                                CdnSpeedTestHeaderActionIcon(
                                    isTesting = cdnIsTesting,
                                    hasAnyResult = cdnHasAnyResult,
                                    enabled = cdnIsTesting || cdnCanStart,
                                    onClick = cdnSpeedTest::toggle,
                                )
                            }
                        } else {
                            null
                        },
                        children = CdnOption.entries.map { option ->
                            val speedResult = cdnResultsSnapshot?.get(option)
                            val isFastest = cdnFastestOption == option
                            CouiMenuItem(
                                label = option.label,
                                selected = option == currentCdn,
                                summary = formatCdnResultSummary(speedResult),
                                hint = if (isFastest) {
                                    { FastestCdnBadge() }
                                } else {
                                    null
                                },
                                group = 0,
                                onClick = {
                                    cdnSpeedTest?.stop(userInitiated = false)
                                    selectCdnState?.invoke(option.id)
                                },
                            )
                        },
                    ),
                )
            }
            if (hasToggleAudio) {
                add(
                    CouiMenuItem(
                        label = if (audioOnly) "退出黑听（恢复画面）" else "黑听（仅听音频）",
                        icon = menuIcon(
                            if (audioOnly) MenuExitAudioOnlyIcon else MenuAudioOnlyIcon,
                            selected = audioOnly,
                        ),
                        selected = audioOnly,
                        onClick = { toggleAudioState?.invoke() },
                        group = 0,
                    ),
                )
            }
            if (hasCast) {
                add(
                    CouiMenuItem(
                        label = "投屏",
                        icon = menuIcon(MenuCastIcon),
                        onClick = { castState?.invoke() },
                        group = 0,
                    ),
                )
            }
            if (hasDownload) {
                add(
                    CouiMenuItem(
                        label = "离线缓存",
                        icon = menuIcon(MenuDownloadIcon),
                        onClick = { downloadState?.invoke() },
                        group = 0,
                    ),
                )
            }
            if (hasSleepTimer) {
                val timerSelected = !sleepTimerSummary.isNullOrBlank() && sleepTimerSummary != "未开启"
                add(
                    CouiMenuItem(
                        label = "定时关闭",
                        icon = menuIcon(MenuSleepTimerIcon, selected = timerSelected),
                        summary = sleepTimerSummary,
                        selected = timerSelected,
                        onClick = { sleepTimerState?.invoke() },
                        group = 0,
                    ),
                )
            }
            if (hasDetailAutoPlay) {
                add(
                    CouiMenuItem(
                        label = "详情页自动播放",
                        icon = menuIcon(MenuDetailAutoPlayIcon, selected = detailAutoPlay),
                        summary = if (detailAutoPlay) "已开启" else "已关闭",
                        selected = detailAutoPlay,
                        onClick = { toggleAutoPlayState?.invoke() },
                        group = 0,
                    ),
                )
            }
            if (hasResizeMode) {
                add(
                    CouiMenuItem(
                        label = "画面比例",
                        icon = menuIcon(MenuAspectRatioIcon, selected = resizeMode != VideoResizeMode.FIT),
                        summary = resizeMode.label,
                        onClick = {},
                        group = 0,
                        children = VideoResizeMode.entries.map { mode ->
                            CouiMenuItem(
                                label = mode.label,
                                selected = mode == resizeMode,
                                onClick = { selectResizeModeState?.invoke(mode) },
                            )
                        },
                    ),
                )
            }
            if (hasPlaybackEnd) {
                add(
                    CouiMenuItem(
                        label = "自动连播",
                        icon = menuIcon(MenuLoopPlayIcon),
                        summary = playbackEndMode.label,
                        onClick = {},
                        group = 0,
                        children = PlaybackEndMode.entries.map { option ->
                            CouiMenuItem(
                                label = option.label,
                                selected = option == playbackEndMode,
                                onClick = { selectModeState?.invoke(option) },
                            )
                        },
                    ),
                )
            }
            if (hasShare) {
                add(
                    CouiMenuItem(
                        label = "分享",
                        icon = menuIcon(MenuShareIcon),
                        onClick = { shareState?.invoke() },
                        group = 1,
                    ),
                )
            }
            if (hasSubmitSponsor) {
                add(
                    CouiMenuItem(
                        label = "提交空降片段",
                        icon = menuIcon(MenuSubmitSponsorIcon),
                        onClick = { submitSponsorState?.invoke() },
                        group = 1,
                    ),
                )
            }
            if (hasReportVideo) {
                add(
                    CouiMenuItem(
                        label = "举报视频",
                        icon = menuIcon(MenuReportIcon, alert = true),
                        alert = true,
                        onClick = { reportVideoState?.invoke() },
                        group = 1,
                    ),
                )
            }
            if (hasTopBarSettings) {
                add(
                    CouiMenuItem(
                        label = "顶栏设置",
                        icon = menuIcon(MenuTopBarSettingsIcon),
                        onClick = { topBarSettingsState?.invoke() },
                        group = 2,
                    ),
                )
            }
            if (hasStats) {
                add(
                    CouiMenuItem(
                        label = "视频信息统计",
                        icon = menuIcon(MenuStatsIcon),
                        onClick = { statsState?.invoke() },
                        group = 2,
                    ),
                )
            }
        }
    }
}

/**
 * 「切换 CDN」二级菜单标题行右侧无底色纯图标按钮：
 * 尺寸与下方选中对勾列（24dp）精确同轴对齐；未测显蓝色仪表盘、测速中显红色停止方块、测完/停止后显蓝色刷新重测图标。
 */
@Composable
private fun CdnSpeedTestHeaderActionIcon(
    isTesting: Boolean,
    hasAnyResult: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val scheme = COUITheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val icon = when {
        isTesting -> MenuSpeedTestStopIcon
        hasAnyResult -> MenuSpeedTestRefreshIcon
        else -> MenuSpeedTestIcon
    }
    val iconSize = if (isTesting) 18.dp else 20.dp
    val contentDescription = when {
        isTesting -> "停止测速"
        hasAnyResult -> "重新测速"
        else -> "线路测速"
    }
    val baseTint = when {
        !enabled -> scheme.onSurfaceSecondary.copy(alpha = 0.45f)
        isTesting -> scheme.error
        else -> scheme.primary
    }
    val tint = if (pressed) baseTint.copy(alpha = 0.55f) else baseTint
    Box(
        modifier = Modifier
            .size(DropdownDefaults.CheckIconSize)
            .clip(CircleShape)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClickLabel = contentDescription,
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(iconSize),
            tint = tint,
        )
    }
}

/** 顶栏右端的三个点：投屏、切换线路、黑听、定时关闭、自动播放、自动连播、分享、空降提交、举报、顶栏设置与视频信息统计。 */
@Composable
internal fun PlayerMoreMenu(
    onShare: (() -> Unit)?,
    playbackEndMode: PlaybackEndMode = PlaybackEndMode.AUTO_NEXT,
    onSelectPlaybackEndMode: ((PlaybackEndMode) -> Unit)? = null,
    onCast: (() -> Unit)? = null,
    onDownload: (() -> Unit)? = null,
    onSelectLine: (() -> Unit)? = null,
    activeCdnId: String? = null,
    onSelectCdn: ((String) -> Unit)? = null,
    cdnSpeedTest: CdnSpeedTestState? = null,
    audioOnly: Boolean = false,
    onToggleAudioOnly: (() -> Unit)? = null,
    onReportVideo: (() -> Unit)? = null,
    onSubmitSponsor: (() -> Unit)? = null,
    onShowStats: (() -> Unit)? = null,
    onOpenTopBarSettings: (() -> Unit)? = null,
    sleepTimerSummary: String? = null,
    onOpenSleepTimer: (() -> Unit)? = null,
    detailAutoPlay: Boolean = true,
    onToggleDetailAutoPlay: (() -> Unit)? = null,
    resizeMode: VideoResizeMode = VideoResizeMode.FIT,
    onSelectResizeMode: ((VideoResizeMode) -> Unit)? = null,
    onExpandedChange: ((Boolean) -> Unit)? = null,
) {
    var expanded by remember { mutableStateOf(false) }
    val setExpanded: (Boolean) -> Unit = { next ->
        if (expanded != next) {
            expanded = next
            onExpandedChange?.invoke(next)
            if (!next) cdnSpeedTest?.stop(userInitiated = false)
        }
    }
    val items = rememberPlayerMoreMenuItems(
        playbackEndMode, onSelectPlaybackEndMode, onShare, onCast, onDownload,
        onSelectLine, activeCdnId, onSelectCdn, cdnSpeedTest, audioOnly, onToggleAudioOnly, onReportVideo, onSubmitSponsor, onShowStats,
        onOpenTopBarSettings, sleepTimerSummary, onOpenSleepTimer, detailAutoPlay, onToggleDetailAutoPlay,
        resizeMode, onSelectResizeMode,
    )
    Box {
        PlayerTopBarIconButton(TopBarMoreIcon, "更多", onClick = { setExpanded(true) })
        CouiPopupMenu(show = expanded, onDismiss = { setExpanded(false) }, items = items)
    }
}

@Composable
internal fun ControlLabel(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 8.dp,
) {
    Text(
        text = text,
        modifier = modifier
            .clip(SquircleShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = horizontalPadding, vertical = 6.dp),
        style = COUITheme.textStyles.footnote1,
        color = Color.White,
        maxLines = 1,
        softWrap = false,
    )
}

internal val PLAYBACK_SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f, 2.5f, 3f)

@Composable
internal fun SpeedLockMenuRow(
    locked: Boolean,
    onToggleLock: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                onToggleLock()
            }
            .heightIn(min = DropdownDefaults.PopupItemMinHeight)
            .padding(
                start = DropdownDefaults.InsideHorizontalPadding,
                end = DropdownDefaults.InsideHorizontalPadding,
                top = 10.dp,
                bottom = 6.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = "锁定倍速",
            style = COUITheme.textStyles.body1,
            fontSize = DropdownDefaults.PopupItemTitleFontSize,
            fontWeight = FontWeight.Normal,
            color = COUITheme.colorScheme.onSurfaceContainer,
        )
        Spacer(Modifier.width(16.dp))
        Switch(
            checked = locked,
            onCheckedChange = { onToggleLock() },
        )
    }
}

@Composable
internal fun rememberSpeedMenuItems(
    activeSpeed: Float,
    onSelectSpeed: (Float) -> Unit,
): List<CouiMenuItem> {
    val onSelectState by rememberUpdatedState(onSelectSpeed)
    return remember(activeSpeed) {
        PLAYBACK_SPEEDS.map { option ->
            CouiMenuItem(
                label = speedLabel(option),
                selected = option == activeSpeed,
                onClick = { onSelectState(option) },
            )
        }
    }
}

@Composable
internal fun rememberQualityMenuItems(
    qualities: List<QualityOption>,
    activeQuality: Int,
    onSelectQuality: (Int) -> Unit,
): List<CouiMenuItem> {
    val onSelectState by rememberUpdatedState(onSelectQuality)
    return remember(qualities, activeQuality) {
        qualities.distinctBy { it.quality }.map { option ->
            CouiMenuItem(
                label = option.label.ifBlank { "${option.quality}P" },
                selected = option.quality == activeQuality,
                hint = when {
                    option.needVip -> ({ Text("大会员", style = COUITheme.textStyles.footnote2, color = COUITheme.colorScheme.primary) })
                    option.needLogin -> ({ Text("登录", style = COUITheme.textStyles.footnote2, color = COUITheme.colorScheme.onSurfaceSecondary) })
                    else -> null
                },
                onClick = { onSelectState(option.quality) },
            )
        }
    }
}

@Composable
internal fun rememberSubtitleMenuItems(
    tracks: List<SubtitleTrack>,
    selectedKey: String?,
    onSelectSubtitle: (String?) -> Unit,
): List<CouiMenuItem> {
    val onSelectState by rememberUpdatedState(onSelectSubtitle)
    return remember(tracks, selectedKey) {
        buildList {
            add(
                CouiMenuItem(
                    label = "关闭字幕",
                    selected = selectedKey == null,
                    onClick = { onSelectState(null) },
                ),
            )
            tracks.forEach { track ->
                add(
                    CouiMenuItem(
                        label = track.label,
                        selected = track.key == selectedKey,
                        onClick = { onSelectState(track.key) },
                    ),
                )
            }
        }
    }
}

@Composable
internal fun PlayerBottomMenuControl(
    text: String,
    menuOpen: Boolean,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
    fullscreen: Boolean,
    items: List<CouiMenuItem>,
    headerContent: (@Composable () -> Unit)? = null,
    maxHeight: Dp? = null,
    stageCoords: () -> LayoutCoordinates?,
    onAnchorEndChange: (Dp) -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 8.dp,
) {
    val density = LocalDensity.current
    Box(
        modifier = modifier.onGloballyPositioned { coords ->
            val stage = stageCoords() ?: return@onGloballyPositioned
            if (stage.isAttached && coords.isAttached) {
                val box = stage.localBoundingBoxOf(coords)
                onAnchorEndChange(with(density) { (stage.size.width - box.right).coerceAtLeast(0f).toDp() })
            }
        },
    ) { ControlLabel(text = text, onClick = onOpen, horizontalPadding = horizontalPadding)
        if (!fullscreen) {
            CouiPopupMenu(
                show = menuOpen,
                onDismiss = onDismiss,
                items = items,
                alignment = PopupPositionProvider.Align.End,
                maxHeight = maxHeight,
                headerContent = headerContent,
            )
        }
    }
}

internal enum class PlayerPopupMenu { NONE, MORE, EPISODES, SPEED, QUALITY, SUBTITLE, SUPER_RESOLUTION }

@Composable
internal fun RowScope.PlayerBottomTrailingControls(
    subtitleLabel: String?,
    speed: Float,
    qualityLabel: String?,
    superResolutionEnabled: Boolean = false,
    superResolutionActive: Boolean = false,
    superResolutionModeLabel: String = "关闭",
    fullscreen: Boolean,
    liveMode: Boolean = false,
    onSelectLine: (() -> Unit)? = null,
    onSuperChatsClick: (() -> Unit)? = null,
    superChatCount: Int = 0,
    activeMenu: PlayerPopupMenu,
    onOpenMenu: (PlayerPopupMenu) -> Unit,
    onDismissMenu: () -> Unit,
    speedLocked: Boolean,
    onToggleSpeedLock: () -> Unit,
    episodesMenuItems: List<CouiMenuItem>,
    speedMenuItems: List<CouiMenuItem>,
    qualityMenuItems: List<CouiMenuItem>,
    superResolutionMenuItems: List<CouiMenuItem> = emptyList(),
    subtitleMenuItems: List<CouiMenuItem>,
    stageCoords: () -> LayoutCoordinates?,
    onEpisodesEndChange: (Dp) -> Unit,
    onSubtitleEndChange: (Dp) -> Unit,
    onSpeedEndChange: (Dp) -> Unit,
    onQualityEndChange: (Dp) -> Unit,
    onSuperResolutionEndChange: (Dp) -> Unit = {},
    onToggleFullscreen: () -> Unit,
) {
    val labelPaddingH = if (fullscreen) 8.dp else 4.dp
    val compactGap = if (fullscreen) 4.dp else 0.dp
    val wideGap = if (fullscreen) 6.dp else 0.dp

    if (!liveMode && episodesMenuItems.isNotEmpty()) {
        PlayerBottomMenuControl(
            text = "选集",
            menuOpen = activeMenu == PlayerPopupMenu.EPISODES,
            onOpen = { onOpenMenu(PlayerPopupMenu.EPISODES) },
            onDismiss = onDismissMenu,
            fullscreen = fullscreen,
            items = episodesMenuItems,
            maxHeight = 350.dp,
            stageCoords = stageCoords,
            onAnchorEndChange = onEpisodesEndChange,
            modifier = Modifier.padding(start = compactGap),
            horizontalPadding = labelPaddingH,
        )
    }
    if (subtitleLabel != null) {
        PlayerBottomMenuControl(
            text = subtitleLabel,
            menuOpen = activeMenu == PlayerPopupMenu.SUBTITLE,
            onOpen = { onOpenMenu(PlayerPopupMenu.SUBTITLE) },
            onDismiss = onDismissMenu,
            fullscreen = fullscreen,
            items = subtitleMenuItems,
            stageCoords = stageCoords,
            onAnchorEndChange = onSubtitleEndChange,
            modifier = Modifier.padding(start = compactGap),
            horizontalPadding = labelPaddingH,
        )
    }
    if (!liveMode) {
        PlayerBottomMenuControl(
            text = speedLabel(speed),
            menuOpen = activeMenu == PlayerPopupMenu.SPEED,
            onOpen = { onOpenMenu(PlayerPopupMenu.SPEED) },
            onDismiss = onDismissMenu,
            fullscreen = fullscreen,
            items = speedMenuItems,
            headerContent = { SpeedLockMenuRow(locked = speedLocked, onToggleLock = onToggleSpeedLock) },
            stageCoords = stageCoords,
            onAnchorEndChange = onSpeedEndChange,
            modifier = Modifier.padding(start = wideGap),
            horizontalPadding = labelPaddingH,
        )
    } else {
        if (onSelectLine != null) {
            ControlLabel(
                text = "线路",
                onClick = onSelectLine,
                modifier = Modifier.padding(start = compactGap),
                horizontalPadding = labelPaddingH,
            )
        }
        if (onSuperChatsClick != null) {
            PlayerSuperChatButton(count = superChatCount, onClick = onSuperChatsClick)
        }
    }
    PlayerBottomMenuControl(
        text = qualityLabel ?: "清晰度",
        menuOpen = activeMenu == PlayerPopupMenu.QUALITY && qualityMenuItems.isNotEmpty(),
        onOpen = { if (qualityMenuItems.isNotEmpty()) onOpenMenu(PlayerPopupMenu.QUALITY) },
        onDismiss = onDismissMenu,
        fullscreen = fullscreen,
        items = qualityMenuItems,
        stageCoords = stageCoords,
        onAnchorEndChange = onQualityEndChange,
        modifier = Modifier.padding(start = wideGap),
        horizontalPadding = labelPaddingH,
    )
    if (superResolutionEnabled) {
        val density = LocalDensity.current
        Box(
            modifier = Modifier.onGloballyPositioned { coords ->
                val stage = stageCoords() ?: return@onGloballyPositioned
                if (stage.isAttached && coords.isAttached) {
                    val box = stage.localBoundingBoxOf(coords)
                    onSuperResolutionEndChange(with(density) { (stage.size.width - box.right).coerceAtLeast(0f).toDp() })
                }
            },
        ) {
            PlayerIconButton(
                icon = SuperResolutionIcon,
                label = "视频超分 $superResolutionModeLabel",
                onClick = { onOpenMenu(PlayerPopupMenu.SUPER_RESOLUTION) },
                tint = if (activeMenu == PlayerPopupMenu.SUPER_RESOLUTION || superResolutionActive) {
                    COUITheme.colorScheme.primary
                } else {
                    Color.White
                },
                buttonSize = if (fullscreen) 40.dp else 36.dp,
                iconPadding = if (fullscreen) 9.dp else 7.dp,
            )
            if (!fullscreen) {
                CouiPopupMenu(
                    show = activeMenu == PlayerPopupMenu.SUPER_RESOLUTION,
                    onDismiss = onDismissMenu,
                    items = superResolutionMenuItems,
                    alignment = PopupPositionProvider.Align.End,
                )
            }
        }
    }
    PlayerIconButton(
        icon = if (fullscreen) FullscreenExitIcon else FullscreenIcon,
        label = if (fullscreen) "退出全屏" else "全屏",
        onClick = onToggleFullscreen,
        buttonSize = if (fullscreen) 40.dp else 36.dp,
        iconPadding = if (fullscreen) 9.dp else 7.dp,
    )
}

@Composable
internal fun PlayerStagePopupMenus(
    activeMenu: PlayerPopupMenu,
    lastBottomMenu: PlayerPopupMenu,
    onDismiss: () -> Unit,
    hdrVideo: Boolean,
    menuBackdrop: LayerBackdrop,
    horizontalBarPad: Dp,
    portraitFullscreen: Boolean = false,
    portraitTopPad: Dp = 0.dp,
    onHideControls: () -> Unit,
    playbackEndMode: PlaybackEndMode,
    onSelectPlaybackEndMode: ((PlaybackEndMode) -> Unit)?,
    onShare: (() -> Unit)?,
    onCast: (() -> Unit)? = null,
    onDownload: (() -> Unit)? = null,
    onSelectLine: (() -> Unit)? = null,
    activeCdnId: String? = null,
    onSelectCdn: ((String) -> Unit)? = null,
    cdnSpeedTest: CdnSpeedTestState? = null,
    audioOnly: Boolean = false,
    onToggleAudioOnly: (() -> Unit)? = null,
    onReportVideo: (() -> Unit)? = null,
    onSubmitSponsor: (() -> Unit)? = null,
    onShowStats: () -> Unit,
    onOpenTopBarSettings: (() -> Unit)? = null,
    sleepTimerSummary: String? = null,
    onOpenSleepTimer: (() -> Unit)? = null,
    detailAutoPlay: Boolean = true,
    onToggleDetailAutoPlay: (() -> Unit)? = null,
    resizeMode: VideoResizeMode = VideoResizeMode.FIT,
    onSelectResizeMode: ((VideoResizeMode) -> Unit)? = null,
    episodesMenuItems: List<CouiMenuItem>,
    speedMenuItems: List<CouiMenuItem>,
    qualityMenuItems: List<CouiMenuItem>,
    subtitleMenuItems: List<CouiMenuItem>,
    superResolutionMenuItems: List<CouiMenuItem> = emptyList(),
    episodesEndMargin: Dp,
    speedEndMargin: Dp,
    qualityEndMargin: Dp,
    subtitleEndMargin: Dp,
    superResolutionEndMargin: Dp = 64.dp,
    speedLocked: Boolean,
    onToggleSpeedLock: () -> Unit,
) {
    CompositionLocalProvider(
        LocalBackdrop provides if (BlurEffectsEnabled && !hdrVideo) menuBackdrop else null,
    ) {
        val stageMoreItems = rememberPlayerMoreMenuItems(
            playbackEndMode = playbackEndMode, onSelectPlaybackEndMode = onSelectPlaybackEndMode,
            onShare = onShare,
            onCast = onCast?.let { open -> { onHideControls(); open() } },
            onDownload = onDownload?.let { open -> { onHideControls(); open() } },
            onSelectLine = onSelectLine?.let { open -> { onHideControls(); open() } },
            activeCdnId = activeCdnId,
            onSelectCdn = onSelectCdn,
            cdnSpeedTest = cdnSpeedTest,
            audioOnly = audioOnly, onToggleAudioOnly = onToggleAudioOnly,
            onReportVideo = onReportVideo?.let { open -> { onHideControls(); open() } },
            onSubmitSponsor = onSubmitSponsor?.let { open -> { onHideControls(); open() } },
            onShowStats = onShowStats,
            onOpenTopBarSettings = onOpenTopBarSettings?.let { open -> { onHideControls(); open() } },
            sleepTimerSummary = sleepTimerSummary,
            onOpenSleepTimer = onOpenSleepTimer?.let { open -> { onHideControls(); open() } },
            detailAutoPlay = detailAutoPlay,
            onToggleDetailAutoPlay = onToggleDetailAutoPlay,
            resizeMode = resizeMode,
            onSelectResizeMode = onSelectResizeMode,
        )
        val screenHeight = LocalScreenConfig.current.screenHeightDp.dp
        val moreTopMargin = if (portraitFullscreen) portraitTopPad + 54.dp else 54.dp
        val moreMaxHeight = if (portraitFullscreen) (screenHeight - moreTopMargin - 88.dp).coerceIn(350.dp, 680.dp) else 350.dp
        val bottomMenuMaxHeight = if (portraitFullscreen) (screenHeight - portraitTopPad - 120.dp).coerceIn(350.dp, 560.dp) else 350.dp
        CouiStagePopupMenu(
            show = activeMenu == PlayerPopupMenu.MORE,
            onDismiss = onDismiss,
            topMargin = moreTopMargin,
            endMargin = horizontalBarPad,
            maxHeight = moreMaxHeight,
            items = stageMoreItems,
        )
        val bottomMenuShown = activeMenu == PlayerPopupMenu.EPISODES ||
            activeMenu == PlayerPopupMenu.SPEED ||
            activeMenu == PlayerPopupMenu.QUALITY ||
            activeMenu == PlayerPopupMenu.SUBTITLE ||
            activeMenu == PlayerPopupMenu.SUPER_RESOLUTION
        val shownMenu = if (bottomMenuShown) activeMenu else lastBottomMenu
        CouiStagePopupMenu(
            show = bottomMenuShown,
            onDismiss = onDismiss,
            items = when (shownMenu) {
                PlayerPopupMenu.EPISODES -> episodesMenuItems
                PlayerPopupMenu.SPEED -> speedMenuItems
                PlayerPopupMenu.QUALITY -> qualityMenuItems
                PlayerPopupMenu.SUPER_RESOLUTION -> superResolutionMenuItems
                else -> subtitleMenuItems
            },
            alignment = Alignment.BottomEnd,
            bottomMargin = 48.dp,
            maxHeight = bottomMenuMaxHeight,
            endMargin = when (shownMenu) {
                PlayerPopupMenu.EPISODES -> episodesEndMargin
                PlayerPopupMenu.SPEED -> speedEndMargin
                PlayerPopupMenu.QUALITY -> qualityEndMargin
                PlayerPopupMenu.SUPER_RESOLUTION -> superResolutionEndMargin
                else -> subtitleEndMargin
            },
            headerContent = if (shownMenu == PlayerPopupMenu.SPEED) {
                { SpeedLockMenuRow(locked = speedLocked, onToggleLock = onToggleSpeedLock) }
            } else {
                null
            },
        )
    }
}

internal fun speedLabel(speed: Float): String {
    val quarter = kotlin.math.round(speed * 4f).toInt()
    if (kotlin.math.abs(speed - quarter / 4f) >= 0.01f) return "${speed}x"
    return when (quarter % 4) {
        0 -> "${quarter / 4}.0x"
        2 -> "${quarter / 4}.5x"
        else -> "${quarter / 4}.${(quarter % 4) * 25}x"
    }
}
