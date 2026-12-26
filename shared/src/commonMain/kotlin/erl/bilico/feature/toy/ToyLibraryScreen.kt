package erl.bilico.feature.toy

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import erl.bilico.data.repository.ToyEntry
import erl.bilico.data.repository.ToyRepository
import erl.bilico.data.repository.ToyTab
import erl.bilico.di.AppContainer
import erl.bilico.ui.LocalRouteIsTop
import erl.bilico.ui.NavState
import erl.bilico.ui.Route
import erl.bilico.ui.components.BackIconButton
import erl.bilico.ui.components.EmptyState
import erl.bilico.ui.components.ErrorState
import erl.bilico.ui.components.LoadingState
import erl.bilico.ui.components.SecondaryPagerPage
import erl.bilico.ui.components.navBottomPadding
import erl.bilico.ui.topBarScrollPx
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.basic.TextButton
import io.github.suqi8.coui.kmp.basic.TopAppBarSearchBar
import io.github.suqi8.coui.kmp.basic.TwoRowTopAppBarDefaults
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.squircle.SquircleShape
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val TOY_CATEGORIES = listOf(
    "ALL" to "全部",
    "GAME" to "游戏",
    "INTERACTIVE_PLAY" to "互动玩法",
    "TOOL" to "工具",
    "TEST" to "测试",
    "GUIDE" to "攻略",
    "COLLECTION" to "合集",
    "OTHER" to "其他",
)

private val TOY_TAB_LABELS = listOf("商店", "我的收藏", "近期玩过")

private data class ToyFeedState(
    val entries: List<ToyEntry> = emptyList(),
    val page: Int = 0,
    val hasMore: Boolean = false,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val error: String? = null,
)

@Composable
fun ToyLibraryScreen(
    container: AppContainer,
    nav: NavState,
) {
    val repository = remember(container) { ToyRepository(container.client, container.session) }
    val account by container.session.account.collectAsStateWithLifecycle()
    val accountMid = account?.mid
    val pagerState = rememberPagerState(pageCount = { ToyTab.entries.size })
    val pageListStates = List(ToyTab.entries.size) { rememberLazyListState() }
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val isRouteTop = LocalRouteIsTop.current
    val currentIsRouteTop by rememberUpdatedState(isRouteTop)

    val feeds = remember(repository) {
        mutableStateMapOf<ToyTab, ToyFeedState>().apply {
            ToyTab.entries.forEach { put(it, ToyFeedState()) }
        }
    }
    val generations = remember(repository) { mutableStateMapOf<ToyTab, Int>() }
    val favoriteStates = remember(repository) { mutableStateMapOf<Long, Boolean>() }
    val favoriteErrors = remember(repository) { mutableStateMapOf<Long, String>() }
    val favoriteChecks = remember(repository) { mutableStateMapOf<Long, Boolean>() }
    val favoriteWrites = remember(repository) { mutableStateMapOf<Long, Boolean>() }
    LaunchedEffect(accountMid) {
        favoriteStates.clear()
        favoriteErrors.clear()
        favoriteChecks.clear()
        favoriteWrites.clear()
        listOf(ToyTab.FAVORITES, ToyTab.HISTORY).forEach { tab ->
            generations[tab] = (generations[tab] ?: 0) + 1
            feeds[tab] = ToyFeedState()
        }
    }
    var query by remember { mutableStateOf("") }
    var searchActive by remember { mutableStateOf(false) }
    var category by remember { mutableStateOf("ALL") }

    suspend fun loadPage(tab: ToyTab, queryText: String, categoryKey: String, reset: Boolean) {
        val old = feeds[tab] ?: ToyFeedState()
        if (!reset && (old.isLoading || old.isLoadingMore || !old.hasMore)) return
        val generation = if (reset) {
            ((generations[tab] ?: 0) + 1).also { generations[tab] = it }
        } else {
            generations[tab] ?: 0
        }
        val requestedPage = if (reset) 1 else old.page + 1
        feeds[tab] = if (reset) {
            ToyFeedState(isLoading = true)
        } else {
            old.copy(isLoadingMore = true, error = null)
        }
        val result = repository.load(
            tab = tab,
            page = requestedPage,
            category = if (tab == ToyTab.STORE) categoryKey else "ALL",
            query = if (tab == ToyTab.STORE) queryText else "",
        )
        if ((generations[tab] ?: 0) != generation) return
        result.fold(
            onSuccess = { response ->
                val current = feeds[tab] ?: ToyFeedState()
                feeds[tab] = ToyFeedState(
                    entries = if (reset) response.items else current.entries + response.items,
                    page = requestedPage,
                    hasMore = response.hasMore,
                )
            },
            onFailure = { error ->
                val message = error.message?.takeIf { it.isNotBlank() } ?: "Toy 列表加载失败，请重试"
                val current = feeds[tab] ?: ToyFeedState()
                feeds[tab] = current.copy(isLoading = false, isLoadingMore = false, error = message)
            },
        )
    }

    suspend fun loadFavoriteState(id: Long, force: Boolean = false) {
        if ((!force && favoriteStates.containsKey(id)) || favoriteChecks[id] == true) return
        if (force) favoriteStates.remove(id)
        favoriteChecks[id] = true
        favoriteErrors.remove(id)
        try {
            repository.favoriteState(id).fold(
                onSuccess = { favoriteStates[id] = it },
                onFailure = { error ->
                    favoriteErrors[id] = error.message?.takeIf(String::isNotBlank) ?: "收藏状态暂时无法读取"
                },
            )
        } finally {
            favoriteChecks.remove(id)
        }
    }

    val activeTab = ToyTab.entries[pagerState.currentPage.coerceIn(0, ToyTab.entries.lastIndex)]
    val activeSearchQuery = if (activeTab == ToyTab.STORE) query else ""
    val currentActiveTab by rememberUpdatedState(activeTab)
    val currentAccountMid by rememberUpdatedState(accountMid)
    val currentQuery by rememberUpdatedState(query)
    val currentCategory by rememberUpdatedState(category)
    LaunchedEffect(activeTab, activeSearchQuery, category, accountMid) {
        // Invalidate outstanding requests immediately, before the search debounce.
        generations[activeTab] = (generations[activeTab] ?: 0) + 1
        delay(if (activeSearchQuery.isBlank()) 0 else 350)
        if (activeTab == ToyTab.STORE || accountMid != null) {
            loadPage(activeTab, activeSearchQuery.trim(), category, reset = true)
        } else {
            feeds[activeTab] = ToyFeedState()
        }
    }
    LaunchedEffect(activeTab) {
        if (activeTab != ToyTab.STORE) searchActive = false
    }

    var wasTop by remember { mutableStateOf(false) }
    var leftTop by remember { mutableStateOf(false) }
    LaunchedEffect(isRouteTop, activeTab, accountMid) {
        if (!isRouteTop) {
            if (wasTop) leftTop = true
            wasTop = false
        } else {
            val returning = leftTop
            wasTop = true
            if (returning && activeTab == ToyTab.HISTORY && accountMid != null) {
                delay(250)
                loadPage(activeTab, query.trim(), category, reset = true)
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        var sawPause = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> sawPause = true
                Lifecycle.Event.ON_RESUME -> {
                    if (sawPause && currentIsRouteTop && currentActiveTab == ToyTab.HISTORY && currentAccountMid != null) {
                        sawPause = false
                        scope.launch { loadPage(ToyTab.HISTORY, currentQuery.trim(), currentCategory, reset = true) }
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    SecondaryPagerPage(
        title = "Toy 游戏",
        onBack = nav::pop,
        pagerState = pagerState,
        tabs = TOY_TAB_LABELS,
        onTabSelected = { index -> scope.launch { pagerState.animateScrollToPage(index) } },
        firstRow = {
            if (activeTab == ToyTab.STORE) {
                TopAppBarSearchBar(
                    query = query,
                    onQueryChange = { query = it },
                    expanded = searchActive,
                    onExpandedChange = { searchActive = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = "搜索 Toy 游戏",
                    cancelText = "取消",
                    onSearch = { searchActive = false },
                    onCancel = { query = ""; searchActive = false },
                    searchButtonContentDescription = "搜索 Toy 游戏",
                    extraActions = {
                        TextButton(
                            text = if (feeds[ToyTab.STORE]?.isLoading == true) "刷新中" else "刷新",
                            onClick = { scope.launch { loadPage(ToyTab.STORE, query.trim(), category, reset = true) } },
                        )
                    },
                    titleContent = {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            BackIconButton(onClick = nav::pop)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Toy 游戏",
                                fontSize = 20.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = COUITheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    },
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(TwoRowTopAppBarDefaults.FirstRowHeight)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BackIconButton(onClick = nav::pop)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Toy 游戏",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = COUITheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        text = if (feeds[activeTab]?.isLoading == true) "刷新中" else "刷新",
                        onClick = { scope.launch { loadPage(activeTab, query.trim(), category, reset = true) } },
                    )
                }
            }
        },
        scrollPxForPage = { index -> pageListStates.getOrNull(index)?.topBarScrollPx() ?: 0f },
    ) { pageIndex, contentTop ->
        val tab = ToyTab.entries[pageIndex]
        val listState = pageListStates[pageIndex]
        val feed = feeds[tab] ?: ToyFeedState()
        val loggedIn = accountMid != null
        val pageQuery = if (tab == ToyTab.STORE) query.trim() else ""
        val pageCategory = if (tab == ToyTab.STORE) category else "ALL"

        LaunchedEffect(tab, feed.entries, accountMid) {
            if (loggedIn) feed.entries.forEach { entry -> loadFavoriteState(entry.id) }
        }
        LaunchedEffect(tab, listState, feed.entries.size, feed.hasMore, feed.isLoadingMore, loggedIn, pageQuery, pageCategory) {
            snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index }
                .distinctUntilChanged()
                .collect { lastVisible ->
                    val current = feeds[tab] ?: ToyFeedState()
                    if (tab == ToyTab.entries[pagerState.currentPage.coerceIn(0, ToyTab.entries.lastIndex)] &&
                        loggedIn || tab == ToyTab.STORE && tab == ToyTab.entries[pagerState.currentPage.coerceIn(0, ToyTab.entries.lastIndex)]
                    ) {
                        val total = listState.layoutInfo.totalItemsCount
                        if (lastVisible != null && current.hasMore && !current.isLoading && !current.isLoadingMore && current.error == null &&
                            total > 0 && lastVisible >= total - 3
                        ) {
                            loadPage(tab, pageQuery, pageCategory, reset = false)
                        }
                    }
                }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 12.dp,
                top = contentTop + 8.dp,
                end = 12.dp,
                bottom = 24.dp + navBottomPadding(),
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (tab == ToyTab.STORE) {
                item(key = "toy-categories") {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TOY_CATEGORIES.forEach { (key, label) ->
                            ToyCategoryChip(label, selected = category == key) {
                                if (category != key) category = key
                            }
                        }
                    }
                }
            }

            if (!loggedIn && tab != ToyTab.STORE) {
                item(key = "toy-login-${tab.name}") {
                    EmptyState(
                        text = "登录后查看官方收藏与近期玩过记录",
                        action = { TextButton(text = "去登录", onClick = { nav.push(Route.Login) }) },
                    )
                }
            } else if (feed.entries.isEmpty()) {
                item(key = "toy-state-${tab.name}") {
                    when {
                        feed.isLoading -> LoadingState()
                        feed.error != null -> ErrorState(feed.error, onRetry = {
                            scope.launch { loadPage(tab, query.trim(), category, reset = true) }
                        })
                        else -> EmptyState(
                            text = when (tab) {
                                ToyTab.STORE -> if (query.isBlank()) "暂时没有找到 Toy 游戏" else "没有找到匹配的 Toy 游戏"
                                ToyTab.FAVORITES -> "还没有收藏的 Toy 游戏"
                                ToyTab.HISTORY -> "还没有近期玩过的 Toy 游戏"
                            },
                        )
                    }
                }
            }

            items(items = if (loggedIn || tab == ToyTab.STORE) feed.entries else emptyList(), key = { it.id }, contentType = { "toy-entry" }) { entry ->
                ToyEntryCard(
                    entry = entry,
                    loggedIn = loggedIn,
                    favorite = favoriteStates[entry.id],
                    favoriteError = favoriteErrors[entry.id],
                    checkingFavorite = favoriteChecks[entry.id] == true,
                    favoriteBusy = favoriteWrites[entry.id] == true,
                    onOpen = {
                        nav.push(Route.WebPage(url = entry.url, title = entry.title, impersonateBiliApp = true))
                    },
                    onRetryFavoriteState = { scope.launch { loadFavoriteState(entry.id) } },
                    onFavoriteClick = {
                        if (!loggedIn) {
                            nav.push(Route.Login)
                        } else {
                            val oldFavorite = favoriteStates[entry.id]
                            if (oldFavorite != null && favoriteWrites[entry.id] != true) {
                                favoriteWrites[entry.id] = true
                                scope.launch {
                                    repository.setFavorite(entry.id, favorite = !oldFavorite).fold(
                                        onSuccess = {
                                            favoriteStates[entry.id] = !oldFavorite
                                            favoriteErrors.remove(entry.id)
                                            if (tab == ToyTab.FAVORITES && oldFavorite) {
                                                loadPage(tab, query.trim(), category, reset = true)
                                            }
                                        },
                                        onFailure = { error ->
                                            favoriteStates.remove(entry.id)
                                            favoriteErrors[entry.id] = error.message?.takeIf(String::isNotBlank)
                                                ?: "收藏操作失败，请稍后重试"
                                            loadFavoriteState(entry.id, force = true)
                                            if (favoriteStates.containsKey(entry.id)) {
                                                favoriteErrors[entry.id] = "收藏请求未确认，已同步服务端状态；请按当前状态重试"
                                            }
                                        },
                                    )
                                    favoriteWrites.remove(entry.id)
                                }
                            }
                        }
                    },
                )
            }

            if ((loggedIn || tab == ToyTab.STORE) && feed.entries.isNotEmpty() && feed.error != null) {
                item(key = "toy-error-${tab.name}") {
                    ErrorState(feed.error, onRetry = {
                        scope.launch { loadPage(tab, query.trim(), category, reset = false) }
                    })
                }
            }
            if ((loggedIn || tab == ToyTab.STORE) && feed.isLoadingMore) item(key = "toy-loading-more-${tab.name}") { LoadingState(compact = true) }
            if ((loggedIn || tab == ToyTab.STORE) && feed.entries.isNotEmpty() && feed.hasMore && !feed.isLoadingMore) {
                item(key = "toy-load-more-${tab.name}") {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        TextButton(
                            text = "加载更多",
                            onClick = { scope.launch { loadPage(tab, query.trim(), category, reset = false) } },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ToyCategoryChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val scheme = COUITheme.colorScheme
    val tint = if (selected) scheme.primary else scheme.onSurfaceSecondary
    Box(
        modifier = Modifier
            .clip(SquircleShape(12.dp))
            .background(if (selected) scheme.primary.copy(alpha = 0.14f) else scheme.onSurface.copy(alpha = 0.055f))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = label, fontSize = 13.sp, color = tint, fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal)
    }
}

@Composable
private fun ToyEntryCard(
    entry: ToyEntry,
    loggedIn: Boolean,
    favorite: Boolean?,
    favoriteError: String?,
    checkingFavorite: Boolean,
    favoriteBusy: Boolean,
    onOpen: () -> Unit,
    onRetryFavoriteState: () -> Unit,
    onFavoriteClick: () -> Unit,
) {
    val favoriteActionDescription = when {
        !loggedIn -> "登录后收藏 ${entry.title}"
        favorite == true -> "取消收藏 ${entry.title}"
        else -> "收藏 ${entry.title}"
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(10.dp),
        onClick = onOpen,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .width(124.dp)
                    .aspectRatio(16f / 10f)
                    .clip(SquircleShape(10.dp))
                    .background(COUITheme.colorScheme.onSurface.copy(alpha = 0.06f)),
                contentAlignment = Alignment.Center,
            ) {
                if (entry.posterUrl.isNotBlank()) {
                    AsyncImage(
                        model = entry.posterUrl,
                        contentDescription = "${entry.title} 封面",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Text("Toy", color = COUITheme.colorScheme.onSurfaceSecondary, fontSize = 14.sp)
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = entry.title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = COUITheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = entry.author.ifBlank { "官方 Toy" },
                    fontSize = 12.sp,
                    color = COUITheme.colorScheme.onSurfaceSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${entry.playCount.coerceAtLeast(0)} 次玩过",
                    fontSize = 12.sp,
                    color = COUITheme.colorScheme.onSurfaceSecondary,
                    maxLines = 1,
                )
                if (favoriteError != null) {
                    Text(
                        text = favoriteError,
                        fontSize = 11.sp,
                        color = COUITheme.colorScheme.onSurfaceSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(SquircleShape(12.dp))
                    .clickable(
                        enabled = !favoriteBusy && !checkingFavorite,
                        role = Role.Button,
                        onClick = {
                            when {
                                !loggedIn -> onFavoriteClick()
                                favorite == null -> onRetryFavoriteState()
                                else -> onFavoriteClick()
                            }
                        },
                    )
                    .semantics { contentDescription = favoriteActionDescription },
                contentAlignment = Alignment.Center,
            ) {
                ToyFavoriteIcon(favorite = favorite == true)
            }
        }
    }
}

@Composable
private fun ToyFavoriteIcon(favorite: Boolean) {
    val tint = COUITheme.colorScheme.onSurface
    Canvas(Modifier.size(24.dp)) {
        val center = size.minDimension / 2f
        val outerRadius = center * 0.88f
        val innerRadius = outerRadius * 0.43f
        val star = Path()
        repeat(10) { point ->
            val angle = PI * point / 5.0 - PI / 2.0
            val radius = if (point % 2 == 0) outerRadius else innerRadius
            val x = center + cos(angle).toFloat() * radius
            val y = center + sin(angle).toFloat() * radius
            if (point == 0) star.moveTo(x, y) else star.lineTo(x, y)
        }
        star.close()
        if (favorite) {
            drawPath(star, tint)
        } else {
            drawPath(star, tint, style = Stroke(width = 1.8.dp.toPx()))
        }
    }
}
