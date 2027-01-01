package erl.bilico.feature.feed

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import erl.bilico.data.model.FeedVideo
import erl.bilico.data.repository.FeedRepository
import erl.bilico.data.session.SessionRepository
import erl.bilico.data.settings.SettingsRepository
import erl.bilico.data.util.VideoAspectCache
import erl.bilico.platform.PlatformContext
import erl.bilico.platform.currentTimeMillis
import erl.bilico.ui.components.awaitChoreographyAndSpin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class FeedUiState(
    val items: List<FeedVideo> = emptyList(),
    /** 启动静默拉新得到的未展示新稿件；非空时显示顶部提示，点按后再插回列表。 */
    val pendingFreshItems: List<FeedVideo> = emptyList(),
    val isInitialLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val isEnd: Boolean = false,
    val error: String? = null,
    /** 最近一次刷新插到列表最前面的新内容条数；0 表示这次没有拼接出新的边界。 */
    val refreshInsertedCount: Int = 0,
    /** 每完成一次刷新加一；列表据此识别新的插入批次并保留当前滚动锚点。 */
    val refreshSerial: Int = 0,
)

internal data class FeedRefreshOutcome(
    val state: FeedUiState,
    val shouldPersist: Boolean,
    val videosToEnrich: List<FeedVideo>,
)

/** 成功刷新后的状态归约：有缓存且启动静默拉新时只暂存新增稿件，避免首屏闪动。 */
internal fun reduceFeedRefreshSuccess(
    current: FeedUiState,
    list: List<FeedVideo>,
    silent: Boolean,
): FeedRefreshOutcome {
    val oldItems = current.items
    if (oldItems.isEmpty()) {
        return FeedRefreshOutcome(
            state = current.copy(
                items = list,
                pendingFreshItems = emptyList(),
                refreshInsertedCount = 0,
                refreshSerial = current.refreshSerial + 1,
                isInitialLoading = false,
                isRefreshing = false,
                isEnd = list.isEmpty(),
            ),
            shouldPersist = true,
            videosToEnrich = list,
        )
    }
    val knownIds = oldItems.mapTo(HashSet()) { it.bvid }
    val fresh = list.filterNot { it.bvid in knownIds }.distinctBy { it.bvid }
    if (silent) {
        return FeedRefreshOutcome(
            state = current.copy(
                pendingFreshItems = fresh,
                isInitialLoading = false,
                isRefreshing = false,
            ),
            shouldPersist = false,
            videosToEnrich = emptyList(),
        )
    }
    return FeedRefreshOutcome(
        state = current.copy(
            items = fresh + oldItems,
            pendingFreshItems = emptyList(),
            refreshInsertedCount = fresh.size,
            refreshSerial = current.refreshSerial + 1,
            isInitialLoading = false,
            isRefreshing = false,
            isEnd = false,
        ),
        shouldPersist = true,
        videosToEnrich = list,
    )
}

/** 用户点击顶部提示后，将暂存稿件去重并置顶。 */
internal fun reduceApplyPendingFresh(current: FeedUiState): FeedRefreshOutcome {
    if (current.pendingFreshItems.isEmpty()) {
        return FeedRefreshOutcome(current, shouldPersist = false, videosToEnrich = emptyList())
    }
    val knownIds = current.items.mapTo(HashSet()) { it.bvid }
    val fresh = current.pendingFreshItems
        .filterNot { it.bvid in knownIds }
        .distinctBy { it.bvid }
    if (fresh.isEmpty()) {
        return FeedRefreshOutcome(
            state = current.copy(pendingFreshItems = emptyList()),
            shouldPersist = false,
            videosToEnrich = emptyList(),
        )
    }
    return FeedRefreshOutcome(
        state = current.copy(
            items = fresh + current.items,
            pendingFreshItems = emptyList(),
            refreshInsertedCount = fresh.size,
            refreshSerial = current.refreshSerial + 1,
            isInitialLoading = false,
            isRefreshing = false,
            isEnd = false,
        ),
        shouldPersist = true,
        videosToEnrich = fresh,
    )
}

class FeedViewModel(
    private val repository: FeedRepository,
    private val settings: SettingsRepository,
    private val session: SessionRepository,
    context: PlatformContext,
) : ViewModel() {

    private val _state = MutableStateFlow(FeedUiState())
    val state: StateFlow<FeedUiState> = _state.asStateFlow()

    private var nextPage = 1
    private var inFlight = false

    init {
        FeedCache.attach(context)
        val cached = FeedCache.load(session.mid(), settings.feedSource.value)
        if (cached != null) {
            // 先把上次的内容原样摆出来，不转圈；要不要后台拉新看设置。
            nextPage = 2
            _state.value = FeedUiState(items = cached, isInitialLoading = false)
            cached.forEach { VideoAspectCache.recordIfAbsent(it.bvid, it.aspect) }
            enrichVideoAspectsAsync(cached)
        }
        if (cached == null || settings.feed.refreshOnLaunch.value) refresh(silent = cached != null)
        viewModelScope.launch {
            settings.feedSource.drop(1).collect {
                // 切换 App 端 / 网页端推荐源后重置列表并按新源加载。
                nextPage = 1
                inFlight = false
                _state.value = FeedUiState(isInitialLoading = true)
                refresh()
            }
        }
    }

    /** [silent] 为真时不显示下拉刷新头：启动时在缓存内容底下悄悄拉新。 */
    fun refresh(
        silent: Boolean = false,
        minimumSpinMillis: Long = 0L,
        minAfterBarrierMillis: Long = 0L,
        waitBeforeCommit: (suspend () -> Long?)? = null,
    ) {
        if (inFlight) return
        inFlight = true
        val startedAt = currentTimeMillis()
        _state.update {
            it.copy(
                isInitialLoading = it.items.isEmpty(),
                isRefreshing = !silent && it.items.isNotEmpty(),
                error = null,
            )
        }
        viewModelScope.launch {
            settings.loaded.first { it }
            val knownIds = _state.value.items.mapTo(HashSet()) { it.bvid }
            val result = repository.recommend(1, count = settings.feed.refreshCount.value, excludeBvids = knownIds)
            if (!silent && _state.value.items.isNotEmpty()) {
                awaitChoreographyAndSpin(startedAt, minimumSpinMillis, minAfterBarrierMillis, waitBeforeCommit)
            }
            result
                .onSuccess { list ->
                    var outcome: FeedRefreshOutcome? = null
                    _state.update { current ->
                        reduceFeedRefreshSuccess(current, list, silent)
                            .also { outcome = it }
                            .state
                    }
                    val settled = outcome ?: return@onSuccess
                    if (settled.shouldPersist) {
                        nextPage = 2
                        saveCache()
                    }
                    if (settled.videosToEnrich.isNotEmpty()) {
                        enrichUpProfilesAsync(settled.videosToEnrich)
                        enrichVideoAspectsAsync(settled.videosToEnrich)
                    }
                }
                .onFailure { error ->
                    _state.update {
                        it.copy(
                            isInitialLoading = false,
                            isRefreshing = false,
                            error = if (silent && it.items.isNotEmpty()) it.error else error.message ?: "推荐加载失败",
                        )
                    }
                }
            inFlight = false
        }
    }

    fun loadMore() {
        val current = _state.value
        if (inFlight || current.isEnd || current.items.isEmpty()) return
        inFlight = true
        _state.update { it.copy(isLoadingMore = true) }
        viewModelScope.launch {
            val page = nextPage
            val knownIds = current.items.mapTo(HashSet()) { it.bvid }
            repository.recommend(page, excludeBvids = knownIds)
                .onSuccess { list ->
                    if (list.isEmpty()) {
                        _state.update { it.copy(isLoadingMore = false, isEnd = true) }
                    } else {
                        nextPage = page + 1
                        _state.update {
                            it.copy(
                                items = (it.items + list).distinctBy { video -> video.bvid },
                                isLoadingMore = false,
                            )
                        }
                        saveCache()
                        enrichUpProfilesAsync(list)
                        enrichVideoAspectsAsync(list)
                    }
                }
                .onFailure {
                    // 翻页失败保留已有内容，下次滚动再试。
                    _state.update { it.copy(isLoadingMore = false) }
                }
            inFlight = false
        }
    }

    private fun enrichUpProfilesAsync(videos: List<FeedVideo>) {
        val missingMids = videos.asSequence()
            .filter { it.upFace.isBlank() && it.upMid > 0L }
            .map { it.upMid }
            .distinct()
            .toList()
        if (missingMids.isEmpty()) return
        viewModelScope.launch {
            val profiles = repository.fetchMissingUpProfiles(missingMids)
            if (profiles.isEmpty()) return@launch
            applyVideoEnrichment { video ->
                if (video.upFace.isNotBlank() || video.upMid <= 0L) return@applyVideoEnrichment null
                val profile = profiles[video.upMid] ?: return@applyVideoEnrichment null
                video.copy(
                    upFace = profile.face,
                    officialType = if (video.officialType == -1) profile.officialType else video.officialType,
                )
            }
        }
    }

    private fun enrichVideoAspectsAsync(videos: List<FeedVideo>) {
        val missingBvids = videos.asSequence()
            .filter { it.aspect <= 0f && it.bvid.isNotBlank() }
            .map { it.bvid }
            .distinct()
            .toList()
        if (missingBvids.isEmpty()) return
        viewModelScope.launch {
            val cachedAspects = buildMap {
                missingBvids.forEach { bvid ->
                    val cached = VideoAspectCache.resolve(bvid)
                    if (cached > 0f) put(bvid, cached)
                }
            }
            if (cachedAspects.isNotEmpty()) {
                applyVideoEnrichment { video ->
                    if (video.aspect > 0f) return@applyVideoEnrichment null
                    val aspect = cachedAspects[video.bvid] ?: return@applyVideoEnrichment null
                    video.copy(aspect = aspect)
                }
            }
            val remaining = missingBvids.filterNot { it in cachedAspects }
            if (remaining.isEmpty()) return@launch
            val fetched = repository.fetchMissingVideoAspects(remaining)
            if (fetched.isEmpty()) return@launch
            applyVideoEnrichment { video ->
                if (video.aspect > 0f) return@applyVideoEnrichment null
                val aspect = fetched[video.bvid] ?: return@applyVideoEnrichment null
                video.copy(aspect = aspect)
            }
        }
    }

    private fun applyVideoEnrichment(transform: (FeedVideo) -> FeedVideo?) {
        var updatedAny = false
        _state.update { current ->
            var changed = false
            val updated = current.items.map { video ->
                val enriched = transform(video)
                if (enriched != null) {
                    changed = true
                    enriched
                } else {
                    video
                }
            }
            updatedAny = changed
            if (changed) current.copy(items = updated) else current
        }
        if (updatedAny) saveCache()
    }

    private fun saveCache() {
        FeedCache.save(session.mid(), settings.feedSource.value, _state.value.items)
    }

    /** 应用启动静默拉新暂存的新稿件，将其置顶并触发缓存与元信息补齐。 */
    fun applyPendingFreshItems() {
        var outcome: FeedRefreshOutcome? = null
        _state.update { current ->
            reduceApplyPendingFresh(current).also { outcome = it }.state
        }
        val settled = outcome ?: return
        if (settled.shouldPersist) saveCache()
        if (settled.videosToEnrich.isNotEmpty()) {
            enrichUpProfilesAsync(settled.videosToEnrich)
            enrichVideoAspectsAsync(settled.videosToEnrich)
        }
    }

    fun dismissError() {
        _state.update { it.copy(error = null) }
    }
}
