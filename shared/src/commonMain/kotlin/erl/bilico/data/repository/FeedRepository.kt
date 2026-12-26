package erl.bilico.data.repository

import erl.bilico.platform.currentTimeMillis
import erl.bilico.data.model.AppFeedItem
import erl.bilico.data.model.AppFeedReason
import erl.bilico.data.model.BaseResponse
import erl.bilico.data.model.FeedDislikeReason
import erl.bilico.data.model.FeedVideo
import erl.bilico.data.model.RecommendItem
import erl.bilico.data.network.AppSignUtils
import erl.bilico.data.network.BiliApi
import erl.bilico.data.network.BuvidManager
import erl.bilico.data.network.TokenRefreshHelper
import erl.bilico.data.network.WbiKeyManager
import erl.bilico.data.network.WbiUtils
import erl.bilico.data.session.CookieStore
import erl.bilico.data.session.SessionRepository
import erl.bilico.data.settings.FeedPreferences
import erl.bilico.data.settings.SettingsRepository
import erl.bilico.data.util.Formatters
import erl.bilico.data.util.VideoAspectCache
import erl.bilico.data.util.parseStoryUriAspect
import erl.bilico.platform.ioDispatcher
import erl.bilico.platform.logWarn
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import erl.bilico.platform.SynchronizedMap
import kotlin.concurrent.Volatile

class FeedRepository(
    private val api: BiliApi,
    private val wbi: WbiKeyManager,
    private val buvid: BuvidManager,
    private val session: SessionRepository,
    private val cookies: CookieStore,
    private val tokenRefresh: TokenRefreshHelper,
    private val settings: SettingsRepository,
    private val blocks: BlockRepository,
) {
    data class FeedUpProfile(
        val face: String,
        val officialType: Int,
    )

    private val upProfileCache = SynchronizedMap<Long, FeedUpProfile>()
    private val upProfileCooldown = FetchCooldown<Long>(UNAVAILABLE_RETRY_MS, MAX_PROFILE_CACHE_SIZE)
    private val videoAspectCooldown = FetchCooldown<String>(UNAVAILABLE_RETRY_MS, MAX_PROFILE_CACHE_SIZE)

    @Volatile
    private var appFeedCursorIdx: Long = 0L

    /**
     * 首页推荐：根据设置选择「App 端推荐」或「网页端推荐」。
     * App 端推荐附带每张卡片的「我不想看 / 反馈」动态理由，异常或空数据时自动回退 Web 端 `rcmd`。
     * [count] 非空时按目标条数拉取（用于下拉刷新控制单次拉取数量），
     * 并在拉取阶段先扣除已展示视频与屏蔽规则后再继续补足。
     */
    suspend fun recommend(
        page: Int,
        count: Int? = null,
        excludeBvids: Set<String> = emptySet(),
    ): Result<List<FeedVideo>> = withContext(ioDispatcher) {
        runCatching {
            settings.loaded.first { it }
            blocks.localLoaded.first { it }
            buvid.ensure()
            val blockSnapshot = blocks.snapshot.value
            val shouldInclude: (FeedVideo) -> Boolean = { video ->
                video.bvid !in excludeBvids && blockSnapshot.shouldShowFeedVideo(video)
            }
            val targetCount = count?.coerceIn(1, FeedPreferences.MAX_REFRESH_COUNT)
            val accessKey = session.readTokens().first
            // 网页扫码登录只提供 Cookie，App 推荐接口需要 access_key 才能绑定到同一账号。
            // 没有 access_key 时继续请求 App 接口会得到匿名推荐，和网页端兴趣完全脱节。
            if (settings.feedSource.value == 1 || accessKey.isNullOrBlank()) {
                return@runCatching fetchWebRecommend(page, targetCount, shouldInclude)
            }
            val appItems = runCatching { fetchAppRecommend(page, targetCount, shouldInclude) }.getOrNull().orEmpty()
            if (appItems.isEmpty()) {
                return@runCatching fetchWebRecommend(page, targetCount, shouldInclude)
            }
            if (targetCount == null || appItems.size >= targetCount) {
                return@runCatching appItems
            }
            val appBvids = appItems.mapTo(HashSet()) { it.bvid }
            val topUp = runCatching {
                fetchWebRecommend(
                    page = page,
                    targetCount = targetCount - appItems.size,
                    shouldInclude = { video -> video.bvid !in appBvids && shouldInclude(video) },
                )
            }.getOrNull().orEmpty()
            (appItems + topUp).take(targetCount)
        }
    }

    private suspend fun fetchAppRecommend(
        page: Int,
        targetCount: Int?,
        shouldInclude: (FeedVideo) -> Boolean,
    ): List<FeedVideo> {
        val accessKey = session.readTokens().first
        val maxRequests = if (targetCount == null) MAX_LOAD_MORE_RETRIES else MAX_APP_BATCH_REQUESTS
        val collected = ArrayList<FeedVideo>(targetCount ?: 12)
        val seenBvids = HashSet<String>()
        var cursorIdx = if (page <= 1) 0L else appFeedCursorIdx
        var emptyYieldStreak = 0

        for (attempt in 0 until maxRequests) {
            val isInitialPull = page <= 1 && attempt == 0
            val reqIdx = if (isInitialPull) {
                "0"
            } else {
                cursorIdx.takeIf { it > 0L }?.toString() ?: (page + attempt).toString()
            }
            val params = buildMap {
                put("build", APP_BUILD)
                put("c_locale", "zh_CN")
                put("channel", "master")
                put("column", "2")
                put("device", "phone")
                put("device_name", "android")
                put("device_type", "0")
                put("disable_rcmd", "0")
                put("flush", "8")
                put("fnval", "976")
                put("fnver", "0")
                put("force_host", "2")
                put("fourk", "1")
                put("guidance", "1")
                put("https_url_req", "1")
                put("idx", reqIdx)
                put("mobi_app", "android")
                put("network", "wifi")
                put("platform", "android")
                put("player_net", "1")
                put("pull", if (isInitialPull) "true" else "false")
                put("qn", "32")
                put("recsys_mode", "0")
                put("s_locale", "zh_CN")
                put("splash_id", "")
                put("voice_balance", "0")
                put("ts", AppSignUtils.getTimestamp().toString())
                if (!accessKey.isNullOrBlank()) put("access_key", accessKey)
            }
            val signed = AppSignUtils.signForTvApi(params)
            val response = api.appRecommend(
                buvid = cookies.get("buvid3").orEmpty(),
                params = signed,
            )
            if (response.code != 0) {
                if (attempt == 0) {
                    error(response.message.ifBlank { "App推荐加载失败(${response.code})" })
                }
                break
            }
            val rawItems = response.data?.items.orEmpty()
            val nextIdx = rawItems.lastOrNull { it.idx > 0L }?.idx
            if (nextIdx != null) cursorIdx = nextIdx

            val beforeCount = collected.size
            val includePromoted = settings.promotionBadgeEnabled.value
            rawItems.asSequence()
                .filter { item ->
                    // 推广卡片的 goto 可能是 ad_av，不能只认 av。
                    if (item.adInfo != null) {
                        includePromoted
                    } else {
                        item.cardGoto == "av" ||
                            item.goto == "av" ||
                            item.cardGoto == "vertical_av" ||
                            item.goto == "vertical_av"
                    }
                }
                .mapNotNull { it.toFeedVideo() }
                .filter(shouldInclude)
                .forEach { video ->
                    if (seenBvids.add(video.bvid)) collected += video
                }

            if (collected.size == beforeCount) {
                emptyYieldStreak++
            } else {
                emptyYieldStreak = 0
            }

            if (targetCount == null && collected.isNotEmpty()) break
            if (targetCount != null && collected.size >= targetCount) break
            if (rawItems.isEmpty() || emptyYieldStreak >= MAX_EMPTY_YIELD_STREAK) break
        }
        if (cursorIdx > 0L) appFeedCursorIdx = cursorIdx

        val result = if (targetCount != null) collected.take(targetCount) else collected
        // 仅同步套用已命中的内存缓存，未命中的头像交由调用方后台异步回填，避免阻塞推荐流首屏渲染。
        return applyCachedUpProfiles(result)
    }

    private fun applyCachedUpProfiles(videos: List<FeedVideo>): List<FeedVideo> =
        videos.map { video ->
            if (video.upFace.isNotBlank() || video.upMid <= 0L) return@map video
            val profile = cachedUpProfile(video.upMid) ?: return@map video
            video.copy(
                upFace = profile.face,
                officialType = if (video.officialType == -1) profile.officialType else video.officialType,
            )
        }

    private fun cachedUpProfile(mid: Long): FeedUpProfile? = upProfileCache[mid]

    private fun storeUpProfile(mid: Long, profile: FeedUpProfile) {
        if (upProfileCache.size() > MAX_PROFILE_CACHE_SIZE) upProfileCache.clear()
        upProfileCache[mid] = profile
    }

    /**
     * App 端双列卡片（small_cover_v2）不下发 UP 主头像。
     * 供 ViewModel 在卡片展示后异步批量拉取缺失的头像与认证角标，失败时静默兜底不影响推荐流。
     */
    suspend fun fetchMissingUpProfiles(mids: Collection<Long>): Map<Long, FeedUpProfile> =
        withContext(ioDispatcher) {
            val distinctMids = mids.asSequence().filter { it > 0L }.distinct().toList()
            if (distinctMids.isEmpty()) return@withContext emptyMap()
            // 冷却期内或别人正在请求的直接跳过，只认领自己负责的那部分。
            val claimed = upProfileCooldown.claim(distinctMids) { cachedUpProfile(it) != null }
            try {
                claimed.chunked(PROFILE_BATCH_SIZE).forEach { chunk ->
                    val data = runCatching {
                        val response = api.liveMultipleUsers(uids = chunk)
                        if (response.code == 0) response.data.orEmpty() else emptyMap()
                    }.getOrNull().orEmpty()
                    val resolved = HashSet<Long>()
                    data.forEach { (midKey, entry) ->
                        val info = entry.info ?: return@forEach
                        val mid = info.uid.takeIf { it > 0L } ?: midKey.toLongOrNull() ?: return@forEach
                        val face = Formatters.normalizeImageUrl(info.face)
                        if (face.isNotBlank()) {
                            storeUpProfile(
                                mid,
                                FeedUpProfile(
                                    face = face,
                                    officialType = info.officialVerify?.resolvedType() ?: -1,
                                ),
                            )
                            resolved += mid
                        }
                    }
                    upProfileCooldown.markUnavailable(chunk.filterNot { it in resolved })
                }
            } finally {
                upProfileCooldown.release(claimed)
            }
            buildMap {
                distinctMids.forEach { mid ->
                    cachedUpProfile(mid)?.let { put(mid, it) }
                }
            }
        }

    /**
     * Web/App 推荐列表接口大多不下发视频 `dimension`，
     * 通过轻量的 `x/player/pagelist` 后台补齐宽高比并写入 [VideoAspectCache]，
     * 让推荐卡片右上角竖屏标识与进入播放页时的初始方向都可即时生效。
     */
    suspend fun fetchMissingVideoAspects(bvids: Collection<String>): Map<String, Float> =
        withContext(ioDispatcher) {
            val distinctBvids = bvids.asSequence().filter { it.isNotBlank() }.distinct().toList()
            if (distinctBvids.isEmpty()) return@withContext emptyMap()
            val claimed = videoAspectCooldown.claim(distinctBvids) { VideoAspectCache.resolve(it) > 0f }
            if (claimed.isNotEmpty()) {
                val gate = Semaphore(ASPECT_FETCH_CONCURRENCY)
                val unresolved = ArrayList<String>()
                try {
                    val fetched = coroutineScope {
                        claimed.map { bvid ->
                            async {
                                gate.withPermit {
                                    val aspect = runCatching {
                                        val resp = api.pagelist(bvid)
                                        if (resp.code == 0) {
                                            resp.data.orEmpty().firstNotNullOfOrNull { page ->
                                                page.dimension?.aspectRatio()?.takeIf { it > 0f }
                                            } ?: 0f
                                        } else {
                                            0f
                                        }
                                    }.getOrDefault(0f)
                                    bvid to aspect
                                }
                            }
                        }.awaitAll()
                    }
                    fetched.forEach { (bvid, aspect) ->
                        if (aspect > 0f) {
                            VideoAspectCache.record(bvid, aspect)
                        } else {
                            unresolved += bvid
                        }
                    }
                    videoAspectCooldown.markUnavailable(unresolved)
                } finally {
                    videoAspectCooldown.release(claimed)
                }
            }
            buildMap {
                distinctBvids.forEach { bvid ->
                    val aspect = VideoAspectCache.resolve(bvid)
                    if (aspect > 0f) put(bvid, aspect)
                }
            }
        }

    private suspend fun fetchWebRecommend(
        page: Int,
        targetCount: Int?,
        shouldInclude: (FeedVideo) -> Boolean,
    ): List<FeedVideo> {
        val keys = wbi.getKeys()
        val maxRequests = if (targetCount == null) MAX_LOAD_MORE_RETRIES else MAX_WEB_BATCH_REQUESTS
        val collected = ArrayList<FeedVideo>(targetCount ?: DEFAULT_WEB_PAGE_SIZE)
        val seenBvids = HashSet<String>()
        val includePromoted = settings.promotionBadgeEnabled.value
        var emptyYieldStreak = 0

        for (attempt in 0 until maxRequests) {
            val remaining = targetCount?.let { (it - collected.size).coerceAtLeast(1) }
            val pageSize = when {
                remaining == null -> DEFAULT_WEB_PAGE_SIZE
                attempt == 0 -> remaining
                else -> maxOf(remaining * 2, MIN_WEB_TOPUP_SIZE).coerceAtMost(FeedPreferences.MAX_REFRESH_COUNT)
            }
            val index = (page + attempt).coerceAtLeast(1).toString()
            val params = mapOf(
                "ps" to pageSize.toString(),
                "fresh_idx" to index,
                "fresh_idx_1h" to index,
                "feed_version" to "V8",
                "fresh_type" to "3",
                "homepage_ver" to "1",
                "web_location" to "1430650",
            )
            val response = api.recommend(WbiUtils.sign(params, keys.first, keys.second))
            if (response.code != 0) {
                if (attempt == 0) {
                    error(response.message.ifBlank { "推荐加载失败(${response.code})" })
                }
                break
            }
            val rawItems = response.data?.item.orEmpty()
            val beforeCount = collected.size
            rawItems.asSequence()
                .filter { item ->
                    if (item.businessInfo != null) {
                        includePromoted
                    } else {
                        item.goto == "av" || item.goto == "vertical_av" || item.goto.isNullOrBlank()
                    }
                }
                .mapNotNull { it.toFeedVideo() }
                .filter(shouldInclude)
                .forEach { video ->
                    if (seenBvids.add(video.bvid)) collected += video
                }

            if (collected.size == beforeCount) {
                emptyYieldStreak++
            } else {
                emptyYieldStreak = 0
            }

            if (targetCount == null && collected.isNotEmpty()) break
            if (targetCount != null && collected.size >= targetCount) break
            if (rawItems.isEmpty() || emptyYieldStreak >= MAX_EMPTY_YIELD_STREAK) break
        }
        return if (targetCount != null) collected.take(targetCount) else collected
    }

    /** 提交推荐卡片「我不想看 / 反馈」到 B 站服务器（`app.bilibili.com/x/feed/dislike`）。 */
    suspend fun feedDislike(
        video: FeedVideo,
        reason: FeedDislikeReason,
    ): Result<String> = withContext(ioDispatcher) {
        runCatching {
            if (!session.isLoggedIn()) {
                error("请先登录后再提交不感兴趣反馈")
            }
            val token = session.ensureAccessToken()
                ?: return@runCatching "已隐藏此视频（当前仅含网页 Cookie，在「我的」重新扫码登录后可同步推荐偏好）"
            val targetId = video.appParam.takeIf { it > 0L } ?: video.aid
            require(targetId > 0L) { "无效视频 ID" }
            val goto = video.cardGoto.ifBlank { "av" }

            val baseParams = buildMap {
                put("goto", goto)
                put("id", targetId.toString())
                put("build", APP_BUILD)
                put("mobi_app", "android")
                put("platform", "android")
                put("ts", AppSignUtils.getTimestamp().toString())
                // 「UP主」「频道」这两类理由服务端还会校验对应对象，和官方客户端一样带上。
                video.upMid.takeIf { it > 0L }?.let { put("mid", it.toString()) }
                video.tid.takeIf { it > 0 }?.let { put("rid", it.toString()) }
                reason.tagId?.takeIf { it > 0L }?.let { put("tag_id", it.toString()) }
                if (reason.isFeedback) {
                    put("feedback_id", reason.id.toString())
                } else {
                    put("reason_id", reason.id.toString())
                }
            }

            suspend fun submitWith(accessKey: String): BaseResponse {
                val signers = listOf(
                    "tv" to AppSignUtils::signForTvApi,
                    "android" to AppSignUtils::signForAndroidAppApi,
                    "hd" to AppSignUtils::signForAndroidHdAppApi,
                )
                var fallback: BaseResponse? = null
                for ((name, signer) in signers) {
                    val resp = api.appFeedDislike(signer(baseParams + ("access_key" to accessKey)))
                    // 「请求错误」可能是这套 appkey 与 token 对不上，换下一套再试；其余结果直接返回。
                    val retryOtherAppKey = resp.code == -400 && resp.message.contains("请求")
                    if (resp.code == 0 || !retryOtherAppKey) {
                        if (resp.code != 0) {
                            logWarn("FeedDislike", "appkey=$name code=${resp.code} message=${resp.message}")
                        }
                        return resp
                    }
                    logWarn("FeedDislike", "appkey=$name code=${resp.code} message=${resp.message} goto=$goto id=$targetId mid=${video.upMid} rid=${video.tid} tagId=${reason.tagId} feedback=${reason.isFeedback} reasonId=${reason.id}")
                    fallback = resp
                }
                return fallback!!
            }

            var response = submitWith(token)
            // 服务端对失效的 access_key 有时回 -400「请求错误」而不是 -101，两种都要尝试续期。
            val authIssue = response.code == -101 ||
                (response.code == -400 && response.message.contains("请求"))
            if (authIssue) {
                if (tokenRefresh.refreshIfPossible()) {
                    val refreshed = session.readTokens().first
                    if (!refreshed.isNullOrBlank()) response = submitWith(refreshed)
                } else {
                    session.clearTokens()
                    val reissued = session.ensureAccessToken()
                    if (!reissued.isNullOrBlank()) response = submitWith(reissued)
                }
            }
            if (response.code == -101) {
                return@runCatching "已隐藏此视频（当前 App 授权已失效，在「我的」重新扫码登录后可同步推荐偏好）"
            }
            if (response.code == -400 && response.message.contains("请求")) {
                return@runCatching "已隐藏此视频（App 授权未通过校验，重新扫码登录后可同步推荐偏好）"
            }
            if (response.code != 0) {
                error(response.message.ifBlank { "提交失败(${response.code})" })
            }
            reason.toast.ifBlank { "将减少相似内容推荐" }
        }
    }

    /** 撤销推荐卡片「我不想看」（`app.bilibili.com/x/feed/dislike/cancel`）。 */
    suspend fun feedDislikeCancel(video: FeedVideo): Result<Unit> = withContext(ioDispatcher) {
        runCatching {
            val token = session.ensureAccessToken() ?: error("请先登录")
            val targetId = video.appParam.takeIf { it > 0L } ?: video.aid
            require(targetId > 0L) { "无效视频 ID" }
            val params = buildMap {
                put("goto", video.cardGoto.ifBlank { "av" })
                put("id", targetId.toString())
                put("build", APP_BUILD)
                put("mobi_app", "android")
                put("platform", "android")
                put("ts", AppSignUtils.getTimestamp().toString())
                video.upMid.takeIf { it > 0L }?.let { put("mid", it.toString()) }
                video.tid.takeIf { it > 0 }?.let { put("rid", it.toString()) }
            }
            val signers = listOf(
                AppSignUtils::signForTvApi,
                AppSignUtils::signForAndroidAppApi,
                AppSignUtils::signForAndroidHdAppApi,
            )
            var response: BaseResponse? = null
            for (signer in signers) {
                val attempt = api.appFeedDislikeCancel(signer(params + ("access_key" to token)))
                response = attempt
                if (attempt.code == 0 || attempt.code == -101) break
            }
            val result = response!!
            if (result.code != 0) {
                error(result.message.ifBlank { "撤销失败(${result.code})" })
            }
        }
    }

    private fun AppFeedItem.toFeedVideo(): FeedVideo? {
        val aidValue = playerArgs?.aid?.takeIf { it > 0L }
            ?: args?.aid?.takeIf { it > 0L }
            ?: param.toLongOrNull()
            ?: 0L
        val resolvedBvid = bvid.ifBlank { if (aidValue > 0L) Formatters.av2bv(aidValue) else "" }
        if (resolvedBvid.isBlank()) return null
        val normalizedCover = Formatters.normalizeImageUrl(cover)
        if (normalizedCover.isBlank()) return null

        val likeFromReason = if (rcmdReason.contains("赞")) {
            Formatters.parseStatCount(rcmdReason)
        } else {
            0L
        }
        val followed = rcmdReason == "已关注" || rcmdReason == "新关注"
        val durationSeconds = playerArgs?.duration ?: Formatters.parseDurationText(coverRightText)
        val durationLabel = if (durationSeconds > 0) {
            Formatters.formatDuration(durationSeconds.toLong())
        } else {
            coverRightText
        }

        val v2Dislike = threePointV2
            .firstOrNull { it.type == "dislike" }
            ?.reasons
            .orEmpty()
            .map { FeedDislikeReason(id = it.id, name = it.name, toast = it.toast, isFeedback = false, tagId = it.extendTagId()) }
        val legacyDislike = threePoint?.dislikeReasons.orEmpty()
            .map { FeedDislikeReason(id = it.id, name = it.name, toast = it.toast, isFeedback = false, tagId = it.extendTagId()) }
        val v2Feedback = threePointV2
            .firstOrNull { it.type == "feedback" }
            ?.reasons
            .orEmpty()
            .map { FeedDislikeReason(id = it.id, name = it.name, toast = it.toast, isFeedback = true) }
        val legacyFeedback = threePoint?.feedbacks.orEmpty()
            .map { FeedDislikeReason(id = it.id, name = it.name, toast = it.toast, isFeedback = true) }

        val isVerticalCard = cardGoto == "vertical_av" ||
            goto == "vertical_av" ||
            rcmdReason == "竖屏" ||
            uri.startsWith("bilibili://story/")
        val resolvedAspect = dimension?.aspectRatio()?.takeIf { it > 0f }
            ?: parseStoryUriAspect(uri).takeIf { it > 0f }
            ?: if (isVerticalCard) 9f / 16f else VideoAspectCache.resolve(resolvedBvid)
        VideoAspectCache.record(resolvedBvid, resolvedAspect)

        return FeedVideo(
            bvid = resolvedBvid,
            aid = aidValue,
            title = Formatters.decodeHtmlEntities(title),
            cover = normalizedCover,
            upName = args?.upName?.ifBlank { descButton?.text.orEmpty() }.orEmpty(),
            upMid = args?.upId ?: 0L,
            upFace = "",
            playCount = Formatters.parseStatCount(coverLeftText1),
            likeCount = likeFromReason,
            danmaku = Formatters.parseStatCount(coverLeftText2),
            durationSec = durationSeconds,
            playCountText = Formatters.statLabelOrBlank(coverLeftText1),
            danmakuText = Formatters.statLabelOrBlank(coverLeftText2),
            durationText = durationLabel,
            pubdate = pubdate,
            isFollowed = followed,
            appParam = param.toLongOrNull() ?: aidValue,
            cardGoto = cardGoto.ifBlank { goto.ifBlank { "av" } },
            fromAppFeed = true,
            isPromoted = adInfo != null,
            tid = args?.tid ?: 0,
            dislikeReasons = v2Dislike.ifEmpty { legacyDislike },
            dislikeFeedbacks = v2Feedback.ifEmpty { legacyFeedback },
            aspect = resolvedAspect,
        )
    }

    private fun RecommendItem.toFeedVideo(): FeedVideo? {
        val videoBvid = bvid?.takeIf { it.isNotBlank() } ?: return null
        val cover = pic?.takeIf { it.isNotBlank() } ?: return null
        val viewCount = stat?.view ?: 0L
        val seconds = (duration ?: 0).toLong().coerceAtLeast(0L)
        val resolvedAspect = dimension?.aspectRatio()?.takeIf { it > 0f }
            ?: if (goto == "vertical_av") 9f / 16f else VideoAspectCache.resolve(videoBvid)
        VideoAspectCache.record(videoBvid, resolvedAspect)
        return FeedVideo(
            bvid = videoBvid,
            aid = id,
            title = title.orEmpty(),
            cover = Formatters.normalizeImageUrl(cover),
            upName = owner?.name.orEmpty(),
            upMid = owner?.mid ?: 0L,
            upFace = Formatters.normalizeImageUrl(owner?.face),
            playCount = viewCount,
            likeCount = stat?.like ?: 0L,
            danmaku = stat?.danmaku ?: 0L,
            durationSec = duration ?: 0,
            playCountText = Formatters.formatStat(viewCount),
            danmakuText = Formatters.formatStat(stat?.danmaku ?: 0L),
            durationText = Formatters.formatDuration(seconds),
            pubdate = pubdate ?: 0L,
            isFollowed = isFollowed == 1,
            isPromoted = businessInfo != null,
            aspect = resolvedAspect,
        )
    }

    /** 「频道」类理由把频道 id 放在 `extend` 的 JSON 串里（`{"tid":"..."}`），提交时要用它作 `tag_id`。 */
    private fun AppFeedReason.extendTagId(): Long? = runCatching {
        Json.parseToJsonElement(extend)
            .jsonObject["tid"]
            ?.jsonPrimitive
            ?.contentOrNull
            ?.toLongOrNull()
    }.getOrNull()

    private companion object {
        const val APP_BUILD = "8430300"
        const val DEFAULT_WEB_PAGE_SIZE = 20
        const val MIN_WEB_TOPUP_SIZE = 10
        const val MAX_APP_BATCH_REQUESTS = 8
        const val MAX_WEB_BATCH_REQUESTS = 6
        const val MAX_LOAD_MORE_RETRIES = 2
        const val MAX_EMPTY_YIELD_STREAK = 3
        const val MAX_PROFILE_CACHE_SIZE = 2000
        /** 接口单次最多接受 50 个 uid。 */
        const val PROFILE_BATCH_SIZE = 50
        const val ASPECT_FETCH_CONCURRENCY = 4
        /** 接口没给头像的 UP 多久后再试一次。 */
        const val UNAVAILABLE_RETRY_MS = 10 * 60 * 1000L
    }

    private class FetchCooldown<K>(
        private val retryMs: Long,
        private val maxEntries: Int,
    ) {
        private val pending = SynchronizedMap<K, Boolean>()
        private val unavailable = SynchronizedMap<K, Long>()

        fun claim(keys: Collection<K>, hasCached: (K) -> Boolean): List<K> {
            val now = currentTimeMillis()
            return keys.filter { key ->
                val retryAt = unavailable[key]
                val coolingDown = if (retryAt == null) {
                    false
                } else if (now < retryAt) {
                    true
                } else {
                    unavailable.remove(key)
                    false
                }
                if (hasCached(key) || coolingDown || pending.containsKey(key)) {
                    false
                } else {
                    pending[key] = true
                    true
                }
            }
        }

        fun markUnavailable(keys: Collection<K>) {
            if (keys.isEmpty()) return
            if (unavailable.size() > maxEntries) unavailable.clear()
            val retryAt = currentTimeMillis() + retryMs
            keys.forEach { unavailable[it] = retryAt }
        }

        fun release(keys: Collection<K>) {
            keys.forEach { pending.remove(it) }
        }
    }
}
