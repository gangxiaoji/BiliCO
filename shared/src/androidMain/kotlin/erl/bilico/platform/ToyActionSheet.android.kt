package erl.bilico.platform

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import erl.bilico.data.model.FavoriteFolder
import erl.bilico.data.model.TripleData
import erl.bilico.data.model.VideoRelationData
import erl.bilico.data.model.VideoDetail
import erl.bilico.data.session.SessionRepository
import erl.bilico.data.util.Formatters
import erl.bilico.di.LocalAppContainer
import erl.bilico.feature.comment.LikeFilledIcon
import erl.bilico.feature.comment.LikeOutlineIcon
import erl.bilico.feature.video.CoinDialog
import erl.bilico.feature.video.FavoriteFolderDialog
import erl.bilico.feature.video.TripleActionRole
import erl.bilico.feature.video.VideoAction
import erl.bilico.ui.components.Avatar
import erl.bilico.ui.components.CoinFilledIcon
import erl.bilico.ui.components.CoinOutlineIcon
import erl.bilico.ui.components.CoverImage
import erl.bilico.ui.components.FollowCapsuleButton
import erl.bilico.ui.components.StarFilledIcon
import erl.bilico.ui.components.StarOutlineIcon
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.basic.TextButton
import io.github.suqi8.coui.kmp.overlay.OverlayDialog
import io.github.suqi8.coui.kmp.theme.COUITheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal sealed interface ToyActionRequest {
    data class Video(val bvid: String) : ToyActionRequest
    data class Author(val mid: Long) : ToyActionRequest
}

private data class ToyAuthorCard(
    val mid: Long,
    val name: String,
    val face: String,
    val following: Boolean,
)

internal data class ToyTripleStateMerge(
    val relation: VideoRelationData,
    val addedLikes: Long,
    val addedCoins: Int,
    val addedFavorites: Long,
)

internal fun mergeToyTripleState(
    previous: VideoRelationData,
    refreshed: VideoRelationData?,
    result: TripleData,
): ToyTripleStateMerge {
    val previousCoins = previous.coin.coerceIn(0, 2)
    val readRelation = refreshed ?: previous
    val addedLikes = if (result.like && !previous.like) 1L else 0L
    val addedCoins = if (result.coin) {
        result.multiply.coerceAtLeast(1).coerceAtMost((2 - previousCoins).coerceAtLeast(0))
    } else {
        0
    }
    val addedFavorites = if (result.fav && !previous.favorite) 1L else 0L

    return ToyTripleStateMerge(
        relation = readRelation.copy(
            like = previous.like || readRelation.like || result.like,
            coin = maxOf(
                previousCoins,
                readRelation.coin.coerceIn(0, 2),
                previousCoins + addedCoins,
            ),
            favorite = previous.favorite || readRelation.favorite || result.fav,
        ),
        addedLikes = addedLikes,
        addedCoins = addedCoins,
        addedFavorites = addedFavorites,
    )
}

@Composable
internal fun ToyActionSheet(request: ToyActionRequest?, onDismiss: () -> Unit) {
    if (request == null) return
    key(request) {
        ToyActionSheetContent(request = request, onDismiss = onDismiss)
    }
}

@Composable
private fun ToyActionSheetContent(
    request: ToyActionRequest,
    onDismiss: () -> Unit,
) {
    val container = LocalAppContainer.current ?: return
    val scope = rememberCoroutineScope()
    val colors = COUITheme.colorScheme

    var show by remember { mutableStateOf(true) }
    var dismissed by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var actionBusy by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf<String?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var retryToken by remember { mutableIntStateOf(0) }

    var detail by remember { mutableStateOf<VideoDetail?>(null) }
    var liked by remember { mutableStateOf<Boolean?>(null) }
    var coined by remember { mutableStateOf<Int?>(null) }
    var favorited by remember { mutableStateOf<Boolean?>(null) }
    var relationLoaded by remember { mutableStateOf(false) }
    var author by remember { mutableStateOf<ToyAuthorCard?>(null) }

    var coinDialogVisible by remember { mutableStateOf(false) }
    var favoriteFolders by remember { mutableStateOf<List<FavoriteFolder>?>(null) }
    var foldersLoading by remember { mutableStateOf(false) }

    suspend fun fetchVideoRelation(aid: Long): VideoRelationData {
        if (!container.session.isLoggedIn()) error("请先登录后读取互动状态")
        container.client.buvid.ensure()
        val response = container.client.api.videoRelation(aid)
        if (response.code != 0) {
            error(response.message.ifBlank { "互动状态获取失败(${response.code})" })
        }
        return response.data ?: error("互动状态未确认：服务端未返回数据")
    }

    fun applyVideoRelation(relation: VideoRelationData) {
        liked = relation.like
        coined = relation.coin.coerceIn(0, 2)
        favorited = relation.favorite
        relationLoaded = true
    }

    fun markRelationUnconfirmed(message: String) {
        liked = null
        coined = null
        favorited = null
        relationLoaded = false
        loadError = message
    }

    LaunchedEffect(request, retryToken) {
        loading = true
        loadError = null
        feedback = null
        detail = null
        liked = null
        coined = null
        favorited = null
        relationLoaded = false
        author = null

        when (request) {
            is ToyActionRequest.Video -> {
                if (request.bvid.isBlank()) {
                    loadError = "视频标识无效"
                } else {
                    val videoResult = container.video.detail(request.bvid)
                    videoResult.fold(
                        onSuccess = { loadedDetail ->
                            detail = loadedDetail
                            if (!container.session.isLoggedIn()) {
                                loadError = "未登录，无法读取个人点赞、投币和收藏状态"
                            } else {
                                try {
                                    applyVideoRelation(fetchVideoRelation(loadedDetail.aid))
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (error: Exception) {
                                    markRelationUnconfirmed(
                                        error.message ?: "互动状态未确认；请重试读取状态",
                                    )
                                }
                            }
                        },
                        onFailure = { error ->
                            loadError = error.message ?: "视频信息加载失败"
                        },
                    )
                }
            }

            is ToyActionRequest.Author -> {
                if (request.mid <= 0L) {
                    loadError = "作者标识无效"
                } else {
                    val authorResult = runCatching {
                        container.client.buvid.ensure()
                        val response = container.client.api.memberCard(request.mid)
                        if (response.code != 0) {
                            error(response.message.ifBlank { "作者信息加载失败(${response.code})" })
                        }
                        val data = response.data ?: error("作者信息为空")
                        val card = data.card ?: error("作者资料为空")
                        ToyAuthorCard(
                            mid = card.mid.takeIf { it > 0L } ?: request.mid,
                            name = card.name.ifBlank { "未知 UP" },
                            face = Formatters.normalizeImageUrl(card.face),
                            following = data.following,
                        )
                    }
                    authorResult.fold(
                        onSuccess = { author = it },
                        onFailure = { error -> loadError = error.message ?: "作者信息加载失败" },
                    )
                }
            }
        }
        loading = false
    }

    fun reportUnavailableInteraction() {
        feedback = when {
            !container.session.isLoggedIn() -> "请先登录后再操作"
            loadError != null -> "互动状态尚未加载；请先重试读取状态"
            !relationLoaded -> "互动状态尚未就绪"
            else -> null
        }
    }

    fun <T> runAction(
        action: suspend () -> Result<T>,
        invalidateRelationOnFailure: Boolean = false,
        onSuccess: (T) -> Unit,
    ) {
        if (actionBusy) return
        if (!container.session.isLoggedIn()) {
            feedback = "请先登录后再操作"
            return
        }
        actionBusy = true
        feedback = null
        scope.launch {
            try {
                action().fold(
                    onSuccess = onSuccess,
                    onFailure = { error ->
                        if (invalidateRelationOnFailure) {
                            markRelationUnconfirmed("操作结果未确认；请重试读取状态后再操作")
                            feedback = "操作结果未确认；请先重试读取状态，避免重复操作"
                        } else {
                            feedback = error.message ?: "操作失败"
                        }
                    },
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (invalidateRelationOnFailure) {
                    markRelationUnconfirmed("操作结果未确认；请重试读取状态后再操作")
                    feedback = "操作结果未确认；请先重试读取状态，避免重复操作"
                } else {
                    feedback = error.message ?: "操作失败"
                }
            } finally {
                actionBusy = false
            }
        }
    }

    fun toggleLike() {
        val current = detail ?: return
        val wasLiked = liked
        if (!relationLoaded || wasLiked == null) {
            reportUnavailableInteraction()
            return
        }
        val target = !wasLiked
        runAction(
            action = { container.interactions.like(current.aid, target) },
            invalidateRelationOnFailure = true,
        ) {
            liked = target
            detail = detail?.let {
                val delta = if (target) 1L else -1L
                it.copy(like = (it.like + delta).coerceAtLeast(0L))
            }
            feedback = if (target) "已点赞" else "已取消点赞"
        }
    }

    fun tripleLike() {
        val current = detail ?: return
        val wasLiked = liked
        val oldCoined = coined
        val wasFavorited = favorited
        if (!relationLoaded || wasLiked == null || oldCoined == null || wasFavorited == null) {
            reportUnavailableInteraction()
            return
        }
        if (wasLiked && oldCoined >= 2 && wasFavorited) {
            feedback = "已经完成三连"
            return
        }
        if (actionBusy) return
        if (!container.session.isLoggedIn()) {
            feedback = "请先登录后再操作"
            return
        }
        actionBusy = true
        feedback = null
        scope.launch {
            try {
                container.client.buvid.ensure()
                val csrf = container.session.csrf()
                require(csrf.isNotBlank()) { "登录后可用" }
                val response = container.client.api.tripleVideo(
                    mapOf(
                        "aid" to current.aid.toString(),
                        "csrf" to csrf,
                    ),
                )
                if (response.code != 0) {
                    error(response.message.ifBlank { "一键三连失败(${response.code})" })
                }
                val result: TripleData = response.data
                    ?: error("三连结果未确认：服务端未返回数据")
                val previousRelation = VideoRelationData(
                    like = wasLiked,
                    coin = oldCoined,
                    favorite = wasFavorited,
                )
                val refreshedRelation = try {
                    fetchVideoRelation(current.aid)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null
                }
                val merged = mergeToyTripleState(previousRelation, refreshedRelation, result)
                applyVideoRelation(merged.relation)
                detail = detail?.let {
                    it.copy(
                        like = it.like + merged.addedLikes,
                        coin = it.coin + merged.addedCoins,
                        favorite = it.favorite + merged.addedFavorites,
                    )
                }

                val likeResult = when {
                    result.like -> "成功"
                    wasLiked -> "原已点赞"
                    else -> "未成功"
                }
                val coinResult = when {
                    !result.coin && oldCoined >= 2 -> "原已投满2枚"
                    !result.coin -> "未成功"
                    result.multiply > 0 -> "成功${result.multiply}枚"
                    else -> "接口标记成功，数量未返回"
                }
                val favoriteResult = when {
                    wasFavorited -> "原已收藏"
                    result.fav -> "成功"
                    else -> "未成功"
                }
                val relationMessage = if (refreshedRelation == null) {
                    "；关系重读未完成，按钮状态按三连响应更新"
                } else {
                    "；按钮状态已更新"
                }
                feedback = "三连结果：点赞$likeResult；投币$coinResult；收藏$favoriteResult$relationMessage"
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                markRelationUnconfirmed(
                    "三连结果未确认；请重试读取状态，确认前不要再次三连",
                )
                feedback = error.message?.let { "三连结果未确认（$it）；请重试读取状态，确认前不要再次三连" }
                    ?: "三连结果未确认；请重试读取状态，确认前不要再次三连"
            } finally {
                actionBusy = false
            }
        }
    }

    fun openCoinPicker() {
        if (!relationLoaded || coined == null) {
            reportUnavailableInteraction()
            return
        }
        if (!container.session.isLoggedIn()) {
            feedback = "请先登录后再投币"
            return
        }
        if (actionBusy) return
        if ((coined ?: 0) >= 2) {
            feedback = "已经投过两个币了"
            return
        }
        coinDialogVisible = true
    }

    fun sendCoins(count: Int) {
        val current = detail ?: return
        val currentCoined = coined
        if (!relationLoaded || currentCoined == null) {
            reportUnavailableInteraction()
            return
        }
        if (currentCoined >= 2) {
            feedback = "已经投过两个币了"
            return
        }
        val add = (count.coerceIn(1, 2) - currentCoined).coerceIn(1, 2)
        runAction(
            action = { container.interactions.coin(current.aid, add) },
            invalidateRelationOnFailure = true,
        ) {
            coined = (currentCoined + add).coerceAtMost(2)
            detail = detail?.let { it.copy(coin = it.coin + add) }
            feedback = "投币成功"
        }
    }

    fun openFavoritePicker() {
        val current = detail ?: return
        if (!relationLoaded || favorited == null) {
            reportUnavailableInteraction()
            return
        }
        if (!container.session.isLoggedIn()) {
            feedback = "请先登录后再收藏"
            return
        }
        if (actionBusy || foldersLoading) return
        foldersLoading = true
        feedback = null
        scope.launch {
            container.favorites.folders(container.session.mid(), current.aid)
                .fold(
                    onSuccess = { favoriteFolders = it },
                    onFailure = { error -> feedback = error.message ?: "收藏夹加载失败" },
                )
            foldersLoading = false
        }
    }

    fun saveFavorite(addMediaIds: List<Long>, delMediaIds: List<Long>, nowFavorited: Boolean) {
        val current = detail ?: return
        val wasFavorited = favorited
        if (!relationLoaded || wasFavorited == null) {
            reportUnavailableInteraction()
            return
        }
        if (addMediaIds.isEmpty() && delMediaIds.isEmpty()) return
        runAction(
            action = { container.interactions.favorite(current.aid, addMediaIds, delMediaIds) },
            invalidateRelationOnFailure = true,
        ) {
            val delta = when {
                !wasFavorited && nowFavorited -> 1L
                wasFavorited && !nowFavorited -> -1L
                else -> 0L
            }
            favorited = nowFavorited
            detail = detail?.let { it.copy(favorite = (it.favorite + delta).coerceAtLeast(0L)) }
            feedback = when {
                !nowFavorited -> "已取消收藏"
                addMediaIds.isNotEmpty() || !wasFavorited -> "已收藏"
                else -> "已更新收藏夹"
            }
        }
    }

    fun followAuthor() {
        val target = author ?: return
        if (!container.session.isLoggedIn()) {
            feedback = "请先登录后再关注"
            return
        }
        if (target.following || actionBusy) return
        runAction(action = { container.interactions.follow(target.mid, following = true) }) {
            author = target.copy(following = true)
            feedback = "已关注"
        }
    }

    val interactionEnabled = relationLoaded && !loading && !actionBusy && container.session.isLoggedIn()

    OverlayDialog(
        show = show,
        title = when (request) {
            is ToyActionRequest.Video -> "视频互动"
            is ToyActionRequest.Author -> "关注作者"
        },
        summary = "操作会在当前 Bilibili 账号执行，不会离开或重新加载 Toy 页面。",
        outsideMargin = DpSize(16.dp, 8.dp),
        onDismissRequest = { if (!actionBusy) show = false },
        onDismissFinished = {
            if (!dismissed) {
                dismissed = true
                onDismiss()
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (loading) {
                Text("正在加载…", color = colors.onSurfaceSecondary)
            }

            when (request) {
                is ToyActionRequest.Video -> {
                    detail?.let { video ->
                        CoverImage(
                            url = video.cover,
                            contentDescription = video.title,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(176.dp)
                                .clip(RoundedCornerShape(12.dp)),
                        )
                        Text(
                            text = video.title.ifBlank { "未命名视频" },
                            color = colors.onSurface,
                            maxLines = 2,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            VideoAction(
                                icon = if (liked == true) LikeFilledIcon else LikeOutlineIcon,
                                label = if (liked == true) "取消点赞" else "点赞",
                                text = Formatters.formatStat(video.like),
                                active = liked == true,
                                onClick = { if (interactionEnabled) toggleLike() },
                                onLongClick = if (interactionEnabled) ::tripleLike else null,
                                tripleRole = TripleActionRole.LIKE,
                                modifier = Modifier.weight(1f).alpha(if (interactionEnabled) 1f else 0.5f),
                            )
                            VideoAction(
                                icon = if ((coined ?: 0) > 0) CoinFilledIcon else CoinOutlineIcon,
                                label = "投币",
                                text = Formatters.formatStat(video.coin),
                                active = (coined ?: 0) > 0,
                                onClick = { if (interactionEnabled) openCoinPicker() },
                                tripleRole = TripleActionRole.COIN,
                                modifier = Modifier.weight(1f).alpha(if (interactionEnabled) 1f else 0.5f),
                            )
                            VideoAction(
                                icon = if (favorited == true) StarFilledIcon else StarOutlineIcon,
                                label = if (favorited == true) "取消收藏" else "收藏",
                                text = Formatters.formatStat(video.favorite),
                                active = favorited == true,
                                onClick = { if (interactionEnabled) openFavoritePicker() },
                                tripleRole = TripleActionRole.FAVORITE,
                                modifier = Modifier.weight(1f).alpha(if (interactionEnabled) 1f else 0.5f),
                            )
                        }
                        if (!relationLoaded && !loading) {
                            Text(
                                text = loadError ?: "互动状态不可用",
                                color = colors.onSurfaceSecondary,
                            )
                        }
                    }
                }

                is ToyActionRequest.Author -> {
                    author?.let { card ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Avatar(url = card.face, size = 52.dp)
                            Text(
                                text = card.name,
                                modifier = Modifier.weight(1f),
                                color = colors.onSurface,
                                maxLines = 1,
                            )
                            FollowCapsuleButton(
                                following = card.following,
                                enabled = !card.following && !actionBusy,
                                onClick = ::followAuthor,
                            )
                        }
                    }
                }
            }

            loadError?.let { error ->
                Text(text = error, color = colors.onSurfaceSecondary)
                if (!loading) {
                    TextButton(
                        text = "重试读取",
                        enabled = !actionBusy,
                        onClick = { retryToken++ },
                        modifier = Modifier.align(Alignment.End),
                    )
                }
            }

            feedback?.let { message ->
                Text(
                    text = message,
                    color = colors.onSurfaceSecondary,
                )
            }

            if (loading || actionBusy || foldersLoading) {
                Text(
                    text = when {
                        loading -> "正在读取状态…"
                        foldersLoading -> "正在读取收藏夹…"
                        else -> "正在提交…"
                    },
                    color = colors.onSurfaceSecondary,
                )
            }

            TextButton(
                text = "关闭",
                enabled = !actionBusy,
                onClick = { show = false },
                modifier = Modifier.align(Alignment.End),
            )
        }
    }

    if (coinDialogVisible) {
        val alreadyCoined = coined ?: 0
        CoinDialog(
            remaining = (2 - alreadyCoined).coerceIn(1, 2),
            onSelect = { count ->
                coinDialogVisible = false
                sendCoins(count)
            },
            onDismiss = { coinDialogVisible = false },
        )
    }

    favoriteFolders?.let { folders ->
        FavoriteFolderDialog(
            folders = folders,
            onConfirm = { addIds, delIds, nowFavorited ->
                favoriteFolders = null
                saveFavorite(addIds, delIds, nowFavorited)
            },
            onDismiss = { favoriteFolders = null },
            onCreateFolder = { title, intro, isPrivate ->
                container.favorites.createFolder(title, intro, isPrivate)
            },
        )
    }
}
