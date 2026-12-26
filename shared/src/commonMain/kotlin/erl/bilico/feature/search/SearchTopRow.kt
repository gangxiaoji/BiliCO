package erl.bilico.feature.search

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import erl.bilico.data.settings.HomeTopBarShortcut
import erl.bilico.data.settings.HomeTopBarShortcutsLayout
import erl.bilico.ui.HomeTopBarShortcutButton
import erl.bilico.ui.LocalVerticalRailActive
import erl.bilico.ui.LocalVerticalRailCameraCenterY
import erl.bilico.ui.NavState
import erl.bilico.ui.Route
import erl.bilico.ui.TitleRowHeight
import erl.bilico.ui.VerticalRailInlineSearchSlot
import erl.bilico.ui.components.SearchClearButton
import erl.bilico.ui.pageContainerColor
import io.github.suqi8.coui.kmp.basic.HighlightedIconButton
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.SearchFilterTopAppBar
import io.github.suqi8.coui.kmp.basic.TopAppBarDefaults
import io.github.suqi8.coui.kmp.basic.TopAppBarSearchBar
import io.github.suqi8.coui.kmp.basic.couiTopAppBarActionItem
import io.github.suqi8.coui.kmp.blur.LocalBackdrop
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Sort
import io.github.suqi8.coui.kmp.theme.COUITheme

/**
 * 便签两行顶栏中搜索框行与胶囊行之间的间距：便签第一行 52dp 里 40dp 搜索框下方留 6dp，
 * 再加 SecondRowGap(11dp) 共 17dp 间隙；此处第一行 44dp 里搜索框下方留 2dp，因此第二行
 * 从第一行底再往下空 15dp，使搜索框与胶囊之间的视觉距离同样保持 17dp。
 */
internal val SearchChipRowGap = 15.dp

/**
 * 推荐页顶栏：搜索框一行，搜索结果态下再挂一行分类胶囊，两行共用一块玻璃。
 *
 * 材质、两行布局与胶囊采样由 coui 的 [SearchFilterTopAppBar] 统一处理：两行结果态默认
 * 使用 `TwoRowTopAppBarDefaults.ExtraHeight`（6dp）与双行渐隐曲线，在第一张结果卡顶边之上
 * 归零；没有结果时不传筛选行，栏高与渐隐带回到单行默认值。这里只负责搜索框本身。
 */
@Composable
internal fun FeedTitleRow(
    searchState: SearchUiState,
    onQueryChange: (String) -> Unit,
    searchExpanded: Boolean,
    onSearchOpen: () -> Unit,
    onSearchCancel: () -> Unit,
    onSearchSubmit: (String) -> Unit,
    avatarUrl: String?,
    accountMid: Long?,
    onAvatarClick: () -> Unit,
    topBarShortcuts: HomeTopBarShortcutsLayout,
    onFeedRefresh: () -> Unit,
    nav: NavState,
    collapsed: () -> Float,
    showingResults: Boolean,
    onTabChange: (Int) -> Unit,
    onSortMenuOpen: () -> Unit,
    panelAlpha: () -> Float,
    modifier: Modifier = Modifier,
    inlineTabs: (@Composable () -> Unit)? = null,
) {
    val density = LocalDensity.current
    val titleHeightPx = with(density) { TitleRowHeight.toPx() }
    // 搜索展开时会瞬间收起右侧搜索/消息按钮，导致父容器宽度变宽；锁住标签栏常态宽度，防止淡出瞬间向右拉宽。
    var restingTabsWidthPx by remember(topBarShortcuts.left) { mutableIntStateOf(0) }
    val verticalRailActive = LocalVerticalRailActive.current
    val showMorphingSearchButton = !verticalRailActive && topBarShortcuts.right.firstOrNull() == HomeTopBarShortcut.SEARCH
    val trailingRightShortcuts = if (verticalRailActive) {
        emptyList()
    } else if (showMorphingSearchButton) {
        topBarShortcuts.right.drop(1)
    } else {
        topBarShortcuts.right
    }
    val leftShortcut = topBarShortcuts.left
    SearchTopAppBar(
        searchState = searchState,
        onQueryChange = onQueryChange,
        searchExpanded = searchExpanded,
        onSearchOpen = onSearchOpen,
        onSearchCancel = onSearchCancel,
        onSearchSubmit = onSearchSubmit,
        showingResults = showingResults,
        onTabChange = onTabChange,
        onSortMenuOpen = onSortMenuOpen,
        panelAlpha = panelAlpha,
        collapsed = collapsed,
        showSearchButton = showMorphingSearchButton,
        verticalRailInlineSearch = verticalRailActive,
        titleContent = {
            if (inlineTabs != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(TitleRowHeight),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (leftShortcut != null) {
                        HomeTopBarShortcutButton(
                            shortcut = leftShortcut,
                            nav = nav,
                            avatarUrl = avatarUrl,
                            accountMid = accountMid,
                            onAvatarClick = onAvatarClick,
                            onSearchOpen = onSearchOpen,
                            onFeedRefresh = onFeedRefresh,
                            enabled = !searchExpanded,
                        )
                        Spacer(Modifier.width(TopAppBarDefaults.NavigationIconGap))
                    }
                    Box(
                        modifier = if (searchExpanded && restingTabsWidthPx > 0) {
                            Modifier
                                .widthIn(max = with(density) { restingTabsWidthPx.toDp() })
                                .fillMaxWidth()
                        } else {
                            Modifier
                                .weight(1f)
                                .onSizeChanged { restingTabsWidthPx = it.width }
                        },
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        inlineTabs()
                    }
                    Spacer(Modifier.width(6.dp))
                }
            } else {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(TitleRowHeight)
                        .clipToBounds(),
                ) {
                    if (leftShortcut != null) {
                        HomeTopBarShortcutButton(
                            shortcut = leftShortcut,
                            nav = nav,
                            avatarUrl = avatarUrl,
                            accountMid = accountMid,
                            onAvatarClick = onAvatarClick,
                            onSearchOpen = onSearchOpen,
                            onFeedRefresh = onFeedRefresh,
                            enabled = !searchExpanded && collapsed() < 0.95f,
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .graphicsLayer {
                                    translationY = -collapsed() * titleHeightPx / 2f
                                },
                        )
                    }
                }
            }
        },
        extraActions = {
            HighlightedIconButton(
                onClick = { if (!searchExpanded) nav.push(Route.ToyLibrary) },
                modifier = Modifier.width(40.dp),
            ) {
                ToyGamepadIcon()
            }
            trailingRightShortcuts.forEach { shortcut ->
                HomeTopBarShortcutButton(
                    shortcut = shortcut,
                    nav = nav,
                    avatarUrl = avatarUrl,
                    accountMid = accountMid,
                    onAvatarClick = onAvatarClick,
                    onSearchOpen = onSearchOpen,
                    onFeedRefresh = onFeedRefresh,
                    enabled = !searchExpanded,
                    wrapAvatarInActionSlot = true,
                )
            }
        },
        modifier = modifier,
    )
}

@Composable
private fun ToyGamepadIcon() {
    val tint = COUITheme.colorScheme.primary
    Canvas(
        modifier = Modifier
            .size(24.dp)
            .semantics { contentDescription = "Toy 游戏管理" },
    ) {
        val scale = size.minDimension / 24f
        fun x(value: Float) = value * scale
        val body = Path().apply {
            moveTo(x(7f), x(7.5f))
            lineTo(x(17f), x(7.5f))
            cubicTo(x(19.1f), x(7.5f), x(20.7f), x(8.9f), x(21.2f), x(11.2f))
            lineTo(x(22.3f), x(16.7f))
            cubicTo(x(22.6f), x(18.4f), x(21.4f), x(19.7f), x(20f), x(19.7f))
            cubicTo(x(19.3f), x(19.7f), x(18.7f), x(19.4f), x(18.1f), x(18.9f))
            lineTo(x(15.9f), x(17f))
            lineTo(x(8.1f), x(17f))
            lineTo(x(5.9f), x(18.9f))
            cubicTo(x(5.3f), x(19.4f), x(4.7f), x(19.7f), x(4f), x(19.7f))
            cubicTo(x(2.6f), x(19.7f), x(1.4f), x(18.4f), x(1.7f), x(16.7f))
            lineTo(x(2.8f), x(11.2f))
            cubicTo(x(3.3f), x(8.9f), x(4.9f), x(7.5f), x(7f), x(7.5f))
            close()
        }
        drawPath(
            path = body,
            color = tint,
            style = Stroke(width = x(1.8f), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        drawLine(tint, androidx.compose.ui.geometry.Offset(x(4.5f), x(12.2f)), androidx.compose.ui.geometry.Offset(x(8.5f), x(12.2f)), x(1.8f), StrokeCap.Round)
        drawLine(tint, androidx.compose.ui.geometry.Offset(x(6.5f), x(10.2f)), androidx.compose.ui.geometry.Offset(x(6.5f), x(14.2f)), x(1.8f), StrokeCap.Round)
        drawCircle(
            color = tint,
            radius = x(1.05f),
            center = androidx.compose.ui.geometry.Offset(x(16.7f), x(11.2f)),
            style = Stroke(width = x(1.8f)),
        )
        drawCircle(
            color = tint,
            radius = x(1.05f),
            center = androidx.compose.ui.geometry.Offset(x(18.8f), x(13.3f)),
            style = Stroke(width = x(1.8f)),
        )
    }
}

/** 通用搜索双行玻璃顶栏，供首页展开搜索与独立搜索页复用。 */
@Composable
internal fun SearchTopAppBar(
    searchState: SearchUiState,
    onQueryChange: (String) -> Unit,
    searchExpanded: Boolean,
    onSearchOpen: () -> Unit,
    onSearchCancel: () -> Unit,
    onSearchSubmit: (String) -> Unit,
    showingResults: Boolean,
    onTabChange: (Int) -> Unit,
    onSortMenuOpen: () -> Unit,
    panelAlpha: () -> Float,
    modifier: Modifier = Modifier,
    collapsed: () -> Float = { 0f },
    showSearchButton: Boolean = true,
    verticalRailInlineSearch: Boolean = false,
    titleContent: (@Composable () -> Unit)? = null,
    extraActions: (@Composable RowScope.() -> Unit)? = null,
) {
    val titleHeightPx = with(LocalDensity.current) { TitleRowHeight.toPx() }
    val cameraCenterY = LocalVerticalRailCameraCenterY.current
    val statusBarTopDp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val railHeaderTopPad = if (verticalRailInlineSearch) {
        if (cameraCenterY != null) {
            (cameraCenterY - statusBarTopDp - TitleRowHeight / 2f).coerceAtLeast(0.dp)
        } else {
            (12.dp - statusBarTopDp).coerceAtLeast(0.dp)
        }
    } else {
        0.dp
    }
    val filterTabs = remember(searchState.tabCounts) {
        buildSearchResultTabs(searchState.tabCounts)
    }
    SearchFilterTopAppBar(
        filters = if (showingResults) filterTabs else null,
        selectedFilter = searchState.tab,
        onFilterSelected = onTabChange,
        modifier = modifier,
        firstRowHeight = TitleRowHeight + railHeaderTopPad,
        rowGap = SearchChipRowGap,
        leadingIcon = COUIIcons.Sort,
        onLeadingIconClick = onSortMenuOpen,
        containerColor = pageContainerColor(),
        backdrop = LocalBackdrop.current,
        scrollFraction = panelAlpha,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(TitleRowHeight + railHeaderTopPad)
                .then(if (verticalRailInlineSearch) Modifier.padding(top = railHeaderTopPad) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .drawWithContent { if (1f - collapsed() > 0.001f) drawContent() }
                    .graphicsLayer {
                        translationY = -collapsed() * titleHeightPx / 2f
                        alpha = 1f - collapsed()
                    },
                contentAlignment = Alignment.Center,
            ) {
                val searchKeyModifier = Modifier
                    .fillMaxWidth()
                    .onPreviewKeyEvent { event ->
                        val enter = event.key == Key.Enter ||
                            event.key == Key.NumPadEnter ||
                            event.key == Key.Search
                        if (searchExpanded && event.type == KeyEventType.KeyDown && enter) {
                            onSearchSubmit(searchState.query)
                            true
                        } else {
                            false
                        }
                    }
                val searchTrailing: @Composable () -> Unit = {
                    if (searchState.query.isNotEmpty()) {
                        SearchClearButton(
                            onClick = { onQueryChange("") },
                        )
                    }
                }
                if (verticalRailInlineSearch) {
                    VerticalRailInlineSearchSlot(
                        expanded = searchExpanded,
                        titleContent = { titleContent?.invoke() },
                        searchContent = {
                            TopAppBarSearchBar(
                                query = searchState.query,
                                onQueryChange = onQueryChange,
                                expanded = true,
                                onExpandedChange = { isExpanded ->
                                    if (isExpanded) onSearchOpen() else onSearchCancel()
                                },
                                modifier = searchKeyModifier,
                                placeholder = "搜索视频 / 番剧 / 直播 / 用户 / 专栏",
                                cancelText = null,
                                onSearch = onSearchSubmit,
                                onCancel = onSearchCancel,
                                enabled = searchExpanded || collapsed() < 0.95f,
                                showSearchButton = false,
                                searchButtonContentDescription = "搜索",
                                gradientColor = Color.Transparent,
                                titleContent = {},
                                trailingIcon = searchTrailing,
                            )
                        },
                    )
                } else {
                    TopAppBarSearchBar(
                        query = searchState.query,
                        onQueryChange = onQueryChange,
                        expanded = searchExpanded,
                        onExpandedChange = { isExpanded ->
                            if (isExpanded) onSearchOpen() else onSearchCancel()
                        },
                        modifier = searchKeyModifier,
                        placeholder = "搜索视频 / 番剧 / 直播 / 用户 / 专栏",
                        cancelText = "取消",
                        onSearch = onSearchSubmit,
                        onCancel = onSearchCancel,
                        enabled = searchExpanded || collapsed() < 0.95f,
                        showSearchButton = showSearchButton,
                        searchButtonContentDescription = "搜索",
                        gradientColor = Color.Transparent,
                        titleContent = titleContent,
                        extraActions = extraActions,
                        trailingIcon = searchTrailing,
                    )
                }
            }
        }
    }
}
