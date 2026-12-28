@file:OptIn(io.github.suqi8.coui.kmp.core.ExperimentalCOUIApi::class)

package erl.bilico.feature.space

import erl.bilico.platform.showToast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridScope
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import erl.bilico.platform.LocalPlatformContext
import erl.bilico.platform.rememberHorizontalSafePadding
import erl.bilico.platform.rememberSingleColumnHorizontalPadding
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import erl.bilico.data.model.SpaceProfile
import erl.bilico.di.AppContainer
import erl.bilico.feature.dynamic.DynamicCard
import erl.bilico.ui.NavState
import erl.bilico.ui.Route
import erl.bilico.ui.asRowScrollState
import erl.bilico.ui.components.EmptyState
import erl.bilico.ui.components.ErrorState
import erl.bilico.ui.components.LibraryVideoRow
import erl.bilico.ui.components.LoadingState
import erl.bilico.ui.components.pinchReflowItemScale
import erl.bilico.ui.components.rememberPinchReflowPlacementSpec
import erl.bilico.ui.components.SkeletonRevealContainer
import erl.bilico.ui.components.navBottomPadding
import io.github.suqi8.coui.kmp.basic.BindScrollToTop
import io.github.suqi8.coui.kmp.utils.scrollEndHaptic
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
private fun rememberSpaceHeaderFallbackScrollConnection(
    active: Boolean,
    onHeaderDrag: (Float) -> Unit,
): NestedScrollConnection {
    val latestOnHeaderDrag = rememberUpdatedState(onHeaderDrag)
    return remember(active) {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (source == NestedScrollSource.UserInput &&
                    shouldRouteUnconsumedSpaceScrollToHeader(active, available.y)
                ) {
                    latestOnHeaderDrag.value(available.y)
                    return Offset(x = 0f, y = available.y)
                }
                return Offset.Zero
            }
        }
    }
}

@Composable
internal fun SpaceTabPage(
    tab: SpaceTab,
    active: Boolean,
    mid: Long,
    currentMid: Long,
    state: SpaceUiState,
    profile: SpaceProfile?,
    isLandscape: Boolean,
    spaceColumns: Int,
    opusColumns: Int,
    gridSpacing: Dp,
    videoColWidthPx: Int,
    opusColWidthPx: Int,
    contentTop: Dp,
    headerSpacerDp: Dp,
    skeletonHeaderOffsetPx: () -> Int,
    videosListState: LazyListState,
    videosGridState: LazyGridState,
    collectionsListState: LazyListState,
    collectionsGridState: LazyGridState,
    dynamicsListState: LazyListState,
    dynamicsGridState: LazyStaggeredGridState,
    opusGridState: LazyStaggeredGridState,
    likesListState: LazyListState,
    likesGridState: LazyGridState,
    onHeaderDrag: (Float) -> Unit,
    viewModel: SpaceViewModel,
    nav: NavState,
    container: AppContainer,
) {
    val placementSpec = rememberPinchReflowPlacementSpec()
    when (tab) {
        SpaceTab.VIDEOS -> {
            val visibleVideos = state.videos
            if (isLandscape) {
                SpaceGridPage(
                    gridState = videosGridState,
                    columns = spaceColumns,
                    gridSpacing = gridSpacing,
                    active = active,
                    contentTop = contentTop,
                    headerSpacerDp = headerSpacerDp,
                    onHeaderDrag = onHeaderDrag,
                    onLoadMore = { if (active) viewModel.loadMore() },
                    showSkeleton = visibleVideos.isEmpty() && state.isVideosLoading,
                    resetKey = mid,
                    skeleton = {
                        SpaceVideoGridSkeleton(
                            contentTop = contentTop,
                            columns = spaceColumns,
                            gridSpacing = gridSpacing,
                            headerSpacerOffsetPx = skeletonHeaderOffsetPx,
                            horizontalPadding = spaceHorizontalPadding(spaceColumns),
                        )
                    },
                ) {
                    if (visibleVideos.isEmpty() && !state.isVideosLoading) {
                        item(key = "videos-state", span = { GridItemSpan(maxLineSpan) }) {
                            if (state.videosError != null) {
                                ErrorState(state.videosError.orEmpty(), onRetry = viewModel::retry)
                            } else {
                                EmptyState(if (state.searchKeyword.isNotBlank()) "未找到相关投稿" else "还没有投稿")
                            }
                        }
                    }
                    items(
                        count = visibleVideos.size,
                        key = { "v-${visibleVideos[it].bvid}" },
                        contentType = { "space-dynamic-video" },
                    ) { index ->
                        val video = visibleVideos[index]
                        SpaceDynamicVideoCard(
                            video = video,
                            columns = spaceColumns,
                            colWidthPx = videoColWidthPx,
                            onClick = { nav.push(Route.Video(video.bvid, initialAspect = video.aspect)) },
                            menuItemsProvider = { rememberSpaceVideoMenuItems(video, profile, container) },
                            modifier = Modifier
                                .spaceLocatedHighlight(video.bvid == state.highlightedVideoBvid)
                                .pinchReflowItemScale(index, itemKey = "v-${video.bvid}")
                                .animateItem(
                                    fadeInSpec = null,
                                    fadeOutSpec = null,
                                    placementSpec = placementSpec,
                                ),
                        )
                    }
                    if (state.isVideosLoadingMore) {
                        item(key = "videos-loading-more", span = { GridItemSpan(maxLineSpan) }) { LoadingState() }
                    }
                }
            } else {
                SpaceListPage(
                    listState = videosListState,
                    active = active,
                    contentTop = contentTop,
                    headerSpacerDp = headerSpacerDp,
                    onHeaderDrag = onHeaderDrag,
                    onLoadMore = { if (active) viewModel.loadMore() },
                    showSkeleton = visibleVideos.isEmpty() && state.isVideosLoading,
                    resetKey = mid,
                    skeleton = {
                        SpaceVideoListSkeleton(
                            contentTop = contentTop,
                            headerSpacerOffsetPx = skeletonHeaderOffsetPx,
                        )
                    },
                ) {
                    if (visibleVideos.isEmpty() && !state.isVideosLoading) {
                        item(key = "videos-state") {
                            if (state.videosError != null) {
                                ErrorState(state.videosError.orEmpty(), onRetry = viewModel::retry)
                            } else {
                                EmptyState(if (state.searchKeyword.isNotBlank()) "未找到相关投稿" else "还没有投稿")
                            }
                        }
                    }
                    items(
                        count = visibleVideos.size,
                        key = { "v-${visibleVideos[it].bvid}" },
                        contentType = { "space-video" },
                    ) { index ->
                        val video = visibleVideos[index]
                        LibraryVideoRow(
                            video = video,
                            onClick = { nav.push(Route.Video(video.bvid, initialAspect = video.aspect)) },
                            modifier = Modifier.spaceLocatedHighlight(video.bvid == state.highlightedVideoBvid),
                            longPressItemsProvider = { rememberSpaceVideoMenuItems(video, profile, container) },
                        )
                    }
                    if (state.isVideosLoadingMore) {
                        item(key = "videos-loading-more") { LoadingState() }
                    }
                }
            }
        }

        SpaceTab.SEASONS -> {
            val list = state.filteredCollections
            val showCollectionsSkeleton = state.collections.isEmpty() &&
                (state.isCollectionsLoading || !state.hasLoadedCollections) &&
                state.collectionsError == null
            if (isLandscape && spaceColumns > 1) {
                val seasonCols = minOf(spaceColumns, 2)
                SpaceGridPage(
                    gridState = collectionsGridState,
                    columns = seasonCols,
                    gridSpacing = spaceOpusGridSpacing(seasonCols),
                    active = active,
                    contentTop = contentTop,
                    headerSpacerDp = headerSpacerDp,
                    onHeaderDrag = onHeaderDrag,
                    onLoadMore = { if (active) viewModel.loadMore() },
                    showSkeleton = showCollectionsSkeleton,
                    resetKey = mid,
                    skeleton = {
                        SpaceVideoListSkeleton(
                            contentTop = contentTop,
                            headerSpacerOffsetPx = skeletonHeaderOffsetPx,
                            horizontalPadding = spaceHorizontalPadding(seasonCols),
                        )
                    },
                ) {
                    if (list.isEmpty() && !state.isCollectionsLoading) {
                        item(key = "seasons-state", span = { GridItemSpan(maxLineSpan) }) {
                            if (state.collectionsError != null) {
                                ErrorState(state.collectionsError.orEmpty(), onRetry = viewModel::retry)
                            } else {
                                EmptyState(if (state.searchKeyword.isNotBlank()) "未找到相关合集" else "还没有创建合集")
                            }
                        }
                    }
                    items(
                        count = list.size,
                        key = { "c-${if (list[it].isSeason) "s" else "r"}-${list[it].id}" },
                        contentType = { "space-collection" },
                    ) { index ->
                        val col = list[index]
                        SpaceCollectionRow(
                            collection = col,
                            onClick = { nav.push(Route.SpaceCollection(mid, col.id, col.isSeason, col.name, col.total)) },
                            modifier = Modifier
                                .pinchReflowItemScale(index, itemKey = "c-${if (col.isSeason) "s" else "r"}-${col.id}")
                                .animateItem(
                                    fadeInSpec = null,
                                    fadeOutSpec = null,
                                    placementSpec = placementSpec,
                                ),
                        )
                    }
                    if (state.isCollectionsLoadingMore) {
                        item(key = "seasons-loading-more", span = { GridItemSpan(maxLineSpan) }) { LoadingState() }
                    }
                }
            } else {
                SpaceListPage(
                    listState = collectionsListState,
                    active = active,
                    contentTop = contentTop,
                    headerSpacerDp = headerSpacerDp,
                    onHeaderDrag = onHeaderDrag,
                    onLoadMore = { if (active) viewModel.loadMore() },
                    showSkeleton = showCollectionsSkeleton,
                    resetKey = mid,
                    skeleton = {
                        SpaceVideoListSkeleton(
                            contentTop = contentTop,
                            headerSpacerOffsetPx = skeletonHeaderOffsetPx,
                        )
                    },
                ) {
                    if (list.isEmpty() && !state.isCollectionsLoading) {
                        item(key = "seasons-state") {
                            if (state.collectionsError != null) {
                                ErrorState(state.collectionsError.orEmpty(), onRetry = viewModel::retry)
                            } else {
                                EmptyState(if (state.searchKeyword.isNotBlank()) "未找到相关合集" else "还没有创建合集")
                            }
                        }
                    }
                    items(
                        count = list.size,
                        key = { "c-${if (list[it].isSeason) "s" else "r"}-${list[it].id}" },
                        contentType = { "space-collection" },
                    ) { index ->
                        val col = list[index]
                        SpaceCollectionRow(
                            collection = col,
                            onClick = { nav.push(Route.SpaceCollection(mid, col.id, col.isSeason, col.name, col.total)) },
                        )
                    }
                    if (state.isCollectionsLoadingMore) {
                        item(key = "seasons-loading-more") { LoadingState() }
                    }
                }
            }
        }

        SpaceTab.DYNAMICS -> {
            val context = LocalPlatformContext.current
            val dynamicsList = state.filteredDynamics
            val renderDynamicItem: @Composable (erl.bilico.data.model.DynamicItemUi, erl.bilico.ui.RowScrollState, Modifier) -> Unit =
                { dyn, rowScrollState, itemModifier ->
                    DynamicCard(
                        item = dyn,
                        onOpenUser = { userMid -> if (userMid != mid) nav.push(Route.Space(userMid)) },
                        onOpenVideo = { bvid, origin -> nav.push(Route.Video(bvid), origin) },
                        onOpenImage = { _, _ -> },
                        onOpenDynamic = { target, origin ->
                            val articleId = target.article?.articleId ?: 0L
                            val dynId = target.dynamicId.ifBlank { target.article?.dynamicId.orEmpty() }
                            val headerTitle = target.title.ifBlank { target.authorName }
                            if (articleId > 0L) nav.push(Route.Article(articleId, headerTitle))
                            else if (dynId.isNotBlank()) nav.push(Route.Opus(dynId, headerTitle), origin)
                        },
                        modifier = itemModifier.fillMaxWidth(),
                        onOpenLive = { roomId -> nav.push(Route.LiveRoom(roomId)) },
                        currentMid = currentMid,
                        onDelete = { target ->
                            viewModel.deleteDynamic(target.dynamicId) { _, msg ->
                                showToast(context, msg)
                            }
                        },
                        onLike = { target ->
                            viewModel.toggleLike(target) { _, msg ->
                                showToast(context, msg)
                            }
                        },
                        onOpenHotReply = { target, reply, origin ->
                            val video = target.video
                            val articleId = target.article?.articleId ?: 0L
                            val dynId = target.dynamicId.ifBlank { target.article?.dynamicId.orEmpty() }
                            val headerTitle = target.title.ifBlank { target.authorName }
                            when {
                                video != null -> nav.push(
                                    Route.Video(
                                        bvid = video.bvid,
                                        commentRootId = reply.rpid,
                                        commentMatchAuthor = reply.authorName,
                                        commentMatchText = reply.contentText,
                                        commentMatchMid = reply.authorMid,
                                        initialAspect = video.aspect,
                                    ),
                                    origin,
                                )

                                articleId > 0L -> nav.push(
                                    Route.Article(
                                        cvId = articleId,
                                        title = headerTitle,
                                        commentRootId = reply.rpid,
                                        commentMatchAuthor = reply.authorName,
                                        commentMatchText = reply.contentText,
                                        commentMatchMid = reply.authorMid,
                                    ),
                                )

                                dynId.isNotBlank() -> nav.push(
                                    Route.Opus(
                                        dynamicId = dynId,
                                        title = headerTitle,
                                        commentRootId = reply.rpid,
                                        commentMatchAuthor = reply.authorName,
                                        commentMatchText = reply.contentText,
                                        commentMatchMid = reply.authorMid,
                                    ),
                                    origin,
                                )
                            }
                        },
                        rowScrollState = rowScrollState,
                        rowKey = "d-${dyn.dynamicId}",
                    )
                }

            val showDynamicsSkeleton = state.dynamics.isEmpty() &&
                (state.isDynamicsLoading || !state.hasLoadedDynamics) &&
                state.dynamicsError == null
            if (isLandscape) {
                val rowScrollState = remember(dynamicsGridState) { dynamicsGridState.asRowScrollState() }
                SpaceStaggeredPage(
                    gridState = dynamicsGridState,
                    columns = spaceColumns,
                    gridSpacing = gridSpacing,
                    active = active,
                    contentTop = contentTop,
                    headerSpacerDp = headerSpacerDp,
                    onHeaderDrag = onHeaderDrag,
                    onLoadMore = { if (active) viewModel.loadMore() },
                    showSkeleton = showDynamicsSkeleton,
                    resetKey = mid,
                    skeleton = {
                        SpaceDynamicsSkeleton(
                            contentTop = contentTop,
                            headerSpacerOffsetPx = skeletonHeaderOffsetPx,
                            columns = spaceColumns,
                            gridSpacing = gridSpacing,
                            horizontalPadding = spaceHorizontalPadding(spaceColumns),
                        )
                    },
                ) {
                    if (dynamicsList.isEmpty() && !state.isDynamicsLoading) {
                        item(key = "dynamics-state", span = StaggeredGridItemSpan.FullLine) {
                            if (state.dynamicsError != null) {
                                ErrorState(state.dynamicsError.orEmpty(), onRetry = viewModel::retry)
                            } else {
                                EmptyState(if (state.searchKeyword.isNotBlank()) "未找到相关动态" else "还没有动态")
                            }
                        }
                    }
                    items(
                        count = dynamicsList.size,
                        key = { "d-${dynamicsList[it].dynamicId}" },
                        contentType = { "space-dynamic" },
                    ) { index ->
                        renderDynamicItem(
                            dynamicsList[index],
                            rowScrollState,
                            Modifier
                                .pinchReflowItemScale(index, itemKey = "d-${dynamicsList[index].dynamicId}")
                                .animateItem(
                                    fadeInSpec = null,
                                    fadeOutSpec = null,
                                    placementSpec = placementSpec,
                                ),
                        )
                    }
                    if (state.isDynamicsLoadingMore) {
                        item(key = "dynamics-loading-more", span = StaggeredGridItemSpan.FullLine) { LoadingState() }
                    }
                }
            } else {
                val rowScrollState = remember(dynamicsListState) { dynamicsListState.asRowScrollState() }
                SpaceListPage(
                    listState = dynamicsListState,
                    active = active,
                    contentTop = contentTop,
                    headerSpacerDp = headerSpacerDp,
                    onHeaderDrag = onHeaderDrag,
                    onLoadMore = { if (active) viewModel.loadMore() },
                    showSkeleton = showDynamicsSkeleton,
                    resetKey = mid,
                    skeleton = {
                        SpaceDynamicsSkeleton(
                            contentTop = contentTop,
                            headerSpacerOffsetPx = skeletonHeaderOffsetPx,
                        )
                    },
                ) {
                    if (dynamicsList.isEmpty() && !state.isDynamicsLoading) {
                        item(key = "dynamics-state") {
                            if (state.dynamicsError != null) {
                                ErrorState(state.dynamicsError.orEmpty(), onRetry = viewModel::retry)
                            } else {
                                EmptyState(if (state.searchKeyword.isNotBlank()) "未找到相关动态" else "还没有动态")
                            }
                        }
                    }
                    items(
                        count = dynamicsList.size,
                        key = { "d-${dynamicsList[it].dynamicId}" },
                        contentType = { "space-dynamic" },
                    ) { index ->
                        renderDynamicItem(dynamicsList[index], rowScrollState, Modifier)
                    }
                    if (state.isDynamicsLoadingMore) {
                        item(key = "dynamics-loading-more") { LoadingState() }
                    }
                }
            }
        }

        SpaceTab.OPUS -> SpaceOpusPage(
            gridState = opusGridState,
            active = active,
            mid = mid,
            isLandscape = isLandscape,
            opusColumns = opusColumns,
            gridSpacing = gridSpacing,
            opusColWidthPx = opusColWidthPx,
            contentTop = contentTop,
            headerSpacerDp = headerSpacerDp,
            skeletonHeaderOffsetPx = skeletonHeaderOffsetPx,
            state = state,
            onHeaderDrag = onHeaderDrag,
            onLoadMore = { if (active) viewModel.loadMore() },
            onRetry = viewModel::retry,
            onOpenOpus = { opusId ->
                nav.push(Route.Opus(opusId, profile?.name?.ifBlank { "图文详情" } ?: "图文详情"))
            },
        )

        SpaceTab.LIKES -> {
            val list = state.filteredLikedVideos
            if (isLandscape) {
                SpaceGridPage(
                    gridState = likesGridState,
                    columns = spaceColumns,
                    gridSpacing = gridSpacing,
                    active = active,
                    contentTop = contentTop,
                    headerSpacerDp = headerSpacerDp,
                    onHeaderDrag = onHeaderDrag,
                    onLoadMore = {},
                    showSkeleton = state.likedVideos.isEmpty() && state.isLikesLoading,
                    resetKey = mid,
                    skeleton = {
                        SpaceVideoGridSkeleton(
                            contentTop = contentTop,
                            columns = spaceColumns,
                            gridSpacing = gridSpacing,
                            headerSpacerOffsetPx = skeletonHeaderOffsetPx,
                            horizontalPadding = spaceHorizontalPadding(spaceColumns),
                        )
                    },
                ) {
                    if (list.isEmpty() && !state.isLikesLoading) {
                        item(key = "likes-state", span = { GridItemSpan(maxLineSpan) }) {
                            if (state.likesError != null) {
                                ErrorState(state.likesError.orEmpty(), onRetry = viewModel::retry)
                            } else {
                                EmptyState(if (state.searchKeyword.isNotBlank()) "未找到相关点赞视频" else "还没有最近点赞")
                            }
                        }
                    }
                    items(
                        count = list.size,
                        key = { "l-${list[it].bvid}" },
                        contentType = { "space-dynamic-like-video" },
                    ) { index ->
                        val video = list[index]
                        SpaceDynamicVideoCard(
                            video = video,
                            columns = spaceColumns,
                            colWidthPx = videoColWidthPx,
                            onClick = { nav.push(Route.Video(video.bvid, initialAspect = video.aspect)) },
                            menuItemsProvider = { rememberSpaceVideoMenuItems(video, profile, container) },
                            modifier = Modifier
                                .pinchReflowItemScale(index, itemKey = "l-${video.bvid}")
                                .animateItem(
                                    fadeInSpec = null,
                                    fadeOutSpec = null,
                                    placementSpec = placementSpec,
                                ),
                        )
                    }
                }
            } else {
                SpaceListPage(
                    listState = likesListState,
                    active = active,
                    contentTop = contentTop,
                    headerSpacerDp = headerSpacerDp,
                    onHeaderDrag = onHeaderDrag,
                    onLoadMore = {},
                    showSkeleton = state.likedVideos.isEmpty() && state.isLikesLoading,
                    resetKey = mid,
                    skeleton = {
                        SpaceVideoListSkeleton(
                            contentTop = contentTop,
                            headerSpacerOffsetPx = skeletonHeaderOffsetPx,
                        )
                    },
                ) {
                    if (list.isEmpty() && !state.isLikesLoading) {
                        item(key = "likes-state") {
                            if (state.likesError != null) {
                                ErrorState(state.likesError.orEmpty(), onRetry = viewModel::retry)
                            } else {
                                EmptyState(if (state.searchKeyword.isNotBlank()) "未找到相关点赞视频" else "还没有最近点赞")
                            }
                        }
                    }
                    items(
                        count = list.size,
                        key = { "l-${list[it].bvid}" },
                        contentType = { "space-like-video" },
                    ) { index ->
                        val video = list[index]
                        LibraryVideoRow(
                            video = video,
                            onClick = { nav.push(Route.Video(video.bvid, initialAspect = video.aspect)) },
                            longPressItemsProvider = { rememberSpaceVideoMenuItems(video, profile, container) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun spaceHorizontalPadding(columns: Int): PaddingValues = if (columns <= 1) {
    rememberSingleColumnHorizontalPadding()
} else {
    val safe = rememberHorizontalSafePadding()
    val dir = LocalLayoutDirection.current
    PaddingValues(
        start = safe.calculateLeftPadding(dir) + 12.dp,
        end = safe.calculateRightPadding(dir) + 12.dp,
    )
}

@Composable
private fun SpaceListPage(
    listState: LazyListState,
    active: Boolean,
    contentTop: Dp,
    headerSpacerDp: Dp,
    onHeaderDrag: (Float) -> Unit,
    onLoadMore: () -> Unit,
    showSkeleton: Boolean = false,
    resetKey: Any? = Unit,
    skeleton: (@Composable () -> Unit)? = null,
    content: LazyListScope.() -> Unit,
) {
    BindScrollToTop(listState, enabled = active)
    LaunchedEffect(listState, active) {
        if (!active) return@LaunchedEffect
        snapshotFlow {
            val info = listState.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: -1) to info.totalItemsCount
        }
            .distinctUntilChanged()
            .collect { (lastVisible, total) ->
                if (total > 0 && lastVisible >= total - 3) onLoadMore()
            }
    }
    val itemSpacing = 8.dp
    val spacerHeight = (headerSpacerDp - itemSpacing).coerceAtLeast(0.dp)
    val headerScrollConnection = rememberSpaceHeaderFallbackScrollConnection(active, onHeaderDrag)
    Box(Modifier.fillMaxSize().nestedScroll(headerScrollConnection)) {
        val listBlock: @Composable () -> Unit = {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().scrollEndHaptic(),
                contentPadding = PaddingValues(
                    start = 12.dp,
                    top = contentTop,
                    end = 12.dp,
                    bottom = 24.dp + navBottomPadding(),
                ),
                verticalArrangement = Arrangement.spacedBy(itemSpacing),
            ) {
                item(key = "space-header-spacer", contentType = "space-header-spacer") {
                    Spacer(Modifier.fillMaxWidth().height(spacerHeight))
                }
                content()
            }
        }
        if (skeleton != null) {
            SkeletonRevealContainer(
                showSkeleton = showSkeleton,
                resetKey = resetKey,
                modifier = Modifier.fillMaxSize(),
                skeleton = skeleton,
                content = listBlock,
            )
        } else {
            listBlock()
        }
    }
}

@Composable
private fun SpaceGridPage(
    gridState: LazyGridState,
    columns: Int,
    gridSpacing: Dp,
    active: Boolean,
    contentTop: Dp,
    headerSpacerDp: Dp,
    onHeaderDrag: (Float) -> Unit,
    onLoadMore: () -> Unit,
    showSkeleton: Boolean = false,
    resetKey: Any? = Unit,
    skeleton: (@Composable () -> Unit)? = null,
    content: LazyGridScope.() -> Unit,
) {
    BindScrollToTop(gridState, enabled = active)
    LaunchedEffect(gridState, active) {
        if (!active) return@LaunchedEffect
        snapshotFlow {
            val info = gridState.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: -1) to info.totalItemsCount
        }
            .distinctUntilChanged()
            .collect { (lastVisible, total) ->
                if (total > 0 && lastVisible >= total - maxOf(4, columns * 2)) onLoadMore()
            }
    }
    val horizontalPadding = spaceHorizontalPadding(columns)
    val dir = LocalLayoutDirection.current
    val spacerHeight = (headerSpacerDp - gridSpacing).coerceAtLeast(0.dp)
    val headerScrollConnection = rememberSpaceHeaderFallbackScrollConnection(active, onHeaderDrag)
    Box(Modifier.fillMaxSize().nestedScroll(headerScrollConnection)) {
        val gridBlock: @Composable () -> Unit = {
            LazyVerticalGrid(
                columns = GridCells.Fixed(columns.coerceAtLeast(1)),
                state = gridState,
                modifier = Modifier.fillMaxSize().scrollEndHaptic(),
                contentPadding = PaddingValues(
                    start = horizontalPadding.calculateLeftPadding(dir),
                    top = contentTop,
                    end = horizontalPadding.calculateRightPadding(dir),
                    bottom = 24.dp + navBottomPadding(),
                ),
                horizontalArrangement = Arrangement.spacedBy(gridSpacing),
                verticalArrangement = Arrangement.spacedBy(gridSpacing),
            ) {
                item(
                    key = "space-header-spacer",
                    span = { GridItemSpan(maxLineSpan) },
                    contentType = "space-header-spacer",
                ) {
                    Spacer(Modifier.fillMaxWidth().height(spacerHeight))
                }
                content()
            }
        }
        if (skeleton != null) {
            SkeletonRevealContainer(
                showSkeleton = showSkeleton,
                resetKey = resetKey,
                modifier = Modifier.fillMaxSize(),
                skeleton = skeleton,
                content = gridBlock,
            )
        } else {
            gridBlock()
        }
    }
}

@Composable
private fun SpaceStaggeredPage(
    gridState: LazyStaggeredGridState,
    columns: Int,
    gridSpacing: Dp,
    active: Boolean,
    contentTop: Dp,
    headerSpacerDp: Dp,
    onHeaderDrag: (Float) -> Unit,
    onLoadMore: () -> Unit,
    showSkeleton: Boolean,
    resetKey: Any?,
    skeleton: @Composable () -> Unit,
    content: LazyStaggeredGridScope.() -> Unit,
) {
    BindScrollToTop(gridState, enabled = active)
    LaunchedEffect(gridState, active) {
        if (!active) return@LaunchedEffect
        snapshotFlow {
            val info = gridState.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: -1) to info.totalItemsCount
        }
            .distinctUntilChanged()
            .collect { (lastVisible, total) ->
                if (total > 0 && lastVisible >= total - maxOf(3, columns * 2)) onLoadMore()
            }
    }
    val horizontalPadding = spaceHorizontalPadding(columns)
    val dir = LocalLayoutDirection.current
    val verticalSpacing = 8.dp
    val spacerHeight = (headerSpacerDp - verticalSpacing).coerceAtLeast(0.dp)
    val headerScrollConnection = rememberSpaceHeaderFallbackScrollConnection(active, onHeaderDrag)
    Box(Modifier.fillMaxSize().nestedScroll(headerScrollConnection)) {
        SkeletonRevealContainer(
            showSkeleton = showSkeleton,
            resetKey = resetKey,
            modifier = Modifier.fillMaxSize(),
            skeleton = skeleton,
        ) {
            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Fixed(columns.coerceAtLeast(1)),
                state = gridState,
                modifier = Modifier.fillMaxSize().scrollEndHaptic(),
                contentPadding = PaddingValues(
                    start = horizontalPadding.calculateLeftPadding(dir),
                    top = contentTop,
                    end = horizontalPadding.calculateRightPadding(dir),
                    bottom = 24.dp + navBottomPadding(),
                ),
                horizontalArrangement = Arrangement.spacedBy(gridSpacing),
                verticalItemSpacing = verticalSpacing,
            ) {
                item(
                    key = "space-header-spacer",
                    span = StaggeredGridItemSpan.FullLine,
                    contentType = "space-header-spacer",
                ) {
                    Spacer(Modifier.fillMaxWidth().height(spacerHeight))
                }
                content()
            }
        }
    }
}

@Composable
private fun SpaceOpusPage(
    gridState: LazyStaggeredGridState,
    active: Boolean,
    mid: Long,
    isLandscape: Boolean,
    opusColumns: Int,
    gridSpacing: Dp,
    opusColWidthPx: Int,
    contentTop: Dp,
    headerSpacerDp: Dp,
    skeletonHeaderOffsetPx: () -> Int,
    state: SpaceUiState,
    onHeaderDrag: (Float) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onOpenOpus: (String) -> Unit,
) {
    val list = state.filteredOpus
    val placementSpec = rememberPinchReflowPlacementSpec()
    val showOpusSkeleton = state.opusItems.isEmpty() &&
        (state.isOpusLoading || !state.hasLoadedOpus) &&
        state.opusError == null
    SpaceStaggeredPage(
        gridState = gridState,
        columns = opusColumns,
        gridSpacing = gridSpacing,
        active = active,
        contentTop = contentTop,
        headerSpacerDp = headerSpacerDp,
        onHeaderDrag = onHeaderDrag,
        onLoadMore = onLoadMore,
        showSkeleton = showOpusSkeleton,
        resetKey = mid,
        skeleton = {
            SpaceOpusSkeleton(
                contentTop = contentTop,
                columns = opusColumns,
                gridSpacing = gridSpacing,
                headerSpacerOffsetPx = skeletonHeaderOffsetPx,
                horizontalPadding = spaceHorizontalPadding(opusColumns),
            )
        },
    ) {
        if (list.isEmpty() && !state.isOpusLoading) {
            item(key = "opus-state", span = StaggeredGridItemSpan.FullLine) {
                if (state.opusError != null) {
                    ErrorState(state.opusError.orEmpty(), onRetry = onRetry)
                } else {
                    EmptyState(if (state.searchKeyword.isNotBlank()) "未找到相关图文" else "还没有图文")
                }
            }
        }
        items(
            count = list.size,
            key = { "o-${list[it].opusId}" },
            contentType = { "space-opus" },
        ) { index ->
            val opus = list[index]
            SpaceOpusWaterfallCard(
                opus = opus,
                colWidthPx = opusColWidthPx,
                onClick = { onOpenOpus(opus.opusId) },
                modifier = Modifier
                    .pinchReflowItemScale(index, itemKey = "o-${opus.opusId}")
                    .animateItem(
                        fadeInSpec = null,
                        fadeOutSpec = null,
                        placementSpec = placementSpec,
                    ),
            )
        }
        if (state.isOpusLoadingMore) {
            item(key = "opus-loading-more", span = StaggeredGridItemSpan.FullLine) { LoadingState() }
        }
    }
}
