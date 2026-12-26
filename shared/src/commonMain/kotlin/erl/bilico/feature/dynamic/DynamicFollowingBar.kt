package erl.bilico.feature.dynamic

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import erl.bilico.ui.components.Avatar
import io.github.suqi8.coui.kmp.basic.CircularProgressIndicator
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.theme.COUITheme
import kotlin.math.roundToInt

private val FollowingEntryWidth = 76.dp

private const val MAX_ALL_DYNAMICS_AVATAR_PREVIEW = 5

internal fun allDynamicsAvatarPreviewUsers(users: List<DynamicFollowUser>): List<DynamicFollowUser> =
    users.take(MAX_ALL_DYNAMICS_AVATAR_PREVIEW)

@Composable
internal fun DynamicFollowingBar(
    users: List<DynamicFollowUser>,
    selectedMid: Long?,
    unreadMids: Set<Long>,
    isLoading: Boolean,
    onAllClick: () -> Unit,
    onUserClick: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = COUITheme.colorScheme
    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    val userOrder = users.map { it.user.mid }
    LaunchedEffect(userOrder) {
        val selectedIndex = selectedMid?.let(userOrder::indexOf) ?: -1
        if (selectedIndex >= 0) {
            val itemWidthPx = with(density) { FollowingEntryWidth.toPx().roundToInt() }
            scrollState.animateScrollTo(itemWidthPx * (selectedIndex + 1))
        }
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(scrollState)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.Top,
    ) {
        DynamicFollowingEntry(
            label = "全部动态",
            selected = selectedMid == null,
            unread = false,
            onClick = onAllClick,
            modifier = Modifier.width(FollowingEntryWidth),
        ) {
            Box(contentAlignment = Alignment.Center) {
                AllDynamicsAvatarStack(users = users)
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.TopEnd).size(16.dp),
                        size = 16.dp,
                        strokeWidth = 2.dp,
                    )
                }
            }
        }

        users.forEach { follow ->
            val user = follow.user
            DynamicFollowingEntry(
                label = user.name.ifBlank { "用户" },
                selected = selectedMid == user.mid,
                unread = user.mid in unreadMids,
                onClick = { onUserClick(user.mid) },
                modifier = Modifier.width(FollowingEntryWidth),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .border(
                                width = if (selectedMid == user.mid) 2.dp else 1.dp,
                                color = if (selectedMid == user.mid) scheme.primary else scheme.dividerLine,
                                shape = CircleShape,
                            )
                            .padding(2.dp),
                    ) {
                        Avatar(
                            url = user.face,
                            size = 50.dp,
                            officialType = user.officialType,
                        )
                    }
                    if (follow.isLive) {
                        Text(
                            text = "开播",
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .offset(y = 3.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(scheme.error)
                                .padding(horizontal = 4.dp, vertical = 1.dp),
                            color = scheme.onError,
                            fontSize = 9.sp,
                            lineHeight = 11.sp,
                        )
                    }
                }
            }
        }
    }
}

internal data class AvatarPlacement(
    val x: Int,
    val y: Int,
    val size: Int,
)

private val AllDynamicsAvatarPlacements = listOf(
    AvatarPlacement(x = -13, y = -9, size = 22),
    AvatarPlacement(x = 11, y = -13, size = 22),
    AvatarPlacement(x = -1, y = 0, size = 24),
    AvatarPlacement(x = 13, y = 10, size = 22),
    AvatarPlacement(x = -12, y = 13, size = 22),
)

internal fun allDynamicsAvatarPlacements(count: Int): List<AvatarPlacement> =
    AllDynamicsAvatarPlacements.take(count.coerceIn(0, AllDynamicsAvatarPlacements.size))

@Composable
private fun AllDynamicsAvatarStack(users: List<DynamicFollowUser>) {
    val scheme = COUITheme.colorScheme
    val previewUsers = allDynamicsAvatarPreviewUsers(users)
    Box(
        modifier = Modifier.size(56.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (previewUsers.isEmpty()) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(scheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                repeat(3) { index ->
                    Box(
                        modifier = Modifier
                            .offset(x = ((index - 1) * 8).dp)
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(scheme.primary),
                    )
                }
            }
        } else {
            val placements = allDynamicsAvatarPlacements(previewUsers.size)
            previewUsers.indices.reversed().forEach { index ->
                val follow = previewUsers[index]
                val placement = placements[index]
                Box(
                    modifier = Modifier
                        .offset(x = placement.x.dp, y = placement.y.dp)
                        .size(placement.size.dp)
                        .border(1.5.dp, scheme.background, CircleShape)
                        .padding(1.dp),
                ) {
                    Avatar(
                        url = follow.user.face,
                        size = (placement.size - 2).dp,
                        officialType = follow.user.officialType,
                    )
                }
            }
        }
    }
}

@Composable
private fun DynamicFollowingEntry(
    label: String,
    selected: Boolean,
    unread: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    avatar: @Composable () -> Unit,
) {
    val scheme = COUITheme.colorScheme
    val itemShape = RoundedCornerShape(12.dp)
    Column(
        modifier = modifier
            .clip(itemShape)
            .background(if (selected) scheme.primary.copy(alpha = 0.10f) else scheme.background.copy(alpha = 0f))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(contentAlignment = Alignment.Center) {
            avatar()
            if (unread) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = (-1).dp, y = 1.dp)
                        .size(9.dp)
                        .border(1.dp, scheme.background, CircleShape)
                        .background(scheme.error, CircleShape),
                )
            }
        }
        Text(
            text = label,
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            color = if (selected) scheme.primary else scheme.onSurface,
            style = COUITheme.textStyles.footnote2,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}
