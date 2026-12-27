package erl.bilico.feature.video

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import erl.bilico.data.model.FavoriteFolder
import erl.bilico.data.model.SponsorCategory
import erl.bilico.data.model.VideoEpisode
import erl.bilico.data.model.isHdr
import erl.bilico.data.settings.LandscapeSplitLayout
import erl.bilico.data.util.VideoAspectCache
import erl.bilico.di.AppContainer
import erl.bilico.feature.comment.ReplyThreadController
import erl.bilico.feature.feed.shareVideo
import erl.bilico.platform.LocalPlatformContext
import erl.bilico.platform.LocalScreenConfig
import erl.bilico.platform.PlatformBackHandler
import erl.bilico.platform.canEnterPip
import erl.bilico.platform.enterPipNow
import erl.bilico.platform.uptimeMillis
import erl.bilico.player.LocalInPipMode
import erl.bilico.player.PlaybackBridge
import erl.bilico.player.PlayerStates
import erl.bilico.player.buildConfiguredBiliPlayer
import erl.bilico.player.hasPlayIntent
import erl.bilico.player.parkPlaybackPlayer
import erl.bilico.player.rememberPlaybackPlayer
import erl.bilico.ui.LocalNavEntry
import erl.bilico.ui.LocalRouteIsTop
import erl.bilico.ui.LocalRouteMinimized
import erl.bilico.ui.LocalRouteTransition
import erl.bilico.ui.LocalVerticalRailActive
import erl.bilico.ui.NavState
import erl.bilico.ui.Route
import erl.bilico.ui.PublishVerticalRailTopButtons
import erl.bilico.ui.VerticalRailButton
import erl.bilico.ui.backRailButton
import erl.bilico.ui.isPlayback
import erl.bilico.ui.components.LocalCommentSeek
import erl.bilico.ui.components.SPONSOR_BADGE_CONFIRMED
import erl.bilico.ui.components.SPONSOR_BADGE_TEXT
import erl.bilico.ui.pageContainerColor
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Download
import io.github.suqi8.coui.kmp.icon.extended.Playlist
import io.github.suqi8.coui.kmp.icon.extended.ScreenMirroring
import io.github.suqi8.coui.kmp.icon.extended.Send
import io.github.suqi8.coui.kmp.icon.extended.Share
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
fun VideoScreen(
    container: AppContainer,
    nav: NavState,
    bvid: String,
    startPositionMs: Long = 0L,
    initialCid: Long = 0L,
    commentRootId: Long = 0L,
    commentTargetId: Long = 0L,
    commentMatchAuthor: String = "",
    commentMatchText: String = "",
    commentMatchMid: Long = 0L,
    offline: Boolean = false,
    promoted: Boolean = false,
    cover: String = "",
    initialAspect: Float = 0f,
) {
    val routeTransition = LocalRouteTransition.current
    val isMinimized = LocalRouteMinimized.current
    var stageReady by remember {
        mutableStateOf(
            routeTransition == null ||
                (!routeTransition.exiting() && routeTransition.progress() >= 0.999f),
        )
    }
    var playerReady by remember { mutableStateOf(stageReady) }
    var blurSettled by remember { mutableStateOf(stageReady) }
    var adjacentReady by remember { mutableStateOf(false) }
    if (routeTransition != null && !stageReady) {
        LaunchedEffect(routeTransition) {
            snapshotFlow { !routeTransition.exiting() && routeTransition.progress() >= 0.999f }
                .first { it }
            stageReady = true
        }
    }
    LaunchedEffect(stageReady) {
        if (stageReady) {
            if (!playerReady) {
                repeat(2) { withFrameNanos { } }
                playerReady = true
            }
            if (!blurSettled) {
                repeat(2) { withFrameNanos { } }
                blurSettled = true
            }
        } else {
            playerReady = false
            blurSettled = false
            adjacentReady = false
        }
    }
    LaunchedEffect(blurSettled, routeTransition) {
        if (!blurSettled) {
            adjacentReady = false
            return@LaunchedEffect
        }
        delay(1200L)
        if (routeTransition == null || (!routeTransition.exiting() && routeTransition.progress() >= 0.999f)) {
            adjacentReady = true
        }
    }
    val blurActive by remember(routeTransition) {
        derivedStateOf {
            blurSettled &&
                (routeTransition == null || routeTransition.progress() >= 0.999f || routeTransition.exiting())
        }
    }

    val playbackEntry = LocalNavEntry.current
    val routeViewModelOwner = playbackEntry?.viewModelStoreOwner ?: checkNotNull(LocalViewModelStoreOwner.current)
    val viewModel: VideoViewModel = viewModel(
        key = "video",
        viewModelStoreOwner = routeViewModelOwner,
    ) {
        VideoViewModel(
            container.video, container.downloads, container.heartbeat,
            container.interactions, container.session, container.settings,
            bvid, startPositionMs, initialCid, offline, container.spaceLastPlayed,
        )
    }
    val stateFlow = remember(viewModel, stageReady, isMinimized) {
        if (stageReady || isMinimized) viewModel.state else MutableStateFlow(viewModel.state.value)
    }
    val currentState by stateFlow.collectAsStateWithLifecycle()
    var cachedUiState by remember(bvid) { mutableStateOf<VideoUiState?>(null) }
    var savedPositionMs by remember(bvid) { mutableLongStateOf(startPositionMs) }
    if ((stageReady || isMinimized) && viewModel.currentBvid == bvid && currentState.detail != null) {
        SideEffect {
            cachedUiState = currentState.copy(
                source = null,
                isPlaybackLoading = false,
                playbackError = null,
            )
        }
    }
    val liveState = if (viewModel.currentBvid == bvid) currentState
    else cachedUiState ?: VideoUiState(resumePositionMs = savedPositionMs)

    val danmakuEnabled by container.settings.danmakuEnabled.collectAsStateWithLifecycle()
    val darkMode by container.settings.darkMode.collectAsStateWithLifecycle()
    val longPressSpeedPercent by container.settings.longPressSpeed.collectAsStateWithLifecycle()
    val autoRotateMode by container.settings.autoRotateMode.collectAsStateWithLifecycle()
    val speedLocked by container.settings.speedLocked.collectAsStateWithLifecycle()
    val lockedSpeed by container.settings.lockedSpeed.collectAsStateWithLifecycle()
    val showVideoDislike by container.settings.showVideoDislike.collectAsStateWithLifecycle()
    val detailChapterThumbnails by container.settings.detailChapterThumbnails.collectAsStateWithLifecycle()
    val sponsorBadgeEnabled by container.settings.sponsorBadgeEnabled.collectAsStateWithLifecycle()
    val promotionBadgeEnabled by container.settings.promotionBadgeEnabled.collectAsStateWithLifecycle()
    val landscapeSplitLayout by container.settings.landscapeSplitLayout.collectAsStateWithLifecycle()
    val duoRailFullscreen by container.settings.duoVideoRailFullscreen.collectAsStateWithLifecycle()
    val duoRailShare by container.settings.duoVideoRailShare.collectAsStateWithLifecycle()
    val duoRailQueue by container.settings.duoVideoRailQueue.collectAsStateWithLifecycle()
    val duoRailDownload by container.settings.duoVideoRailDownload.collectAsStateWithLifecycle()
    val portraitVideoSplitLayout by container.settings.portraitVideoSplitLayout.collectAsStateWithLifecycle()
    val playerLoadingStyle by container.settings.playerLoadingStyle.collectAsStateWithLifecycle()
    val inPipMode = LocalInPipMode.current

    val scope = rememberCoroutineScope()
    val danmakuController = remember { DanmakuController(container.danmaku, scope, container.blocks.snapshot) }
    val subtitleController = remember { SubtitleController(container.subtitles, scope) }
    val sponsorController = remember { SponsorBlockController(container.sponsorBlock, scope) }
    val clock = remember { VideoPlaybackClock() }

    val state = rememberEnterState(bvid, liveState, stageReady)
    val resolvedCoverUrl = cover.ifBlank { state.detail?.cover.orEmpty() }

    val context = LocalPlatformContext.current
    val isTop = LocalRouteIsTop.current
    val otherVideoExiting = playbackEntry != null && nav.stack.any {
        it !== playbackEntry && it.route.isPlayback() && it.exiting
    }
    val staysInOrb = isMinimized || playbackEntry?.minimizingToOrb == true
    val isActiveRoute = isTop || staysInOrb
    val player = if (playerReady || isMinimized) rememberPlaybackPlayer("video") { buildConfiguredBiliPlayer(context) } else null
    DisposableEffect(playbackEntry) {
        playbackEntry?.onDiscard = {
            val hasOtherVideo = nav.stack.any { it !== playbackEntry && it.route is Route.Video } ||
                (nav.minimizedEntry != null && nav.minimizedEntry !== playbackEntry && nav.minimizedEntry?.route is Route.Video)
            if (!hasOtherVideo) {
                parkPlaybackPlayer("video")
            }
        }
        onDispose { }
    }
    if (isTop && !otherVideoExiting && player != null) {
        PlaybackBridge.suppressStaleFrameForRoute(player, bvid)
    }
    LaunchedEffect(isTop, otherVideoExiting, player, bvid) {
        if (!isTop || otherVideoExiting || player == null) return@LaunchedEffect
        PlaybackBridge.resetPlayerIfSwitchingRoute(player, bvid)
    }
    LaunchedEffect(isTop, stageReady, isMinimized, otherVideoExiting, bvid, startPositionMs, initialCid, offline) {
        if (!isTop || (!stageReady && !isMinimized) || otherVideoExiting) return@LaunchedEffect
        if (nav.minimizedEntry?.route is Route.Video) {
            nav.dismissMinimized(pausePlayback = false)
        }
        val cached = cachedUiState
        if (viewModel.currentBvid != bvid) {
            player?.let { PlaybackBridge.resetPlayerIfSwitchingRoute(it, bvid) }
            PlaybackBridge.activeMediaId = ""
            viewModel.switchTo(
                bvid = bvid,
                startPositionMs = if (cached != null) savedPositionMs else startPositionMs,
                initialCid = initialCid,
                offline = offline,
                cachedState = cached,
            )
        } else {
            viewModel.switchTo(bvid, startPositionMs, initialCid, offline = offline)
        }
    }

    val knownInitialAspect = remember(bvid, initialAspect) {
        VideoAspectCache.resolve(bvid, initialAspect)
    }
    var playerVideoAspect by remember(bvid, state.selectedCid) { mutableFloatStateOf(0f) }
    val effectiveVideoAspect = playerVideoAspect.takeIf { it > 0f }
        ?: state.detail?.aspectFor(state.selectedCid)?.takeIf { it > 0f }
        ?: state.source?.aspect?.takeIf { it > 0f }
        ?: knownInitialAspect.takeIf { it > 0f }
        ?: 0f
    var screenLocked by remember { mutableStateOf(false) }
    val fsController = rememberPlayerFullscreenController(
        videoAspect = effectiveVideoAspect,
        autoRotateMode = autoRotateMode,
        inPipMode = inPipMode || screenLocked,
        orientationEnabled = stageReady,
    )
    val fullscreen = fsController.fullscreen
    SideEffect { playbackEntry?.isFullscreen = fullscreen }
    DisposableEffect(playbackEntry) {
        onDispose { playbackEntry?.isFullscreen = false }
    }
    val deviceSide = fsController.deviceSide
    val applyFullscreen = fsController.applyFullscreen
    val onScreenLockedChange: (Boolean) -> Unit = { locked ->
        if (screenLocked && !locked && fullscreen && !inPipMode && deviceSide == 0) applyFullscreen(true)
        screenLocked = locked
    }
    val hasCommentTarget = commentRootId > 0L ||
        commentTargetId > 0L ||
        commentMatchText.isNotBlank() ||
        commentMatchAuthor.isNotBlank() ||
        commentMatchMid > 0L
    val detailPager = rememberPagerState(
        initialPage = if (hasCommentTarget) 1 else 0,
        pageCount = { DETAIL_PAGES.size },
    )
    val landscapeTabsPager = rememberPagerState(
        initialPage = if (hasCommentTarget) 1 else 0,
        pageCount = { 2 },
    )
    val infoListState = rememberLazyListState()
    val recommendListState = rememberLazyListState()
    val commentListState = rememberLazyListState()
    val replyThread = remember(bvid) { ReplyThreadController() }
    var commentComposeTrigger by remember(bvid) { mutableIntStateOf(0) }
    val replyListState = rememberLazyListState()
    var queueSheetVisible by remember { mutableStateOf(false) }
    var chapterDialogVisible by remember { mutableStateOf(false) }
    var danmakuSettingsDialogVisible by remember { mutableStateOf(false) }
    var sponsorSubmitVisible by remember { mutableStateOf(false) }
    var castDialogVisible by remember { mutableStateOf(false) }
    var downloadDialogVisible by remember { mutableStateOf(false) }
    var reportVideoVisible by remember { mutableStateOf(false) }
    var coinDialogVisible by remember { mutableStateOf(false) }
    var favoriteFolders by remember { mutableStateOf<List<FavoriteFolder>?>(null) }
    var audioOnly by rememberSaveable { mutableStateOf(false) }
    var speed by rememberSaveable {
        mutableFloatStateOf(if (speedLocked) lockedSpeed else 1f)
    }
    val longPressSpeed = rememberLongPressSpeedController(
        baseSpeed = speed,
        boostPercent = longPressSpeedPercent,
    )
    val onSelectSpeed: (Float) -> Unit = { value ->
        longPressSpeed.onActiveChange(false)
        speed = value
        if (speedLocked) container.settings.setLockedSpeed(value)
    }
    val onToggleSpeedLock: () -> Unit = {
        container.settings.setSpeedLock(!speedLocked, speed)
    }
    var danmakuComposing by rememberSaveable { mutableStateOf(false) }
    var danmakuDraft by rememberSaveable { mutableStateOf("") }

    val sendDanmaku: () -> Unit = {
        submitDanmaku(
            danmakuDraft, state.detail?.aid ?: 0L, state.selectedCid,
            player?.currentPosition?.coerceAtLeast(0L) ?: 0L, container, scope,
            viewModel, danmakuController, { player?.currentPosition?.coerceAtLeast(0L) },
        ) { danmakuDraft = ""; danmakuComposing = false }
    }

    val effectiveSpeed = longPressSpeed.effectiveSpeed
    var isPlaying by remember(player) { mutableStateOf(player?.isPlaying == true) }
    var playIntent by remember(player) { mutableStateOf(player?.hasPlayIntent == true) }
    var isBuffering by remember { mutableStateOf(false) }
    var playerError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(isTop, staysInOrb) {
        if (!isTop) {
            val position = player?.currentPosition?.coerceAtLeast(0L) ?: clock.positionMs
            if (position > 0L) {
                savedPositionMs = position
                viewModel.preserveResumePosition(position)
            }
            if (!staysInOrb) {
                if (playbackEntry?.exiting != true) {
                    isPlaying = false
                }
            }
            if (playbackEntry?.exiting != true) {
                isBuffering = false
                longPressSpeed.onActiveChange(false)
            }
        }
    }

    val playbackAttempts = remember(player) { player?.let { PlaybackAttempts(it) { effectiveSpeed } } }
    val (autoNextController, promptAutoNext) = rememberAutoNextRecommendController(
        bvid = bvid,
        selectedCid = state.selectedCid,
        isTop = isTop,
        inPipMode = inPipMode,
        container = container,
        onExecuteTarget = { target ->
            when (target) {
                is AutoNextTarget.Recommend -> nav.replaceTop(
                    Route.Video(
                        target.video.bvid,
                        0L,
                        cover = target.video.cover,
                        initialAspect = VideoAspectCache.resolve(target.video.bvid, target.video.aspect),
                    ),
                )
                is AutoNextTarget.Part -> {
                    if (viewModel.currentBvid == target.bvid) {
                        viewModel.playPartByCid(target.cid)
                    } else {
                        nav.replaceTop(
                            Route.Video(
                                target.bvid,
                                0L,
                                target.cid,
                                initialAspect = VideoAspectCache.resolve(target.bvid),
                            ),
                        )
                    }
                }
                is AutoNextTarget.Episode -> {
                    val detail = state.detail
                    val resolvedBvid = detail?.bvid?.ifBlank { bvid } ?: bvid
                    val currentCid = state.selectedCid.takeIf { it > 0L } ?: detail?.cid ?: 0L
                    if (target.episode.bvid == resolvedBvid) {
                        val targetCid = target.episode.cid.takeIf { it > 0L }
                            ?: detail?.pages?.firstOrNull()?.cid
                            ?: 0L
                        if (targetCid > 0L && targetCid != currentCid) {
                            viewModel.playPartByCid(targetCid)
                        }
                    } else {
                        nav.replaceTop(
                            Route.Video(
                                target.episode.bvid,
                                0L,
                                target.episode.cid,
                                initialAspect = VideoAspectCache.resolve(target.episode.bvid, target.episode.aspect),
                            ),
                        )
                    }
                }
                is AutoNextTarget.Queue -> {
                    val queueIndex = nav.playQueue.items.indexOfFirst { it.video.bvid == target.queued.video.bvid }
                    val next = if (queueIndex >= 0) nav.playQueue.jumpTo(queueIndex) else nav.playQueue.next()
                    val resolved = next ?: target.queued
                    nav.replaceTop(
                        Route.Video(
                            bvid = resolved.video.bvid,
                            startSec = resolved.startSec,
                            cover = resolved.video.cover,
                            initialAspect = VideoAspectCache.resolve(resolved.video.bvid, resolved.video.aspect),
                        ),
                    )
                }
            }
        },
    )

    val lineSwitchHintEnabled by container.settings.lineSwitchHint.collectAsStateWithLifecycle()
    var lineSwitchVisible by remember(bvid, state.selectedCid) { mutableStateOf(false) }
    var lineSwitchGeneration by remember(bvid, state.selectedCid) { mutableIntStateOf(0) }
    var lineSwitchCooldownUntil by remember(bvid, state.selectedCid) { mutableLongStateOf(0L) }
    val playbackUnhealthy = rememberPlaybackUnhealthy(
        player = player,
        enabled = lineSwitchHintEnabled,
        active = isTop && !inPipMode && !state.isPlaybackLoading && playerError == null,
        resetKey = listOf(bvid, state.selectedCid, state.source?.videoUrl, lineSwitchGeneration),
    )
    LaunchedEffect(playbackUnhealthy, lineSwitchCooldownUntil) {
        if (!playbackUnhealthy || lineSwitchVisible) return@LaunchedEffect
        val waitMs = lineSwitchCooldownUntil - uptimeMillis()
        if (waitMs > 0L) delay(waitMs)
        lineSwitchVisible = true
    }
    LaunchedEffect(lineSwitchVisible) {
        if (!lineSwitchVisible) return@LaunchedEffect
        delay(LINE_SWITCH_PROMPT_TIMEOUT_MS)
        if (lineSwitchVisible) {
            lineSwitchVisible = false
            lineSwitchCooldownUntil = uptimeMillis() + LINE_SWITCH_COOLDOWN_MS
            lineSwitchGeneration++
        }
    }
    val switchPlaybackLine: () -> Unit = {
        lineSwitchVisible = false
        lineSwitchGeneration++
        val position = player?.currentPosition?.coerceAtLeast(0L) ?: 0L
        if (playbackAttempts?.next() == true) {
            viewModel.showMessage("已切换播放线路")
        } else {
            viewModel.switchPlaybackCdn(position)
            viewModel.showMessage("正在切换播放线路")
        }
    }
    val dismissLineSwitch: () -> Unit = {
        lineSwitchVisible = false
        lineSwitchCooldownUntil = uptimeMillis() + LINE_SWITCH_COOLDOWN_MS
        lineSwitchGeneration++
    }

    if (player != null) {
        VideoPlaybackEffects(
            player = player, bvid = bvid, isTop = isTop && !otherVideoExiting, isActiveRoute = isActiveRoute,
            pauseWhenCovered = !isTop && !staysInOrb,
            isPlaying = isPlaying, state = state, viewModel = viewModel,
            container = container, nav = nav, clock = clock,
            attempts = playbackAttempts, effectiveSpeed = effectiveSpeed,
            danmakuController = danmakuController, sponsorController = sponsorController,
            onPlayingChanged = { if (playbackEntry?.exiting != true) isPlaying = it },
            onBufferingChanged = { if (playbackEntry?.exiting != true) isBuffering = it },
            onPlayIntentChanged = { if (playbackEntry?.exiting != true) playIntent = it },
            onError = { error ->
                if (playbackAttempts?.next() != true) playerError = describePlaybackError(error)
            },
            onClearError = { playerError = null },
            onVideoAspectChanged = {
                playerVideoAspect = it
                VideoAspectCache.record(bvid, it)
            },
            onPromptAutoNextRecommend = promptAutoNext, onCancelAutoNext = autoNextController::cancel,
            audioOnly = audioOnly,
        )
    }

    var routeInitialized by remember { mutableStateOf(false) }
    LaunchedEffect(bvid, startPositionMs, initialCid) {
        nav.playQueue.sync(bvid)
        autoNextController.cancel()
        if (!routeInitialized) {
            routeInitialized = true
            return@LaunchedEffect
        }
        clock.reset()
        isPlaying = false
        isBuffering = false
        playerError = null
        longPressSpeed.onActiveChange(false)
        speed = if (container.settings.speedLocked.value) {
            container.settings.lockedSpeed.value
        } else {
            1f
        }
        danmakuComposing = false
        danmakuDraft = ""
        chapterDialogVisible = false
        danmakuSettingsDialogVisible = false
        coinDialogVisible = false
        favoriteFolders = null
        queueSheetVisible = false
        danmakuController.attach(0L)
        subtitleController.clear()
        if (player != null) sponsorController.clear(player)
        detailPager.scrollToPage(0)
        landscapeTabsPager.scrollToPage(0)
        infoListState.scrollToItem(0)
        recommendListState.scrollToItem(0)
        commentListState.scrollToItem(0)
        replyThread.close()
    }

    LaunchedEffect(state.selectedCid, state.detail?.aid) {
        val cid = state.selectedCid
        if (cid > 0L) {
            danmakuController.attach(cid)
            danmakuController.onPosition(player?.currentPosition ?: 0L)
            subtitleController.attach(
                bvid = bvid,
                aid = state.detail?.aid ?: 0L,
                cid = cid,
                preferLocal = state.offlineMode,
                onAuxiliaryLoaded = { info ->
                    val seekMs = viewModel.applyServerResumeHint(info.lastPlayCid, info.lastPlayTimeMs)
                    if (player != null && seekMs > 0L && player.playbackState != PlayerStates.STATE_IDLE && player.currentPosition < 3_000L) {
                        player.seekTo(seekMs)
                        viewModel.consumeResumePosition()
                    }
                },
            )
        }
    }

    PlatformBackHandler(enabled = fullscreen && !screenLocked) { applyFullscreen(false) }

    val message = state.message
    if (message != null) {
        LaunchedEffect(message) {
            delay(2600)
            viewModel.consumeMessage()
        }
    }

    val barBackdrops = rememberVideoBarBackdrops(pageContainerColor())
    val hdrSurface = state.source?.isHdr == true && !audioOnly

    val detailAid = state.detail?.aid ?: 0L
    val openSponsor = if (state.selectedCid > 0L) ({ sponsorSubmitVisible = true }) else null
    val openCast = if (state.selectedCid > 0L) ({ castDialogVisible = true }) else null
    val openDownload = if (state.detail != null) ({ downloadDialogVisible = true }) else null
    val openReportVideo = if (detailAid > 0L) ({ reportVideoVisible = true }) else null
    val downloadTasks by container.downloads.tasks.collectAsStateWithLifecycle()
    val currentPartCached = remember(downloadTasks, bvid, state.selectedCid) {
        container.downloads.hasCompletedVideo(bvid, state.selectedCid)
    }
    val renderDownload = erl.bilico.feature.download.rememberVideoDownloadDialog(
        visible = downloadDialogVisible, container = container, detail = state.detail,
        selectedCid = state.selectedCid, activeQuality = state.activeQuality,
        qualities = state.source?.qualities.orEmpty(),
        onEnqueued = { if (it > 0) viewModel.showMessage("已加入离线缓存队列 ($it)") },
        onOpenDownloads = { applyFullscreen(false); nav.push(Route.Downloads) },
        onDismiss = { downloadDialogVisible = false },
    )
    val renderSponsorSubmit = rememberSponsorSubmitDialog(
        visible = sponsorSubmitVisible, bvid = bvid, cid = state.selectedCid, durationMs = clock.durationMs,
        currentPositionMs = { player?.currentPosition?.coerceAtLeast(0L) ?: clock.positionMs },
        controller = sponsorController, sponsorUserIdProvider = container.settings::ensureSponsorUserId,
        onSuccess = { msg -> sponsorSubmitVisible = false; viewModel.showMessage(msg) },
        onDismiss = { sponsorSubmitVisible = false },
    )
    val renderCast = rememberCastDialog(
        visible = castDialogVisible, bvid = bvid, cid = state.selectedCid, qn = state.activeQuality,
        title = state.detail?.title.orEmpty(), positionProvider = { player?.currentPosition?.coerceAtLeast(0L) ?: clock.positionMs },
    ) { castDialogVisible = false }
    val renderReportVideo = rememberReportVideoDialog(
        visible = reportVideoVisible, aid = detailAid, bvid = bvid, title = state.detail?.title.orEmpty(),
    ) { reportVideoVisible = false }
    fun openVideoRoute(nextRoute: Route.Video, origin: erl.bilico.ui.ExpandOrigin? = null) {
        autoNextController.cancel()
        val posSec = (player?.currentPosition?.coerceAtLeast(0L) ?: clock.positionMs) / 1000L
        viewModel.flushHeartbeat(posSec, container.scope)
        val resolvedAspect = VideoAspectCache.resolve(nextRoute.bvid, nextRoute.initialAspect)
        val resolvedRoute = if (resolvedAspect > 0f && nextRoute.initialAspect <= 0f) {
            nextRoute.copy(initialAspect = resolvedAspect)
        } else {
            nextRoute
        }
        nav.push(resolvedRoute, origin)
    }
    val selectPart: (Int) -> Unit = { index ->
        autoNextController.cancel()
        val pos = player?.currentPosition ?: 0L
        viewModel.flushHeartbeat(pos / 1000, container.scope); viewModel.selectPart(index, pos)
    }
    val selectEpisode: (VideoEpisode) -> Unit = { episode ->
        autoNextController.cancel()
        val partIndex = state.detail?.pages?.indexOfFirst { it.cid == episode.cid } ?: -1
        if (episode.bvid == bvid && partIndex >= 0) selectPart(partIndex)
        else if (fullscreen) nav.replaceTop(Route.Video(episode.bvid, 0L, episode.cid))
        else openVideoRoute(Route.Video(episode.bvid, 0L, episode.cid))
    }

    val openFavorite: () -> Unit = {
        if (!container.session.isLoggedIn()) {
            viewModel.showLoginHint()
        } else {
            scope.launch {
                container.favorites.folders(container.session.mid(), state.detail?.aid)
                    .onSuccess { favoriteFolders = it }
                    .onFailure { viewModel.showMessage(it.message ?: "收藏夹加载失败") }
            }
        }
    }
    val onShareVideo: () -> Unit = { shareVideo(context, state.detail?.title.orEmpty(), bvid) }
    val screenConfig = LocalScreenConfig.current
    val isPortraitVideo = effectiveVideoAspect > 0f && effectiveVideoAspect < 1f
    val activeSplitLayout = if (isPortraitVideo) portraitVideoSplitLayout else landscapeSplitLayout
    val duoVideoRail = LocalVerticalRailActive.current && !fullscreen
    if (duoVideoRail) {
        val commentPaneVisible = if (screenConfig.isLandscape) {
            when (activeSplitLayout) {
                LandscapeSplitLayout.LEFT_INFO_RIGHT_COMMENT -> true
                LandscapeSplitLayout.LEFT_SUMMARY_RIGHT_TABS -> landscapeTabsPager.currentPage == 1
                else -> detailPager.currentPage == 1
            }
        } else {
            detailPager.currentPage == 1
        }
        val canPublishComment = !fullscreen &&
            commentPaneVisible &&
            (state.detail?.aid ?: 0L) > 0L &&
            replyThread.root == null
        val actionPill = buildList {
            if (canPublishComment) add(
                VerticalRailButton(
                    icon = COUIIcons.Send,
                    contentDescription = "发送评论",
                    label = "发布",
                    slotKey = "publish",
                    onClick = { commentComposeTrigger++ },
                ),
            )
            if (duoRailShare) add(
                VerticalRailButton(
                    icon = COUIIcons.Share,
                    contentDescription = "分享",
                    label = "分享",
                    slotKey = "share",
                    onClick = onShareVideo,
                ),
            )
            if (duoRailQueue) add(
                VerticalRailButton(
                    icon = COUIIcons.Playlist,
                    contentDescription = "播放队列",
                    label = "播放队列",
                    slotKey = "queue",
                    onClick = { queueSheetVisible = true },
                ),
            )
            if (duoRailDownload) add(
                VerticalRailButton(
                    icon = COUIIcons.Download,
                    contentDescription = "缓存",
                    label = "缓存",
                    slotKey = "download",
                    onClick = { downloadDialogVisible = true },
                ),
            )
        }
        val bottomButtons = if (duoRailFullscreen) {
            listOf(
                VerticalRailButton(
                    icon = COUIIcons.ScreenMirroring,
                    contentDescription = "全屏",
                    label = "全屏",
                    slotKey = "end",
                    onClick = { applyFullscreen(!fullscreen) },
                ),
            )
        } else {
            emptyList()
        }
        PublishVerticalRailTopButtons(
            ownerKey = "video_outer_screen_rail",
            topButtons = listOf(
                backRailButton { if (fullscreen) applyFullscreen(false) else nav.pop() },
            ),
            actionPill = actionPill,
            bottomButtons = bottomButtons,
        )
    }
    val onSeekCommentMs: (Long) -> Unit = { ms ->
        player?.let { clock.seekTo(it, ms) }
        if (player?.isPlaying == false) player.play()
    }
    val onSelectChapter: (erl.bilico.data.model.VideoChapter) -> Unit = { chapter ->
        player?.let { p -> clock.seekTo(p, chapter.fromMs) }
        if (player?.isPlaying == false) player.play()
    }
    val onOpenUser: (Long) -> Unit = { if (it > 0L) nav.push(Route.Space(it)) }
    val onOpenRelatedVideo: (String, String, erl.bilico.ui.ExpandOrigin?) -> Unit = { targetBvid, coverUrl, origin ->
        openVideoRoute(Route.Video(targetBvid, cover = coverUrl), origin)
    }
    val onTagClick: (String) -> Unit = { tag ->
        val keyword = tag.trim()
        if (keyword.isNotEmpty()) nav.push(Route.Search(keyword))
    }
    val sponsorLabel = when {
        !sponsorBadgeEnabled -> null
        sponsorController.fullSponsorMark -> SPONSOR_BADGE_CONFIRMED
        sponsorController.segments.any { it.category == SponsorCategory.Sponsor } ->
            SPONSOR_BADGE_TEXT
        else -> null
    }
    val promotedBadge = promotionBadgeEnabled && promoted

    VideoFullscreenStage(
        fullscreen = fullscreen,
        landscapeSide = deviceSide,
        inPipMode = inPipMode,
        darkMode = darkMode,
        onExitFullscreen = { applyFullscreen(false) },
        videoAspect = effectiveVideoAspect,
        portraitResizable = true,
        playing = playIntent,
        surfaceViewPlayer = hdrSurface,
        screenLocked = screenLocked,
        onScreenLockedChange = onScreenLockedChange,
        freezeDetailHeight = true,
        canExpand = {
            val list = when {
                replyThread.root != null -> replyListState
                detailPager.currentPage == 0 -> infoListState
                else -> commentListState
            }
            list.firstVisibleItemIndex == 0 && list.firstVisibleItemScrollOffset == 0
        },
        playerContent = {
            if (player == null) {
                EmptyVideoPlayerSlot(
                    coverUrl = resolvedCoverUrl,
                    loadingStyle = playerLoadingStyle,
                )
            } else {
                VideoPlayerSlot(
                    player = player,
                    clock = clock,
                    state = state,
                    container = container,
                    viewModel = viewModel,
                    nav = nav,
                    bvid = bvid,
                    fullscreen = fullscreen,
                    portraitFullscreen = fullscreen && fsController.portraitStage,
                    inPipMode = inPipMode,
                    isPlaying = isPlaying,
                    isBuffering = isBuffering,
                    playerError = playerError,
                    message = message,
                    hdrVideo = hdrSurface,
                    speed = speed,
                    speedLocked = speedLocked,
                    longPressSpeed = longPressSpeed,
                    onSelectSpeed = onSelectSpeed,
                    onToggleSpeedLock = onToggleSpeedLock,
                    danmakuEnabled = danmakuEnabled,
                    onOpenDanmakuSettings = { danmakuSettingsDialogVisible = true },
                    subtitleController = subtitleController,
                    danmakuController = danmakuController,
                    sponsorController = sponsorController,
                    danmakuDraft = danmakuDraft,
                    onDanmakuDraftChange = { danmakuDraft = it },
                    onSendDanmaku = sendDanmaku,
                    onSelectPart = selectPart, onSelectEpisode = selectEpisode,
                    danmakuSettingsDialogVisible = danmakuSettingsDialogVisible,
                    onDismissDanmakuSettings = { danmakuSettingsDialogVisible = false },
                    sponsorSubmitDialog = renderSponsorSubmit, onSubmitSponsor = openSponsor,
                    castDialog = renderCast, onCast = openCast,
                    downloadDialog = renderDownload, onDownload = openDownload,
                    reportVideoDialog = renderReportVideo, onReportVideo = openReportVideo,
                    onFullscreenChange = applyFullscreen,
                    onEnterPip = if (canEnterPip(context)) { { enterPipNow(context) } } else null,
                    autoNextController = autoNextController,
                    showAutoNextInPlayer = fullscreen || playbackEntry?.collapsedBarVisible != true,
                    coverUrl = resolvedCoverUrl,
                    audioOnly = audioOnly,
                    onToggleAudioOnly = {
                        val next = !audioOnly
                        audioOnly = next
                        viewModel.showMessage(if (next) "已开启黑听（仅加载音频）" else "已退出黑听，恢复画面")
                    },
                    onExitAudioOnly = { audioOnly = false },
                )
            }
            if (fullscreen && lineSwitchVisible && !inPipMode) {
                PlaybackLineSwitchPrompt(
                    fullscreen = true,
                    bottomPad = 104.dp,
                    endPad = 24.dp,
                    onSwitch = switchPlaybackLine,
                    onDismiss = dismissLineSwitch,
                )
            }
        },
        splitBelowContent = if (activeSplitLayout == LandscapeSplitLayout.LEFT_PLAYER_RIGHT_DETAIL) {
            null
        } else {
            {
                val navBarBottom = rememberStableNavBarBottomDp()
                CompositionLocalProvider(LocalCommentSeek provides onSeekCommentMs) {
                    when (activeSplitLayout) {
                        LandscapeSplitLayout.LEFT_INFO_RIGHT_COMMENT -> {
                            Box(Modifier.fillMaxSize()) {
                                VideoInfoTab(
                                    detail = state.detail,
                                    isLoading = state.isLoading,
                                    error = state.error,
                                    selectedCid = state.selectedCid,
                                    onRetry = viewModel::load,
                                    onSelectPart = selectPart,
                                    onSelectEpisode = selectEpisode,
                                    onOpenUser = onOpenUser,
                                    onOpenVideo = onOpenRelatedVideo,
                                    related = state.related,
                                    container = container,
                                    liked = state.liked,
                                    disliked = state.disliked,
                                    coined = state.coined,
                                    favorited = state.favorited,
                                    following = state.following,
                                    upFollowers = state.upFollowers,
                                    upOfficialType = state.upOfficialType,
                                    upOfficialDesc = state.upOfficialDesc,
                                    onLike = viewModel::toggleLike,
                                    onTriple = viewModel::triple,
                                    onDislike = viewModel::toggleDislike,
                                    showDislike = showVideoDislike,
                                    onCoin = { coinDialogVisible = true },
                                    onFavorite = openFavorite,
                                    onWatchLater = viewModel::addToWatchLater,
                                    onFollow = viewModel::toggleFollow,
                                    onShare = onShareVideo,
                                    onDownload = openDownload,
                                    downloaded = currentPartCached,
                                    listState = infoListState,
                                    topInset = 16.dp,
                                    bottomInset = navBarBottom,
                                    chapters = subtitleController.chapters,
                                    positionMsProvider = { clock.positionMs },
                                    onSelectChapter = onSelectChapter,
                                    onOpenChapters = { chapterDialogVisible = true },
                                    onTagClick = onTagClick,
                                    sponsorLabel = sponsorLabel,
                                    promotedBadge = promotedBadge,
                                    bvid = bvid,
                                    isRelatedLoading = state.isRelatedLoading,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Start)),
                                )
                                if (nav.playQueue.items.isNotEmpty()) {
                                    VideoCornerFab(
                                        icon = COUIIcons.Playlist,
                                        contentDescription = "播放队列",
                                        onClick = { queueSheetVisible = true },
                                        navBarBottom = navBarBottom,
                                    )
                                }
                            }
                        }

                        LandscapeSplitLayout.LEFT_SUMMARY_RIGHT_TABS -> {
                            VideoSplitSummaryPanel(
                                detail = state.detail,
                                isLoading = state.isLoading,
                                error = state.error,
                                onRetry = viewModel::load,
                                onOpenUser = onOpenUser,
                                liked = state.liked,
                                disliked = state.disliked,
                                coined = state.coined,
                                favorited = state.favorited,
                                following = state.following,
                                upFollowers = state.upFollowers,
                                upOfficialType = state.upOfficialType,
                                upOfficialDesc = state.upOfficialDesc,
                                onLike = viewModel::toggleLike,
                                onTriple = viewModel::triple,
                                onDislike = viewModel::toggleDislike,
                                showDislike = showVideoDislike,
                                onCoin = { coinDialogVisible = true },
                                onFavorite = openFavorite,
                                onWatchLater = viewModel::addToWatchLater,
                                onFollow = viewModel::toggleFollow,
                                onShare = onShareVideo,
                                onDownload = openDownload,
                                downloaded = currentPartCached,
                                bottomInset = navBarBottom,
                                onTagClick = onTagClick,
                                sponsorLabel = sponsorLabel,
                                promotedBadge = promotedBadge,
                                bvid = bvid,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }

                        LandscapeSplitLayout.LEFT_PLAYER_RIGHT_DETAIL -> Unit
                    }
                }
            }
        },
        detailContent = {
            val detailLayoutMode = if (!LocalStageSplitLandscape.current) {
                VideoDetailLayoutMode.PORTRAIT_TABS
            } else {
                when (activeSplitLayout) {
                    LandscapeSplitLayout.LEFT_INFO_RIGHT_COMMENT -> VideoDetailLayoutMode.SPLIT_COMMENT_ONLY
                    LandscapeSplitLayout.LEFT_SUMMARY_RIGHT_TABS -> VideoDetailLayoutMode.SPLIT_SUMMARY_TABS
                    LandscapeSplitLayout.LEFT_PLAYER_RIGHT_DETAIL -> VideoDetailLayoutMode.PORTRAIT_TABS
                }
            }
            VideoDetailSection(
                container = container,
                nav = nav,
                state = state,
                detailPager = detailPager,
                infoListState = infoListState,
                commentListState = commentListState,
                replyThread = replyThread,
                replyListState = replyListState,
                danmakuEnabled = danmakuEnabled,
                danmakuComposing = danmakuComposing,
                danmakuDraft = danmakuDraft,
                onOpenDanmakuSettings = { danmakuSettingsDialogVisible = true },
                onDanmakuDraftChange = { danmakuDraft = it },
                onDanmakuComposingChange = {
                    danmakuComposing = it
                    if (!it) danmakuDraft = ""
                },
                onSendDanmaku = sendDanmaku,
                onSelectPage = { page -> scope.launch { detailPager.animateScrollToPage(page) } },
                onRetry = viewModel::load,
                onSelectPart = selectPart,
                onSelectEpisode = selectEpisode,
                onOpenQueue = { queueSheetVisible = true },
                onOpenCoin = { coinDialogVisible = true },
                onOpenFavorite = openFavorite,
                onShare = onShareVideo,
                onDownload = openDownload,
                downloaded = currentPartCached,
                onSeekCommentMs = onSeekCommentMs,
                onLike = viewModel::toggleLike, onTriple = viewModel::triple,
                onDislike = viewModel::toggleDislike, showDislike = showVideoDislike,
                onWatchLater = viewModel::addToWatchLater, onFollow = viewModel::toggleFollow,
                onOpenUser = onOpenUser,
                onOpenVideo = onOpenRelatedVideo,
                chapters = subtitleController.chapters, positionMsProvider = { clock.positionMs },
                onSelectChapter = onSelectChapter,
                onOpenChapters = { chapterDialogVisible = true },
                barBackdrops = barBackdrops,
                blurActive = blurActive,
                preloadAdjacent = adjacentReady || detailPager.currentPage != 0,
                backEnabled = !fullscreen,
                commentRootId = commentRootId, commentTargetId = commentTargetId,
                commentMatchAuthor = commentMatchAuthor, commentMatchText = commentMatchText,
                commentMatchMid = commentMatchMid,
                sponsorLabel = sponsorLabel,
                promotedBadge = promotedBadge,
                layoutMode = detailLayoutMode,
                landscapeTabsPager = landscapeTabsPager,
                recommendListState = recommendListState,
                commentComposeTrigger = commentComposeTrigger,
                bvid = bvid,
            )
        },
        portraitOverlay = {
            VideoMessageToast(message = message, inPipMode = inPipMode, inFullscreen = false)
            if (!fullscreen && lineSwitchVisible && !inPipMode) {
                PlaybackLineSwitchPrompt(
                    fullscreen = false,
                    bottomPad = 24.dp,
                    endPad = 12.dp,
                    onSwitch = switchPlaybackLine,
                    onDismiss = dismissLineSwitch,
                    modifier = Modifier.navigationBarsPadding(),
                )
            }
            PortraitCollapsedAutoNextOverlay(
                controller = autoNextController,
                visible = !fullscreen && playbackEntry?.collapsedBarVisible == true,
            )
        },
        portraitCollapsedBar = {
            VideoCollapsedBarSlot(
                player = player, isPlaying = isPlaying, container = container, nav = nav,
                bvid = bvid, state = state, backdrop = barBackdrops.barMaterial, clock = clock,
                onCast = openCast, onDownload = openDownload, onReportVideo = openReportVideo,
            )
        },
    )

    if (!fullscreen && (
            coinDialogVisible || favoriteFolders != null || danmakuSettingsDialogVisible ||
                chapterDialogVisible || renderSponsorSubmit != null ||
                renderCast != null || renderDownload != null || renderReportVideo != null
            )
    ) {
        VideoScreenDialogs(
            coinDialogVisible = coinDialogVisible, coined = state.coined,
            onSelectCoin = { coinDialogVisible = false; viewModel.coin(it) },
            onDismissCoin = { coinDialogVisible = false },
            favoriteFolders = favoriteFolders,
            onConfirmFavorite = { add, del, fav -> favoriteFolders = null; viewModel.favorite(add, del, fav) },
            onDismissFavorite = { favoriteFolders = null },
            onCreateFavoriteFolder = { title, intro, isPrivate ->
                container.favorites.createFolder(title, intro, isPrivate)
            },
            danmakuSettingsDialogVisible = danmakuSettingsDialogVisible,
            danmakuSettings = if (danmakuSettingsDialogVisible) container.settings.danmakuSettings.collectAsStateWithLifecycle().value else null,
            settingsRepository = container.settings,
            onDismissDanmakuSettings = { danmakuSettingsDialogVisible = false },
            chapterDialogVisible = chapterDialogVisible, chapters = subtitleController.chapters,
            showChapterThumbnails = detailChapterThumbnails,
            positionMs = clock.positionMs,
            onSelectChapter = {
                chapterDialogVisible = false
                player?.let { p -> clock.seekTo(p, it.fromMs) }
                if (player?.isPlaying == false) player.play()
            },
            onDismissChapter = { chapterDialogVisible = false },
            sponsorSubmitDialog = renderSponsorSubmit, castDialog = renderCast,
            downloadDialog = renderDownload, reportVideoDialog = renderReportVideo,
            inlineInStage = false,
        )
    }

    PlayQueueSheet(
        visible = queueSheetVisible, queue = nav.playQueue, onDismiss = { queueSheetVisible = false },
        onPlay = { queued ->
            queueSheetVisible = false
            if (queued.video.bvid != nav.playQueue.playingBvid) {
                viewModel.flushHeartbeat((player?.currentPosition ?: 0L) / 1000, container.scope)
                nav.playQueue.jumpTo(nav.playQueue.items.indexOf(queued))
                nav.replaceTop(
                    Route.Video(
                        queued.video.bvid,
                        queued.startSec,
                        cover = queued.video.cover,
                        initialAspect = VideoAspectCache.resolve(queued.video.bvid, queued.video.aspect),
                    ),
                )
            }
        },
    )
}

private const val LINE_SWITCH_PROMPT_TIMEOUT_MS = 12_000L
private const val LINE_SWITCH_COOLDOWN_MS = 120_000L
