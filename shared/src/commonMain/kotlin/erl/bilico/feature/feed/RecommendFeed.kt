package erl.bilico.feature.feed

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import erl.bilico.platform.LocalScreenConfig
import erl.bilico.platform.LocalPlatformContext
import erl.bilico.platform.WideScreenMinWidthDp
import erl.bilico.platform.adaptiveGridColumns
import erl.bilico.platform.quantizeCoverWidthPx
import erl.bilico.platform.rememberHorizontalSafePadding
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import erl.bilico.data.model.FeedVideo
import erl.bilico.data.util.Formatters
import erl.bilico.di.AppContainer
import erl.bilico.ui.BlurEffectsEnabled
import erl.bilico.ui.LocalTopBarBounds
import erl.bilico.ui.NavState
import erl.bilico.ui.Route
import erl.bilico.ui.TitleRowHeight
import erl.bilico.ui.asRowScrollState
import erl.bilico.ui.attachToRow
import erl.bilico.ui.components.BiliFullPagePullToRefresh
import erl.bilico.ui.components.COUISmoothCapsuleShape
import erl.bilico.ui.components.DoubleTapRefreshEffect
import erl.bilico.ui.components.EmptyState
import erl.bilico.ui.components.ErrorState
import erl.bilico.ui.components.FullPageRefreshTexts
import erl.bilico.ui.components.inputCapsuleGlass
import erl.bilico.ui.components.LoadingState
import erl.bilico.ui.components.PinchColumnsContainer
import erl.bilico.ui.components.pinchReflowItemScale
import erl.bilico.ui.components.rememberPinchReflowPlacementSpec
import erl.bilico.ui.components.RefreshDivider
import erl.bilico.ui.components.navBottomPadding
import erl.bilico.ui.components.resolveLandscapeEffectiveColumns
import erl.bilico.ui.expandOrigin
import erl.bilico.ui.layerBackdropIf
import erl.bilico.ui.pageContainerColor
import erl.bilico.ui.rememberExpandOrigin
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.BindScrollToTop
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.basic.fullPagePullToRefreshColors
import io.github.suqi8.coui.kmp.basic.rememberFullPagePullToRefreshState
import io.github.suqi8.coui.kmp.anim.folmeSpring
import io.github.suqi8.coui.kmp.blur.Backdrop
import io.github.suqi8.coui.kmp.blur.rememberLayerBackdrop
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Refresh
import io.github.suqi8.coui.kmp.theme.COUITheme
import kotlinx.coroutines.flow.distinctUntilChanged
import io.github.suqi8.coui.kmp.utils.scrollEndHaptic
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 刷新拼接线的固定 key，重排时不会和视频卡片抢位置。 */
private const val RefreshDividerKey = "feed-refresh-divider"
/** 刷新时新卡片逐项上移淡入，且每张卡片只播放一次。 */
private const val FreshItemStaggerMillis = 55L
private const val FreshFadeInMillis = 320
/** 列表当前真正画出来的那一批。 */
private data class ShownFeed(
    val items: List<FeedVideo>,
    val inserted: Int,
    val serial: Int,
)

/** 推荐分段：原来的首页推荐列表，外面那层分段胶囊归 [FeedScreen]。 */
@Composable
internal fun RecommendFeed(
    container: AppContainer,
    nav: NavState,
    topInset: Dp,
    listState: LazyGridState,
    active: Boolean,
    onCollapse: (Float) -> Unit,
    refreshTick: Int,
    pullTopInset: Dp = topInset,
) {
    BindScrollToTop(listState, enabled = active)
    val viewModel: FeedViewModel = viewModel { FeedViewModel(container.feed, container.settings, container.session, container.appContext) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val blocks by container.blocks.snapshot.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val pullState = rememberFullPagePullToRefreshState()
    val density = LocalDensity.current
    val screenConfig = LocalScreenConfig.current
    val screenWidthDp = screenConfig.screenWidthDp
    val titleHeightPx = with(density) { TitleRowHeight.toPx() }

    val coverAspect by container.settings.feed.coverAspect.collectAsStateWithLifecycle()
    val foldableMode by container.settings.foldableMode.collectAsStateWithLifecycle()
    val generalColumns by container.settings.feed.columns.collectAsStateWithLifecycle()
    val landscapeFeedColumns by container.settings.feed.landscapeFeedColumns.collectAsStateWithLifecycle()
    val textScale by container.settings.feed.textScale.collectAsStateWithLifecycle()
    val foldableColumns by container.settings.feed.foldableColumns.collectAsStateWithLifecycle()
    val preferredColumns = if (foldableMode && screenConfig.maxScreenWidthDp >= WideScreenMinWidthDp) {
        foldableColumns
    } else {
        generalColumns
    }
    val columns = resolveLandscapeEffectiveColumns(
        savedLandscapeColumns = landscapeFeedColumns,
        screenConfig = screenConfig,
        portraitFallback = preferredColumns,
        minCardWidthDp = if (preferredColumns <= 1) 420 else 280,
    )
    val safePadding = rememberHorizontalSafePadding()
    val layoutDirection = LocalLayoutDirection.current
    val gridSpacing = when {
        columns >= 4 -> 6.dp
        columns == 3 -> 8.dp
        else -> 10.dp
    }
    val prefetchDistance = maxOf(6, columns * 3)
    val coverPrefetchCount = maxOf(16, columns * 6)
    val swapCoverCount = maxOf(8, columns * 4)
    val refCoverSpacing = if (screenConfig.isLandscape) 10.dp else gridSpacing
    val coverWidthPx = remember(screenWidthDp, density, screenConfig.isLandscape, if (screenConfig.isLandscape) 2 else columns, refCoverSpacing) {
        val refCols = if (screenConfig.isLandscape) 2 else columns
        val totalGap = 24.dp + refCoverSpacing * (refCols - 1)
        val maxPx = if (!screenConfig.isLandscape && refCols <= 1) 1080 else 640
        val raw = with(density) { ((screenWidthDp.dp - totalGap) / refCols.toFloat()).roundToPx() }
            .coerceIn(1, maxPx)
        quantizeCoverWidthPx(raw)
    }
    val coverHeightPx = remember(coverWidthPx, coverAspect) {
        (coverWidthPx / coverAspect.ratio).toInt()
    }

    // 列表末尾的封面提前解码进内存缓存：滑到那儿时图已经在，不会当着面加载。
    val coilContext = coil3.compose.LocalPlatformContext.current
    LaunchedEffect(state.items.size, coverWidthPx, coverHeightPx, coverPrefetchCount) {
        val tail = state.items.takeLast(coverPrefetchCount)
        if (tail.isEmpty()) return@LaunchedEffect
        val loader = SingletonImageLoader.get(coilContext)
        tail.forEach { video ->
            loader.enqueue(
                ImageRequest.Builder(coilContext)
                    .data(Formatters.sizedImageUrl(video.cover, coverWidthPx, coverHeightPx))
                    .size(coverWidthPx, coverHeightPx)
                    .build(),
            )
        }
    }

    // 重建页面时把当前列表视为已展示，避免旧一批 fresh 项目再次播放入场动画。
    var shown by remember {
        mutableStateOf(ShownFeed(state.items, inserted = 0, serial = state.refreshSerial))
    }
    val animatedFreshIds = remember(shown.serial) { mutableStateMapOf<String, Boolean>() }
    LaunchedEffect(state.items, state.refreshSerial) {
        val next = ShownFeed(state.items, state.refreshInsertedCount, state.refreshSerial)
        if (next.serial == shown.serial) {
            // 头像、封面比例等后续补全不会重新判定这批卡片是新内容。
            shown = next.copy(inserted = shown.inserted)
            return@LaunchedEffect
        }
        if (shown.items.isEmpty()) {
            // 首次加载不是刷新，不为整页初始内容播放 stagger 动画。
            shown = next.copy(inserted = 0)
            return@LaunchedEffect
        }
        val loader = SingletonImageLoader.get(coilContext)
        next.items.take(swapCoverCount).forEach { video ->
            loader.enqueue(
                ImageRequest.Builder(coilContext)
                    .data(Formatters.sizedImageUrl(video.cover, coverWidthPx, coverHeightPx))
                    .size(coverWidthPx, coverHeightPx)
                    .build(),
            )
        }
        val wasAtTop = next.inserted > 0 &&
            listState.firstVisibleItemIndex == 0 &&
            listState.firstVisibleItemScrollOffset == 0
        shown = next
        if (wasAtTop) listState.scrollToItem(0)
    }

    // 只有自己是当前页时才报折叠量：翻走时收起来，翻回来按列表实际位置重新报一次。
    LaunchedEffect(listState, active) {
        if (!active) return@LaunchedEffect
        snapshotFlow {
            val first = listState.layoutInfo.visibleItemsInfo.firstOrNull()
            if (first == null || first.index > 0) titleHeightPx
            else (-first.offset.y).toFloat().coerceIn(0f, titleHeightPx)
        }
            .distinctUntilChanged()
            .collect(onCollapse)
    }

    // 双击底栏当前 Tab / 双击分段标题：立刻异步拉取，同时回顶并显示刷新球；等刷新球播完一小段后再显现新内容。
    DoubleTapRefreshEffect(
        refreshTick = refreshTick,
        active = active,
        pullState = pullState,
        isRefreshing = { viewModel.state.value.isRefreshing },
        isAtTop = { listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0 },
        scrollNearTopAndAnimate = {
            if (listState.firstVisibleItemIndex > 6) {
                listState.scrollToItem(6)
            }
            listState.animateScrollToItem(0)
        },
        onStartRefresh = { minSpin, postBarrier, barrier ->
            viewModel.refresh(
                minimumSpinMillis = minSpin,
                minAfterBarrierMillis = postBarrier,
                waitBeforeCommit = barrier,
            )
        },
    )

    LaunchedEffect(listState, prefetchDistance) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index }
            .distinctUntilChanged()
            .collect { lastVisible ->
                val size = viewModel.state.value.items.size
                if (lastVisible != null && size > 0 && lastVisible >= size - prefetchDistance) {
                    viewModel.loadMore()
                }
            }
    }

    val rowScrollState = remember(listState) { listState.asRowScrollState() }
    val topBar = LocalTopBarBounds.current
    PinchColumnsContainer(
        enabled = screenConfig.isLandscape,
        columns = columns,
        onColumnsChange = container.settings.feed::setLandscapeFeedColumns,
        scrollableState = listState,
        hudTopOffset = topInset + 8.dp,
        modifier = Modifier.fillMaxSize(),
    ) {
    val placementSpec = rememberPinchReflowPlacementSpec()
    val visiblePendingCount = remember(state.pendingFreshItems, blocks) {
        state.pendingFreshItems.count { blocks.shouldShowFeedVideo(it) }
    }
    var displayedPendingCount by remember { mutableIntStateOf(0) }
    if (visiblePendingCount > 0) displayedPendingCount = visiblePendingCount
    val pillVisibility = remember { MutableTransitionState(false) }
    pillVisibility.targetState = visiblePendingCount > 0 && !state.isRefreshing
    val pillBackdrop = rememberLayerBackdrop()
    val pillBlurActive = BlurEffectsEnabled && (pillVisibility.currentState || pillVisibility.targetState)
    Box(Modifier.fillMaxSize()) {
    BiliFullPagePullToRefresh(
        isRefreshing = state.isRefreshing,
        onRefreshWithBarrier = { minSpin, postBarrier, barrier ->
            viewModel.refresh(
                minimumSpinMillis = minSpin,
                minAfterBarrierMillis = postBarrier,
                waitBeforeCommit = barrier,
            )
        },
        modifier = Modifier
            .fillMaxSize()
            .layerBackdropIf(pillBlurActive, pillBackdrop),
        state = pullState,
        contentPadding = PaddingValues(top = pullTopInset),
        colors = fullPagePullToRefreshColors(backgroundColor = pageContainerColor()),
        refreshTexts = FullPageRefreshTexts,
    ) {
        LazyVerticalGrid(
            state = listState,
            columns = GridCells.Fixed(columns),
            modifier = Modifier
                .fillMaxSize()
                .scrollEndHaptic(),
            contentPadding = PaddingValues(
                start = 12.dp + safePadding.calculateLeftPadding(layoutDirection),
                top = topInset,
                end = 12.dp + safePadding.calculateRightPadding(layoutDirection),
                bottom = 66.dp + navBottomPadding(),
            ),
            horizontalArrangement = Arrangement.spacedBy(gridSpacing),
            verticalArrangement = Arrangement.spacedBy(gridSpacing),
        ) {
            if (shown.items.isEmpty()) {
                item(key = "state", span = { GridItemSpan(maxLineSpan) }) {
                    Box(Modifier.fillMaxWidth()) {
                        when {
                            state.isInitialLoading -> LoadingState()
                            state.error != null -> ErrorState(state.error.orEmpty()) {
                                scope.launch { viewModel.refresh() }
                            }

                            else -> EmptyState("暂时没有推荐内容")
                        }
                    }
                }
            }
            val inserted = shown.inserted.coerceIn(0, shown.items.size)
            val freshItems = shown.items.take(inserted).filter { blocks.shouldShowFeedVideo(it) }
            val olderItems = shown.items.drop(inserted).filter { blocks.shouldShowFeedVideo(it) }
            val card: @Composable (FeedVideo, Modifier) -> Unit = { video, itemModifier ->
                val origin = rememberExpandOrigin()
                SideEffect {
                    origin.attachToRow(rowScrollState, video.bvid, topBar)
                }
                FeedCard(
                    video = video,
                    aspect = coverAspect,
                    coverWidthPx = coverWidthPx,
                    coverHeightPx = coverHeightPx,
                    modifier = itemModifier.expandOrigin(origin),
                    columns = columns,
                    textScale = textScale,
                    onOpen = {
                        nav.push(
                            Route.Video(
                                bvid = video.bvid,
                                promoted = video.isPromoted,
                                cover = Formatters.sizedImageUrl(video.cover, coverWidthPx, coverHeightPx),
                                initialAspect = video.aspect,
                            ),
                            origin,
                        )
                    },
                    onWatchLater = rememberWatchLaterAction(container, video),
                    onOpenUp = video.upMid.takeIf { it > 0L }?.let { mid -> { nav.push(Route.Space(mid)) } },
                )
            }
            itemsIndexed(
                items = freshItems,
                key = { _, video -> video.bvid },
                contentType = { _, _ -> "feed-card" },
            ) { index, video ->
                val alreadyAnimated = animatedFreshIds[video.bvid] == true
                val entryProgress = remember(video.bvid, shown.serial) {
                    Animatable(if (alreadyAnimated) 1f else 0f)
                }
                LaunchedEffect(video.bvid, shown.serial) {
                    if (alreadyAnimated) return@LaunchedEffect
                    // 先记为已启动；项目离开/重新进入 LazyGrid 组合时不会重复播放。
                    animatedFreshIds[video.bvid] = true
                    delay(index * FreshItemStaggerMillis)
                    entryProgress.animateTo(1f, tween(FreshFadeInMillis))
                }
                card(
                    video,
                    Modifier
                        .graphicsLayer {
                            alpha = entryProgress.value
                            translationY = (1f - entryProgress.value) * 24.dp.toPx()
                        }
                        .pinchReflowItemScale(index, itemKey = video.bvid)
                        .animateItem(
                            fadeInSpec = null,
                            fadeOutSpec = null,
                            placementSpec = placementSpec,
                        ),
                )
            }
            if (inserted in 1 until shown.items.size) {
                item(key = RefreshDividerKey, span = { GridItemSpan(maxLineSpan) }) {
                    RefreshDivider(
                        onBackToTop = {
                            viewModel.refresh()
                            scope.launch { listState.animateScrollToItem(0) }
                        },
                    )
                }
            }
            itemsIndexed(
                items = olderItems,
                key = { _, video -> video.bvid },
                contentType = { _, _ -> "feed-card" },
            ) { index, video ->
                card(
                    video,
                    Modifier
                        .pinchReflowItemScale(index, itemKey = video.bvid)
                        .animateItem(
                            fadeInSpec = null,
                            fadeOutSpec = null,
                            placementSpec = placementSpec,
                        ),
                )
            }
            if (shown.items.isNotEmpty()) {
                item(key = "footer", span = { GridItemSpan(maxLineSpan) }) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        if (state.isLoadingMore) {
                            LoadingState()
                        } else {
                            Text(
                                text = "没有更多了",
                                color = COUITheme.colorScheme.onSurfaceSecondary,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(vertical = 16.dp),
                            )
                        }
                    }
                }
            }
        }
    }
    FreshContentPill(
        visibleState = pillVisibility,
        count = displayedPendingCount,
        backdrop = if (pillBlurActive) pillBackdrop else null,
        onClick = { viewModel.applyPendingFreshItems() },
        modifier = Modifier
            .align(Alignment.TopCenter)
            .padding(top = topInset + 4.dp, start = 16.dp, end = 16.dp),
    )
    }
    }
}

/** 启动后台静默拉新完成后的顶部胶囊提示：点按后将暂存新稿件插回列表顶部。 */
@Composable
private fun FreshContentPill(
    visibleState: MutableTransitionState<Boolean>,
    count: Int,
    backdrop: Backdrop?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visibleState = visibleState,
        enter = fadeIn(tween(180)) +
            slideInVertically(tween(240, easing = LinearOutSlowInEasing)) { -it / 2 } +
            scaleIn(tween(240, easing = LinearOutSlowInEasing), initialScale = 0.92f),
        exit = fadeOut(tween(150)) +
            slideOutVertically(tween(180)) { -it / 2 } +
            scaleOut(tween(180), targetScale = 0.94f),
        modifier = modifier,
    ) {
        val colors = COUITheme.colorScheme
        val isDark = colors.background.luminance() < 0.5f
        val fallbackColor = if (isDark) Color(0xFF3E3E3E) else Color.White
        val interactionSource = remember { MutableInteractionSource() }
        val isPressed by interactionSource.collectIsPressedAsState()
        val pressProgress by animateFloatAsState(
            targetValue = if (isPressed) 1f else 0f,
            animationSpec = remember {
                folmeSpring(damping = 1f, response = 0.3f, visibilityThreshold = 0.001f)
            },
            label = "freshContentPillPress",
        )
        val scale = 1f - 0.06f * pressProgress
        Box(
            modifier = Modifier
                .height(38.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .inputCapsuleGlass(
                    backdrop = backdrop,
                    isDark = isDark,
                    cornerRadius = null,
                    fallbackColor = fallbackColor,
                    shape = COUISmoothCapsuleShape,
                )
                .clip(COUISmoothCapsuleShape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                    onClick = onClick,
                )
                .testTag("feed_pending_fresh_pill")
                .padding(start = 8.dp, end = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(colors.primary.copy(alpha = if (isDark) 0.22f else 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = COUIIcons.Refresh,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(13.dp),
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "有 $count 条新内容",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.onSurface,
                        maxLines = 1,
                        softWrap = false,
                    )
                    Text(
                        text = " · ",
                        fontSize = 13.sp,
                        color = colors.onSurfaceSecondary,
                        maxLines = 1,
                        softWrap = false,
                    )
                    Text(
                        text = "点击查看",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.primary,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}
