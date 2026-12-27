package erl.bilico.feature.live

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import io.github.suqi8.coui.kmp.squircle.SquircleShape
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import erl.bilico.platform.LocalScreenConfig
import erl.bilico.platform.quantizeCoverWidthPx
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import erl.bilico.data.model.LiveRoomDetail
import erl.bilico.data.model.LiveRoomItem
import erl.bilico.data.repository.LiveRepository
import erl.bilico.data.util.Formatters
import erl.bilico.feature.dynamic.InlineVolumeMuteIcon
import erl.bilico.feature.dynamic.LocalDynamicInlineAutoPlay
import erl.bilico.player.InlinePreviewSurface
import erl.bilico.ui.components.OfficialVerifyBadge
import erl.bilico.ui.components.VolumeIcon
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.theme.COUITheme

/** 让列表/动态卡片在可见时按需补齐高能观众人数，并共享仓库内存缓存。 */
internal val LocalLiveRepository = staticCompositionLocalOf<LiveRepository?> { null }

@Composable
internal fun rememberOnlineRankCount(
    roomId: Long,
    uid: Long,
    initial: Long?,
    active: Boolean = true,
): Long? {
    val repository = LocalLiveRepository.current
    var count by remember(roomId, initial) {
        mutableStateOf(initial ?: repository?.cachedOnlineRankCount(roomId))
    }
    LaunchedEffect(roomId, uid, active, repository) {
        if (!active || repository == null || roomId <= 0L || uid <= 0L || count != null) return@LaunchedEffect
        repository.onlineRankCount(roomId, uid).onSuccess { count = it }
    }
    return count
}

/**
 * 直播间的封面卡片：直播首页与动态页的直播筛选共用。
 * 封面按两列布局的控件宽度请求缩略图，避免拉整张原图。
 */
@Composable
internal fun LiveRoomCard(
    room: LiveRoomItem,
    onClick: () -> Unit,
    focusKey: String? = null,
) {
    val autoPlay = LocalDynamicInlineAutoPlay.current
    val trackAutoPlay = autoPlay != null && !focusKey.isNullOrBlank() && room.roomId > 0L
    val isFocusedLive = trackAutoPlay && autoPlay.activeKey == focusKey
    val showInlineLive = isFocusedLive && autoPlay.firstFrameReady
    val inlinePlayer = if (isFocusedLive) autoPlay.player else null
    val liveAlpha by animateFloatAsState(
        targetValue = if (showInlineLive) 1f else 0f,
        animationSpec = tween(durationMillis = 180),
        label = "liveRoomPreviewAlpha",
    )
    if (trackAutoPlay) {
        DisposableEffect(autoPlay, focusKey) {
            onDispose { autoPlay.unregisterCandidate(focusKey) }
        }
    }

    val screenWidthDp = LocalScreenConfig.current.screenWidthDp
    val density = LocalDensity.current
    val coverUrl = remember(room.cover, screenWidthDp, density) {
        val raw = with(density) { ((screenWidthDp.dp - 34.dp) / 2).roundToPx() }.coerceIn(1, 640)
        val widthPx = quantizeCoverWidthPx(raw)
        Formatters.sizedImageUrl(room.cover, widthPx, widthPx * 10 / 16)
    }
    val onlineCount = rememberOnlineRankCount(
        roomId = room.roomId,
        uid = room.uid,
        initial = room.onlineCount,
    )
    val highEnergyText = onlineCount?.let { "高能观众(${Formatters.formatStat(it)})" }.orEmpty()

    Card(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(6.dp),
        onClick = onClick,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 10f)
                .then(
                    if (trackAutoPlay) {
                        Modifier.onGloballyPositioned { coords ->
                            autoPlay.registerLiveCandidate(focusKey, room.roomId, coords.boundsInRoot())
                        }
                    } else {
                        Modifier
                    },
                )
                .clip(SquircleShape(10.dp)),
        ) {
            AsyncImage(
                model = coverUrl,
                contentDescription = null,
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
            if (showInlineLive) {
                val muted = autoPlay.muted
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(Color(0x99000000))
                        .clickable(onClick = autoPlay::toggleMute)
                        .semantics { contentDescription = if (muted) "取消静音" else "静音" },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (muted) InlineVolumeMuteIcon else VolumeIcon,
                        contentDescription = null,
                        modifier = Modifier.size(13.dp),
                        tint = Color.White,
                    )
                }
            }
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(Color(0x66000000))
                    .padding(horizontal = 6.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = "直播中", fontSize = 11.sp, color = Color.White)
                Box(Modifier.padding(start = 6.dp).weight(1f))
                if (highEnergyText.isNotEmpty()) {
                    Text(text = highEnergyText, fontSize = 11.sp, color = Color.White, maxLines = 1)
                }
            }
        }
        Column(Modifier.padding(horizontal = 6.dp, vertical = 8.dp)) {
            Text(
                text = room.title,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Medium,
                color = COUITheme.colorScheme.onSurface,
                // 固定按两行排版：单行标题也占两行高，两列卡片才不会一高一低。
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = buildString {
                    append(room.anchor.ifBlank { "未知主播" })
                    if (room.areaName.isNotBlank()) append(" · ").append(room.areaName)
                },
                modifier = Modifier.padding(top = 3.dp),
                fontSize = 11.sp,
                color = COUITheme.colorScheme.onSurfaceSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun LiveRoomInfo(detail: LiveRoomDetail, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val avatarPx = with(density) { 36.dp.roundToPx() }
    val avatarUrl = remember(detail.anchorFace) {
        Formatters.sizedImageUrl(detail.anchorFace, avatarPx, avatarPx)
    }

    Column(modifier) {
        Text(
            text = detail.title,
            style = COUITheme.textStyles.title3,
            maxLines = 2,
        )

        Spacer(Modifier.height(10.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            if (detail.anchorFace.isNotBlank()) {
                Box(modifier = Modifier.size(36.dp)) {
                    AsyncImage(
                        model = avatarUrl,
                        contentDescription = null,
                        modifier = Modifier.size(36.dp).clip(CircleShape),
                        contentScale = ContentScale.Crop,
                    )
                    if (detail.anchorOfficialType == 0 || detail.anchorOfficialType == 1) {
                        OfficialVerifyBadge(
                            type = detail.anchorOfficialType,
                            size = 13.dp,
                            modifier = Modifier.align(Alignment.BottomEnd),
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
            }
            Column {
                Text(
                    text = detail.anchorName.ifBlank { "未知主播" },
                    style = COUITheme.textStyles.body2,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = buildString {
                        if (detail.areaName.isNotBlank()) append(detail.areaName).append(" · ")
                        if (detail.isLive) {
                            val count = detail.onlineCount
                            if (count != null) {
                                append("高能观众(").append(Formatters.formatStat(count)).append(")")
                            } else {
                                append("高能观众")
                            }
                        } else {
                            append("未开播")
                        }
                    },
                    style = COUITheme.textStyles.footnote2,
                    color = COUITheme.colorScheme.onSurfaceSecondary,
                )
            }
        }

        val cleanDescription = remember(detail.description) {
            Formatters.htmlToPlainText(detail.description)
        }
        if (cleanDescription.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = cleanDescription,
                style = COUITheme.textStyles.footnote1,
                color = COUITheme.colorScheme.onSurfaceSecondary,
                maxLines = 2,
            )
        }
    }
}
