package erl.bilico.feature.toy

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import erl.bilico.data.settings.ToyGameEntry
import erl.bilico.data.settings.toyGameIdentity
import erl.bilico.di.AppContainer
import erl.bilico.ui.NavState
import erl.bilico.ui.Route
import erl.bilico.ui.components.BackIconButton
import erl.bilico.ui.components.SearchClearButton
import erl.bilico.ui.components.SecondaryPagerPage
import erl.bilico.ui.components.navBottomPadding
import erl.bilico.ui.topBarScrollPx
import io.github.suqi8.coui.kmp.basic.HighlightedIconButton
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.basic.TextButton
import io.github.suqi8.coui.kmp.basic.TopAppBarDefaults
import io.github.suqi8.coui.kmp.basic.TopAppBarSearchBar
import io.github.suqi8.coui.kmp.basic.TwoRowTopAppBarDefaults
import io.github.suqi8.coui.kmp.basic.couiTopAppBarActionItem
import io.github.suqi8.coui.kmp.theme.COUITheme
import kotlinx.coroutines.launch

private const val TOY_SQUARE_URL = "https://www.bilibili.com/h5/btoy/square/"

private val ToySquareStoreIcon: ImageVector = ImageVector.Builder(
    name = "ToySquareStore",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
).apply {
    path(
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 1.8f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    ) {
        moveTo(5.5f, 4.5f)
        lineTo(4f, 10f)
        lineTo(4f, 20f)
        lineTo(20f, 20f)
        lineTo(20f, 10f)
        lineTo(18.5f, 4.5f)
        close()
        moveTo(3.5f, 10f)
        horizontalLineTo(20.5f)
        moveTo(7f, 7.5f)
        horizontalLineTo(17f)
        moveTo(9f, 20f)
        verticalLineTo(14f)
        horizontalLineTo(15f)
        verticalLineTo(20f)
    }
}.build()

@Composable
fun ToyLibraryScreen(
    container: AppContainer,
    nav: NavState,
) {
    val history by container.settings.toyGameHistory.collectAsStateWithLifecycle()
    val favorites by container.settings.toyGameFavorites.collectAsStateWithLifecycle()
    val pagerState = rememberPagerState(pageCount = { 2 })
    val historyListState = rememberLazyListState()
    val favoritesListState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var searchQuery by remember { mutableStateOf("") }
    var searchExpanded by remember { mutableStateOf(false) }

    SecondaryPagerPage(
        title = "Toy 游戏管理",
        onBack = nav::pop,
        pagerState = pagerState,
        tabs = listOf("玩过历史", "收藏"),
        onTabSelected = { index -> scope.launch { pagerState.animateScrollToPage(index) } },
        firstRow = {
            val currentTab = if (pagerState.currentPage == 0) "玩过历史" else "收藏"
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(TwoRowTopAppBarDefaults.FirstRowHeight),
                contentAlignment = Alignment.Center,
            ) {
                TopAppBarSearchBar(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    expanded = searchExpanded,
                    onExpandedChange = { searchExpanded = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = "筛选$currentTab",
                    cancelText = "取消",
                    onSearch = {},
                    onCancel = {
                        searchExpanded = false
                        searchQuery = ""
                    },
                    searchButtonContentDescription = "筛选 Toy 记录",
                    gradientColor = Color.Transparent,
                    titleContent = {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            BackIconButton(onClick = nav::pop)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Toy 游戏管理",
                                fontSize = with(LocalDensity.current) {
                                    TopAppBarDefaults.ToolbarTitleTextSize.toSp()
                                },
                                fontWeight = FontWeight(550),
                                color = COUITheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                softWrap = false,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    },
                    extraActions = {
                        HighlightedIconButton(
                            onClick = {
                                nav.push(
                                    Route.WebPage(
                                        url = TOY_SQUARE_URL,
                                        title = "Toy 广场",
                                        // The H5 browser branch uses the signed-in web session rather than
                                        // unsupported native auth.getUserInfo JSB calls.
                                        impersonateBiliApp = false,
                                    ),
                                )
                            },
                            modifier = Modifier.couiTopAppBarActionItem(),
                        ) {
                            Icon(ToySquareStoreIcon, "Toy 广场", Modifier.size(24.dp))
                        }
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            SearchClearButton(onClick = { searchQuery = "" })
                        }
                    },
                )
            }
        },
        scrollPxForPage = { index ->
            if (index == 0) historyListState.topBarScrollPx() else favoritesListState.topBarScrollPx()
        },
    ) { pageIndex, contentTop ->
        val isHistoryTab = pageIndex == 0
        val entries = if (isHistoryTab) history else favorites
        val filteredEntries = remember(entries, searchQuery) {
            val query = searchQuery.trim()
            if (query.isBlank()) entries else entries.filter {
                it.title.contains(query, ignoreCase = true) || it.url.contains(query, ignoreCase = true)
            }
        }
        val favoriteKeys = remember(favorites) { favorites.map { toyGameIdentity(it.url) }.toSet() }
        ToyGameList(
            entries = filteredEntries,
            isHistoryTab = isHistoryTab,
            listState = if (isHistoryTab) historyListState else favoritesListState,
            contentTop = contentTop,
            emptyMessage = when {
                searchQuery.isNotBlank() -> "没有匹配的 Toy"
                isHistoryTab -> "在 BiliCO 打开 Toy 后，会自动记录在这里"
                else -> "在玩过历史中收藏 Toy，即可在这里管理"
            },
            isFavorite = { entry -> toyGameIdentity(entry.url) in favoriteKeys },
            onOpen = { entry ->
                nav.push(
                    Route.WebPage(
                        url = entry.url,
                        title = entry.title,
                        impersonateBiliApp = true,
                    ),
                )
            },
            onToggleFavorite = container.settings::toggleToyFavorite,
            onRemove = { entry ->
                if (isHistoryTab) {
                    container.settings.removeToyHistory(entry.url)
                } else {
                    container.settings.removeToyFavorite(entry.url)
                }
            },
        )
    }
}

@Composable
private fun ToyGameList(
    entries: List<ToyGameEntry>,
    isHistoryTab: Boolean,
    listState: LazyListState,
    contentTop: Dp,
    emptyMessage: String,
    isFavorite: (ToyGameEntry) -> Boolean,
    onOpen: (ToyGameEntry) -> Unit,
    onToggleFavorite: (ToyGameEntry) -> Unit,
    onRemove: (ToyGameEntry) -> Unit,
) {
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 12.dp,
            top = contentTop,
            end = 12.dp,
            bottom = 24.dp + navBottomPadding(),
        ),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (entries.isEmpty()) {
            item(key = "toy-empty-$isHistoryTab-$emptyMessage") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = emptyMessage,
                        color = COUITheme.colorScheme.onSurface.copy(alpha = 0.68f),
                    )
                }
            }
        } else {
            items(entries, key = { toyGameIdentity(it.url) }) { entry ->
                ToyGameRow(
                    entry = entry,
                    isHistoryTab = isHistoryTab,
                    isFavorite = isFavorite(entry),
                    onOpen = { onOpen(entry) },
                    onToggleFavorite = { onToggleFavorite(entry) },
                    onRemove = { onRemove(entry) },
                )
            }
        }
    }
}

@Composable
private fun ToyGameRow(
    entry: ToyGameEntry,
    isHistoryTab: Boolean,
    isFavorite: Boolean,
    onOpen: () -> Unit,
    onToggleFavorite: () -> Unit,
    onRemove: () -> Unit,
) {
    androidx.compose.foundation.layout.Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            androidx.compose.foundation.layout.Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.title,
                    fontWeight = FontWeight(550),
                    color = COUITheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = entry.url.substringAfter("/toy/", entry.url),
                    fontSize = 12.sp,
                    color = COUITheme.colorScheme.onSurface.copy(alpha = 0.62f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            if (isHistoryTab) {
                TextButton(
                    text = if (isFavorite) "取消收藏" else "收藏",
                    onClick = onToggleFavorite,
                )
            }
            TextButton(
                text = if (isHistoryTab) "移除记录" else "取消收藏",
                onClick = onRemove,
            )
        }
    }
}
