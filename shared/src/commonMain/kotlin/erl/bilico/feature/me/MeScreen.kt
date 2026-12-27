package erl.bilico.feature.me

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.overscroll
import androidx.compose.foundation.rememberOverscrollEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.CircleShape
import erl.bilico.data.settings.MessageBadgeMode
import erl.bilico.data.settings.MeLandscapeSection
import erl.bilico.data.settings.totalFor
import erl.bilico.platform.LocalScreenConfig
import erl.bilico.platform.rememberHorizontalSafePadding
import erl.bilico.platform.rememberSingleColumnHorizontalPadding
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import erl.bilico.di.AppContainer
import erl.bilico.feature.login.LoginContent
import erl.bilico.feature.login.LoginViewModel
import erl.bilico.ui.AppBarSurface
import erl.bilico.ui.BlurEffectsEnabled
import erl.bilico.ui.MeIconPalette
import erl.bilico.ui.NavState
import erl.bilico.ui.PinnedBarDensity
import erl.bilico.ui.Route
import erl.bilico.ui.TitleRowHeight
import erl.bilico.ui.glassBarContentTop
import erl.bilico.ui.layerBackdropIf
import erl.bilico.ui.meEntryIconColor
import erl.bilico.ui.pageContainerColor
import erl.bilico.ui.topBarScrollPx
import erl.bilico.ui.components.ConfirmDialog
import erl.bilico.ui.components.MeBangumiIcon
import erl.bilico.ui.components.MeDownloadsIcon
import erl.bilico.ui.components.MeFavoritesIcon
import erl.bilico.ui.components.MeFollowIcon
import erl.bilico.ui.components.MeHistoryIcon
import erl.bilico.ui.components.MeLogoutIcon
import erl.bilico.ui.components.MeMessageIcon
import erl.bilico.ui.components.MeSettingsIcon
import erl.bilico.ui.components.MeSwitchAccountIcon
import erl.bilico.ui.components.MeWebQrAuthorizationIcon
import erl.bilico.ui.components.MeWatchLaterIcon
import erl.bilico.ui.components.ShortListOverscrollHost
import erl.bilico.ui.components.navBottomPadding
import io.github.suqi8.coui.kmp.anim.COUIMoveEase
import io.github.suqi8.coui.kmp.basic.AppBarBlurOverlayDefaults
import io.github.suqi8.coui.kmp.basic.Badge
import io.github.suqi8.coui.kmp.basic.BasicComponent
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.BindScrollToTop
import io.github.suqi8.coui.kmp.basic.CardDefaults
import io.github.suqi8.coui.kmp.basic.CardListPosition
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.ListDetailViewDefaults
import io.github.suqi8.coui.kmp.basic.LocalEdgeToEdge
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.blur.LocalBackdrop
import io.github.suqi8.coui.kmp.blur.rememberLayerBackdrop
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.basic.ArrowRight
import io.github.suqi8.coui.kmp.preference.ArrowPreference
import io.github.suqi8.coui.kmp.squircle.SquircleShape
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.utils.scrollEndHaptic
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun MeScreen(
    container: AppContainer,
    nav: NavState,
    topInset: Dp,
    listState: LazyListState = rememberLazyListState(),
    onEditProfile: () -> Unit = {},
) {
    val account by container.session.account.collectAsStateWithLifecycle()
    val appLoginAvailable by container.session.appLoginAvailable.collectAsStateWithLifecycle()
    val sessions by container.session.sessions.collectAsStateWithLifecycle()
    val unread by container.messages.unread.collectAsStateWithLifecycle()
    val messageBadgeMode by container.settings.messageBadgeMode.collectAsStateWithLifecycle()
    val messageUnreadTypes by container.settings.messageUnreadTypes.collectAsStateWithLifecycle()
    val unreadTotal = unread.totalFor(messageUnreadTypes)
    val downloadTasks by container.downloads.tasks.collectAsStateWithLifecycle()
    val activeDownloadCount = remember(downloadTasks) { downloadTasks.count { it.isActive } }
    val completedDownloadCount = remember(downloadTasks) { downloadTasks.count { it.isCompleted } }
    val activeDownloadProgress = remember(downloadTasks) {
        val active = downloadTasks.filter { it.isActive }
        when {
            active.isEmpty() -> 0f
            active.all { it.totalBytes > 0L } -> {
                val total = active.sumOf { it.totalBytes }.coerceAtLeast(1L)
                (active.sumOf { it.downloadedBytes }.toFloat() / total.toFloat()).coerceIn(0f, 1f)
            }

            else -> {
                (active.sumOf { it.progress.toDouble() } / active.size).toFloat().coerceIn(0f, 1f)
            }
        }
    }
    val current = account
    val scope = rememberCoroutineScope()
    var confirmLogout by remember { mutableStateOf(false) }
    var switchAccounts by remember { mutableStateOf(false) }
    var customizeExpandedOpen by remember { mutableStateOf(false) }
    var focusedSectionId by rememberSaveable { mutableStateOf<String?>(null) }
    val expandedSectionIds by container.settings.meLandscapeSections.collectAsStateWithLifecycle()
    val isLandscape = LocalScreenConfig.current.isLandscape
    val focusedSection = remember(focusedSectionId) { focusedSectionId?.let(MeLandscapeSection::fromId) }
    val activeRightListState = remember(focusedSectionId) { LazyListState() }

    val fallbackOverscroll = rememberOverscrollEffect()
    val fallbackScrollState = rememberScrollableState { 0f }
    val fitsInViewport = !listState.canScrollForward && !listState.canScrollBackward
    BindScrollToTop(if (isLandscape) activeRightListState else listState)

    LaunchedEffect(current?.mid) {
        if (current != null) {
            container.session.refreshProfile()
            container.memberProfile.fetchEditableProfile()
        }
    }

    fun selectOrOpen(section: MeLandscapeSection, fallbackRoute: Route) {
        if (!isLandscape) {
            nav.push(fallbackRoute)
            return
        }
        focusedSectionId = if (focusedSectionId == section.id) null else section.id
    }

    fun LazyListScope.meMenuItems() {
        if (current == null) {
            if (sessions.isNotEmpty()) {
                item(key = "account-switch") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = CardDefaults.GroupCornerRadius,
                        insideMargin = PaddingValues(0.dp),
                        weight = CardDefaults.GroupWeight,
                    ) {
                        EntryRow(
                            title = "切换账号",
                            icon = MeSwitchAccountIcon,
                            palette = MeIconPalette.Blue,
                            position = CardListPosition.None,
                            onClick = { switchAccounts = true },
                        )
                    }
                }
            }
            item(key = "login") {
                LoginSection(
                    container = container,
                    onWebLogin = { nav.push(Route.WebLogin) },
                )
            }
        } else {
            item(key = "profile") {
                ProfileCard(
                    account = current,
                    onOpenSpace = { nav.push(Route.Space(current.mid)) },
                    onOpenFollowing = { nav.push(Route.Following) },
                )
            }
            item(key = "web-qr-authorization") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = CardDefaults.GroupCornerRadius,
                    insideMargin = PaddingValues(0.dp),
                    weight = CardDefaults.GroupWeight,
                ) {
                    EntryRow(
                        title = "网页登录授权",
                        icon = MeWebQrAuthorizationIcon,
                        palette = MeIconPalette.Blue,
                        position = CardListPosition.None,
                        statusText = "用当前账号授权其他网页",
                        onClick = { nav.push(Route.WebQrAuthorization) },
                    )
                }
            }
        }

        item(key = "entries") {
            if (isLandscape) {
                MeLandscapeEntriesCard(
                    focusedSection = focusedSection,
                    unreadCount = if (messageBadgeMode == MessageBadgeMode.HIDDEN) 0 else unreadTotal,
                    unreadBadgeMode = messageBadgeMode,
                    activeDownloadCount = activeDownloadCount,
                    completedDownloadCount = completedDownloadCount,
                    activeDownloadProgress = activeDownloadProgress,
                    onSelectSection = { section ->
                        focusedSectionId = if (focusedSectionId == section.id) null else section.id
                    },
                    onOpenSettings = { nav.push(Route.Settings) },
                )
            } else {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = CardDefaults.GroupCornerRadius,
                    insideMargin = PaddingValues(0.dp),
                    weight = CardDefaults.GroupWeight,
                ) {
                    EntryRow(
                        title = "历史记录",
                        icon = MeHistoryIcon,
                        palette = MeIconPalette.Blue,
                        position = CardListPosition.Head,
                        onClick = { selectOrOpen(MeLandscapeSection.HISTORY, Route.History) },
                    )
                    EntryRow(
                        title = "消息",
                        icon = MeMessageIcon,
                        palette = MeIconPalette.Green,
                        position = CardListPosition.Middle,
                        statusText = if (messageBadgeMode == MessageBadgeMode.NUMBER) {
                            unreadTotal.takeIf { it > 0 }?.toString()
                        } else {
                            null
                        },
                        showRedDot = messageBadgeMode != MessageBadgeMode.HIDDEN && unreadTotal > 0,
                        onClick = { selectOrOpen(MeLandscapeSection.MESSAGES, Route.Messages) },
                    )
                    EntryRow(
                        title = "收藏夹",
                        icon = MeFavoritesIcon,
                        palette = MeIconPalette.Yellow,
                        position = CardListPosition.Middle,
                        onClick = { selectOrOpen(MeLandscapeSection.FAVORITES, Route.Favorites) },
                    )
                    EntryRow(
                        title = "稍后再看",
                        icon = MeWatchLaterIcon,
                        palette = MeIconPalette.Orange,
                        position = CardListPosition.Middle,
                        onClick = { selectOrOpen(MeLandscapeSection.WATCH_LATER, Route.WatchLater) },
                    )
                    EntryRow(
                        title = "离线缓存",
                        icon = MeDownloadsIcon,
                        palette = MeIconPalette.Blue,
                        position = CardListPosition.Middle,
                        endActionReplacement = {
                            OfflineCacheEndAction(
                                activeCount = activeDownloadCount,
                                completedCount = completedDownloadCount,
                                progress = activeDownloadProgress,
                            )
                        },
                        onClick = { selectOrOpen(MeLandscapeSection.DOWNLOADS, Route.Downloads) },
                    )
                    EntryRow(
                        title = "追番",
                        icon = MeBangumiIcon,
                        palette = MeIconPalette.Yellow,
                        position = CardListPosition.Middle,
                        onClick = { selectOrOpen(MeLandscapeSection.BANGUMI, Route.BangumiFollow) },
                    )
                    EntryRow(
                        title = "关注",
                        icon = MeFollowIcon,
                        palette = MeIconPalette.Blue,
                        position = CardListPosition.Middle,
                        onClick = { selectOrOpen(MeLandscapeSection.FOLLOWING, Route.Following) },
                    )
                    EntryRow(
                        title = "设置",
                        icon = MeSettingsIcon,
                        palette = MeIconPalette.Neutral,
                        position = CardListPosition.Tail,
                        onClick = { nav.push(Route.Settings) },
                    )
                }
            }
        }

        if (current != null) {
            item(key = "logout") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = CardDefaults.GroupCornerRadius,
                    insideMargin = PaddingValues(0.dp),
                    weight = CardDefaults.GroupWeight,
                ) {
                    EntryRow(
                        title = "切换账号",
                        icon = MeSwitchAccountIcon,
                        palette = MeIconPalette.Blue,
                        position = CardListPosition.Head,
                        onClick = { switchAccounts = true },
                    )
                    EntryRow(
                        title = "退出登录",
                        icon = MeLogoutIcon,
                        palette = MeIconPalette.Red,
                        position = CardListPosition.Tail,
                        onClick = { confirmLogout = true },
                    )
                }
            }
        }
    }

    if (isLandscape) {
        val pageColor = pageContainerColor()
        val scheme = COUITheme.colorScheme
        val safePadding = rememberHorizontalSafePadding()
        val layoutDirection = LocalLayoutDirection.current
        val leftSafePadding = safePadding.calculateLeftPadding(layoutDirection)
        val rightSafePadding = safePadding.calculateRightPadding(layoutDirection)
        val contentTop = glassBarContentTop(topInset, 10.dp)
        val bottomPadding = 112.dp + navBottomPadding()
        val leftBackdrop = rememberLayerBackdrop()
        val rightBackdrop = rememberLayerBackdrop()
        val defaultSections = remember(expandedSectionIds) {
            expandedSectionIds.mapNotNull(MeLandscapeSection::fromId)
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize().background(pageColor)) {
            val mainWidth = (maxWidth * 0.36f).coerceIn(ListDetailViewDefaults.MinMainWidth, 388.dp)

            Row(Modifier.fillMaxSize()) {
                // 左栏：独立 backdrop + 账号卡片与功能入口 + 独立「我的」顶栏
                Box(
                    modifier = Modifier
                        .width(mainWidth)
                        .fillMaxHeight()
                        .background(pageColor),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .layerBackdropIf(BlurEffectsEnabled, leftBackdrop)
                            .background(pageColor),
                    ) {
                        ShortListOverscrollHost(
                            listState = listState,
                            modifier = Modifier.fillMaxSize(),
                        ) { listScrollEnabled ->
                            LazyColumn(
                                state = listState,
                                userScrollEnabled = listScrollEnabled,
                                overscrollEffect = null,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .scrollEndHaptic(),
                                contentPadding = PaddingValues(
                                    start = 12.dp + leftSafePadding,
                                    top = contentTop,
                                    end = 12.dp,
                                    bottom = bottomPadding,
                                ),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                meMenuItems()
                            }
                        }
                    }

                    CompositionLocalProvider(
                        LocalBackdrop provides if (BlurEffectsEnabled) leftBackdrop else null,
                        LocalEdgeToEdge provides true,
                    ) {
                        MeLandscapeLeftTopBar(
                            listState = listState,
                            leadingInset = leftSafePadding,
                            modifier = Modifier.align(Alignment.TopCenter),
                        )
                    }
                }

                // COUI ListDetailView 0.33dp 分割线
                Box(
                    modifier = Modifier
                        .width(ListDetailViewDefaults.DividerWidth)
                        .fillMaxHeight()
                        .background(scheme.dividerLine),
                )

                // 右栏：独立 backdrop + 方向感知动画内容 + 独立标题与操作顶栏
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(pageColor),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .layerBackdropIf(BlurEffectsEnabled, rightBackdrop)
                            .background(pageColor),
                    ) {
                        MeLandscapeRightPane(
                            container = container,
                            nav = nav,
                            loggedInMid = current?.mid,
                            topInset = topInset,
                            rightSafePadding = rightSafePadding,
                            rightListState = activeRightListState,
                            focusedSection = focusedSection,
                            expandedSectionIds = expandedSectionIds,
                            onOpenCustomize = { customizeExpandedOpen = true },
                        )
                    }

                    CompositionLocalProvider(
                        LocalBackdrop provides if (BlurEffectsEnabled) rightBackdrop else null,
                        LocalEdgeToEdge provides true,
                    ) {
                        MeLandscapeDetailTopBar(
                            focusedSection = focusedSection,
                            defaultSections = defaultSections,
                            listState = activeRightListState,
                            trailingInset = rightSafePadding,
                            nav = nav,
                            onClearFocus = { focusedSectionId = null },
                            onOpenCustomize = { customizeExpandedOpen = true },
                            onEditProfile = onEditProfile,
                            modifier = Modifier.align(Alignment.TopCenter),
                        )
                    }
                }
            }
        }
    } else {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .overscroll(fallbackOverscroll)
                .scrollable(
                    state = fallbackScrollState,
                    orientation = Orientation.Vertical,
                    enabled = fitsInViewport,
                    overscrollEffect = fallbackOverscroll,
                ),
        ) {
            val horizontalPadding = rememberSingleColumnHorizontalPadding()
            val layoutDirection = LocalLayoutDirection.current
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().scrollEndHaptic(),
                contentPadding = PaddingValues(
                    start = horizontalPadding.calculateLeftPadding(layoutDirection),
                    top = topInset + 12.dp,
                    end = horizontalPadding.calculateRightPadding(layoutDirection),
                    bottom = 112.dp + navBottomPadding(),
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                meMenuItems()
            }
        }
    }

    if (customizeExpandedOpen) {
        MeLandscapeDefaultExpandDialog(
            enabledIds = expandedSectionIds,
            onToggle = container.settings::toggleMeLandscapeSection,
            onDismiss = { customizeExpandedOpen = false },
        )
    }

    if (switchAccounts) {
        AccountSwitchDialog(
            sessions = sessions,
            activeMid = current?.mid,
            activeAppLoginAvailable = appLoginAvailable,
            onDismiss = { switchAccounts = false },
            onSwitch = { mid ->
                switchAccounts = false
                scope.launch { container.session.switchAccount(mid) }
            },
            onRemove = { mid ->
                scope.launch { container.session.removeAccount(mid) }
            },
            onAdd = {
                switchAccounts = false
                nav.push(Route.Login)
            },
        )
    }

    if (confirmLogout) {
        ConfirmDialog(
            title = "退出登录",
            message = "只退出当前账号。还有别的已保存账号时会自动换过去，没有的话需要重新扫码或网页登录。",
            confirmText = "退出",
            onDismiss = { confirmLogout = false },
            onConfirm = {
                confirmLogout = false
                container.scope.launch { container.session.logout() }
            },
        )
    }
}

/** 带图标的一行设置项：默认用 COUI 箭头行，传入 [endActionReplacement] 时替换右侧箭头。 */
@Composable
private fun EntryRow(
    title: String,
    icon: ImageVector,
    palette: MeIconPalette,
    position: CardListPosition,
    statusText: String? = null,
    showRedDot: Boolean = false,
    endActionReplacement: (@Composable RowScope.() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val startIcon: @Composable () -> Unit = {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = meEntryIconColor(palette),
            modifier = Modifier.size(24.dp),
        )
    }
    if (endActionReplacement != null) {
        BasicComponent(
            title = title,
            cardListPosition = position,
            startAction = startIcon,
            endActions = endActionReplacement,
            onClick = onClick,
        )
    } else {
        ArrowPreference(
            title = title,
            statusText = statusText,
            showRedDot = showRedDot,
            cardListPosition = position,
            startAction = startIcon,
            onClick = onClick,
        )
    }
}

@Composable
private fun LoginSection(
    container: AppContainer,
    onWebLogin: () -> Unit,
) {
    val loginViewModel: LoginViewModel = viewModel {
        LoginViewModel(container.session)
    }
    val loginState by loginViewModel.state.collectAsStateWithLifecycle()
    DisposableEffect(loginViewModel) {
        onDispose { loginViewModel.stop() }
    }
    LoginContent(
        state = loginState,
        onRefresh = loginViewModel::refreshQr,
        onWebLogin = onWebLogin,
    )
}

@Composable
private fun MeLandscapeLeftTopBar(
    listState: LazyListState,
    leadingInset: Dp,
    modifier: Modifier = Modifier,
) {
    val pageColor = pageContainerColor()
    PinnedBarDensity {
        val density = LocalDensity.current
        val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val barRowHeight = TitleRowHeight
        val pageBarHeight = statusBarTop + barRowHeight
        val barBlurEnabled = BlurEffectsEnabled
        val barScrollFraction: () -> Float = {
            if (barBlurEnabled) {
                AppBarBlurOverlayDefaults.scrollAlpha(listState.topBarScrollPx(), density)
            } else {
                1f
            }
        }
        Box(modifier.fillMaxWidth()) {
            AppBarSurface(
                modifier = Modifier.fillMaxWidth(),
                containerColor = pageColor,
                scrollFraction = barScrollFraction,
            ) {
                Box(Modifier.fillMaxWidth().height(pageBarHeight))
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp + leadingInset, top = statusBarTop, end = 12.dp)
                    .height(barRowHeight),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    text = "我的",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Medium,
                    color = COUITheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    softWrap = false,
                )
            }
        }
    }
}

private data class MeLandscapeEntrySpec(
    val key: String,
    val title: String,
    val icon: ImageVector,
    val palette: MeIconPalette,
    val section: MeLandscapeSection? = null,
)

private val ME_LANDSCAPE_ENTRY_SPECS = listOf(
    MeLandscapeEntrySpec("history", "历史记录", MeHistoryIcon, MeIconPalette.Blue, MeLandscapeSection.HISTORY),
    MeLandscapeEntrySpec("messages", "消息", MeMessageIcon, MeIconPalette.Green, MeLandscapeSection.MESSAGES),
    MeLandscapeEntrySpec("favorites", "收藏夹", MeFavoritesIcon, MeIconPalette.Yellow, MeLandscapeSection.FAVORITES),
    MeLandscapeEntrySpec("watch_later", "稍后再看", MeWatchLaterIcon, MeIconPalette.Orange, MeLandscapeSection.WATCH_LATER),
    MeLandscapeEntrySpec("downloads", "离线缓存", MeDownloadsIcon, MeIconPalette.Blue, MeLandscapeSection.DOWNLOADS),
    MeLandscapeEntrySpec("bangumi", "追番", MeBangumiIcon, MeIconPalette.Yellow, MeLandscapeSection.BANGUMI),
    MeLandscapeEntrySpec("following", "关注", MeFollowIcon, MeIconPalette.Blue, MeLandscapeSection.FOLLOWING),
    MeLandscapeEntrySpec("settings", "设置", MeSettingsIcon, MeIconPalette.Neutral, section = null),
)

@Composable
private fun MeLandscapeEntriesCard(
    focusedSection: MeLandscapeSection?,
    unreadCount: Int,
    unreadBadgeMode: MessageBadgeMode,
    activeDownloadCount: Int,
    completedDownloadCount: Int,
    activeDownloadProgress: Float,
    onSelectSection: (MeLandscapeSection) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val scheme = COUITheme.colorScheme
    val density = LocalDensity.current
    val rowBounds = remember { mutableStateMapOf<String, Pair<Float, Float>>() }
    val indicatorTop = remember { Animatable(0f) }
    val indicatorHeight = remember { Animatable(0f) }
    val activeKey = focusedSection?.id
    val activeBounds = activeKey?.let { key ->
        ME_LANDSCAPE_ENTRY_SPECS.firstOrNull { it.section?.id == key }?.let { rowBounds[it.key] }
    }
    var hadSelection by remember { mutableStateOf(activeBounds != null) }

    val indicatorAlpha by animateFloatAsState(
        targetValue = if (activeBounds != null) 1f else 0f,
        animationSpec = tween(durationMillis = 180, easing = COUIMoveEase),
        label = "me_entry_indicator_alpha",
    )

    LaunchedEffect(activeBounds) {
        val (targetTop, targetHeight) = activeBounds ?: run {
            hadSelection = false
            return@LaunchedEffect
        }
        if (!hadSelection) {
            indicatorTop.snapTo(targetTop)
            indicatorHeight.snapTo(targetHeight)
            hadSelection = true
        } else {
            launch {
                indicatorTop.animateTo(
                    targetValue = targetTop,
                    animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f),
                )
            }
            launch {
                indicatorHeight.animateTo(
                    targetValue = targetHeight,
                    animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f),
                )
            }
        }
    }

    val itemShape = remember {
        SquircleShape(
            cornerRadius = (CardDefaults.GroupCornerRadius - 6.dp).coerceAtLeast(12.dp),
            capsuleCircleBlend = false,
            weight = CardDefaults.GroupWeight,
        )
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = CardDefaults.GroupCornerRadius,
        insideMargin = PaddingValues(6.dp),
        weight = CardDefaults.GroupWeight,
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            if (indicatorHeight.value > 0f && indicatorAlpha > 0.001f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .offset { IntOffset(0, indicatorTop.value.roundToInt()) }
                        .height(with(density) { indicatorHeight.value.toDp() })
                        .graphicsLayer { alpha = indicatorAlpha }
                        .clip(itemShape)
                        .background(scheme.primary.copy(alpha = 0.12f)),
                )
            }

            Column(modifier = Modifier.fillMaxWidth()) {
                ME_LANDSCAPE_ENTRY_SPECS.forEach { spec ->
                    val selected = spec.section != null && spec.section == focusedSection
                    val interactionSource = remember(spec.key) { MutableInteractionSource() }
                    val pressed by interactionSource.collectIsPressedAsState()
                    val pressScale by animateFloatAsState(
                        targetValue = if (pressed) 0.975f else 1f,
                        animationSpec = spring(
                            dampingRatio = 0.82f,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                        label = "me_entry_press_scale",
                    )
                    val pressOverlayAlpha by animateFloatAsState(
                        targetValue = if (pressed && !selected) 0.05f else 0f,
                        animationSpec = tween(durationMillis = 120),
                        label = "me_entry_press_alpha",
                    )
                    val textColor by animateColorAsState(
                        targetValue = if (selected) scheme.primary else scheme.onSurface,
                        animationSpec = tween(durationMillis = 200, easing = COUIMoveEase),
                        label = "me_entry_text_color",
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned { coords ->
                                val top = coords.positionInParent().y
                                val height = coords.size.height.toFloat()
                                val existing = rowBounds[spec.key]
                                if (existing == null || existing.first != top || existing.second != height) {
                                    rowBounds[spec.key] = top to height
                                }
                            }
                            .graphicsLayer {
                                scaleX = pressScale
                                scaleY = pressScale
                            }
                            .clip(itemShape)
                            .background(scheme.onSurface.copy(alpha = pressOverlayAlpha))
                            .clickable(
                                interactionSource = interactionSource,
                                indication = null,
                                onClick = {
                                    if (spec.section != null) onSelectSection(spec.section)
                                    else onOpenSettings()
                                },
                            )
                            .padding(horizontal = 12.dp, vertical = 12.dp)
                            .testTag("me_landscape_entry_${spec.key}"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = spec.icon,
                            contentDescription = spec.title,
                            tint = meEntryIconColor(spec.palette),
                            modifier = Modifier.size(24.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = spec.title,
                            style = COUITheme.textStyles.headline1,
                            fontWeight = FontWeight.Medium,
                            color = textColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        when (spec.section) {
                            MeLandscapeSection.MESSAGES -> when {
                                unreadCount <= 0 -> Unit
                                unreadBadgeMode == MessageBadgeMode.DOT -> {
                                    Spacer(Modifier.width(8.dp))
                                    Box(
                                        Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(scheme.error),
                                    )
                                }
                                else -> {
                                    Spacer(Modifier.width(8.dp))
                                    Badge(count = unreadCount)
                                }
                            }

                            MeLandscapeSection.DOWNLOADS -> {
                                Spacer(Modifier.width(8.dp))
                                OfflineCacheEndAction(
                                    activeCount = activeDownloadCount,
                                    completedCount = completedDownloadCount,
                                    progress = activeDownloadProgress,
                                )
                            }

                            null -> {
                                Spacer(Modifier.width(8.dp))
                                Icon(
                                    imageVector = COUIIcons.Basic.ArrowRight,
                                    contentDescription = null,
                                    tint = scheme.onSurfaceSecondary.copy(alpha = 0.6f),
                                    modifier = Modifier.size(16.dp),
                                )
                            }

                            else -> Unit
                        }
                    }
                }
            }
        }
    }
}
