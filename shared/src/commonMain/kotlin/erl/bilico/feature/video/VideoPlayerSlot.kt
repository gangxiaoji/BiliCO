package erl.bilico.feature.video

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import erl.bilico.data.model.VideoEpisode
import erl.bilico.data.settings.GestureStepSettings
import erl.bilico.data.settings.PlayerLoadingStyle
import erl.bilico.data.util.Formatters
import erl.bilico.di.AppContainer
import erl.bilico.platform.LocalPlatformContext
import erl.bilico.player.BiliPlayer
import erl.bilico.ui.BlurEffectsEnabled
import erl.bilico.ui.NavState
import erl.bilico.ui.Route
import erl.bilico.ui.components.PlayerCoverBackdrop
import erl.bilico.ui.layerBackdropIf
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.blur.Backdrop
import io.github.suqi8.coui.kmp.blur.LocalBackdrop
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Music
import io.github.suqi8.coui.kmp.squircle.SquircleShape

@Composable
internal fun BoxScope.VideoPlayerSlot(
    player: BiliPlayer,
    clock: VideoPlaybackClock,
    state: VideoUiState,
    container: AppContainer,
    viewModel: VideoViewModel,
    nav: NavState,
    bvid: String,
    fullscreen: Boolean,
    portraitFullscreen: Boolean,
    inPipMode: Boolean,
    isPlaying: Boolean,
    isBuffering: Boolean,
    playerError: String?,
    message: String?,
    hdrVideo: Boolean,
    speed: Float,
    speedLocked: Boolean,
    longPressSpeed: LongPressSpeedController?,
    onSelectSpeed: (Float) -> Unit,
    onToggleSpeedLock: () -> Unit,
    danmakuEnabled: Boolean,
    onOpenDanmakuSettings: () -> Unit,
    subtitleController: SubtitleController,
    danmakuController: DanmakuController,
    sponsorController: SponsorBlockController,
    danmakuDraft: String,
    onDanmakuDraftChange: (String) -> Unit,
    onSendDanmaku: () -> Unit,
    onSelectPart: (Int) -> Unit,
    onSelectEpisode: (VideoEpisode) -> Unit,
    danmakuSettingsDialogVisible: Boolean,
    onDismissDanmakuSettings: () -> Unit,
    sponsorSubmitDialog: (@Composable (Boolean) -> Unit)?,
    onSubmitSponsor: (() -> Unit)?,
    castDialog: (@Composable (Boolean) -> Unit)? = null,
    onCast: (() -> Unit)? = null,
    downloadDialog: (@Composable (Boolean) -> Unit)? = null,
    onDownload: (() -> Unit)? = null,
    reportVideoDialog: (@Composable (Boolean) -> Unit)? = null,
    onReportVideo: (() -> Unit)? = null,
    onFullscreenChange: (Boolean) -> Unit,
    onEnterPip: (() -> Unit)?,
    autoNextController: AutoNextRecommendController? = null,
    showAutoNextInPlayer: Boolean = true,
    coverUrl: String = "",
    audioOnly: Boolean = false,
    onToggleAudioOnly: (() -> Unit)? = null,
    onExitAudioOnly: (() -> Unit)? = null,
) {
    val context = LocalPlatformContext.current
    val scope = rememberCoroutineScope()
    val captureStageBackdrop = BlurEffectsEnabled && fullscreen && !hdrVideo
    val stageBackdropActive = captureStageBackdrop && (
        danmakuSettingsDialogVisible ||
            sponsorSubmitDialog != null ||
            castDialog != null ||
            downloadDialog != null ||
            reportVideoDialog != null
        )
    val stageBackdrop = rememberStageVideoBackdrop(
        player = player,
        active = stageBackdropActive,
        isPlaying = isPlaying,
    )

    val danmakuSettings by container.settings.danmakuSettings.collectAsStateWithLifecycle()
    val gestureHaptic by container.settings.gestureHaptic.collectAsStateWithLifecycle()
    val adjustableLongPressSpeed by container.settings.adjustableLongPressSpeed.collectAsStateWithLifecycle()
    val swipeDownLockLongPressSpeed by container.settings.swipeDownLockLongPressSpeed.collectAsStateWithLifecycle()
    val gestureVolBright by container.settings.gestureVolumeBrightness.collectAsStateWithLifecycle()
    val gestureStep by container.settings.gestureStep.collectAsStateWithLifecycle()
    val doubleTapSeek by container.settings.doubleTapSeek.collectAsStateWithLifecycle()
    val doubleTapSeekSeconds by container.settings.doubleTapSeekSeconds.collectAsStateWithLifecycle()
    val superResolution by container.settings.superResolution.collectAsStateWithLifecycle()
    val fullscreenGestureHint by container.settings.fullscreenGestureHint.collectAsStateWithLifecycle()
    val playerConicLight by container.settings.playerConicLight.collectAsStateWithLifecycle()
    val sponsorBlockEnabled by container.settings.sponsorBlockEnabled.collectAsStateWithLifecycle()
    val sponsorSkipMode by container.settings.sponsorSkipMode.collectAsStateWithLifecycle()
    val sponsorCategories by container.settings.sponsorCategories.collectAsStateWithLifecycle()
    val playbackEndMode by container.settings.playbackEndMode.collectAsStateWithLifecycle()
    val cdnOption by container.settings.cdnOption.collectAsStateWithLifecycle()
    val topBarLayoutFullscreen by container.settings.playerTopBar.fullscreen.collectAsStateWithLifecycle()
    val topBarLayoutPortrait by container.settings.playerTopBar.portrait.collectAsStateWithLifecycle()

    val returnHome = LocalStageReturnHome.current ?: { nav.popToMain() }
    val episodesMenuItems = rememberEpisodesMenuItems(
        detail = state.detail,
        selectedCid = state.selectedCid,
        onSelectPart = onSelectPart,
        onSelectEpisode = onSelectEpisode,
    )
    val seekPreview = rememberSeekPreviewController(
        repository = container.video,
        bvid = if (state.offlineMode) "" else bvid,
        cid = state.selectedCid,
    )

    LaunchedEffect(player, superResolution.activeMode) {
        player.setSuperResolutionMode(superResolution.activeMode.id)
    }

    VideoPlayer(
        player = player,
        title = state.detail?.title.orEmpty(),
        isPlaying = isPlaying,
        positionMs = 0L,
        durationMs = clock.durationMs.takeIf { it > 0L } ?: state.source?.durationMs ?: 0L,
        bufferedMs = 0L,
        positionMsProvider = { clock.positionMs },
        bufferedMsProvider = { clock.bufferedMs },
        isBuffering = state.isPlaybackLoading || isBuffering,
        errorMessage = state.playbackError ?: playerError,
        qualityLabel = if (audioOnly) "纯音频" else state.qualityLabel(),
        source = state.source,
        hdrVideo = hdrVideo,
        speed = speed,
        fullscreen = fullscreen,
        portraitFullscreen = portraitFullscreen,
        onPlayPause = { player.togglePlaybackOrReplay { clock.seekTo(player, 0L) } },
        onSeek = { clock.seekTo(player, it) },
        onToggleFullscreen = { onFullscreenChange(!fullscreen) },
        onFullscreenChange = onFullscreenChange,
        hapticEnabled = gestureHaptic,
        volumeBrightnessEnabled = gestureVolBright,
        fullscreenHintEnabled = fullscreenGestureHint,
        stepSettings = gestureStep,
        doubleTapSeekEnabled = doubleTapSeek,
        doubleTapSeekSeconds = doubleTapSeekSeconds,
        conicLightEnabled = playerConicLight,
        qualities = state.source?.qualities.orEmpty(),
        activeQuality = state.activeQuality,
        onSelectQuality = { qn ->
            if (audioOnly) onExitAudioOnly?.invoke()
            viewModel.selectQuality(qn, player.currentPosition)
        },
        speedLocked = speedLocked,
        onToggleSpeedLock = onToggleSpeedLock,
        onSelectSpeed = onSelectSpeed,
        topBarLayoutFullscreen = topBarLayoutFullscreen,
        topBarLayoutPortrait = topBarLayoutPortrait,
        onToggleTopBarItem = container.settings.playerTopBar::setVisible,
        onMoveTopBarItem = container.settings.playerTopBar::moveItem,
        onBack = { if (fullscreen) onFullscreenChange(false) else nav.pop() },
        onRetry = viewModel::load,
        modifier = Modifier
            .fillMaxSize()
            .layerBackdropIf(captureStageBackdrop, stageBackdrop),
        inPipMode = inPipMode,
        danmakuEnabled = danmakuEnabled,
        onToggleDanmaku = { container.settings.setDanmakuEnabled(!danmakuEnabled) },
        onDanmakuSettingsClick = onOpenDanmakuSettings,
        subtitleLabel = subtitleController.buttonLabel,
        subtitleTracks = subtitleController.tracks,
        selectedSubtitleKey = subtitleController.selectedTrackKey,
        onSelectSubtitle = subtitleController::selectTrack,
        onEnterPip = onEnterPip,
        onHome = returnHome,
        audioOnly = audioOnly,
        onToggleAudioOnly = onToggleAudioOnly,
        audioOnlyOverlay = {
            VideoAudioOnlyOverlay(
                coverUrl = coverUrl.ifBlank { state.detail?.cover.orEmpty() },
                subtitle = state.detail?.upName.orEmpty(),
            )
        },
        onWatchLater = viewModel::addToWatchLater,
        playbackEndMode = playbackEndMode,
        onSelectPlaybackEndMode = container.settings::setPlaybackEndMode,
        onShare = { shareVideo(context, state.detail?.title.orEmpty(), bvid) },
        onCast = onCast,
        onDownload = onDownload,
        activeCdnId = cdnOption,
        onSelectCdn = if (state.offlineMode) null else { cdnId -> viewModel.selectCdn(cdnId, player.currentPosition) },
        onReportVideo = onReportVideo,
        longPressSpeed = longPressSpeed,
        longPressSpeedMode = resolveLongPressSpeedMode(
            adjustableLongPressSpeed,
            swipeDownLockLongPressSpeed,
        ),
        chapters = subtitleController.chapters,
        episodesMenuItems = episodesMenuItems,
        sponsorSegments = if (sponsorBlockEnabled) {
            sponsorController.segments.filter { it.category.id in sponsorCategories }
        } else {
            emptyList()
        },
        onSubmitSponsor = onSubmitSponsor,
        onJumpSponsorSegment = { segment -> sponsorController.jumpToSegment(player, segment) },
        sponsorOverlay = { bottomPad, startPad ->
            if (sponsorBlockEnabled && sponsorSkipMode >= 0) {
                SponsorBlockPromptOverlay(
                    undoNotice = sponsorController.undoNotice,
                    promptSegment = sponsorController.promptSegment,
                    poiSegment = sponsorController.poiSegment,
                    poiRemainingSeconds = sponsorController.poiRemainingSeconds,
                    bottomPad = bottomPad,
                    startPad = startPad,
                    onUndoSkip = { sponsorController.undoSkip(player) },
                    onSkipPrompt = { sponsorController.skipPromptSegment(player) },
                    onDismissPrompt = { sponsorController.dismissPromptSegment() },
                    onJumpPoi = { sponsorController.jumpToPoi(player) },
                    onDismissPoi = { sponsorController.dismissPoi() },
                )
            }
        },
        autoNextOverlay = { bottomPad, endPad ->
            if (autoNextController != null) {
                AutoNextRecommendOverlay(
                    target = autoNextController.target,
                    visible = showAutoNextInPlayer,
                    remainingSeconds = autoNextController.remainingSeconds,
                    totalSeconds = autoNextController.totalSeconds,
                    fullscreen = fullscreen,
                    bottomPad = bottomPad,
                    endPad = endPad,
                    onPlayNow = autoNextController::playNow,
                    onDismiss = autoNextController::cancel,
                )
            }
        },
        subtitleOverlay = { chromeVisible ->
            SubtitleOverlay(
                cues = subtitleController.cues,
                positionMs = 0L,
                positionMsProvider = { clock.positionMs },
                fullscreen = fullscreen,
                controlsVisible = chromeVisible,
                inPip = inPipMode,
                modifier = Modifier.fillMaxSize(),
            )
        },
        danmakuComposer = { onFocusChange ->
            FullscreenDanmakuComposer(
                draft = danmakuDraft,
                onDraftChange = onDanmakuDraftChange,
                onSend = onSendDanmaku,
                onFocusChange = onFocusChange,
            )
        },
        overlay = {
            DanmakuStageOverlay(
                player = player,
                items = danmakuController.items,
                isPlaying = isPlaying,
                settings = danmakuSettings,
                modifier = Modifier.fillMaxSize(),
                fullscreen = fullscreen,
            )
        },
        danmakuActions = rememberDanmakuActions(
            aid = state.detail?.aid ?: 0L,
            cid = state.selectedCid,
            fullscreen = fullscreen,
            positionMs = { player.currentPosition.coerceAtLeast(0L) },
            isLoggedIn = { container.session.isLoggedIn() },
            repository = container.danmaku,
            controller = danmakuController,
            scope = scope,
            onShowMessage = viewModel::showMessage,
            onShowLoginHint = viewModel::showLoginHint,
        ),
        seekPreview = seekPreview,
        coverUrl = coverUrl.ifBlank { state.detail?.cover.orEmpty() },
        coverKey = bvid,
    )

    if (fullscreen) {
        VideoMessageToast(message = message, inPipMode = inPipMode, inFullscreen = true)
        CompositionLocalProvider(
            LocalBackdrop provides if (BlurEffectsEnabled && !hdrVideo) stageBackdrop else null,
        ) {
            VideoScreenDialogs(
                coinDialogVisible = false,
                coined = state.coined,
                onSelectCoin = {},
                onDismissCoin = {},
                favoriteFolders = null,
                onConfirmFavorite = { _, _, _ -> },
                onDismissFavorite = {},
                danmakuSettingsDialogVisible = danmakuSettingsDialogVisible,
                danmakuSettings = danmakuSettings,
                settingsRepository = container.settings,
                onDismissDanmakuSettings = onDismissDanmakuSettings,
                sponsorSubmitDialog = sponsorSubmitDialog,
                castDialog = castDialog,
                downloadDialog = downloadDialog,
                reportVideoDialog = reportVideoDialog,
                inlineInStage = true,
            )
        }
    }
}

@Composable
internal fun VideoAudioOnlyOverlay(
    coverUrl: String,
    subtitle: String = "",
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0E1015)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 24.dp),
        ) {
            if (coverUrl.isNotBlank()) {
                AsyncImage(
                    model = Formatters.sizedImageUrl(coverUrl, 240, 150),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(width = 88.dp, height = 56.dp)
                        .clip(SquircleShape(12.dp)),
                )
            } else {
                Icon(
                    imageVector = COUIIcons.Music,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(34.dp),
                )
            }
            Text(
                text = "黑听中 · 仅加载音频",
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = listOfNotNull(
                    subtitle.takeIf { it.isNotBlank() },
                    "点击屏幕可在右上角退出黑听",
                ).joinToString(" · "),
                color = Color.White.copy(alpha = 0.65f),
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
internal fun EmptyVideoPlayerSlot(
    coverUrl: String = "",
    loadingStyle: PlayerLoadingStyle = PlayerLoadingStyle.ACCENT_RING,
    modifier: Modifier = Modifier.fillMaxSize(),
) {
    if (loadingStyle == PlayerLoadingStyle.COVER_DISSOLVE && coverUrl.isNotBlank()) {
        PlayerCoverBackdrop(coverUrl = coverUrl, modifier = modifier)
    } else {
        Box(modifier.background(Color.Black))
    }
}

@Composable
internal fun VideoCollapsedBarSlot(
    player: BiliPlayer?,
    isPlaying: Boolean,
    container: AppContainer,
    nav: NavState,
    bvid: String,
    state: VideoUiState,
    backdrop: Backdrop?,
    clock: VideoPlaybackClock? = null,
    onCast: (() -> Unit)? = null,
    onDownload: (() -> Unit)? = null,
    onReportVideo: (() -> Unit)? = null,
) {
    val context = LocalPlatformContext.current
    val slotHeight = LocalPortraitSlotHeight.current
    val returnHome = LocalStageReturnHome.current ?: { nav.popToMain() }
    val playbackEndMode by container.settings.playbackEndMode.collectAsStateWithLifecycle()
    CollapsedVideoBar(
        isPlaying = isPlaying,
        onBack = { nav.pop() },
        onHome = returnHome,
        onPlayPause = {
            val p = player ?: return@CollapsedVideoBar
            p.togglePlaybackOrReplay { clock?.seekTo(p, 0L) }
        },
        onExpand = { slotHeight.floatValue = 0f },
        playbackEndMode = playbackEndMode,
        onSelectPlaybackEndMode = container.settings::setPlaybackEndMode,
        onShare = { shareVideo(context, state.detail?.title.orEmpty(), bvid) },
        onCast = onCast,
        onDownload = onDownload,
        onReportVideo = onReportVideo,
        backdrop = backdrop,
    )
}
