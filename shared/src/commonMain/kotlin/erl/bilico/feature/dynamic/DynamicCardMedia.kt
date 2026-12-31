package erl.bilico.feature.dynamic

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import coil3.compose.AsyncImage
import erl.bilico.platform.LocalScreenConfig
import erl.bilico.platform.quantizeCoverWidthPx
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import erl.bilico.data.model.DynamicCommonCard
import erl.bilico.data.model.DynamicImage
import erl.bilico.data.model.DynamicLiveCard
import erl.bilico.data.repository.DynamicReserveState
import erl.bilico.data.util.Formatters
import erl.bilico.di.LocalAppContainer
import erl.bilico.feature.live.rememberOnlineRankCount
import erl.bilico.platform.LocalPlatformContext
import erl.bilico.platform.showToast
import erl.bilico.player.InlinePreviewSurface
import erl.bilico.ui.ExternalLink
import erl.bilico.ui.LocalNavState
import erl.bilico.ui.Route
import erl.bilico.ui.imageOrigin
import erl.bilico.ui.components.COUISmoothCapsuleShape
import erl.bilico.ui.components.LoadingImage
import erl.bilico.ui.components.LocalOpenBvid
import erl.bilico.ui.components.LocalOpenUrl
import erl.bilico.ui.components.VolumeIcon
import erl.bilico.ui.parseExternalLink
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.squircle.SquircleShape
import io.github.suqi8.coui.kmp.theme.COUITheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

private val MediaGridThumbShape = RoundedCornerShape(6.dp)
private val MediaSingleShape = SquircleShape(8.dp)
private val EmptyReserveOverridesFlow = MutableStateFlow<Map<Long, DynamicReserveState>>(emptyMap())

/**
 * 卡片内可用宽度：横屏平板在动态瀑布流（双列）和动态详情页（左栏）均约占半屏，
 * 对齐两侧宽度基准即可让九宫格直接命中 Coil 同尺寸内存缓存，打开详情免重复解码。
 */
@Composable
internal fun cardContentWidthDp(): Dp {
    val cfg = LocalScreenConfig.current
    return if (cfg.isLandscape && cfg.screenWidthDp >= 720) {
        ((cfg.screenWidthDp - 48) / 2f - 28f).coerceAtLeast(240f).dp
    } else {
        (cfg.screenWidthDp - 52).coerceAtLeast(200).dp
    }
}

/**
 * 单图布局沿用动态客户端的尺寸规则。横图占满内容宽度，方图和竖图使用
 * 两列或一列半的宽度，长图高度最多保留 2.6 倍，避免低分辨率图片被硬拉伸。
 */
internal fun dynamicSingleImageWidthDp(contentWidth: Dp, image: DynamicImage): Dp {
    val width = image.width.toFloat()
    val height = image.height.toFloat()
    if (width <= 0f || height <= 0f) return (contentWidth * 0.68f).coerceAtLeast(160.dp)
    val ratio = width / height
    val cell = ((contentWidth - 10.dp) / 3f).coerceAtLeast(1.dp)
    return when {
        ratio > 1.45f -> contentWidth
        ratio >= 1f || (height > width && height / width < 1.5f) -> (cell * 2f).coerceAtMost(contentWidth)
        else -> (cell * 1.5f).coerceAtMost(contentWidth)
    }
}

@Composable
internal fun DynamicCommonCardView(
    card: DynamicCommonCard,
    modifier: Modifier = Modifier,
    dynamicId: String = "",
) {
    val container = LocalAppContainer.current
    val context = LocalPlatformContext.current
    val nav = LocalNavState.current
    val openBvid = LocalOpenBvid.current
    val openUrl = LocalOpenUrl.current
    val scope = rememberCoroutineScope()
    val reserve = card.reserve
    val reserveOverrides by (container?.dynamic?.reserveOverrides ?: EmptyReserveOverridesFlow)
        .collectAsStateWithLifecycle()
    val reserveOverride = reserve?.let { reserveOverrides[it.reserveId] }
    var reserveSubmitting by remember(reserve?.reserveId) { mutableStateOf(false) }

    val effectiveReserveStatus = reserveOverride?.buttonStatus ?: reserve?.buttonStatus ?: 0
    val effectiveReserveTotal = reserveOverride?.reserveTotal ?: reserve?.reserveTotal ?: 0L
    val effectiveReserveDesc2 = reserveOverride?.desc2 ?: reserve?.desc2.orEmpty()
    val isReserved = effectiveReserveStatus == 2
    val reserveButtonJumpUrl = reserve?.jumpUrl.orEmpty()
    val canJumpReserveButton = reserveButtonJumpUrl.isNotBlank()
    val resolvedActionUrl = if (canJumpReserveButton) reserveButtonJumpUrl else card.jumpUrl
    val canToggleReserve = reserve != null && !canJumpReserveButton && reserve.reserveId > 0L

    val openCardUrl: (String) -> Unit = { url ->
        when (val parsed = parseExternalLink(url)) {
            is ExternalLink.Video -> {
                val bvid = parsed.bvid
                if (!bvid.isNullOrBlank()) {
                    nav?.push(Route.Video(bvid = bvid, startSec = parsed.startSec))
                } else if (parsed.aid != null) {
                    openBvid?.invoke("av${parsed.aid}")
                }
            }
            is ExternalLink.Article -> nav?.push(Route.Article(cvId = parsed.cvId, title = card.title))
            is ExternalLink.Opus -> nav?.push(Route.Opus(dynamicId = parsed.dynamicId, title = card.title))
            is ExternalLink.Pgc -> nav?.push(Route.Pgc(seasonId = parsed.seasonId, epId = parsed.epId, startSec = parsed.startSec))
            is ExternalLink.LiveRoom -> nav?.push(Route.LiveRoom(roomId = parsed.roomId))
            is ExternalLink.Space -> nav?.push(Route.Space(mid = parsed.mid))
            is ExternalLink.Search -> if (parsed.query.isNotBlank()) nav?.push(Route.Search(parsed.query))
            is ExternalLink.ShortLink -> openBvid?.invoke(parsed.url) ?: openUrl?.invoke(parsed.url, card.title)
            is ExternalLink.WebPage -> openUrl?.invoke(parsed.url, card.title)
            ExternalLink.Home, null -> openUrl?.invoke(url, card.title)
        }
    }

    val performReserveToggle: () -> Unit = {
        if (reserve != null && !reserveSubmitting) {
            when {
                reserve.disabled -> showToast(context, reserve.disabledToast.ifBlank { "当前不可预约" })
                container == null || !container.session.isLoggedIn() -> showToast(context, "登录后可用")
                reserve.reserveId <= 0L -> showToast(context, "暂时无法预约")
                else -> {
                    reserveSubmitting = true
                    scope.launch {
                        container.dynamic.toggleReserve(
                            reserveId = reserve.reserveId,
                            curBtnStatus = effectiveReserveStatus,
                            dynamicId = reserve.dynamicId.ifBlank { dynamicId },
                            reserveTotal = effectiveReserveTotal,
                            fallbackDesc2 = effectiveReserveDesc2,
                        ).onSuccess { updated ->
                            val toast = updated.toast.ifBlank {
                                if (updated.buttonStatus == 2) "已预约" else "已取消预约"
                            }
                            showToast(context, toast)
                        }.onFailure { err ->
                            showToast(context, err.message ?: "预约操作失败")
                        }
                        reserveSubmitting = false
                    }
                }
            }
        }
    }

    val isDark = COUITheme.colorScheme.background.luminance() < 0.5f
    val containerColor = if (isDark) Color(0xFF2B2D31) else Color(0xFFF2F3F5)
    val borderColor = if (isDark) Color(0xFF3A3D42) else Color(0x14000000)
    val cardShape = SquircleShape(10.dp)
    val density = LocalDensity.current
    // 方案 A 使用轻量缩略图，避免竖图动态右侧被大封面和多行标题挤空。
    val thumbSize = 56.dp
    val thumbPx = remember(density) { with(density) { thumbSize.roundToPx() } }
    val coverUrl = remember(card.cover, thumbPx) {
        Formatters.sizedImageUrl(card.cover, thumbPx, thumbPx)
    }
    val hasAction = resolvedActionUrl.isNotBlank() || reserve != null

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(containerColor)
            .border(0.5.dp, borderColor, cardShape)
            .then(
                if (hasAction) {
                    Modifier.clickable {
                        when {
                            canJumpReserveButton -> openCardUrl(reserveButtonJumpUrl)
                            card.jumpUrl.isNotBlank() -> openCardUrl(card.jumpUrl)
                            reserve != null -> performReserveToggle()
                        }
                    }
                } else {
                    Modifier
                },
            )
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (coverUrl.isNotBlank()) {
            Box(
                modifier = Modifier
                    .size(thumbSize)
                    .clip(MediaSingleShape)
                    .background(COUITheme.colorScheme.surfaceContainerHigh),
            ) {
                LoadingImage(
                    url = coverUrl,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .then(if (coverUrl.isNotBlank()) Modifier.heightIn(min = thumbSize).padding(start = 10.dp) else Modifier),
            verticalArrangement = if (coverUrl.isNotBlank()) Arrangement.Center else Arrangement.Top,
        ) {
            Text(
                text = card.title,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Medium,
                color = COUITheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val resolvedSubtitle = if (reserve != null) {
                listOfNotNull(
                    reserve.desc1.takeIf { it.isNotEmpty() },
                    effectiveReserveDesc2.takeIf { it.isNotEmpty() },
                ).joinToString(" · ")
            } else {
                card.subtitle
            }
            val subText = resolvedSubtitle.ifBlank {
                if (resolvedActionUrl.isNotBlank() && !canToggleReserve) "点击查看详情" else ""
            }
            if (subText.isNotBlank()) {
                Text(
                    text = subText,
                    modifier = Modifier.padding(top = 4.dp),
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    color = if (resolvedSubtitle.isBlank() && resolvedActionUrl.isNotBlank()) {
                        COUITheme.colorScheme.primary
                    } else {
                        COUITheme.colorScheme.onSurfaceSecondary
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (reserve != null) {
            val btnLabel = when {
                canJumpReserveButton -> reserve.jumpText.ifBlank { "去查看" }
                isReserved -> reserve.checkText.ifBlank { "已预约" }
                else -> reserve.uncheckText.ifBlank { "预约" }
            }
            val mutedBtn = !canJumpReserveButton && (isReserved || reserve.disabled)
            val btnBg = when {
                canJumpReserveButton -> COUITheme.colorScheme.primary.copy(alpha = 0.12f)
                mutedBtn -> if (isDark) Color(0xFF3A3D42) else Color(0x14000000)
                else -> COUITheme.colorScheme.primary
            }
            val btnFg = when {
                canJumpReserveButton -> COUITheme.colorScheme.primary
                mutedBtn -> COUITheme.colorScheme.onSurfaceSecondary
                else -> COUITheme.colorScheme.onPrimary
            }
            val btnTextStyle = TextStyle(
                fontSize = 12.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.Medium,
            )
            val textMeasurer = rememberTextMeasurer()
            val reserveLabels = remember(reserve.jumpText, reserve.checkText, reserve.uncheckText) {
                listOf(
                    reserve.jumpText.ifBlank { "去查看" },
                    reserve.checkText.ifBlank { "已预约" },
                    reserve.uncheckText.ifBlank { "预约" },
                )
            }
            val btnWidth = remember(reserveLabels, btnTextStyle, textMeasurer, density) {
                val maxTextWidthPx = reserveLabels.maxOf { label ->
                    textMeasurer.measure(
                        text = label,
                        style = btnTextStyle,
                        maxLines = 1,
                        softWrap = false,
                    ).size.width
                }
                with(density) { maxTextWidthPx.toDp() } + 24.dp + 2.dp
            }
            Spacer(Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .width(btnWidth)
                    .clip(COUISmoothCapsuleShape)
                    .background(if (reserveSubmitting) btnBg.copy(alpha = btnBg.alpha * 0.6f) else btnBg)
                    .clickable(enabled = !reserveSubmitting) {
                        if (canJumpReserveButton) {
                            openCardUrl(reserveButtonJumpUrl)
                        } else {
                            performReserveToggle()
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = btnLabel,
                    fontSize = 12.sp,
                    lineHeight = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = btnFg,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

/**
 * 开播动态：封面右上角是「高能观众(N)」与「直播中」，左下角是分区名，封面下面是直播间标题。
 * 整块点进直播间。
 */
@Composable
internal fun DynamicLiveCardView(
    live: DynamicLiveCard,
    onOpenLive: (Long) -> Unit,
    modifier: Modifier = Modifier,
    focusKey: String? = null,
) {
    val autoPlay = LocalDynamicInlineAutoPlay.current
    val trackAutoPlay = autoPlay != null && !focusKey.isNullOrBlank() && live.living && live.roomId > 0L
    val isFocusedLive = trackAutoPlay && autoPlay.activeKey == focusKey
    val showInlineLive = isFocusedLive && autoPlay.firstFrameReady
    val inlinePlayer = if (isFocusedLive) autoPlay.player else null
    val liveAlpha by animateFloatAsState(
        targetValue = if (showInlineLive) 1f else 0f,
        animationSpec = tween(durationMillis = 180),
        label = "inlineLiveAlpha",
    )
    if (trackAutoPlay) {
        DisposableEffect(autoPlay, focusKey) {
            onDispose { autoPlay.unregisterCandidate(focusKey) }
        }
    }

    val density = LocalDensity.current
    val contentWidth = cardContentWidthDp()
    val widthPx = remember(density, contentWidth) {
        quantizeCoverWidthPx(with(density) { contentWidth.roundToPx() }.coerceIn(1, 1080))
    }
    val coverUrl = remember(live.cover, widthPx) {
        Formatters.sizedImageUrl(live.cover, widthPx, widthPx * 9 / 16)
    }
    val onlineCount = rememberOnlineRankCount(
        roomId = live.roomId,
        uid = live.uid,
        initial = live.onlineCount,
        active = live.living,
    )
    val onClick = remember(live.roomId, onOpenLive) { { onOpenLive(live.roomId) } }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .then(
                    if (trackAutoPlay) {
                        Modifier.onGloballyPositioned { coords ->
                            autoPlay.registerLiveCandidate(focusKey, live.roomId, coords.boundsInRoot())
                        }
                    } else {
                        Modifier
                    },
                )
                .clip(SquircleShape(10.dp)),
        ) {
            LoadingImage(
                url = coverUrl,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
            if (inlinePlayer != null) {
                InlinePreviewSurface(
                    player = inlinePlayer,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = liveAlpha },
                )
            }
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (live.living && onlineCount != null) {
                    Text(
                        text = "高能观众(${Formatters.formatStat(onlineCount)})",
                        modifier = Modifier
                            .clip(COUISmoothCapsuleShape)
                            .background(Color(0x66000000))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White,
                        maxLines = 1,
                    )
                }
                if (live.living) {
                    Row(
                        modifier = Modifier
                            .clip(COUISmoothCapsuleShape)
                            .background(Color(0xFFFB7299))
                            .padding(start = 6.dp, end = 8.dp, top = 3.dp, bottom = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LiveSignalBars()
                        Spacer(Modifier.width(3.dp))
                        Text(
                            text = "直播中",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White,
                            maxLines = 1,
                        )
                    }
                }
            }
            if (showInlineLive) {
                val muted = autoPlay.muted
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp)
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(Color(0x99000000))
                        .clickable(onClick = autoPlay::toggleMute)
                        .semantics { contentDescription = if (muted) "取消静音" else "静音" },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (muted) InlineVolumeMuteIcon else VolumeIcon,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = Color.White,
                    )
                }
            }
            if (live.areaName.isNotBlank()) {
                Text(
                    text = live.areaName,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(
                            start = if (showInlineLive) 38.dp else 10.dp,
                            end = 10.dp,
                            bottom = 8.dp,
                        ),
                    style = TextStyle(
                        shadow = Shadow(color = Color(0xCC000000), offset = Offset(0f, 1f), blurRadius = 4f),
                    ),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (live.title.isNotBlank()) {
            Text(
                text = live.title,
                modifier = Modifier.padding(top = 8.dp),
                fontSize = 16.sp,
                lineHeight = 23.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** 「直播中」角标左边那三根信号格：由矮到高，纯装饰。 */
@Composable
private fun LiveSignalBars() {
    Row(
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(1.5.dp),
    ) {
        listOf(4.dp, 7.dp, 10.dp).forEach { height ->
            Box(
                modifier = Modifier
                    .width(2.dp)
                    .height(height)
                    .clip(SquircleShape(1.dp))
                    .background(Color.White),
            )
        }
    }
}

/**
 * 长文型动态的正文图还在取时占位：形状和后面的真实九宫格一致（三列方格），
 * 取到图直接换成同一块，卡片不会先闪一串「[图片]」再重排。
 */
@Composable
internal fun OpusImagePlaceholder(modifier: Modifier = Modifier) {
    val cell = COUITheme.colorScheme.surfaceContainer
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(3) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(3) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .clip(MediaGridThumbShape)
                            .background(cell),
                    )
                }
            }
        }
    }
}

/** feed 里长文图片的占位写法。 */
private const val IMAGE_PLACEHOLDER = "[图片]"

/** 去掉占位标记，顺便把因此空出来的行收掉。 */
internal fun String.withoutImagePlaceholders(): String =
    replace(IMAGE_PLACEHOLDER, "")
        .lines()
        .map { it.trimEnd() }
        .filter { it.isNotBlank() }
        .joinToString("\n")

@Composable
internal fun DynamicImageGrid(
    images: List<DynamicImage>,
    onOpenImage: (List<DynamicImage>, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val contentWidth = cardContentWidthDp()
    val cellBg = COUITheme.colorScheme.surfaceContainerHigh

    if (images.size == 1) {
        val image = images.first()
        val ratio = if (image.width > 0 && image.height > 0) {
            (image.width.toFloat() / image.height.toFloat()).coerceAtLeast(1f / 2.6f)
        } else {
            4f / 3f
        }
        val singleWidthDp = remember(contentWidth, image.width, image.height) {
            dynamicSingleImageWidthDp(contentWidth, image)
        }
        val singleWidthPx = remember(density, singleWidthDp) {
            quantizeCoverWidthPx(with(density) { singleWidthDp.roundToPx() })
        }
        val url = remember(image.url, singleWidthPx) {
            Formatters.widthImageUrl(image.url, singleWidthPx)
        }
        val keyUrl = remember(image.url) { Formatters.normalizeImageUrl(image.url) }
        val trueAspect = if (image.width > 0 && image.height > 0) {
            image.width.toFloat() / image.height.toFloat()
        } else {
            null
        }
        val isLongImage = trueAspect != null && trueAspect < LongImageAspect
        Box(
            modifier = modifier
                .width(singleWidthDp)
                .aspectRatio(ratio)
                .imageOrigin(url = keyUrl, cornerRadius = 8.dp, aspect = trueAspect, model = url)
                .clip(MediaSingleShape)
                .background(cellBg)
                .clickable { onOpenImage(images, 0) },
        ) {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = if (isLongImage) Alignment.TopCenter else Alignment.Center,
                modifier = Modifier.fillMaxSize(),
            )
        }
        return
    }

    val columns = if (images.size == 2 || images.size == 4) 2 else 3
    val cellPx = remember(density, columns, contentWidth) {
        quantizeCoverWidthPx(
            with(density) { ((contentWidth - 8.dp) / columns).roundToPx().coerceAtLeast(1) },
        )
    }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        images.chunked(columns).forEachIndexed { rowIndex, rowItems ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                rowItems.forEachIndexed { columnIndex, image ->
                    val index = rowIndex * columns + columnIndex
                    val url = remember(image.url, cellPx) {
                        Formatters.sizedImageUrl(image.url, cellPx, cellPx)
                    }
                    val keyUrl = remember(image.url) { Formatters.normalizeImageUrl(image.url) }
                    val trueAspect = if (image.width > 0 && image.height > 0) {
                        image.width.toFloat() / image.height.toFloat()
                    } else {
                        null
                    }
                    val onClick = remember(images, index, onOpenImage) {
                        { onOpenImage(images, index) }
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .imageOrigin(url = keyUrl, cornerRadius = 6.dp, aspect = trueAspect, model = url)
                            .clip(MediaGridThumbShape)
                            .background(cellBg)
                            .clickable(onClick = onClick),
                    ) {
                        AsyncImage(
                            model = url,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                repeat(columns - rowItems.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}
