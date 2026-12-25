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
    private val lastReadByMid = mutableMapOf<Long, Long>()
    private val latestDynamicByMid = mutableMapOf<Long, Long>()

    init {
        viewModelScope.launch {
            session.account.collect { account ->
                val nextOwnerMid = account?.mid?.takeIf { it > 0L } ?: 0L
                if (nextOwnerMid != ownerMid) {
                    changeOwner(nextOwnerMid)
                    if (nextOwnerMid > 0L) refresh()
                } else if (nextOwnerMid <= 0L && _state.value.isLoading) {
                    _state.update { it.copy(isLoading = false) }
                }
            }
        }
    }

    /** 拉取全部关注用户与全部在播关注用户；同一时间只允许一个有效分页任务。 */
    fun refresh() {
        val currentOwnerMid = session.account.value?.mid?.takeIf { it > 0L } ?: 0L
        if (currentOwnerMid != ownerMid) changeOwner(currentOwnerMid)
        if (currentOwnerMid <= 0L) {
            _state.value = DynamicFollowingUiState(isLoading = false)
            return
        }
        if (refreshJob?.isActive == true) return

        val requestGeneration = ++generation
        _state.update { it.copy(isLoading = true, error = null) }
        refreshJob = viewModelScope.launch {
            var loadedFollowings: List<FollowingUser> = emptyList()
            try {
                loadedFollowings = loadAllFollowings(currentOwnerMid)
                if (!isCurrent(currentOwnerMid, requestGeneration)) return@launch

                val watermarks = initializeMissingWatermarks(currentOwnerMid, loadedFollowings)
                if (!isCurrent(currentOwnerMid, requestGeneration)) return@launch
                lastReadByMid.clear()
                lastReadByMid.putAll(watermarks)
                _state.update { state ->
                    state.copy(
                        users = prioritizeLiveFollowings(loadedFollowings, emptySet()),
                        unreadMids = calculateUnread(loadedFollowings, watermarks),
                    )
                }

                val liveMids = loadAllLiveMids()
                if (!isCurrent(currentOwnerMid, requestGeneration)) return@launch
                _state.update { state ->
                    state.copy(
                        users = prioritizeLiveFollowings(loadedFollowings, liveMids),
                        unreadMids = calculateUnread(loadedFollowings, lastReadByMid),
                        isLoading = false,
                        error = null,
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Throwable) {
                if (!isCurrent(currentOwnerMid, requestGeneration)) return@launch
                val watermarks = lastReadByMid.toMap()
                _state.update { state ->
                    state.copy(
                        users = if (loadedFollowings.isEmpty()) state.users else {
                            prioritizeLiveFollowings(loadedFollowings, emptySet())
                        },
                        unreadMids = calculateUnread(loadedFollowings, watermarks),
                        isLoading = false,
                        error = failure.message ?: "关注动态栏加载失败",
                    )
                }
            }
        }
    }

    /** 动态列表到达后仅在内存中合并最新发布时间；不随每次列表更新写 DataStore。 */
    fun observeDynamicItems(items: List<DynamicItemUi>) {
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
            state.copy(unreadMids = calculateUnread(state.users.map { it.user }, lastReadByMid))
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
        _state.update { state ->
            state.copy(unreadMids = state.unreadMids - mid)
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

    /** 新关注用户的初始水位只写一次；单次 DataStore edit 批量初始化，避免旧动态初次亮点。 */
    private suspend fun initializeMissingWatermarks(
        owner: Long,
        users: List<FollowingUser>,
    ): Map<Long, Long> {
        val store = context.biliDataStore
        val now = currentTimeMillis() / MILLIS_PER_SECOND
        val keys = users.distinctBy { it.mid }.associate { it.mid to watermarkKey(owner, it.mid) }
        val current = store.data.first()
        if (keys.values.any { current[it] == null }) {
            store.edit { preferences ->
                keys.forEach { (_, key) ->
                    if (preferences[key] == null) preferences[key] = now
                }
            }
        }
        val snapshot = store.data.first()
        return keys.mapNotNull { (mid, key) -> snapshot[key]?.let { mid to it } }.toMap()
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
        longPreferencesKey("dynamic_following_last_read_${ownerMid}_$followedMid")

    private companion object {
        const val FOLLOWING_PAGE_SIZE = 50
        const val MAX_PAGES = 1000
        const val MILLIS_PER_SECOND = 1000L
    }
}
