package erl.bilico.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import erl.bilico.data.settings.HomeTabType
import erl.bilico.data.settings.RankingSectionStyle
import erl.bilico.feature.dynamic.DynamicFilters
import erl.bilico.feature.dynamic.DynamicScrollStates
import erl.bilico.feature.feed.FeedScrollStates
import erl.bilico.feature.rank.RANKING_SECTIONS
import erl.bilico.platform.LocalScreenConfig
import erl.bilico.ui.components.BiliSegmentTabRow
import erl.bilico.ui.components.CouiMenuItem
import erl.bilico.ui.components.CouiPopupMenu
import io.github.suqi8.coui.kmp.anim.COUIOutEase
import io.github.suqi8.coui.kmp.basic.AppBarBlurOverlayDefaults
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.LocalEdgeToEdge
import io.github.suqi8.coui.kmp.basic.LocalScrollToTopController
import io.github.suqi8.coui.kmp.basic.PopupPositionProvider
import io.github.suqi8.coui.kmp.basic.TabRowDefaults
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.basic.TopAppBarDefaults
import io.github.suqi8.coui.kmp.basic.TwoRowTopAppBar
import io.github.suqi8.coui.kmp.basic.TwoRowTopAppBarDefaults
import io.github.suqi8.coui.kmp.blur.LocalBackdrop
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.basic.ArrowUpDown
import io.github.suqi8.coui.kmp.theme.COUITheme
import kotlin.math.roundToInt

/**
 * 首页常驻顶栏材质：有分段胶囊的页签（推荐、动态）共用一块连续的 [TwoRowTopAppBar] 玻璃，
 * 切换时整条栏随 `collapsed` 平滑上下滚动到目标页的位置，第二行内的胶囊通过 [Crossfade]
 * 淡出淡入交换；切到「我的」等无标签页时立即卸载双行顶栏，退回单行 [AppBarSurface]，零残留。
 * 页面自己录了 `layerBackdrop`，所以材质一律 `platformRenderer = false`。
 */
@Composable
internal fun MainBarUnderlay(
    tab: Int,
    loggedIn: Boolean,
    collapsed: () -> Float,
    feedTabs: List<HomeTabType>,
    feedTabLabels: List<String>,
    feedPager: PagerState,
    feedScrollStates: FeedScrollStates,
    onSegment: (Int) -> Unit,
    dynamicPager: PagerState,
    dynamicScrollStates: DynamicScrollStates,
    meListState: LazyListState,
    onDynamicFilter: (Int) -> Unit,
    onFeedReselect: () -> Unit,
    onDynamicReselect: () -> Unit,
    onDoubleTap: () -> Unit,
    searchExpanded: Boolean,
    panelCovering: Boolean,
    bounds: TopBarBounds,
    modifier: Modifier = Modifier,
    /** 列表滚动像素所在的密度；本组件通常挂在钉住密度里，需要页面密度来换算渐显距离。 */
    scrollDensity: Density = LocalDensity.current,
    rankingSectionIndex: Int = 0,
    onRankingSectionSelect: (Int) -> Unit = {},
    rankingSectionStyle: RankingSectionStyle = RankingSectionStyle.CHIPS,
    rankingSectionArrow: Boolean = true,
    singleRowFeedTopBar: Boolean = false,
) {
    val density = LocalDensity.current
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val verticalRailActive = LocalVerticalRailActive.current
    val cameraCenterY = LocalVerticalRailCameraCenterY.current
    val railHeaderTopPad = if (verticalRailActive) {
        if (cameraCenterY != null) {
            (cameraCenterY - statusBarTop - TitleRowHeight / 2f).coerceAtLeast(0.dp)
        } else {
            (12.dp - statusBarTop).coerceAtLeast(0.dp)
        }
    } else {
        0.dp
    }
    val pageBarHeight = statusBarTop + TitleRowHeight + railHeaderTopPad
    val titleHeightPx = with(density) { TitleRowHeight.toPx() }
    val contentGap = AppBarBlurOverlayDefaults.ExtraHeight + 4.dp
    val doubleTap = Modifier.pointerInput(onDoubleTap) {
        detectTapGestures(onDoubleTap = { onDoubleTap() })
    }

    val feedWeight by animateFloatAsState(if (tab == 0) 1f else 0f, tween(MainTabFadeMillis), label = "mainBarFeedWeight")
    val dynamicWeight by animateFloatAsState(if (tab == 1) 1f else 0f, tween(MainTabFadeMillis), label = "mainBarDynamicWeight")
    val meWeight by animateFloatAsState(if (tab == ME_TAB_INDEX) 1f else 0f, tween(MainTabFadeMillis), label = "mainBarMeWeight")

    val feedHasTabs = feedTabs.size > 1
    val feedNeedsTwoRow = feedHasTabs && !singleRowFeedTopBar
    val dynamicNeedsTwoRow = false
    val activeHasSegmentRow = (tab == 0 && feedNeedsTwoRow) || (tab == 1 && dynamicNeedsTwoRow)
    val segmentSlot = when {
        tab == 0 && feedNeedsTwoRow -> 0
        tab == 1 && dynamicNeedsTwoRow -> 1
        else -> -1
    }
    val hasTwoRowSurface = activeHasSegmentRow || (tab == 0 && !feedNeedsTwoRow)

    // 从无标签页（如「我的」）切入带胶囊的页签时，胶囊沿用两段式错峰交接在后半程柔和淡入；
    // 切往「我的」时立即卸载双行容器，零残留；推荐（含单行）与动态之间始终共用同一套双行模糊高度。
    var wasTwoRowSurface by remember { mutableStateOf(hasTwoRowSurface) }
    val segmentEnterAlpha = remember { Animatable(if (activeHasSegmentRow) 1f else 0f) }
    LaunchedEffect(hasTwoRowSurface, activeHasSegmentRow) {
        if (activeHasSegmentRow) {
            if (!wasTwoRowSurface) {
                segmentEnterAlpha.snapTo(0f)
                segmentEnterAlpha.animateTo(
                    1f,
                    tween(durationMillis = 187, delayMillis = 33, easing = COUIOutEase),
                )
            } else {
                segmentEnterAlpha.snapTo(1f)
            }
        } else {
            segmentEnterAlpha.snapTo(if (hasTwoRowSurface) 1f else 0f)
        }
        wasTwoRowSurface = hasTwoRowSurface
    }

    val feedAlpha: () -> Float = {
        twoRowPagerScrollAlpha(
            pagerState = feedPager,
            pageCount = feedTabs.size,
            density = scrollDensity,
            contentGap = contentGap,
        ) { idx ->
            feedTabs.getOrNull(idx)?.let { feedScrollStates.stateFor(it).topBarScrollPx() } ?: 0f
        }
    }
    val dynamicAlpha: () -> Float = {
        twoRowPagerScrollAlpha(
            pagerState = dynamicPager,
            pageCount = DynamicFilters.size,
            density = scrollDensity,
            contentGap = contentGap,
        ) { idx ->
            DynamicFilters.getOrNull(idx)?.first?.let(dynamicScrollStates::scrollPxFor) ?: 0f
        }
    }
    val meAlpha: () -> Float = {
        AppBarBlurOverlayDefaults.scrollAlpha(meListState.topBarScrollPx(), scrollDensity)
    }
    // 单行顶栏（仅一个分类或开启顶栏单行显示）直接跟当前激活页的滚动走。
    val singleFeedAlpha: () -> Float = {
        pagerTopBarScrollAlpha(
            pagerState = feedPager,
            pageCount = feedTabs.size,
            density = scrollDensity,
        ) { idx ->
            feedTabs.getOrNull(idx)?.let { feedScrollStates.stateFor(it).topBarScrollPx() } ?: 0f
        }
    }

    val holdCover: (Float, () -> Float) -> Float = { weight, alphaProvider ->
        if (weight > 0.001f) {
            val hold = ((weight - 0.05f) / 0.35f).coerceIn(0f, 1f)
            alphaProvider() * hold
        } else {
            0f
        }
    }

    val singleRowScrollFraction: () -> Float = {
        val exitingDyn = if (tab != 1 && dynamicNeedsTwoRow) holdCover(dynamicWeight, dynamicAlpha) else 0f
        val exitingFeed = if (tab != 0) holdCover(feedWeight, if (feedNeedsTwoRow) feedAlpha else singleFeedAlpha) else 0f
        val exitingMe = if (tab != ME_TAB_INDEX) holdCover(meWeight, meAlpha) else 0f
        when (tab) {
            0 -> maxOf(singleFeedAlpha(), exitingDyn, exitingMe)
            1 -> maxOf(exitingFeed, exitingMe)
            else -> maxOf(meAlpha(), exitingFeed, exitingDyn)
        }.coerceIn(0f, 1f)
    }

    val twoRowScrollFraction: () -> Float = {
        val exitingMe = if (tab != ME_TAB_INDEX) holdCover(meWeight, meAlpha) else 0f
        if (feedNeedsTwoRow) {
            val fW = feedWeight
            val dW = if (dynamicNeedsTwoRow) dynamicWeight else 0f
            val sum = fW + dW
            val base = if (sum > 0.001f) {
                ((fW * feedAlpha() + dW * dynamicAlpha()) / sum).coerceIn(0f, 1f)
            } else {
                when (tab) {
                    0 -> feedAlpha()
                    1 -> dynamicAlpha()
                    else -> 0f
                }
            }
            maxOf(base, exitingMe).coerceIn(0f, 1f)
        } else {
            when (tab) {
                1 -> maxOf(
                    dynamicAlpha(),
                    holdCover(feedWeight, singleFeedAlpha),
                    exitingMe,
                )

                0 -> maxOf(
                    singleFeedAlpha(),
                    if (dynamicNeedsTwoRow) holdCover(dynamicWeight, dynamicAlpha) else 0f,
                    exitingMe,
                )

                else -> exitingMe
            }.coerceIn(0f, 1f)
        }
    }

    val barBlurEnabled = BlurEffectsEnabled
    val hideForLandscapeMe = tab == ME_TAB_INDEX && LocalScreenConfig.current.isLandscape
    Box(modifier) {
        if (hideForLandscapeMe) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(pageBarHeight)
                    .then(if (panelCovering) Modifier else Modifier.reportTopBarBottom(bounds)),
            )
        } else {
            CompositionLocalProvider(
                LocalEdgeToEdge provides true,
                LocalScrollToTopController provides null,
            ) {
                val segmentRowPx = with(density) {
                    (TwoRowTopAppBarDefaults.SecondRowGap +
                        TabRowDefaults.TabRowWithContourHeight +
                        TwoRowTopAppBarDefaults.SecondRowBottom).toPx()
                }
                val railSecondRowAlignPx = if (verticalRailActive && cameraCenterY != null) {
                    with(density) {
                        (TwoRowTopAppBarDefaults.SecondRowGap +
                            TabRowDefaults.TabRowWithContourHeight / 2f -
                            TitleRowHeight / 2f).toPx()
                    }.coerceAtLeast(0f)
                } else {
                    0f
                }
                val collapsedRowShiftPx = collapsed() * (titleHeightPx + railSecondRowAlignPx)
                val barCollapseShiftPx = if (!feedNeedsTwoRow) {
                    segmentRowPx * feedWeight + collapsedRowShiftPx * (1f - feedWeight)
                } else {
                    collapsedRowShiftPx
                }
                TwoRowTopAppBar(
                    modifier = Modifier
                        .fillMaxWidth()
                        .offset {
                            IntOffset(
                                0,
                                if (hasTwoRowSurface) -barCollapseShiftPx.roundToInt() else 0,
                            )
                        }
                        .then(if (panelCovering) Modifier.clearAndSetSemantics {} else Modifier)
                        .then(if (panelCovering) Modifier else Modifier.reportTopBarBottom(bounds)),
                    firstRowHeight = TitleRowHeight + railHeaderTopPad,
                    secondRowHeight = TabRowDefaults.TabRowWithContourHeight,
                    containerColor = pageContainerColor(),
                    backdrop = if (barBlurEnabled) LocalBackdrop.current else null,
                    extraHeight = if (hasTwoRowSurface) {
                        TwoRowTopAppBarDefaults.ExtraHeight
                    } else {
                        AppBarBlurOverlayDefaults.ExtraHeight
                    },
                    scrollFraction = if (!barBlurEnabled) {
                        { 1f }
                    } else if (hasTwoRowSurface) {
                        twoRowScrollFraction
                    } else {
                        singleRowScrollFraction
                    },
                    platformRenderer = false,
                    secondRow = if (hasTwoRowSurface) {
                        {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer {
                                        alpha = segmentEnterAlpha.value
                                    },
                            ) {
                                AnimatedVisibility(
                                    visible = !searchExpanded,
                                    enter = fadeIn(animationSpec = tween(200)),
                                    exit = fadeOut(animationSpec = tween(150)),
                                ) {
                                    AnimatedContent(
                                        targetState = segmentSlot,
                                        transitionSpec = {
                                            fadeIn(tween(durationMillis = 187, delayMillis = 33, easing = COUIOutEase))
                                                .togetherWith(
                                                    fadeOut(tween(durationMillis = 165, easing = COUIOutEase)),
                                                )
                                                .using(SizeTransform(clip = false))
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        label = "mainSegmentCrossfade",
                                    ) { slot ->
                                        when (slot) {
                                            0 -> {
                                                FeedSegmentTabBar(
                                                    tab = tab,
                                                    searchExpanded = searchExpanded,
                                                    feedTabs = feedTabs,
                                                    feedTabLabels = feedTabLabels,
                                                    feedPager = feedPager,
                                                    onSegment = onSegment,
                                                    onFeedReselect = onFeedReselect,
                                                    rankingSectionIndex = rankingSectionIndex,
                                                    onRankingSectionSelect = onRankingSectionSelect,
                                                    rankingSectionStyle = rankingSectionStyle,
                                                    rankingSectionArrow = rankingSectionArrow,
                                                )
                                            }

                                            1 -> BiliSegmentTabRow(
                                                tabs = DynamicFilters.map { it.second },
                                                selectedTabIndex = dynamicPager.targetPage
                                                    .coerceIn(0, (DynamicFilters.size - 1).coerceAtLeast(0)),
                                                onTabSelected = onDynamicFilter,
                                                onTabReselected = { _: Int -> onDynamicReselect() },
                                                backdrop = LocalBackdrop.current,
                                            )

                                            else -> Spacer(
                                                Modifier
                                                    .fillMaxWidth()
                                                    .height(TabRowDefaults.TabRowWithContourHeight),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        null
                    },
                ) {
                    Box(Modifier.fillMaxSize().then(doubleTap))
                }
            }
        }
    }
}

/** 首页推荐页分段胶囊栏，供双行顶栏第二行与单行顶栏内嵌模式共用。 */
@Composable
internal fun FeedSegmentTabBar(
    tab: Int,
    searchExpanded: Boolean,
    feedTabs: List<HomeTabType>,
    feedTabLabels: List<String>,
    feedPager: PagerState,
    onSegment: (Int) -> Unit,
    onFeedReselect: () -> Unit,
    rankingSectionIndex: Int,
    onRankingSectionSelect: (Int) -> Unit,
    rankingSectionStyle: RankingSectionStyle,
    rankingSectionArrow: Boolean,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = TopAppBarDefaults.TitlePadding,
) {
    val rankingTabIndex = feedTabs.indexOf(HomeTabType.RANKING)
    val menuStyleEnabled = rankingSectionStyle == RankingSectionStyle.MENU && rankingTabIndex >= 0
    var rankingMenuOpen by remember { mutableStateOf(false) }
    LaunchedEffect(tab, feedPager.targetPage, searchExpanded, menuStyleEnabled) {
        if (tab != 0 || feedPager.targetPage != rankingTabIndex || searchExpanded || !menuStyleEnabled) {
            rankingMenuOpen = false
        }
    }
    val currentRankingLabel = remember(rankingSectionIndex) {
        RANKING_SECTIONS.getOrElse(rankingSectionIndex) { RANKING_SECTIONS.first() }.label
    }
    val displayFeedLabels = remember(
        feedTabLabels,
        rankingTabIndex,
        menuStyleEnabled,
        rankingSectionArrow,
        currentRankingLabel,
    ) {
        if (menuStyleEnabled) {
            feedTabLabels.mapIndexed { idx, label ->
                if (idx == rankingTabIndex) {
                    if (rankingSectionArrow) "$currentRankingLabel　 " else currentRankingLabel
                } else {
                    label
                }
            }
        } else {
            feedTabLabels
        }
    }
    BiliSegmentTabRow(
        tabs = displayFeedLabels,
        selectedTabIndex = feedPager.targetPage
            .coerceIn(0, (feedTabLabels.size - 1).coerceAtLeast(0)),
        onTabSelected = onSegment,
        onTabReselected = { idx ->
            if (menuStyleEnabled && idx == rankingTabIndex) {
                rankingMenuOpen = !rankingMenuOpen
            } else {
                onFeedReselect()
            }
        },
        modifier = modifier,
        backdrop = LocalBackdrop.current,
        horizontalPadding = horizontalPadding,
        tabContent = if (menuStyleEnabled) {
            { idx, _, _ ->
                if (idx == rankingTabIndex) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                text = currentRankingLabel,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = COUITheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (rankingSectionArrow) {
                                Spacer(Modifier.width(3.dp))
                                Icon(
                                    imageVector = COUIIcons.Basic.ArrowUpDown,
                                    contentDescription = "切换排行榜分区",
                                    modifier = Modifier.size(width = 12.dp, height = 20.5.dp),
                                    tint = COUITheme.colorScheme.onSurface,
                                )
                            }
                        }
                        CouiPopupMenu(
                            show = rankingMenuOpen,
                            onDismiss = { rankingMenuOpen = false },
                            alignment = PopupPositionProvider.Align.Start,
                            maxHeight = 360.dp,
                            items = RANKING_SECTIONS.mapIndexed { secIdx, sec ->
                                CouiMenuItem(
                                    label = sec.label,
                                    selected = secIdx == rankingSectionIndex,
                                    onClick = { onRankingSectionSelect(secIdx) },
                                )
                            },
                        )
                    }
                } else {
                    Text(
                        text = feedTabLabels.getOrElse(idx) { "" },
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = COUITheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        softWrap = false,
                    )
                }
            }
        } else {
            null
        },
    )
}
