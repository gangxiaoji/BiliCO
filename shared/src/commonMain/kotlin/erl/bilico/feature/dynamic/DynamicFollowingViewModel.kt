package erl.bilico.feature.dynamic

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import erl.bilico.data.biliDataStore
import erl.bilico.data.longPreferencesKey
import erl.bilico.data.model.DynamicItemUi
import erl.bilico.data.model.FollowingUser
import erl.bilico.data.repository.LiveRepository
import erl.bilico.data.repository.RelationRepository
import erl.bilico.data.session.SessionRepository
import erl.bilico.platform.PlatformContext
import erl.bilico.platform.currentTimeMillis
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 一个关注用户及其当前开播状态。 */
data class DynamicFollowUser(
    val user: FollowingUser,
    val isLive: Boolean,
)

data class DynamicFollowingUiState(
    val users: List<DynamicFollowUser> = emptyList(),
    val isLoading: Boolean = true,
    val error: String? = null,
    val unreadMids: Set<Long> = emptySet(),
)

/** 将开播用户稳定地提到前面；同一分组内保留关注列表原始顺序。 */
internal fun prioritizeLiveFollowings(
    followings: List<FollowingUser>,
    liveMids: Set<Long>,
): List<DynamicFollowUser> = buildList(followings.size) {
    followings.forEach { user ->
        if (user.mid in liveMids) add(DynamicFollowUser(user, isLive = true))
    }
    followings.forEach { user ->
        if (user.mid !in liveMids) add(DynamicFollowUser(user, isLive = false))
    }
}

/** 发布时间与最后读时间相等时不算未读。 */
internal fun isDynamicUnread(latestTimeSec: Long, lastReadTimeSec: Long): Boolean =
    latestTimeSec > lastReadTimeSec

/** 开播用户置顶；其余未读置顶，并按最新动态时间倒序；时间相同则保留当前顺序。 */
internal fun sortFollowingsForBar(
    followings: List<DynamicFollowUser>,
    unreadMids: Set<Long>,
    latestDynamicByMid: Map<Long, Long>,
): List<DynamicFollowUser> = followings.withIndex()
    .sortedWith(
        compareByDescending<IndexedValue<DynamicFollowUser>> { it.value.isLive }
            .thenByDescending { !it.value.isLive && it.value.user.mid in unreadMids }
            .thenByDescending {
                if (it.value.isLive) 0L else latestDynamicByMid[it.value.user.mid] ?: 0L
            }
            .thenBy { it.index },
    )
    .map { it.value }

internal fun preserveFollowingOrderWithUnread(
    state: DynamicFollowingUiState,
    unreadMids: Set<Long>,
): DynamicFollowingUiState = state.copy(unreadMids = unreadMids)

class DynamicFollowingViewModel(
    private val relations: RelationRepository,
    private val liveRepository: LiveRepository,
    private val session: SessionRepository,
    private val context: PlatformContext,
) : ViewModel() {
    private val _state = MutableStateFlow(DynamicFollowingUiState())
    val state: StateFlow<DynamicFollowingUiState> = _state.asStateFlow()

    private var ownerMid = 0L
    private var generation = 0
    private var refreshJob: Job? = null
    private var initialOrderPublished = false
    private var reorderRequestedWhileRefreshing = false
    private val lastReadByMid = mutableMapOf<Long, Long>()
    private val latestDynamicByMid = mutableMapOf<Long, Long>()

    init {
        viewModelScope.launch {
            session.account.collect { account ->
                val nextOwnerMid = account?.mid?.takeIf { it > 0L } ?: 0L
                if (nextOwnerMid != ownerMid) {
                    changeOwner(nextOwnerMid)
                    if (nextOwnerMid > 0L) refresh(reorder = false)
                } else if (nextOwnerMid <= 0L && _state.value.isLoading) {
                    _state.update { it.copy(isLoading = false) }
                }
            }
        }
    }

    /** 拉取全部关注用户与全部在播关注用户；同一时间只允许一个有效分页任务。 */
    fun refresh(reorder: Boolean = true) {
        val currentOwnerMid = session.account.value?.mid?.takeIf { it > 0L } ?: 0L
        if (currentOwnerMid != ownerMid) changeOwner(currentOwnerMid)
        if (currentOwnerMid <= 0L) {
            _state.value = DynamicFollowingUiState(isLoading = false)
            return
        }
        if (refreshJob?.isActive == true) {
            if (reorder) reorderRequestedWhileRefreshing = true
            return
        }

        val requestGeneration = ++generation
        _state.update { it.copy(isLoading = true, error = null) }
        refreshJob = viewModelScope.launch {
            var loadedFollowings: List<FollowingUser> = emptyList()
            try {
                loadedFollowings = loadAllFollowings(currentOwnerMid)
                if (!isCurrent(currentOwnerMid, requestGeneration)) return@launch

                val watermarks = loadWatermarks(currentOwnerMid, loadedFollowings)
                if (!isCurrent(currentOwnerMid, requestGeneration)) return@launch
                lastReadByMid.clear()
                lastReadByMid.putAll(watermarks)
                val initialUnreadMids = calculateUnread(loadedFollowings, watermarks)
                _state.update { state ->
                    preserveFollowingOrderWithUnread(state, initialUnreadMids)
                }

                val liveMids = loadAllLiveMids()
                if (!isCurrent(currentOwnerMid, requestGeneration)) return@launch
                val liveUnreadMids = calculateUnread(loadedFollowings, lastReadByMid)
                val liveFollowings = prioritizeLiveFollowings(loadedFollowings, liveMids)
                val shouldReorder = reorder || reorderRequestedWhileRefreshing || _state.value.users.isEmpty()
                _state.update { state ->
                    state.copy(
                        users = if (shouldReorder) {
                            sortFollowingsForBar(liveFollowings, liveUnreadMids, latestDynamicByMid)
                        } else {
                            state.users
                        },
                        unreadMids = liveUnreadMids,
                        isLoading = false,
                        error = null,
                    )
                }
                if (reorder || reorderRequestedWhileRefreshing) initialOrderPublished = true
                reorderRequestedWhileRefreshing = false
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Throwable) {
                if (!isCurrent(currentOwnerMid, requestGeneration)) return@launch
                val watermarks = lastReadByMid.toMap()
                val shouldReorder = reorder || reorderRequestedWhileRefreshing || _state.value.users.isEmpty()
                _state.update { state ->
                    val followings = if (loadedFollowings.isEmpty()) {
                        state.users
                    } else {
                        prioritizeLiveFollowings(loadedFollowings, emptySet())
                    }
                    val unreadMids = calculateUnread(followings.map { it.user }, watermarks)
                    state.copy(
                        users = if (shouldReorder) {
                            sortFollowingsForBar(followings, unreadMids, latestDynamicByMid)
                        } else {
                            state.users
                        },
                        unreadMids = unreadMids,
                        isLoading = false,
                        error = failure.message ?: "关注动态栏加载失败",
                    )
                }
                if (reorder || reorderRequestedWhileRefreshing) initialOrderPublished = true
                reorderRequestedWhileRefreshing = false
            }
        }
    }

    /** 动态列表到达后仅在内存中合并最新发布时间；不随每次列表更新写 DataStore。 */
    fun observeDynamicItems(items: List<DynamicItemUi>, initialFeedLoaded: Boolean = false) {
        if (ownerMid <= 0L || session.account.value?.mid != ownerMid) return
        items.asSequence()
            .filter { it.authorMid > 0L && it.timeSec > 0L }
            .groupBy { it.authorMid }
            .forEach { (mid, authorItems) ->
                val newest = authorItems.maxOfOrNull { it.timeSec } ?: return@forEach
                val current = latestDynamicByMid[mid]
                if (current == null || newest > current) latestDynamicByMid[mid] = newest
            }
        _state.update { state ->
            val unreadMids = calculateUnread(state.users.map { it.user }, lastReadByMid)
            if (initialFeedLoaded && !initialOrderPublished) {
                initialOrderPublished = true
                state.copy(
                    users = sortFollowingsForBar(state.users, unreadMids, latestDynamicByMid),
                    unreadMids = unreadMids,
                )
            } else {
                preserveFollowingOrderWithUnread(state, unreadMids)
            }
        }
    }

    /** 将用户的最后读时间推进到当前时间或已加载的最新动态时间，并立即清除小点。 */
    fun markSeen(mid: Long) {
        val owner = ownerMid
        if (owner <= 0L || session.account.value?.mid != owner || mid <= 0L) return
        val isFollowed = _state.value.users.any { it.user.mid == mid }
        if (!isFollowed) return

        val seenAt = maxOf(currentTimeMillis() / MILLIS_PER_SECOND, latestDynamicByMid[mid] ?: 0L)
        lastReadByMid[mid] = seenAt
        initialOrderPublished = true
        _state.update { state ->
            val unreadMids = calculateUnread(state.users.map { it.user }, lastReadByMid)
            preserveFollowingOrderWithUnread(state, unreadMids)
        }
        viewModelScope.launch {
            context.biliDataStore.edit { preferences ->
                preferences[watermarkKey(owner, mid)] = seenAt
            }
        }
    }

    private fun changeOwner(nextOwnerMid: Long) {
        ownerMid = nextOwnerMid
        generation++
        refreshJob?.cancel()
        refreshJob = null
        initialOrderPublished = false
        reorderRequestedWhileRefreshing = false
        lastReadByMid.clear()
        latestDynamicByMid.clear()
        _state.value = DynamicFollowingUiState(isLoading = nextOwnerMid > 0L)
    }

    private fun isCurrent(owner: Long, requestGeneration: Int): Boolean =
        ownerMid == owner && generation == requestGeneration && session.account.value?.mid == owner

    private suspend fun loadAllFollowings(owner: Long): List<FollowingUser> {
        val result = mutableListOf<FollowingUser>()
        val seenMids = mutableSetOf<Long>()
        var page = 1
        var hasMore = true
        while (hasMore && page <= MAX_PAGES) {
            val (batch, nextPageExists) = relations.followings(owner, page, pageSize = FOLLOWING_PAGE_SIZE).getOrThrow()
            batch.forEach { user -> if (seenMids.add(user.mid)) result += user }
            hasMore = nextPageExists && batch.isNotEmpty()
            page++
        }
        return result
    }

    private suspend fun loadAllLiveMids(): Set<Long> {
        val result = mutableSetOf<Long>()
        var page = 1
        var hasMore = true
        while (hasMore && page <= MAX_PAGES) {
            val livePage = liveRepository.following(page).getOrThrow()
            livePage.items.asSequence()
                .map { it.uid }
                .filter { it > 0L }
                .forEach(result::add)
            hasMore = livePage.hasMore && livePage.items.isNotEmpty()
            page++
        }
        return result
    }

    /** 无水位视为尚未看过；旧版本曾用当前时间初始化，会掩盖首批未读，因此使用 v2 键迁移。 */
    private suspend fun loadWatermarks(
        owner: Long,
        users: List<FollowingUser>,
    ): Map<Long, Long> {
        val snapshot = context.biliDataStore.data.first()
        return users.distinctBy { it.mid }.associate { user ->
            user.mid to (snapshot[watermarkKey(owner, user.mid)] ?: 0L)
        }
    }

    private fun calculateUnread(
        users: List<FollowingUser>,
        watermarks: Map<Long, Long>,
    ): Set<Long> = users.asSequence()
        .map { it.mid }
        .distinct()
        .filter { mid ->
            val latest = latestDynamicByMid[mid] ?: return@filter false
            val lastRead = watermarks[mid] ?: return@filter false
            isDynamicUnread(latest, lastRead)
        }
        .toSet()

    private fun watermarkKey(ownerMid: Long, followedMid: Long) =
        longPreferencesKey("dynamic_following_last_read_v2_${ownerMid}_$followedMid")

    private companion object {
        const val FOLLOWING_PAGE_SIZE = 50
        const val MAX_PAGES = 1000
        const val MILLIS_PER_SECOND = 1000L
    }
}
