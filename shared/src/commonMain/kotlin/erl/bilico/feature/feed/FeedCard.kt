package erl.bilico.feature.feed

import erl.bilico.platform.PlatformContext
import erl.bilico.platform.shareText
import erl.bilico.platform.showToast
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import io.github.suqi8.coui.kmp.squircle.SquircleShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import erl.bilico.platform.LocalPlatformContext
import erl.bilico.platform.LocalScreenConfig
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import erl.bilico.data.model.FeedVideo
import erl.bilico.data.settings.CoverAspect
import erl.bilico.data.util.Formatters
import erl.bilico.data.util.VideoAspectCache
import erl.bilico.ui.components.Avatar
import erl.bilico.ui.components.CouiMenuItem
import erl.bilico.ui.components.CouiPopupMenu
import erl.bilico.ui.components.DanmakuStatIcon
import erl.bilico.ui.components.MenuBlockUserIcon
import erl.bilico.ui.components.MenuDislikeIcon
import erl.bilico.ui.components.MenuDownloadIcon
import erl.bilico.ui.components.MenuKeywordBlockIcon
import erl.bilico.ui.components.MenuReportIcon
import erl.bilico.ui.components.MenuShareIcon
import erl.bilico.ui.components.MenuWatchLaterIcon
import erl.bilico.ui.components.OfficialVerifyBadge
import erl.bilico.ui.components.PortraitVideoCoverBadge
import erl.bilico.ui.components.menuIcon
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.basic.preciseClickAnchor
import io.github.suqi8.coui.kmp.basic.rememberPreciseClickState
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.More
import io.github.suqi8.coui.kmp.icon.extended.Play
import io.github.suqi8.coui.kmp.theme.COUITheme
import kotlinx.coroutines.launch

/** 不同列数与卡片宽度下的排版密度参数：按单卡可用宽度分档，避免平板多列卡片被误压成小字号。 */
private data class FeedCardMetrics(
    val edgeInset: Dp,
    val chipGap: Dp,
    val chipFontSize: TextUnit,
    val chipIconSize: Dp,
    val chipPaddingH: Dp,
    val showDanmakuOnCover: Boolean,
    val infoPadding: PaddingValues,
    val titleFontSize: TextUnit,
    val titleLineHeight: TextUnit,
    val rowSpacer: Dp,
    val showAvatar: Boolean,
    val avatarSize: Dp,
    val avatarGap: Dp,
    val upFontSize: TextUnit,
    val moreButtonSize: Dp,
    val moreIconSize: Dp,
) {
    companion object {
        private val Dense = FeedCardMetrics(
            edgeInset = 2.dp,
            chipGap = 3.dp,
            chipFontSize = 8.sp,
            chipIconSize = 8.dp,
            chipPaddingH = 3.dp,
            showDanmakuOnCover = false,
            infoPadding = PaddingValues(start = 5.dp, end = 2.dp, top = 5.dp, bottom = 4.dp),
            titleFontSize = 11.sp,
            titleLineHeight = 14.sp,
            rowSpacer = 3.dp,
            showAvatar = false,
            avatarSize = 14.dp,
            avatarGap = 4.dp,
            upFontSize = 10.sp,
            moreButtonSize = 16.dp,
            moreIconSize = 14.dp,
        )

        private val Compact = FeedCardMetrics(
            edgeInset = 2.dp,
            chipGap = 5.dp,
            chipFontSize = 9.sp,
            chipIconSize = 9.dp,
            chipPaddingH = 3.dp,
            showDanmakuOnCover = false,
            infoPadding = PaddingValues(start = 7.dp, end = 2.dp, top = 6.dp, bottom = 5.dp),
            titleFontSize = 13.sp,
            titleLineHeight = 17.sp,
            rowSpacer = 4.dp,
            showAvatar = true,
            avatarSize = 14.dp,
            avatarGap = 4.dp,
            upFontSize = 11.sp,
            moreButtonSize = 18.dp,
            moreIconSize = 16.dp,
        )

        private val Standard = FeedCardMetrics(
            edgeInset = 3.dp,
            chipGap = 4.dp,
            chipFontSize = 10.sp,
            chipIconSize = 10.dp,
            chipPaddingH = 4.dp,
            showDanmakuOnCover = true,
            infoPadding = PaddingValues(start = 10.dp, end = 2.dp, top = 8.dp, bottom = 6.dp),
            titleFontSize = 15.sp,
            titleLineHeight = 21.sp,
            rowSpacer = 6.dp,
            showAvatar = true,
            avatarSize = 18.dp,
            avatarGap = 6.dp,
            upFontSize = 12.sp,
            moreButtonSize = 20.dp,
            moreIconSize = 18.dp,
        )

        fun forCard(columns: Int, screenWidthDp: Int): FeedCardMetrics {
            val safeColumns = columns.coerceAtLeast(1)
            val gridGapDp = when {
                safeColumns >= 4 -> 6
                safeColumns == 3 -> 8
                else -> 10
            }
            val estimatedCardWidthDp = (screenWidthDp - 24 - gridGapDp * (safeColumns - 1))
                .coerceAtLeast(0) / safeColumns
            return when {
                safeColumns <= 2 || estimatedCardWidthDp >= 160 -> Standard
                estimatedCardWidthDp >= 105 -> Compact
                else -> Dense
            }
        }
    }
}

/** 推荐流与排行榜共用的视频卡片。 */
@Composable
internal fun FeedCard(
    video: FeedVideo,
    aspect: CoverAspect,
    coverWidthPx: Int,
    coverHeightPx: Int,
    modifier: Modifier = Modifier,
    columns: Int = 2,
    textScale: Float = 1f,
    onOpen: () -> Unit,
    onWatchLater: () -> Unit,
    onOpenUp: (() -> Unit)? = null,
) {
    val screenWidthDp = LocalScreenConfig.current.screenWidthDp
    val metrics = remember(columns, screenWidthDp) {
        FeedCardMetrics.forCard(columns = columns, screenWidthDp = screenWidthDp)
    }
    val coverUrl = remember(video.cover, coverWidthPx, coverHeightPx) {
        Formatters.sizedImageUrl(video.cover, coverWidthPx, coverHeightPx)
    }
    val publishTimeText = remember(video.pubdate) { Formatters.formatTimeAgo(video.pubdate) }
    val density = LocalDensity.current
    val avatarUrl = remember(video.upFace, density, metrics.avatarSize) {
        val pixels = with(density) { metrics.avatarSize.roundToPx() }.coerceAtLeast(1)
        val thumbnailPx = ((pixels + 31) / 32) * 32
        Formatters.sizedImageUrl(video.upFace, thumbnailPx, thumbnailPx)
    }
    val context = LocalPlatformContext.current
    val scheme = COUITheme.colorScheme
    // 长按卡片在手指位置弹同一个三点菜单，不跳到播放页也不走卡片点击。
    val pressState = rememberPreciseClickState()
    var menuActivated by remember(video.bvid) { mutableStateOf(false) }
    var moreExpanded by remember(video.bvid) { mutableStateOf(false) }
    var longPressExpanded by remember(video.bvid) { mutableStateOf(false) }
    val openLongPressMenu = {
        menuActivated = true
        longPressExpanded = true
    }
    val sharedMenuItems = if (menuActivated) {
        rememberVideoCardMenuItems(video = video, onWatchLater = onWatchLater)
    } else {
        null
    }
    val openUpAction = onOpenUp?.takeIf { video.upMid > 0L }

    Box(modifier) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .preciseClickAnchor(pressState),
            insideMargin = PaddingValues(0.dp),
            onClick = onOpen,
            onLongPress = openLongPressMenu,
        ) {
        // 封面顶到卡片上沿和两侧，圆角由卡片自己的轮廓裁出来，不再单独套内边距。
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(aspect.ratio),
        ) {
            AsyncImage(
                model = coverUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            PortraitVideoCoverBadge(
                isPortrait = VideoAspectCache.isPortrait(video.bvid, video.aspect),
                edgePadding = metrics.edgeInset + 2.dp,
                iconSize = (metrics.chipIconSize + 3.dp).coerceAtLeast(11.dp),
                cornerRadius = 4.dp,
            )
            if (publishTimeText.isNotBlank()) {
                Text(
                    text = publishTimeText,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(metrics.edgeInset)
                        .clip(CoverChipShape)
                        .background(CoverChipBackground)
                        .padding(horizontal = metrics.chipPaddingH, vertical = 1.dp),
                    fontSize = metrics.chipFontSize * textScale,
                    color = Color.White,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            // 底部一行：整数化紧凑格式 + 仅在窄屏多列才默认隐藏弹幕；宽屏/平板每张卡片足够宽时展示弹幕，放不下再由 CoverBottomBadges 自动回退为「播放+时长」。
            val estimatedCardWidthDp = screenWidthDp / columns.coerceAtLeast(1)
            val showDanmakuOnCover = metrics.showDanmakuOnCover || estimatedCardWidthDp >= 170
            val compactPlay = remember(video.playCountText) { Formatters.compactStatLabel(video.playCountText) }
            val compactDanmaku = remember(video.danmakuText, showDanmakuOnCover) {
                if (showDanmakuOnCover) Formatters.compactStatLabel(video.danmakuText) else ""
            }
            val compactDuration = remember(video.durationText) { Formatters.compactDurationLabel(video.durationText) }
            CoverBottomBadges(
                playText = compactPlay,
                danmakuText = compactDanmaku,
                durationText = compactDuration,
                metrics = metrics,
                textScale = textScale,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(metrics.edgeInset),
            )
        }

        Column(
            modifier = Modifier.padding(metrics.infoPadding),
        ) {
            Text(
                text = video.title,
                fontSize = metrics.titleFontSize * textScale,
                lineHeight = metrics.titleLineHeight * textScale,
                fontWeight = FontWeight.Medium,
                color = scheme.onSurface,
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(Modifier.height(metrics.rowSpacer))

            Row(verticalAlignment = Alignment.CenterVertically) {
                val upRowModifier = if (openUpAction != null) {
                    Modifier
                        .clip(UpAreaShape)
                        .combinedClickable(
                            role = Role.Button,
                            onClickLabel = "查看 UP 主页",
                            onLongClick = openLongPressMenu,
                            onClick = openUpAction,
                        )
                } else {
                    Modifier
                }
                Row(
                    modifier = Modifier.weight(1f).then(upRowModifier),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (metrics.showAvatar && video.upFace.isNotBlank()) {
                        Avatar(avatarUrl, metrics.avatarSize)
                        Spacer(Modifier.width(metrics.avatarGap))
                    }
                    Text(
                        text = video.upName.ifBlank { "未知 UP" },
                        fontSize = metrics.upFontSize * textScale,
                        color = scheme.onSurfaceSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (video.officialType == 0 || video.officialType == 1) {
                        val idBadgeSize = with(LocalDensity.current) { metrics.upFontSize.toDp() }
                        Spacer(Modifier.width(3.dp))
                        OfficialVerifyBadge(
                            type = video.officialType,
                            size = idBadgeSize,
                            ringColor = Color.Transparent,
                        )
                    }
                }
                // 播放量搬进封面之后，三点菜单跟 UP 主同一行靠右，卡片少一行。
                Box {
                    Box(
                        modifier = Modifier
                            .size(metrics.moreButtonSize)
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {
                                    menuActivated = true
                                    moreExpanded = true
                                },
                            )
                            .semantics { contentDescription = "更多" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = COUIIcons.More,
                            contentDescription = null,
                            modifier = Modifier.size(metrics.moreIconSize),
                            tint = scheme.onSurfaceSecondary,
                        )
                    }
                    if (sharedMenuItems != null) {
                        CouiPopupMenu(
                            show = moreExpanded,
                            onDismiss = { moreExpanded = false },
                            items = sharedMenuItems,
                        )
                    }
                }
            }
        }
    }

        if (sharedMenuItems != null) {
            CouiPopupMenu(
                show = longPressExpanded,
                onDismiss = { longPressExpanded = false },
                items = sharedMenuItems,
                preciseClickState = pressState,
            )
        }
    }
}

private val UpAreaShape = SquircleShape(6.dp)
private val CoverChipShape = RoundedCornerShape(4.dp)
private val CoverChipBackground = Color(0x80000000)

/** 封面底部角标排布：优先完整展示「播放 + 弹幕 + 时长」，放不下时整项隐去弹幕而非截成省略号。 */
@Composable
private fun CoverBottomBadges(
    playText: String,
    danmakuText: String,
    durationText: String,
    metrics: FeedCardMetrics,
    textScale: Float,
    modifier: Modifier = Modifier,
) {
    if (playText.isBlank() && danmakuText.isBlank() && durationText.isBlank()) return
    val fontSize = metrics.chipFontSize * textScale
    val iconSize = metrics.chipIconSize * textScale
    val hasPlay = playText.isNotBlank()
    val hasDm = danmakuText.isNotBlank()
    Layout(
        modifier = modifier,
        content = {
            if (hasPlay || hasDm) {
                Box(
                    Modifier
                        .layoutId("statsBg")
                        .clip(CoverChipShape)
                        .background(CoverChipBackground),
                )
            }
            if (hasPlay) {
                Row(
                    Modifier.layoutId("play"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(COUIIcons.Play, null, Modifier.size(iconSize), tint = Color.White)
                    Spacer(Modifier.width(2.dp))
                    Text(
                        text = playText,
                        fontSize = fontSize,
                        color = Color.White,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (hasDm) {
                Row(
                    Modifier.layoutId("dm"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(DanmakuStatIcon, null, Modifier.size(iconSize), tint = Color.White)
                    Spacer(Modifier.width(2.dp))
                    Text(
                        text = danmakuText,
                        fontSize = fontSize,
                        color = Color.White,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (durationText.isNotBlank()) {
                Box(Modifier.layoutId("dur")) {
                    Text(
                        text = durationText,
                        modifier = Modifier
                            .clip(CoverChipShape)
                            .background(CoverChipBackground)
                            .padding(horizontal = metrics.chipPaddingH, vertical = 1.dp),
                        fontSize = fontSize,
                        color = Color.White,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        },
    ) { measurables, constraints ->
        val gapPx = metrics.chipGap.roundToPx()
        val padHPx = metrics.chipPaddingH.roundToPx()
        val padVPx = 1.dp.roundToPx()
        val innerGapPx = 4.dp.roundToPx()
        val durPlaceable = measurables.firstOrNull { it.layoutId == "dur" }?.measure(Constraints())
        val durWidth = durPlaceable?.width ?: 0
        val leftBudget = (constraints.maxWidth - durWidth - if (durPlaceable != null) gapPx else 0).coerceAtLeast(0)
        val innerBudget = (leftBudget - padHPx * 2).coerceAtLeast(0)
        val playMeas = measurables.firstOrNull { it.layoutId == "play" }
        val dmMeas = measurables.firstOrNull { it.layoutId == "dm" }
        val playPlaceable = playMeas?.measure(Constraints(maxWidth = innerBudget))
        val dmFull = dmMeas?.measure(Constraints())
        val showDm = dmFull != null && (
            if (playPlaceable != null) {
                playPlaceable.width + innerGapPx + dmFull.width <= innerBudget
            } else {
                true
            }
        )
        val dmPlaceable = when {
            !showDm -> null
            playPlaceable != null -> dmFull
            dmFull.width <= innerBudget -> dmFull
            else -> dmMeas.measure(Constraints(maxWidth = innerBudget))
        }
        val statsContentW = when {
            playPlaceable != null && dmPlaceable != null -> playPlaceable.width + innerGapPx + dmPlaceable.width
            playPlaceable != null -> playPlaceable.width
            dmPlaceable != null -> dmPlaceable.width
            else -> 0
        }
        val statsContentH = maxOf(playPlaceable?.height ?: 0, dmPlaceable?.height ?: 0)
        val statsW = if (statsContentW > 0) (statsContentW + padHPx * 2).coerceAtMost(leftBudget) else 0
        val statsH = if (statsContentH > 0) statsContentH + padVPx * 2 else 0
        val statsBg = if (statsW > 0 && statsH > 0) {
            measurables.firstOrNull { it.layoutId == "statsBg" }?.measure(Constraints.fixed(statsW, statsH))
        } else {
            null
        }
        val height = maxOf(statsH, durPlaceable?.height ?: 0)
        layout(constraints.maxWidth, height) {
            val statsTop = height - statsH
            statsBg?.placeRelative(0, statsTop)
            var x = padHPx
            if (playPlaceable != null) {
                playPlaceable.placeRelative(x, statsTop + (statsH - playPlaceable.height) / 2)
                x += playPlaceable.width + innerGapPx
            }
            if (dmPlaceable != null) {
                dmPlaceable.placeRelative(x, statsTop + (statsH - dmPlaceable.height) / 2)
            }
            durPlaceable?.placeRelative(constraints.maxWidth - durWidth, height - durPlaceable.height)
        }
    }
}

@Composable
internal fun rememberVideoCardMenuItems(
    video: FeedVideo,
    onWatchLater: () -> Unit,
): List<CouiMenuItem> {
    val context = LocalPlatformContext.current
    val container = erl.bilico.di.LocalAppContainer.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var showDislike by remember(video.bvid) { mutableStateOf(false) }
    var showReport by remember(video.bvid) { mutableStateOf(false) }
    var showKeyword by remember(video.bvid) { mutableStateOf(false) }
    var showDownload by remember(video.bvid) { mutableStateOf(false) }

    if (showDownload && container != null) {
        erl.bilico.feature.download.FeedVideoDownloadDialog(
            container = container,
            bvid = video.bvid,
            onEnqueued = { count ->
                if (count > 0) {
                    showToast(context, "已加入离线缓存队列 ($count)")
                }
            },
            onDismiss = { showDownload = false },
        )
    }

    if (showDislike) {
        erl.bilico.ui.components.FeedDislikeDialog(
            video = video,
            onDismiss = { showDislike = false },
        )
    }
    if (showReport && video.aid > 0L) {
        erl.bilico.ui.components.ReportDialog(
            target = erl.bilico.ui.components.ReportTarget.Video(
                aid = video.aid,
                bvid = video.bvid,
                title = video.title,
            ),
            onDismiss = { showReport = false },
        )
    }
    if (showKeyword) {
        erl.bilico.ui.components.KeywordBlockDialog(
            allowedScopes = listOf(
                erl.bilico.data.repository.BlockKeywordScope.VIDEO_TITLE,
                erl.bilico.data.repository.BlockKeywordScope.UP_NAME,
            ),
            initialScope = erl.bilico.data.repository.BlockKeywordScope.VIDEO_TITLE,
            scopeInitialKeywords = mapOf(
                erl.bilico.data.repository.BlockKeywordScope.VIDEO_TITLE to video.title,
                erl.bilico.data.repository.BlockKeywordScope.UP_NAME to video.upName,
            ),
            onDismiss = { showKeyword = false },
        )
    }

    return remember(video, onWatchLater, container, context, scope) {
        buildList {
            add(CouiMenuItem("稍后再看", onWatchLater, icon = menuIcon(MenuWatchLaterIcon)))
            if (container != null) {
                add(CouiMenuItem("离线缓存", { showDownload = true }, icon = menuIcon(MenuDownloadIcon)))
            }
            add(CouiMenuItem("分享", { shareVideo(context, video) }, icon = menuIcon(MenuShareIcon)))
            if (container != null) {
                add(CouiMenuItem("我不想看", onClick = { showDislike = true }, icon = menuIcon(MenuDislikeIcon), group = 1))
                add(CouiMenuItem("关键词屏蔽", onClick = { showKeyword = true }, icon = menuIcon(MenuKeywordBlockIcon), group = 1))
                if (video.upMid > 0L) {
                    add(
                        CouiMenuItem(
                            label = "屏蔽该 UP 主",
                            icon = menuIcon(MenuBlockUserIcon),
                            group = 1,
                            onClick = {
                                if (container.session.isLoggedIn() && container.session.csrf().isNotBlank()) {
                                    scope.launch {
                                        container.blocks.toggleServerBlacklist(
                                            mid = video.upMid,
                                            add = true,
                                            name = video.upName,
                                            face = video.upFace,
                                        ).onSuccess {
                                            showToast(context, "已屏蔽 UP 主（已同步账号黑名单）")
                                        }.onFailure { err ->
                                            container.blocks.blockUserLocally(video.upMid, video.upName, video.upFace)
                                            showToast(context, "已本地屏蔽 UP 主 ${video.upName}（云端同步失败：${err.message ?: "未知错误"}）")
                                        }
                                    }
                                } else {
                                    container.blocks.blockUserLocally(video.upMid, video.upName, video.upFace)
                                    showToast(context, "已本地屏蔽 UP 主 ${video.upName}")
                                }
                            },
                        ),
                    )
                }
                if (video.aid > 0L) {
                    add(
                        CouiMenuItem(
                            label = "举报视频",
                            onClick = { showReport = true },
                            icon = menuIcon(MenuReportIcon, alert = true),
                            alert = true,
                            group = 2,
                        ),
                    )
                }
            }
        }
    }
}

/** 卡片右下角的三个点：COUI 的玻璃弹层菜单，稍后再看、分享、屏蔽与举报。 */
@Composable
internal fun MoreMenu(
    onWatchLater: () -> Unit,
    onShare: () -> Unit,
    items: List<CouiMenuItem>? = null,
    buttonSize: Dp = 20.dp,
    iconSize: Dp = 18.dp,
) {
    val scheme = COUITheme.colorScheme
    var expanded by remember { mutableStateOf(false) }

    Box {
        Box(
            modifier = Modifier
                .size(buttonSize)
                .clip(CircleShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { expanded = true },
                )
                .semantics { contentDescription = "更多" },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = COUIIcons.More,
                contentDescription = null,
                modifier = Modifier.size(iconSize),
                tint = scheme.onSurfaceSecondary,
            )
        }

        CouiPopupMenu(
            show = expanded,
            onDismiss = { expanded = false },
            items = items ?: listOf(
                CouiMenuItem("稍后再看", onWatchLater, icon = menuIcon(MenuWatchLaterIcon)),
                CouiMenuItem("分享", onShare, icon = menuIcon(MenuShareIcon)),
            ),
        )
    }
}

internal fun shareVideo(context: PlatformContext, video: FeedVideo) {
    val link = "https://www.bilibili.com/video/${video.bvid}"
    shareText(context, "${video.title}\n$link", "分享视频")
}
