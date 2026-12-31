package erl.bilico.data.settings

import erl.bilico.platform.KeyValueStore
import erl.bilico.platform.PlatformContext
import erl.bilico.platform.randomUuid
import kotlin.concurrent.Volatile
import erl.bilico.data.biliDataStore
import erl.bilico.data.model.PlaybackEndMode
import erl.bilico.data.model.SponsorCategory
import erl.bilico.data.repository.CdnOption
import erl.bilico.data.repository.SponsorBlockRepository
import erl.bilico.data.settings.SettingsKeys.DEFAULT_LONG_PRESS_SPEED
import erl.bilico.data.settings.SettingsKeys.HISTORY_LIMIT
import erl.bilico.data.settings.SettingsKeys.KEY_ACCEPT_PRERELEASE
import erl.bilico.data.settings.SettingsKeys.KEY_ACCENT_COLOR
import erl.bilico.data.settings.SettingsKeys.KEY_ACCENT_HYPERLINK
import erl.bilico.data.settings.SettingsKeys.KEY_ALLOW_LANDSCAPE
import erl.bilico.data.settings.SettingsKeys.KEY_ME_ICON_COLOR_MODE
import erl.bilico.data.settings.SettingsKeys.KEY_ADJUSTABLE_LONG_PRESS_SPEED
import erl.bilico.data.settings.SettingsKeys.KEY_ADVANCED_PLUS_ONE
import erl.bilico.data.settings.SettingsKeys.KEY_AUTO_CHECK_UPDATE
import erl.bilico.data.settings.SettingsKeys.KEY_AUTO_PIP
import erl.bilico.data.settings.SettingsKeys.KEY_AUTO_PLAY_NEXT
import erl.bilico.data.settings.SettingsKeys.KEY_AUTO_ROTATE_ANGLE_DEGREES
import erl.bilico.data.settings.SettingsKeys.KEY_AUTO_ROTATE_DELAY_MS
import erl.bilico.data.settings.SettingsKeys.KEY_AUTO_ROTATE_IGNORE_SYSTEM_LOCK
import erl.bilico.data.settings.SettingsKeys.KEY_AUTO_ROTATE_MODE
import erl.bilico.data.settings.SettingsKeys.KEY_IOS_FULLSCREEN_MODE
import erl.bilico.data.settings.SettingsKeys.KEY_IOS_IN_PLACE_FULLSCREEN
import erl.bilico.data.settings.SettingsKeys.KEY_ANDROID_FULLSCREEN_MODE
import erl.bilico.data.settings.SettingsKeys.KEY_PORTRAIT_FULLSCREEN
import erl.bilico.data.settings.SettingsKeys.KEY_PORTRAIT_VIDEO_AUTO_EXPAND
import erl.bilico.platform.syncPlatformIosFullscreenMode
import erl.bilico.platform.syncPlatformIosFullscreenSmoothTransition
import erl.bilico.platform.useNativeFullscreenRotation
import erl.bilico.data.settings.SettingsKeys.KEY_BACKGROUND_PLAY
import erl.bilico.data.settings.SettingsKeys.KEY_BLUR_EFFECTS_ENABLED
import erl.bilico.data.settings.SettingsKeys.KEY_CDN
import erl.bilico.data.settings.SettingsKeys.KEY_LINE_SWITCH_HINT
import erl.bilico.data.settings.SettingsKeys.KEY_DANMAKU_AREA
import erl.bilico.data.settings.SettingsKeys.KEY_DANMAKU_ENABLED
import erl.bilico.data.settings.SettingsKeys.KEY_DANMAKU_FONT
import erl.bilico.data.settings.SettingsKeys.KEY_DANMAKU_FONT_FS
import erl.bilico.data.settings.SettingsKeys.KEY_DANMAKU_OPACITY
import erl.bilico.data.settings.SettingsKeys.KEY_DARK_MODE
import erl.bilico.data.settings.SettingsKeys.KEY_DETAIL_AUTO_PLAY
import erl.bilico.data.settings.SettingsKeys.KEY_DETAIL_CHAPTER_THUMBNAILS
import erl.bilico.data.settings.SettingsKeys.KEY_DETAIL_PARTS_DEFAULT_EXPANDED
import erl.bilico.data.settings.SettingsKeys.KEY_SPACE_LAST_PLAYED_CAPSULE_STYLE
import erl.bilico.data.settings.SettingsKeys.KEY_SPACE_LAST_PLAYED_LOCATE_ENABLED
import erl.bilico.data.settings.SettingsKeys.KEY_DYNAMIC_AUTO_PLAY
import erl.bilico.data.settings.SettingsKeys.KEY_DETAIL_PARTS_LAYOUT
import erl.bilico.data.settings.SettingsKeys.KEY_DETAIL_SHOW_CHAPTERS
import erl.bilico.data.settings.SettingsKeys.KEY_DM_ALLOW_BOTTOM
import erl.bilico.data.settings.SettingsKeys.KEY_DM_ALLOW_COLORFUL
import erl.bilico.data.settings.SettingsKeys.KEY_DM_ALLOW_SCROLL
import erl.bilico.data.settings.SettingsKeys.KEY_DM_ALLOW_SPECIAL
import erl.bilico.data.settings.SettingsKeys.KEY_DM_ALLOW_TOP
import erl.bilico.data.settings.SettingsKeys.KEY_DM_LINE_HEIGHT
import erl.bilico.data.settings.SettingsKeys.KEY_DM_MASSIVE
import erl.bilico.data.settings.SettingsKeys.KEY_DM_MERGE_DUP
import erl.bilico.data.settings.SettingsKeys.KEY_DM_SPEED
import erl.bilico.data.settings.SettingsKeys.KEY_DM_STROKE
import erl.bilico.data.settings.SettingsKeys.KEY_DM_WEIGHT
import erl.bilico.data.settings.SettingsKeys.KEY_DUO_VIDEO_RAIL_DOWNLOAD
import erl.bilico.data.settings.SettingsKeys.KEY_DUO_VIDEO_RAIL_FULLSCREEN
import erl.bilico.data.settings.SettingsKeys.KEY_DUO_VIDEO_RAIL_QUEUE
import erl.bilico.data.settings.SettingsKeys.KEY_DUO_VIDEO_RAIL_SHARE
import erl.bilico.data.settings.SettingsKeys.KEY_FEED_SOURCE
import erl.bilico.data.settings.SettingsKeys.KEY_FOLDABLE_MODE
import erl.bilico.data.settings.SettingsKeys.KEY_FS_GESTURE_HINT
import erl.bilico.data.settings.SettingsKeys.KEY_GESTURE_HAPTIC
import erl.bilico.data.settings.SettingsKeys.KEY_GESTURE_VOL_BRIGHT
import erl.bilico.data.settings.SettingsKeys.KEY_GESTURE_BRIGHTNESS_PERCENT
import erl.bilico.data.settings.SettingsKeys.KEY_GESTURE_SEEK_MODE
import erl.bilico.data.settings.SettingsKeys.KEY_DOUBLE_TAP_SEEK
import erl.bilico.data.settings.SettingsKeys.KEY_DOUBLE_TAP_SEEK_SECONDS
import erl.bilico.data.settings.SettingsKeys.KEY_GESTURE_SEEK_PERCENT
import erl.bilico.data.settings.SettingsKeys.KEY_GESTURE_SEEK_SECONDS
import erl.bilico.data.settings.SettingsKeys.KEY_GESTURE_STEP_CUSTOM
import erl.bilico.data.settings.SettingsKeys.KEY_GESTURE_VOLUME_PERCENT
import erl.bilico.data.settings.SettingsKeys.KEY_IN_APP_BACKGROUND_PLAY
import erl.bilico.data.settings.SettingsKeys.KEY_IN_APP_UPDATE
import erl.bilico.data.settings.SettingsKeys.KEY_LANDSCAPE_AUTO_FULLSCREEN
import erl.bilico.data.settings.SettingsKeys.KEY_LANDSCAPE_SPLIT_LAYOUT
import erl.bilico.data.settings.SettingsKeys.KEY_PORTRAIT_VIDEO_SPLIT_LAYOUT
import erl.bilico.data.settings.SettingsKeys.KEY_LOCKED_SPEED
import erl.bilico.data.settings.SettingsKeys.KEY_LONG_PRESS_SPEED
import erl.bilico.data.settings.SettingsKeys.KEY_ME_LANDSCAPE_SECTIONS
import erl.bilico.data.settings.SettingsKeys.KEY_PLAYBACK_END_MODE
import erl.bilico.data.settings.SettingsKeys.KEY_PLAYER_CONIC_LIGHT
import erl.bilico.data.settings.SettingsKeys.KEY_PLAYER_LOADING_STYLE
import erl.bilico.data.settings.SettingsKeys.KEY_PREDICTIVE_BACK_FOLLOW
import erl.bilico.data.settings.SettingsKeys.KEY_PREDICTIVE_BACK_BACKDROP_STYLE
import erl.bilico.data.settings.SettingsKeys.KEY_PURE_BLACK_MODE
import erl.bilico.data.settings.SettingsKeys.KEY_QUALITY
import erl.bilico.data.settings.SettingsKeys.KEY_SUPER_RESOLUTION_ENABLED
import erl.bilico.data.settings.SettingsKeys.KEY_SUPER_RESOLUTION_MODE
import erl.bilico.data.settings.SettingsKeys.KEY_RETURN_BOUNCE
import erl.bilico.data.settings.SettingsKeys.KEY_RELATED_VIDEO_CARD_FRAME
import erl.bilico.data.settings.SettingsKeys.KEY_SEARCH_HIDE_HOT
import erl.bilico.data.settings.SettingsKeys.KEY_SEARCH_HIDE_SUGGEST
import erl.bilico.data.settings.SettingsKeys.KEY_SEARCH_HISTORY
import erl.bilico.data.settings.SettingsKeys.KEY_TOY_FAVORITES
import erl.bilico.data.settings.SettingsKeys.KEY_TOY_HISTORY
import erl.bilico.data.settings.SettingsKeys.KEY_SEARCH_HOT_GRID
import erl.bilico.data.settings.SettingsKeys.KEY_SEARCH_RESULT_GRID
import erl.bilico.data.settings.SettingsKeys.KEY_BACKUP_UNLOCKED
import erl.bilico.data.settings.SettingsKeys.KEY_MESSAGE_BADGE_MODE
import erl.bilico.data.settings.SettingsKeys.KEY_MESSAGE_UNREAD_TYPES
import erl.bilico.data.settings.SettingsKeys.KEY_SHOW_VIDEO_DISLIKE
import erl.bilico.data.settings.SettingsKeys.KEY_TRIPLE_LIKE_STYLE
import erl.bilico.data.settings.SettingsKeys.KEY_STATUS_BAR_PILL_CORNER_RADIUS
import erl.bilico.data.settings.SettingsKeys.KEY_STATUS_BAR_PILL_END_INSET
import erl.bilico.data.settings.SettingsKeys.KEY_STATUS_BAR_PILL_HEIGHT
import erl.bilico.data.settings.SettingsKeys.KEY_STATUS_BAR_PILL_TOP_OFFSET
import erl.bilico.data.settings.SettingsKeys.KEY_STATUS_BAR_PILL_WIDTH
import erl.bilico.data.settings.SettingsKeys.KEY_SKIPPED_UPDATE
import erl.bilico.data.settings.SettingsKeys.KEY_SPEED_LOCKED
import erl.bilico.data.settings.SettingsKeys.KEY_PROMOTION_BADGE_ENABLED
import erl.bilico.data.settings.SettingsKeys.KEY_SPONSOR_BADGE_ENABLED
import erl.bilico.data.settings.SettingsKeys.KEY_SPONSOR_BLOCK_ENABLED
import erl.bilico.data.settings.SettingsKeys.KEY_SPONSOR_CATEGORIES
import erl.bilico.data.settings.SettingsKeys.KEY_SPONSOR_SERVER_URL
import erl.bilico.data.settings.SettingsKeys.KEY_SPONSOR_SKIP_MODE
import erl.bilico.data.settings.SettingsKeys.KEY_SPONSOR_USER_ID
import erl.bilico.data.settings.SettingsKeys.KEY_SWIPE_DOWN_LOCK_LONG_PRESS_SPEED
import erl.bilico.data.settings.SettingsKeys.KEY_UPDATE_CHECKED_AT
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

internal enum class MeLandscapeSection(val id: String, val label: String) {
    WATCH_LATER("watch_later", "稍后再看"),
    FAVORITES("favorites", "收藏夹"),
    HISTORY("history", "历史记录"),
    DOWNLOADS("downloads", "离线缓存"),
    BANGUMI("bangumi", "追番"),
    FOLLOWING("following", "关注"),
    MESSAGES("messages", "消息"),
    ;

    companion object {
        val DEFAULT_IDS: List<String> = listOf(WATCH_LATER.id, FAVORITES.id)
        fun fromId(id: String): MeLandscapeSection? = entries.firstOrNull { it.id == id }
    }
}

private fun parseMeLandscapeSections(raw: String?): List<String> {
    if (raw == null) return MeLandscapeSection.DEFAULT_IDS
    if (raw.isBlank()) return emptyList()
    val valid = raw.split(',').filter { MeLandscapeSection.fromId(it) != null }.distinct()
    return MeLandscapeSection.entries.map { it.id }.filter { it in valid }
}

/**
 * 本地设置：深色模式、默认清晰度、弹幕设置、播放手势、应用更新与搜索历史。
 * 值是 StateFlow，Compose 直接 collect；写入走 DataStore，进程重启后保留。
 */
/** 浅色模式横屏视频详情页右上角状态栏胶囊的尺寸与位置配置（单位 dp）。 */
data class StatusBarPillSettings(
    val widthDp: Float = DEFAULT_WIDTH_DP,
    val heightDp: Float = DEFAULT_HEIGHT_DP,
    val cornerRadiusDp: Float = DEFAULT_CORNER_RADIUS_DP,
    val endInsetDp: Float = DEFAULT_END_INSET_DP,
    val topOffsetDp: Float = DEFAULT_TOP_OFFSET_DP,
) {
    fun clamped(): StatusBarPillSettings = StatusBarPillSettings(
        widthDp = widthDp.coerceIn(MIN_WIDTH_DP, MAX_WIDTH_DP),
        heightDp = heightDp.coerceIn(MIN_HEIGHT_DP, MAX_HEIGHT_DP),
        cornerRadiusDp = cornerRadiusDp.coerceIn(MIN_CORNER_RADIUS_DP, MAX_CORNER_RADIUS_DP),
        endInsetDp = endInsetDp.coerceIn(MIN_END_INSET_DP, MAX_END_INSET_DP),
        topOffsetDp = topOffsetDp.coerceIn(MIN_TOP_OFFSET_DP, MAX_TOP_OFFSET_DP),
    )

    companion object {
        const val MIN_WIDTH_DP = 32f
        const val MAX_WIDTH_DP = 160f
        const val DEFAULT_WIDTH_DP = 60f

        const val MIN_HEIGHT_DP = 10f
        const val MAX_HEIGHT_DP = 28f
        const val DEFAULT_HEIGHT_DP = 15f

        const val MIN_CORNER_RADIUS_DP = 0f
        const val MAX_CORNER_RADIUS_DP = 32f
        const val DEFAULT_CORNER_RADIUS_DP = 7.5f

        const val MIN_END_INSET_DP = 0f
        const val MAX_END_INSET_DP = 40f
        const val DEFAULT_END_INSET_DP = 10f

        const val MIN_TOP_OFFSET_DP = -8f
        const val MAX_TOP_OFFSET_DP = 16f
        const val DEFAULT_TOP_OFFSET_DP = 0f
    }
}

class SettingsRepository(
    private val context: PlatformContext,
    private val scope: CoroutineScope,
) {
    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    private val _darkMode = MutableStateFlow(0)
    val darkMode: StateFlow<Int> = _darkMode.asStateFlow()

    /** 深色模式下是否把页面背景换成纯黑；卡片、胶囊与弹窗等其余元素保持原样。 */
    private val _pureBlackMode = MutableStateFlow(
        KeyValueStore(context, "bilico").getBoolean(KEY_PURE_BLACK_MODE.name, false),
    )
    val pureBlackMode: StateFlow<Boolean> = _pureBlackMode.asStateFlow()

    /** 是否开启全局高阶材质（模糊与透明）；关闭后统一退化为纯色实心以降低性能开销与功耗。 */
    private val _blurEffectsEnabled = MutableStateFlow(
        KeyValueStore(context, "bilico").let { kv ->
            if (kv.contains(KEY_BLUR_EFFECTS_ENABLED.name)) {
                kv.getBoolean(KEY_BLUR_EFFECTS_ENABLED.name, true)
            } else {
                true
            }
        },
    )
    val blurEffectsEnabled: StateFlow<Boolean> = _blurEffectsEnabled.asStateFlow()

    /** 未进入视频或非全屏状态下是否允许应用横屏显示。 */
    private val _allowLandscape = MutableStateFlow(
        KeyValueStore(context, "bilico").getBoolean(KEY_ALLOW_LANDSCAPE.name, false),
    )
    val allowLandscape: StateFlow<Boolean> = _allowLandscape.asStateFlow()

    /** 横屏状态下打开视频时是否直接自动进入全屏；关闭则展示左右双栏。 */
    private val _landscapeAutoFullscreen = MutableStateFlow(
        KeyValueStore(context, "bilico").getBoolean(KEY_LANDSCAPE_AUTO_FULLSCREEN.name, false),
    )
    val landscapeAutoFullscreen: StateFlow<Boolean> = _landscapeAutoFullscreen.asStateFlow()

    /** 横屏非全屏视频详情页的左右分栏排布方式（方案 A / 方案 B / 经典版）。 */
    private val _landscapeSplitLayout = MutableStateFlow(
        LandscapeSplitLayout.fromCode(
            KeyValueStore(context, "bilico").getInt(
                KEY_LANDSCAPE_SPLIT_LAYOUT.name,
                LandscapeSplitLayout.LEFT_INFO_RIGHT_COMMENT.code,
            ),
        ),
    )
    val landscapeSplitLayout: StateFlow<LandscapeSplitLayout> = _landscapeSplitLayout.asStateFlow()

    /** 横屏下播放竖屏视频时的左右分栏排布方式（默认左视频右详情）。 */
    private val _portraitVideoSplitLayout = MutableStateFlow(
        LandscapeSplitLayout.fromCode(
            KeyValueStore(context, "bilico").getInt(
                KEY_PORTRAIT_VIDEO_SPLIT_LAYOUT.name,
                LandscapeSplitLayout.LEFT_PLAYER_RIGHT_DETAIL.code,
            ),
            default = LandscapeSplitLayout.LEFT_PLAYER_RIGHT_DETAIL,
        ),
    )
    val portraitVideoSplitLayout: StateFlow<LandscapeSplitLayout> = _portraitVideoSplitLayout.asStateFlow()

    /** 折叠屏模式：外屏保持竖屏，展开后允许横屏并使用独立的折叠屏列数。 */
    private val _foldableMode = MutableStateFlow(
        KeyValueStore(context, "bilico").getBoolean(KEY_FOLDABLE_MODE.name, false),
    )
    val foldableMode: StateFlow<Boolean> = _foldableMode.asStateFlow()

    /** iPhone Duo 视频详情页侧边栏底部四个按钮的显示开关，默认全部显示。 */
    private val _duoVideoRailFullscreen = MutableStateFlow(
        KeyValueStore(context, "bilico").getBoolean(KEY_DUO_VIDEO_RAIL_FULLSCREEN.name, true),
    )
    val duoVideoRailFullscreen: StateFlow<Boolean> = _duoVideoRailFullscreen.asStateFlow()

    private val _duoVideoRailShare = MutableStateFlow(
        KeyValueStore(context, "bilico").getBoolean(KEY_DUO_VIDEO_RAIL_SHARE.name, true),
    )
    val duoVideoRailShare: StateFlow<Boolean> = _duoVideoRailShare.asStateFlow()

    private val _duoVideoRailQueue = MutableStateFlow(
        KeyValueStore(context, "bilico").getBoolean(KEY_DUO_VIDEO_RAIL_QUEUE.name, true),
    )
    val duoVideoRailQueue: StateFlow<Boolean> = _duoVideoRailQueue.asStateFlow()

    private val _duoVideoRailDownload = MutableStateFlow(
        KeyValueStore(context, "bilico").getBoolean(KEY_DUO_VIDEO_RAIL_DOWNLOAD.name, true),
    )
    val duoVideoRailDownload: StateFlow<Boolean> = _duoVideoRailDownload.asStateFlow()

    /** 浅色模式横屏视频详情页右上角状态栏胶囊的宽高与上下左右偏移。 */
    private val _statusBarPill = MutableStateFlow(StatusBarPillSettings())
    val statusBarPill: StateFlow<StatusBarPillSettings> = _statusBarPill.asStateFlow()

    /** 主题强调色 ARGB；0 为默认，1 为 Jeb_ 动态循环，其余为 0xFFRRGGBB。 */
    private val _accentColor = MutableStateFlow(0)
    val accentColor: StateFlow<Int> = _accentColor.asStateFlow()

    /** 是否将主题强调色应用到超链接文本（话题、@提及、网址与回复链接等）。 */
    private val _accentHyperlink = MutableStateFlow(false)
    val accentHyperlink: StateFlow<Boolean> = _accentHyperlink.asStateFlow()

    /** 「我的」页面入口左侧图标配色模式：0 默认色（ColorOS 17 彩色），1 黑白色，2 强调色。 */
    private val _meIconColorMode = MutableStateFlow(0)
    val meIconColorMode: StateFlow<Int> = _meIconColorMode.asStateFlow()

    /** 横屏模式下「我的」页右侧栏默认展开的区块 ID 列表（默认展开稍后再看与收藏夹）。 */
    private val _meLandscapeSections = MutableStateFlow(
        parseMeLandscapeSections(
            KeyValueStore(context, "bilico").getString(KEY_ME_LANDSCAPE_SECTIONS.name),
        ),
    )
    val meLandscapeSections: StateFlow<List<String>> = _meLandscapeSections.asStateFlow()

    private val _defaultQuality = MutableStateFlow(DefaultQuality.P1080.id)
    val defaultQuality: StateFlow<Int> = _defaultQuality.asStateFlow()

    private val _superResolution = MutableStateFlow(SuperResolutionSettings())
    val superResolution: StateFlow<SuperResolutionSettings> = _superResolution.asStateFlow()

    private val _cdnOption = MutableStateFlow(CdnOption.Auto.id)
    val cdnOption: StateFlow<String> = _cdnOption.asStateFlow()

    /** 播放卡顿时是否提示切换线路；直播按此开关自动换线，视频在右下角询问。 */
    private val _lineSwitchHint = MutableStateFlow(true)
    val lineSwitchHint: StateFlow<Boolean> = _lineSwitchHint.asStateFlow()

    /** 首页推荐流来源：0 App 端推荐，1 网页端推荐。新安装默认使用网页端账号推荐。 */
    // 同步读出：推荐页启动就按它取缓存，异步 restore 晚到再改值会把刚摆出的缓存清掉重拉。
    private val _feedSource = MutableStateFlow(
        KeyValueStore(context, "bilico").getInt(KEY_FEED_SOURCE.name, 1).coerceIn(0, 1),
    )
    val feedSource: StateFlow<Int> = _feedSource.asStateFlow()

    private val _searchHistory = MutableStateFlow<List<String>>(emptyList())
    val searchHistory: StateFlow<List<String>> = _searchHistory.asStateFlow()

    /** 搜索框下热搜词条是否使用双列网格排版。 */
    private val _searchHotGrid = MutableStateFlow(true)
    val searchHotGrid: StateFlow<Boolean> = _searchHotGrid.asStateFlow()

    /** 搜索视频结果是否使用双列网格排版。 */
    private val _searchResultGrid = MutableStateFlow(false)
    val searchResultGrid: StateFlow<Boolean> = _searchResultGrid.asStateFlow()

    /** 搜索页是否隐藏热搜榜并跳过热搜请求。 */
    // 同步读出：首页启动创建搜索 ViewModel 时就按它决定是否请求热搜，避免异步恢复前发出无谓请求。
    private val _searchHideHot = MutableStateFlow(
        KeyValueStore(context, "bilico").getBoolean(KEY_SEARCH_HIDE_HOT.name, false),
    )
    val searchHideHot: StateFlow<Boolean> = _searchHideHot.asStateFlow()

    /** 搜索输入期间是否隐藏联想建议列表并跳过建议请求。 */
    private val _searchHideSuggest = MutableStateFlow(
        KeyValueStore(context, "bilico").getBoolean(KEY_SEARCH_HIDE_SUGGEST.name, false),
    )
    val searchHideSuggest: StateFlow<Boolean> = _searchHideSuggest.asStateFlow()

    private val _danmakuSettings = MutableStateFlow(DanmakuSettings())
    val danmakuSettings: StateFlow<DanmakuSettings> = _danmakuSettings.asStateFlow()

    private val _danmakuEnabled = MutableStateFlow(true)
    val danmakuEnabled: StateFlow<Boolean> = _danmakuEnabled.asStateFlow()

    private val _danmakuOpacity = MutableStateFlow(100)
    val danmakuOpacity: StateFlow<Int> = _danmakuOpacity.asStateFlow()

    private val _danmakuFontScale = MutableStateFlow(DanmakuSettings.DEFAULT_FONT_SCALE)
    val danmakuFontScale: StateFlow<Int> = _danmakuFontScale.asStateFlow()

    private val _danmakuFontScaleFullscreen = MutableStateFlow(DanmakuSettings.DEFAULT_FONT_SCALE)
    val danmakuFontScaleFullscreen: StateFlow<Int> = _danmakuFontScaleFullscreen.asStateFlow()

    private val _danmakuArea = MutableStateFlow(1)
    val danmakuArea: StateFlow<Int> = _danmakuArea.asStateFlow()

    /** 直播间点击弹幕 +1 时是否附带发送者的粉丝牌。 */
    private val _advancedPlusOne = MutableStateFlow(false)
    val advancedPlusOne: StateFlow<Boolean> = _advancedPlusOne.asStateFlow()

    private val _inAppBackgroundPlay = MutableStateFlow(true)
    val inAppBackgroundPlay: StateFlow<Boolean> = _inAppBackgroundPlay.asStateFlow()

    private val _backgroundPlay = MutableStateFlow(true)
    val backgroundPlay: StateFlow<Boolean> = _backgroundPlay.asStateFlow()

    /** 进入视频或番剧详情页时是否自动起播。 */
    private val _detailAutoPlay = MutableStateFlow(true)
    val detailAutoPlay: StateFlow<Boolean> = _detailAutoPlay.asStateFlow()

    /** 一个视频播完是否自动接着播下一个（下一 P 或播放队列里的下一条）。 */
    private val _autoPlayNext = MutableStateFlow(true)
    val autoPlayNext: StateFlow<Boolean> = _autoPlayNext.asStateFlow()

    /** 播完后的连播/循环策略。 */
    private val _playbackEndMode = MutableStateFlow(PlaybackEndMode.AUTO_NEXT)
    val playbackEndMode: StateFlow<PlaybackEndMode> = _playbackEndMode.asStateFlow()

    private val _autoPip = MutableStateFlow(true)
    val autoPip: StateFlow<Boolean> = _autoPip.asStateFlow()

    private val _gestureHaptic = MutableStateFlow(true)
    val gestureHaptic: StateFlow<Boolean> = _gestureHaptic.asStateFlow()

    /** 是否在视频详情页操作栏显示「点踩」按钮。 */
    private val _showVideoDislike = MutableStateFlow(true)
    val showVideoDislike: StateFlow<Boolean> = _showVideoDislike.asStateFlow()

    /** 是否在视频详情页「其他推荐视频」条目外层显示卡片外框。 */
    private val _relatedVideoCardFrame = MutableStateFlow(true)
    val relatedVideoCardFrame: StateFlow<Boolean> = _relatedVideoCardFrame.asStateFlow()

    private val _detailShowChapters = MutableStateFlow(true)
    val detailShowChapters: StateFlow<Boolean> = _detailShowChapters.asStateFlow()

    private val _detailChapterThumbnails = MutableStateFlow(false)
    val detailChapterThumbnails: StateFlow<Boolean> = _detailChapterThumbnails.asStateFlow()

    private val _detailPartsLayout = MutableStateFlow(DetailPartsLayout.HORIZONTAL)
    val detailPartsLayout: StateFlow<DetailPartsLayout> = _detailPartsLayout.asStateFlow()

    private val _detailPartsDefaultExpanded = MutableStateFlow(true)
    val detailPartsDefaultExpanded: StateFlow<Boolean> = _detailPartsDefaultExpanded.asStateFlow()

    /** 动态列表视线焦点视频自动播放策略，默认仅在 Wi-Fi 下静音预览。 */
    private val _dynamicAutoPlay = MutableStateFlow(DynamicAutoPlayMode.WIFI_ONLY)
    val dynamicAutoPlay: StateFlow<DynamicAutoPlayMode> = _dynamicAutoPlay.asStateFlow()

    private val _tripleLikeStyle = MutableStateFlow(TripleLikeStyle.RING_PULSE)
    val tripleLikeStyle: StateFlow<TripleLikeStyle> = _tripleLikeStyle.asStateFlow()

    private val _messageBadgeMode = MutableStateFlow(MessageBadgeMode.NUMBER)
    val messageBadgeMode: StateFlow<MessageBadgeMode> = _messageBadgeMode.asStateFlow()

    private val _messageUnreadTypes = MutableStateFlow(MessageUnreadCategory.DEFAULT_TYPES)
    val messageUnreadTypes: StateFlow<Set<MessageUnreadCategory>> = _messageUnreadTypes.asStateFlow()

    private val _backupUnlocked = MutableStateFlow(
        KeyValueStore(context, "bilico").getBoolean(KEY_BACKUP_UNLOCKED.name, false),
    )
    val backupUnlocked: StateFlow<Boolean> = _backupUnlocked.asStateFlow()

    /** 卡片展开后退回列表时是否保留轻压回弹效果。 */
    private val _returnBounce = MutableStateFlow(true)
    val returnBounce: StateFlow<Boolean> = _returnBounce.asStateFlow()

    /** 详情页预测性返回时是否跟随手指偏移，并顺着甩出方向回缩。 */
    private val _predictiveBackFollow = MutableStateFlow(true)
    val predictiveBackFollow: StateFlow<Boolean> = _predictiveBackFollow.asStateFlow()

    private val _predictiveBackBackdropStyle = MutableStateFlow(PredictiveBackBackdropStyle.BLUR)
    val predictiveBackBackdropStyle: StateFlow<PredictiveBackBackdropStyle> = _predictiveBackBackdropStyle.asStateFlow()

    /** 长按倍速的倍数，按百分比存：200 = 2x。 */
    private val _longPressSpeed = MutableStateFlow(DEFAULT_LONG_PRESS_SPEED)
    val longPressSpeed: StateFlow<Int> = _longPressSpeed.asStateFlow()

    /** 长按倍速时是否允许上下滑动调节倍速（步进 0.25x），与下滑锁定互斥。 */
    private val _adjustableLongPressSpeed = MutableStateFlow(false)
    val adjustableLongPressSpeed: StateFlow<Boolean> = _adjustableLongPressSpeed.asStateFlow()

    /** 长按倍速时是否允许向下滑动锁定当前倍速，与可调变速互斥。 */
    private val _swipeDownLockLongPressSpeed = MutableStateFlow(false)
    val swipeDownLockLongPressSpeed: StateFlow<Boolean> = _swipeDownLockLongPressSpeed.asStateFlow()

    /** 是否锁定播放倍速：开启后切视频、切分 P 或切集时自动维持锁定的倍速。 */
    private val _speedLocked = MutableStateFlow(false)
    val speedLocked: StateFlow<Boolean> = _speedLocked.asStateFlow()

    private val _lockedSpeed = MutableStateFlow(1f)
    val lockedSpeed: StateFlow<Float> = _lockedSpeed.asStateFlow()

    /** 自动横屏模式：0 关闭、1 迟钝 (±15°)、2 标准 (±25°)、3 灵敏 (±35°)。 */
    private val _autoRotateMode = MutableStateFlow(1)
    val autoRotateMode: StateFlow<Int> = _autoRotateMode.asStateFlow()

    /** Android 重力感应倾斜角度阈值（10°~90°，默认 30°，与 PiliPlus 一致）。 */
    private val _autoRotateAngleDegrees = MutableStateFlow(30)
    val autoRotateAngleDegrees: StateFlow<Int> = _autoRotateAngleDegrees.asStateFlow()

    /** 重力感应防抖延迟（毫秒，默认 500ms，0~1500ms）。 */
    private val _autoRotateDelayMs = MutableStateFlow(500)
    val autoRotateDelayMs: StateFlow<Int> = _autoRotateDelayMs.asStateFlow()

    /** Android 是否忽略系统方向锁定，强制按重力转屏（对应 PiliPlus gravity 模式）。 */
    private val _autoRotateIgnoreSystemLock = MutableStateFlow(false)
    val autoRotateIgnoreSystemLock: StateFlow<Boolean> = _autoRotateIgnoreSystemLock.asStateFlow()

    /** C5: iOS 全屏横屏方式（仅 iOS 生效：平滑缩放 / 直接旋转 / 应用内无缝旋转）。 */
    private val _iosFullscreenMode = MutableStateFlow(IosFullscreenMode.SMOOTH_SYSTEM)
    val iosFullscreenMode: StateFlow<IosFullscreenMode> = _iosFullscreenMode.asStateFlow()

    private val _iosInPlaceFullscreen = MutableStateFlow(false)
    val iosInPlaceFullscreen: StateFlow<Boolean> = _iosInPlaceFullscreen.asStateFlow()

    /** Android 全屏横屏方式（无缝横屏 / 系统旋转）。 */
    private val defaultAndroidFullscreenMode =
        if (useNativeFullscreenRotation) AndroidFullscreenMode.SYSTEM else AndroidFullscreenMode.SEAMLESS
    private val _androidFullscreenMode = MutableStateFlow(defaultAndroidFullscreenMode)
    val androidFullscreenMode: StateFlow<AndroidFullscreenMode> = _androidFullscreenMode.asStateFlow()

    /** 全屏时是否强制保持竖屏显示所有内容（关闭时按视频方向自适应）。 */
    private val _portraitFullscreen = MutableStateFlow(false)
    val portraitFullscreen: StateFlow<Boolean> = _portraitFullscreen.asStateFlow()

    /** UP 主空间投稿页右下角是否显示「定位上次播放」悬浮入口（默认关闭）。 */
    private val _spaceLastPlayedLocateEnabled = MutableStateFlow(false)
    val spaceLastPlayedLocateEnabled: StateFlow<Boolean> = _spaceLastPlayedLocateEnabled.asStateFlow()

    /** UP 主空间「定位上次播放」悬浮入口样式（双行进度胶囊 / 悬浮圆钮）。 */
    private val _spaceLastPlayedCapsuleStyle = MutableStateFlow(SpaceLastPlayedCapsuleStyle.FLUID_CAPSULE)
    val spaceLastPlayedCapsuleStyle: StateFlow<SpaceLastPlayedCapsuleStyle> =
        _spaceLastPlayedCapsuleStyle.asStateFlow()

    /** 进入竖屏视频时是否默认直接展开为竖屏高度（关闭时先保持 16:9 横屏框、下拉再展开）。 */
    private val _portraitVideoAutoExpand = MutableStateFlow(false)
    val portraitVideoAutoExpand: StateFlow<Boolean> = _portraitVideoAutoExpand.asStateFlow()

    private val _gestureVolumeBrightness = MutableStateFlow(true)
    val gestureVolumeBrightness: StateFlow<Boolean> = _gestureVolumeBrightness.asStateFlow()

    private val _gestureStep = MutableStateFlow(GestureStepSettings.Defaults)
    val gestureStep: StateFlow<GestureStepSettings> = _gestureStep.asStateFlow()

    /** 是否开启左侧双击快退、右侧双击快进；默认关闭以保留全画面双击播放/暂停。 */
    private val _doubleTapSeek = MutableStateFlow(DoubleTapSeekSettings.DEFAULT_ENABLED)
    val doubleTapSeek: StateFlow<Boolean> = _doubleTapSeek.asStateFlow()

    /** 双击快进/快退的单次跳转秒数。 */
    private val _doubleTapSeekSeconds = MutableStateFlow(DoubleTapSeekSettings.DEFAULT_SECONDS)
    val doubleTapSeekSeconds: StateFlow<Int> = _doubleTapSeekSeconds.asStateFlow()

    private val _fullscreenGestureHint = MutableStateFlow(true)
    val fullscreenGestureHint: StateFlow<Boolean> = _fullscreenGestureHint.asStateFlow()

    /** 播放器进度条是否启用 ColorOS 17 光感（锥形光效）。 */
    private val _playerConicLight = MutableStateFlow(true)
    val playerConicLight: StateFlow<Boolean> = _playerConicLight.asStateFlow()

    /** 播放器加载/缓冲指示样式。 */
    private val _playerLoadingStyle = MutableStateFlow(PlayerLoadingStyle.ACCENT_RING)
    val playerLoadingStyle: StateFlow<PlayerLoadingStyle> = _playerLoadingStyle.asStateFlow()

    /** 播放器顶栏的显示配置，全屏与竖屏各一份。 */
    val playerTopBar = PlayerTopBarPreferences(context, scope)

    /** 信息流外观（封面比例等）。 */
    val feed = FeedPreferences(context, scope)

    /** 自动连播下一条推荐视频时的弹窗与倒计时设置。 */
    val autoNext = AutoNextPreferences(context, scope)

    /** 动态附加卡片（预约、活动、游戏等）的显示总开关与分类开关。 */
    val dynamicCards = DynamicCardPreferences(context, scope)

    /** 播放器视频统计信息浮窗配置。 */
    val statsOverlay = StatsOverlayPreferences(context, scope)

    /** 空降助手（SponsorBlock）总开关与跳过模式：0 自动跳过，1 手动跳过，2 仅进度条标记。 */
    private val _sponsorBlockEnabled = MutableStateFlow(true)
    val sponsorBlockEnabled: StateFlow<Boolean> = _sponsorBlockEnabled.asStateFlow()

    /** 在视频详情页标题后标注空降助手识别到的商单。 */
    private val _sponsorBadgeEnabled = MutableStateFlow(true)
    val sponsorBadgeEnabled: StateFlow<Boolean> = _sponsorBadgeEnabled.asStateFlow()

    /** 在视频标题前标注推荐流下发的商业推广（小火箭）内容。 */
    private val _promotionBadgeEnabled = MutableStateFlow(true)
    val promotionBadgeEnabled: StateFlow<Boolean> = _promotionBadgeEnabled.asStateFlow()

    private val _sponsorSkipMode = MutableStateFlow(0)
    val sponsorSkipMode: StateFlow<Int> = _sponsorSkipMode.asStateFlow()

    private val _sponsorCategories = MutableStateFlow(SponsorCategory.DEFAULT_IDS)
    val sponsorCategories: StateFlow<Set<String>> = _sponsorCategories.asStateFlow()

    private val _sponsorServerUrl = MutableStateFlow("")
    val sponsorServerUrl: StateFlow<String> = _sponsorServerUrl.asStateFlow()

    @Volatile
    private var sponsorUserIdCache: String = ""

    private val _autoCheckUpdate = MutableStateFlow(true)
    val autoCheckUpdate: StateFlow<Boolean> = _autoCheckUpdate.asStateFlow()

    private val _acceptPrerelease = MutableStateFlow(true)
    val acceptPrerelease: StateFlow<Boolean> = _acceptPrerelease.asStateFlow()

    private val _inAppUpdate = MutableStateFlow(true)
    val inAppUpdate: StateFlow<Boolean> = _inAppUpdate.asStateFlow()

    private val _updateCheckedAt = MutableStateFlow(0L)
    val updateCheckedAt: StateFlow<Long> = _updateCheckedAt.asStateFlow()

    private val _skippedUpdateVersion = MutableStateFlow("")
    val skippedUpdateVersion: StateFlow<String> = _skippedUpdateVersion.asStateFlow()

    private val toyGameEntriesJson = Json { ignoreUnknownKeys = true }
    private val _toyGameHistory = MutableStateFlow<List<ToyGameEntry>>(emptyList())
    val toyGameHistory: StateFlow<List<ToyGameEntry>> = _toyGameHistory.asStateFlow()
    private val _toyGameFavorites = MutableStateFlow<List<ToyGameEntry>>(emptyList())
    val toyGameFavorites: StateFlow<List<ToyGameEntry>> = _toyGameFavorites.asStateFlow()

    init {
        scope.launch { loadFromStore() }
    }

    suspend fun loadFromStore() {
        val prefs = context.biliDataStore.data.first()
        _darkMode.value = prefs[KEY_DARK_MODE] ?: 0
        _pureBlackMode.value = prefs[KEY_PURE_BLACK_MODE] ?: false
        val blurEnabledValue = prefs[KEY_BLUR_EFFECTS_ENABLED] ?: true
        _blurEffectsEnabled.value = blurEnabledValue
        val allowLandscapeValue = prefs[KEY_ALLOW_LANDSCAPE] ?: false
        val landscapeAutoFsValue = prefs[KEY_LANDSCAPE_AUTO_FULLSCREEN] ?: false
        val landscapeSplitLayoutValue = LandscapeSplitLayout.fromCode(
            prefs[KEY_LANDSCAPE_SPLIT_LAYOUT] ?: LandscapeSplitLayout.LEFT_INFO_RIGHT_COMMENT.code,
        )
        val portraitVideoSplitLayoutValue = LandscapeSplitLayout.fromCode(
            prefs[KEY_PORTRAIT_VIDEO_SPLIT_LAYOUT] ?: LandscapeSplitLayout.LEFT_PLAYER_RIGHT_DETAIL.code,
            default = LandscapeSplitLayout.LEFT_PLAYER_RIGHT_DETAIL,
        )
        val foldableModeValue = prefs[KEY_FOLDABLE_MODE] ?: false
        val duoVideoRailFullscreenValue = prefs[KEY_DUO_VIDEO_RAIL_FULLSCREEN] ?: true
        val duoVideoRailShareValue = prefs[KEY_DUO_VIDEO_RAIL_SHARE] ?: true
        val duoVideoRailQueueValue = prefs[KEY_DUO_VIDEO_RAIL_QUEUE] ?: true
        val duoVideoRailDownloadValue = prefs[KEY_DUO_VIDEO_RAIL_DOWNLOAD] ?: true
        _allowLandscape.value = allowLandscapeValue
        _landscapeAutoFullscreen.value = landscapeAutoFsValue
        _landscapeSplitLayout.value = landscapeSplitLayoutValue
        _portraitVideoSplitLayout.value = portraitVideoSplitLayoutValue
        _foldableMode.value = foldableModeValue
        _duoVideoRailFullscreen.value = duoVideoRailFullscreenValue
        _duoVideoRailShare.value = duoVideoRailShareValue
        _duoVideoRailQueue.value = duoVideoRailQueueValue
        _duoVideoRailDownload.value = duoVideoRailDownloadValue
        _statusBarPill.value = StatusBarPillSettings(
            widthDp = prefs[KEY_STATUS_BAR_PILL_WIDTH] ?: StatusBarPillSettings.DEFAULT_WIDTH_DP,
            heightDp = prefs[KEY_STATUS_BAR_PILL_HEIGHT] ?: StatusBarPillSettings.DEFAULT_HEIGHT_DP,
            cornerRadiusDp = prefs[KEY_STATUS_BAR_PILL_CORNER_RADIUS] ?: StatusBarPillSettings.DEFAULT_CORNER_RADIUS_DP,
            endInsetDp = prefs[KEY_STATUS_BAR_PILL_END_INSET] ?: StatusBarPillSettings.DEFAULT_END_INSET_DP,
            topOffsetDp = prefs[KEY_STATUS_BAR_PILL_TOP_OFFSET] ?: StatusBarPillSettings.DEFAULT_TOP_OFFSET_DP,
        ).clamped()
        val kv = KeyValueStore(context, "bilico")
        kv.putBoolean(KEY_ALLOW_LANDSCAPE.name, allowLandscapeValue)
        kv.putBoolean(KEY_LANDSCAPE_AUTO_FULLSCREEN.name, landscapeAutoFsValue)
        kv.putInt(KEY_LANDSCAPE_SPLIT_LAYOUT.name, landscapeSplitLayoutValue.code)
        kv.putInt(KEY_PORTRAIT_VIDEO_SPLIT_LAYOUT.name, portraitVideoSplitLayoutValue.code)
        kv.putBoolean(KEY_FOLDABLE_MODE.name, foldableModeValue)
        kv.putBoolean(KEY_DUO_VIDEO_RAIL_FULLSCREEN.name, duoVideoRailFullscreenValue)
        kv.putBoolean(KEY_DUO_VIDEO_RAIL_SHARE.name, duoVideoRailShareValue)
        kv.putBoolean(KEY_DUO_VIDEO_RAIL_QUEUE.name, duoVideoRailQueueValue)
        kv.putBoolean(KEY_DUO_VIDEO_RAIL_DOWNLOAD.name, duoVideoRailDownloadValue)
        kv.putBoolean(KEY_BLUR_EFFECTS_ENABLED.name, blurEnabledValue)
        _accentColor.value = normalizeAccentColor(prefs[KEY_ACCENT_COLOR] ?: 0)
        _accentHyperlink.value = prefs[KEY_ACCENT_HYPERLINK] ?: false
        _meIconColorMode.value = (prefs[KEY_ME_ICON_COLOR_MODE] ?: 0).coerceIn(0, 2)
        _defaultQuality.value = DefaultQuality.fromId(prefs[KEY_QUALITY] ?: DefaultQuality.P1080.id).id
        _superResolution.value = SuperResolutionSettings(
            enabled = prefs[KEY_SUPER_RESOLUTION_ENABLED] ?: false,
            mode = SuperResolutionMode.fromId(prefs[KEY_SUPER_RESOLUTION_MODE] ?: SuperResolutionMode.EFFICIENCY.id),
        )
        _cdnOption.value = CdnOption.fromId(prefs[KEY_CDN]).id
        _lineSwitchHint.value = prefs[KEY_LINE_SWITCH_HINT] ?: true
        _feedSource.value = (prefs[KEY_FEED_SOURCE] ?: 1).coerceIn(0, 1)
        _searchHistory.value = prefs[KEY_SEARCH_HISTORY]
            ?.split('\u0001')
            ?.filter { it.isNotBlank() }
            ?.take(HISTORY_LIMIT)
            .orEmpty()
        _toyGameHistory.value = decodeToyGameEntries(prefs[KEY_TOY_HISTORY])
        _toyGameFavorites.value = decodeToyGameEntries(prefs[KEY_TOY_FAVORITES])
        _searchHotGrid.value = prefs[KEY_SEARCH_HOT_GRID] ?: true
        _searchResultGrid.value = prefs[KEY_SEARCH_RESULT_GRID] ?: false
        val searchHideHotValue = prefs[KEY_SEARCH_HIDE_HOT] ?: false
        val searchHideSuggestValue = prefs[KEY_SEARCH_HIDE_SUGGEST] ?: false
        _searchHideHot.value = searchHideHotValue
        _searchHideSuggest.value = searchHideSuggestValue
        kv.putBoolean(KEY_SEARCH_HIDE_HOT.name, searchHideHotValue)
        kv.putBoolean(KEY_SEARCH_HIDE_SUGGEST.name, searchHideSuggestValue)
        val (baseFontScale, fullscreenFontScale) = resolveDanmakuFontScales(
            storedFontScale = prefs[KEY_DANMAKU_FONT],
            storedFontScaleFullscreen = prefs[KEY_DANMAKU_FONT_FS],
        )
        val dm = DanmakuSettings(
            enabled = prefs[KEY_DANMAKU_ENABLED] ?: true,
            allowScroll = prefs[KEY_DM_ALLOW_SCROLL] ?: true,
            allowTop = prefs[KEY_DM_ALLOW_TOP] ?: true,
            allowBottom = prefs[KEY_DM_ALLOW_BOTTOM] ?: true,
            allowColorful = prefs[KEY_DM_ALLOW_COLORFUL] ?: true,
            allowSpecial = prefs[KEY_DM_ALLOW_SPECIAL] ?: true,
            mergeDuplicates = prefs[KEY_DM_MERGE_DUP] ?: true,
            massiveMode = prefs[KEY_DM_MASSIVE] ?: false,
            area = (prefs[KEY_DANMAKU_AREA] ?: 1).coerceIn(0, 3),
            opacity = (prefs[KEY_DANMAKU_OPACITY] ?: 100).coerceIn(10, 100),
            fontScale = baseFontScale,
            fontScaleFullscreen = fullscreenFontScale,
            speed = (prefs[KEY_DM_SPEED] ?: 100).coerceIn(50, 200),
            strokeWidth = (prefs[KEY_DM_STROKE] ?: 16).coerceIn(0, 30),
            fontWeight = (prefs[KEY_DM_WEIGHT] ?: 6).coerceIn(1, 9),
            lineHeight = (prefs[KEY_DM_LINE_HEIGHT] ?: 135).coerceIn(100, 200),
        )
        syncDanmakuState(dm)
        _advancedPlusOne.value = prefs[KEY_ADVANCED_PLUS_ONE] ?: false
        _inAppBackgroundPlay.value = prefs[KEY_IN_APP_BACKGROUND_PLAY] ?: true
        _backgroundPlay.value = prefs[KEY_BACKGROUND_PLAY] ?: true
        _detailAutoPlay.value = prefs[KEY_DETAIL_AUTO_PLAY] ?: true
        val legacyAutoPlay = prefs[KEY_AUTO_PLAY_NEXT] ?: true
        val resolvedEndMode = prefs[KEY_PLAYBACK_END_MODE]
            ?.let(PlaybackEndMode::fromCode)
            ?: if (legacyAutoPlay) PlaybackEndMode.AUTO_NEXT else PlaybackEndMode.OFF
        _playbackEndMode.value = resolvedEndMode
        _autoPlayNext.value = resolvedEndMode == PlaybackEndMode.AUTO_NEXT
        _autoPip.value = prefs[KEY_AUTO_PIP] ?: true
        _gestureHaptic.value = prefs[KEY_GESTURE_HAPTIC] ?: true
        _returnBounce.value = prefs[KEY_RETURN_BOUNCE] ?: true
        _predictiveBackFollow.value = prefs[KEY_PREDICTIVE_BACK_FOLLOW] ?: true
        _predictiveBackBackdropStyle.value = PredictiveBackBackdropStyle.fromId(
            prefs[KEY_PREDICTIVE_BACK_BACKDROP_STYLE] ?: PredictiveBackBackdropStyle.BLUR.id,
        )
        _longPressSpeed.value = (prefs[KEY_LONG_PRESS_SPEED] ?: DEFAULT_LONG_PRESS_SPEED)
            .coerceIn(125, 400)
        val adjustable = prefs[KEY_ADJUSTABLE_LONG_PRESS_SPEED] ?: false
        val swipeDownLock = if (adjustable) false else (prefs[KEY_SWIPE_DOWN_LOCK_LONG_PRESS_SPEED] ?: false)
        _adjustableLongPressSpeed.value = adjustable
        _swipeDownLockLongPressSpeed.value = swipeDownLock
        _speedLocked.value = prefs[KEY_SPEED_LOCKED] ?: false
        _lockedSpeed.value = (prefs[KEY_LOCKED_SPEED] ?: 1f).coerceIn(0.25f, 4f)
        _autoRotateMode.value = (prefs[KEY_AUTO_ROTATE_MODE] ?: 1).coerceIn(0, 3)
        _autoRotateAngleDegrees.value = (prefs[KEY_AUTO_ROTATE_ANGLE_DEGREES] ?: 30).coerceIn(10, 90)
        _autoRotateDelayMs.value = (prefs[KEY_AUTO_ROTATE_DELAY_MS] ?: 500).coerceIn(0, 1500)
        _autoRotateIgnoreSystemLock.value = prefs[KEY_AUTO_ROTATE_IGNORE_SYSTEM_LOCK] ?: false
        val legacyInPlace = prefs[KEY_IOS_IN_PLACE_FULLSCREEN] ?: false
        val iosMode = prefs[KEY_IOS_FULLSCREEN_MODE]?.let(IosFullscreenMode::fromId)
            ?: if (legacyInPlace) IosFullscreenMode.IN_PLACE else IosFullscreenMode.SMOOTH_SYSTEM
        _iosFullscreenMode.value = iosMode
        _iosInPlaceFullscreen.value = iosMode == IosFullscreenMode.IN_PLACE
        syncPlatformIosFullscreenMode(iosMode.id)
        _androidFullscreenMode.value = prefs[KEY_ANDROID_FULLSCREEN_MODE]
            ?.let(AndroidFullscreenMode::fromId)
            ?: defaultAndroidFullscreenMode
        _portraitFullscreen.value = prefs[KEY_PORTRAIT_FULLSCREEN] ?: false
        _spaceLastPlayedLocateEnabled.value = prefs[KEY_SPACE_LAST_PLAYED_LOCATE_ENABLED] ?: false
        _spaceLastPlayedCapsuleStyle.value = SpaceLastPlayedCapsuleStyle.fromCode(
            prefs[KEY_SPACE_LAST_PLAYED_CAPSULE_STYLE] ?: SpaceLastPlayedCapsuleStyle.FLUID_CAPSULE.code,
        )
        _portraitVideoAutoExpand.value = prefs[KEY_PORTRAIT_VIDEO_AUTO_EXPAND] ?: false
        _gestureVolumeBrightness.value = prefs[KEY_GESTURE_VOL_BRIGHT] ?: true
        _gestureStep.value = GestureStepSettings(
            custom = prefs[KEY_GESTURE_STEP_CUSTOM] ?: false,
            seekMode = GestureSeekMode.fromId(prefs[KEY_GESTURE_SEEK_MODE] ?: 0),
            seekSeconds = (prefs[KEY_GESTURE_SEEK_SECONDS] ?: GestureStepSettings.DEFAULT_SEEK_SECONDS)
                .coerceIn(GestureStepSettings.MIN_SEEK_SECONDS, GestureStepSettings.MAX_SEEK_SECONDS),
            seekPercent = (prefs[KEY_GESTURE_SEEK_PERCENT] ?: GestureStepSettings.DEFAULT_SEEK_PERCENT)
                .coerceIn(GestureStepSettings.MIN_PERCENT, GestureStepSettings.MAX_PERCENT),
            volumePercent = (prefs[KEY_GESTURE_VOLUME_PERCENT] ?: GestureStepSettings.DEFAULT_VOLUME_PERCENT)
                .coerceIn(GestureStepSettings.MIN_PERCENT, GestureStepSettings.MAX_PERCENT),
            brightnessPercent = (prefs[KEY_GESTURE_BRIGHTNESS_PERCENT] ?: GestureStepSettings.DEFAULT_BRIGHTNESS_PERCENT)
                .coerceIn(GestureStepSettings.MIN_PERCENT, GestureStepSettings.MAX_PERCENT),
        )
        _doubleTapSeek.value = prefs[KEY_DOUBLE_TAP_SEEK] ?: DoubleTapSeekSettings.DEFAULT_ENABLED
        _doubleTapSeekSeconds.value = DoubleTapSeekSettings.normalizeSeconds(
            prefs[KEY_DOUBLE_TAP_SEEK_SECONDS] ?: DoubleTapSeekSettings.DEFAULT_SECONDS,
        )
        _fullscreenGestureHint.value = prefs[KEY_FS_GESTURE_HINT] ?: true
        _playerConicLight.value = prefs[KEY_PLAYER_CONIC_LIGHT] ?: true
        _playerLoadingStyle.value = PlayerLoadingStyle.fromId(
            prefs[KEY_PLAYER_LOADING_STYLE] ?: PlayerLoadingStyle.ACCENT_RING.id,
        )
        playerTopBar.restore()
        feed.restore()
        autoNext.restore()
        dynamicCards.restore()
        statsOverlay.restore()
        _sponsorBlockEnabled.value = prefs[KEY_SPONSOR_BLOCK_ENABLED] ?: true
        _sponsorBadgeEnabled.value = prefs[KEY_SPONSOR_BADGE_ENABLED] ?: true
        _promotionBadgeEnabled.value = prefs[KEY_PROMOTION_BADGE_ENABLED] ?: true
        _sponsorSkipMode.value = (prefs[KEY_SPONSOR_SKIP_MODE] ?: 0).coerceIn(0, 2)
        _sponsorCategories.value = prefs[KEY_SPONSOR_CATEGORIES]
            ?.split(',')
            ?.filter { SponsorCategory.fromId(it) != null }
            ?.toSet()
            ?: SponsorCategory.DEFAULT_IDS
        sponsorUserIdCache = prefs[KEY_SPONSOR_USER_ID]?.takeIf { it.length >= 30 }.orEmpty()
        _sponsorServerUrl.value = SponsorBlockRepository.normalizeServerOrigin(
            prefs[KEY_SPONSOR_SERVER_URL].orEmpty(),
        )
        _autoCheckUpdate.value = prefs[KEY_AUTO_CHECK_UPDATE] ?: true
        _acceptPrerelease.value = prefs[KEY_ACCEPT_PRERELEASE] ?: true
        _inAppUpdate.value = prefs[KEY_IN_APP_UPDATE] ?: true
        _updateCheckedAt.value = prefs[KEY_UPDATE_CHECKED_AT] ?: 0L
        _skippedUpdateVersion.value = prefs[KEY_SKIPPED_UPDATE] ?: ""
        _showVideoDislike.value = prefs[KEY_SHOW_VIDEO_DISLIKE] ?: true
        _relatedVideoCardFrame.value = prefs[KEY_RELATED_VIDEO_CARD_FRAME] ?: true
        _detailShowChapters.value = prefs[KEY_DETAIL_SHOW_CHAPTERS] ?: true
        _detailChapterThumbnails.value = prefs[KEY_DETAIL_CHAPTER_THUMBNAILS] ?: false
        _detailPartsLayout.value = DetailPartsLayout.fromCode(
            prefs[KEY_DETAIL_PARTS_LAYOUT] ?: DetailPartsLayout.HORIZONTAL.code,
        )
        _detailPartsDefaultExpanded.value = prefs[KEY_DETAIL_PARTS_DEFAULT_EXPANDED] ?: true
        _dynamicAutoPlay.value = DynamicAutoPlayMode.fromCode(
            prefs[KEY_DYNAMIC_AUTO_PLAY] ?: DynamicAutoPlayMode.WIFI_ONLY.code,
        )
        _tripleLikeStyle.value = TripleLikeStyle.fromCode(
            prefs[KEY_TRIPLE_LIKE_STYLE] ?: TripleLikeStyle.RING_PULSE.code,
        )
        _messageBadgeMode.value = MessageBadgeMode.fromCode(
            prefs[KEY_MESSAGE_BADGE_MODE] ?: MessageBadgeMode.NUMBER.code,
        )
        _messageUnreadTypes.value = prefs[KEY_MESSAGE_UNREAD_TYPES]
            ?.split(',')
            ?.mapNotNull { MessageUnreadCategory.fromId(it.trim()) }
            ?.toSet()
            ?: MessageUnreadCategory.DEFAULT_TYPES
        prefs[KEY_ME_LANDSCAPE_SECTIONS]?.let { raw ->
            _meLandscapeSections.value = parseMeLandscapeSections(raw)
        }
        _backupUnlocked.value = prefs[KEY_BACKUP_UNLOCKED] ?: false
        _loaded.value = true
    }

    private fun syncDanmakuState(dm: DanmakuSettings) {
        _danmakuSettings.value = dm
        _danmakuEnabled.value = dm.enabled
        _danmakuOpacity.value = dm.opacity
        _danmakuFontScale.value = dm.fontScale
        _danmakuFontScaleFullscreen.value = dm.fontScaleFullscreen
        _danmakuArea.value = dm.area
    }

    fun toggleMeLandscapeSection(id: String) {
        val current = _meLandscapeSections.value
        val next = if (id in current) {
            current.filterNot { it == id }
        } else {
            (current + id).distinct()
        }
        setMeLandscapeSections(next)
    }

    fun setMeLandscapeSections(ids: List<String>) {
        val normalized = MeLandscapeSection.entries.map { it.id }.filter { it in ids }
        _meLandscapeSections.value = normalized
        val encoded = normalized.joinToString(",")
        KeyValueStore(context, "bilico").putString(KEY_ME_LANDSCAPE_SECTIONS.name, encoded)
        scope.launch { context.biliDataStore.edit { it[KEY_ME_LANDSCAPE_SECTIONS] = encoded } }
    }

    fun setAutoRotateMode(mode: Int) {
        _autoRotateMode.value = mode.coerceIn(0, 3)
        scope.launch { context.biliDataStore.edit { it[KEY_AUTO_ROTATE_MODE] = _autoRotateMode.value } }
    }

    fun setAutoRotateAngleDegrees(degrees: Int) {
        _autoRotateAngleDegrees.value = degrees.coerceIn(10, 90)
        scope.launch {
            context.biliDataStore.edit { it[KEY_AUTO_ROTATE_ANGLE_DEGREES] = _autoRotateAngleDegrees.value }
        }
    }

    fun setAutoRotateDelayMs(delayMs: Int) {
        _autoRotateDelayMs.value = delayMs.coerceIn(0, 1500)
        scope.launch {
            context.biliDataStore.edit { it[KEY_AUTO_ROTATE_DELAY_MS] = _autoRotateDelayMs.value }
        }
    }

    fun setAutoRotateIgnoreSystemLock(ignore: Boolean) {
        _autoRotateIgnoreSystemLock.value = ignore
        scope.launch {
            context.biliDataStore.edit { it[KEY_AUTO_ROTATE_IGNORE_SYSTEM_LOCK] = ignore }
        }
    }

    fun setIosFullscreenMode(mode: IosFullscreenMode) {
        _iosFullscreenMode.value = mode
        _iosInPlaceFullscreen.value = mode == IosFullscreenMode.IN_PLACE
        syncPlatformIosFullscreenMode(mode.id)
        scope.launch {
            context.biliDataStore.edit {
                it[KEY_IOS_FULLSCREEN_MODE] = mode.id
                it[KEY_IOS_IN_PLACE_FULLSCREEN] = (mode == IosFullscreenMode.IN_PLACE)
            }
        }
    }

    fun setIosInPlaceFullscreen(enabled: Boolean) {
        setIosFullscreenMode(if (enabled) IosFullscreenMode.IN_PLACE else IosFullscreenMode.SMOOTH_SYSTEM)
    }

    fun setAndroidFullscreenMode(mode: AndroidFullscreenMode) {
        _androidFullscreenMode.value = mode
        scope.launch {
            context.biliDataStore.edit { it[KEY_ANDROID_FULLSCREEN_MODE] = mode.id }
        }
    }

    fun setPortraitFullscreen(enabled: Boolean) {
        _portraitFullscreen.value = enabled
        scope.launch { context.biliDataStore.edit { it[KEY_PORTRAIT_FULLSCREEN] = enabled } }
    }

    fun setSpaceLastPlayedLocateEnabled(enabled: Boolean) {
        _spaceLastPlayedLocateEnabled.value = enabled
        scope.launch { context.biliDataStore.edit { it[KEY_SPACE_LAST_PLAYED_LOCATE_ENABLED] = enabled } }
    }

    fun setSpaceLastPlayedCapsuleStyle(style: SpaceLastPlayedCapsuleStyle) {
        _spaceLastPlayedCapsuleStyle.value = style
        scope.launch { context.biliDataStore.edit { it[KEY_SPACE_LAST_PLAYED_CAPSULE_STYLE] = style.code } }
    }

    fun setPortraitVideoAutoExpand(enabled: Boolean) {
        _portraitVideoAutoExpand.value = enabled
        scope.launch { context.biliDataStore.edit { it[KEY_PORTRAIT_VIDEO_AUTO_EXPAND] = enabled } }
    }

    fun setGestureVolumeBrightness(enabled: Boolean) {
        _gestureVolumeBrightness.value = enabled
        scope.launch { context.biliDataStore.edit { it[KEY_GESTURE_VOL_BRIGHT] = enabled } }
    }

    fun setGestureStepCustom(enabled: Boolean) {
        _gestureStep.value = _gestureStep.value.copy(custom = enabled)
        scope.launch { context.biliDataStore.edit { it[KEY_GESTURE_STEP_CUSTOM] = enabled } }
    }

    fun setGestureSeekMode(mode: GestureSeekMode) {
        _gestureStep.value = _gestureStep.value.copy(seekMode = mode)
        scope.launch { context.biliDataStore.edit { it[KEY_GESTURE_SEEK_MODE] = mode.id } }
    }

    fun setGestureSeekSeconds(seconds: Int) {
        val value = seconds.coerceIn(GestureStepSettings.MIN_SEEK_SECONDS, GestureStepSettings.MAX_SEEK_SECONDS)
        _gestureStep.value = _gestureStep.value.copy(seekSeconds = value)
        scope.launch { context.biliDataStore.edit { it[KEY_GESTURE_SEEK_SECONDS] = value } }
    }

    fun setGestureSeekPercent(percent: Int) {
        val value = percent.coerceIn(GestureStepSettings.MIN_PERCENT, GestureStepSettings.MAX_PERCENT)
        _gestureStep.value = _gestureStep.value.copy(seekPercent = value)
        scope.launch { context.biliDataStore.edit { it[KEY_GESTURE_SEEK_PERCENT] = value } }
    }

    fun setGestureVolumePercent(percent: Int) {
        val value = percent.coerceIn(GestureStepSettings.MIN_PERCENT, GestureStepSettings.MAX_PERCENT)
        _gestureStep.value = _gestureStep.value.copy(volumePercent = value)
        scope.launch { context.biliDataStore.edit { it[KEY_GESTURE_VOLUME_PERCENT] = value } }
    }

    fun setGestureBrightnessPercent(percent: Int) {
        val value = percent.coerceIn(GestureStepSettings.MIN_PERCENT, GestureStepSettings.MAX_PERCENT)
        _gestureStep.value = _gestureStep.value.copy(brightnessPercent = value)
        scope.launch { context.biliDataStore.edit { it[KEY_GESTURE_BRIGHTNESS_PERCENT] = value } }
    }

    fun setDoubleTapSeek(enabled: Boolean) {
        _doubleTapSeek.value = enabled
        scope.launch { context.biliDataStore.edit { it[KEY_DOUBLE_TAP_SEEK] = enabled } }
    }

    fun setDoubleTapSeekSeconds(seconds: Int) {
        val resolved = DoubleTapSeekSettings.normalizeSeconds(seconds)
        _doubleTapSeekSeconds.value = resolved
        scope.launch { context.biliDataStore.edit { it[KEY_DOUBLE_TAP_SEEK_SECONDS] = resolved } }
    }

    fun setFullscreenGestureHint(enabled: Boolean) {
        _fullscreenGestureHint.value = enabled
        scope.launch { context.biliDataStore.edit { it[KEY_FS_GESTURE_HINT] = enabled } }
    }

    fun setPlayerConicLight(enabled: Boolean) {
        _playerConicLight.value = enabled
        scope.launch { context.biliDataStore.edit { it[KEY_PLAYER_CONIC_LIGHT] = enabled } }
    }

    fun setPlayerLoadingStyle(style: PlayerLoadingStyle) {
        _playerLoadingStyle.value = style
        scope.launch { context.biliDataStore.edit { it[KEY_PLAYER_LOADING_STYLE] = style.id } }
    }

    fun setSponsorBlockEnabled(enabled: Boolean) {
        _sponsorBlockEnabled.value = enabled
        scope.launch { context.biliDataStore.edit { it[KEY_SPONSOR_BLOCK_ENABLED] = enabled } }
    }

    fun setSponsorBadgeEnabled(enabled: Boolean) {
        _sponsorBadgeEnabled.value = enabled
        scope.launch { context.biliDataStore.edit { it[KEY_SPONSOR_BADGE_ENABLED] = enabled } }
    }

    fun setPromotionBadgeEnabled(enabled: Boolean) {
        _promotionBadgeEnabled.value = enabled
        scope.launch { context.biliDataStore.edit { it[KEY_PROMOTION_BADGE_ENABLED] = enabled } }
    }

    fun setSponsorSkipMode(mode: Int) {
        _sponsorSkipMode.value = mode.coerceIn(0, 2)
        scope.launch { context.biliDataStore.edit { it[KEY_SPONSOR_SKIP_MODE] = _sponsorSkipMode.value } }
    }

    fun ensureSponsorUserId(): String {
        val existing = sponsorUserIdCache
        if (existing.length >= 30) return existing
        val generated = randomUuid().replace("-", "")
        sponsorUserIdCache = generated
        scope.launch {
            context.biliDataStore.edit { prefs ->
                val persisted = prefs[KEY_SPONSOR_USER_ID].orEmpty()
                if (persisted.length >= 30) {
                    sponsorUserIdCache = persisted
                } else {
                    prefs[KEY_SPONSOR_USER_ID] = generated
                }
            }
        }
        return generated
    }

    fun setSponsorCategoryEnabled(id: String, enabled: Boolean) {
        if (SponsorCategory.fromId(id) == null) return
        val next = if (enabled) _sponsorCategories.value + id else _sponsorCategories.value - id
        _sponsorCategories.value = next
        val encoded = next.sorted().joinToString(",")
        scope.launch { context.biliDataStore.edit { it[KEY_SPONSOR_CATEGORIES] = encoded } }
    }

    fun setSponsorServerUrl(url: String) {
        val normalized = SponsorBlockRepository.normalizeServerOrigin(url)
        _sponsorServerUrl.value = normalized
        scope.launch {
            context.biliDataStore.edit { prefs ->
                if (normalized.isEmpty()) {
                    prefs.remove(KEY_SPONSOR_SERVER_URL)
                } else {
                    prefs[KEY_SPONSOR_SERVER_URL] = normalized
                }
            }
        }
    }

    fun setLongPressSpeed(percent: Int) {
        _longPressSpeed.value = percent.coerceIn(125, 400)
        scope.launch { context.biliDataStore.edit { it[KEY_LONG_PRESS_SPEED] = _longPressSpeed.value } }
    }

    fun setAdjustableLongPressSpeed(enabled: Boolean) {
        _adjustableLongPressSpeed.value = enabled
        if (enabled) _swipeDownLockLongPressSpeed.value = false
        scope.launch {
            context.biliDataStore.edit {
                it[KEY_ADJUSTABLE_LONG_PRESS_SPEED] = enabled
                if (enabled) it[KEY_SWIPE_DOWN_LOCK_LONG_PRESS_SPEED] = false
            }
        }
    }

    fun setSwipeDownLockLongPressSpeed(enabled: Boolean) {
        _swipeDownLockLongPressSpeed.value = enabled
        if (enabled) _adjustableLongPressSpeed.value = false
        scope.launch {
            context.biliDataStore.edit {
                it[KEY_SWIPE_DOWN_LOCK_LONG_PRESS_SPEED] = enabled
                if (enabled) it[KEY_ADJUSTABLE_LONG_PRESS_SPEED] = false
            }
        }
    }

    fun setGestureHaptic(enabled: Boolean) {
        _gestureHaptic.value = enabled
        scope.launch { context.biliDataStore.edit { it[KEY_GESTURE_HAPTIC] = enabled } }
    }

    fun setShowVideoDislike(show: Boolean) {
        _showVideoDislike.value = show
        scope.launch { context.biliDataStore.edit { it[KEY_SHOW_VIDEO_DISLIKE] = show } }
    }

    fun setRelatedVideoCardFrame(enabled: Boolean) {
        _relatedVideoCardFrame.value = enabled
        scope.launch { context.biliDataStore.edit { it[KEY_RELATED_VIDEO_CARD_FRAME] = enabled } }
    }

    fun setDetailShowChapters(enabled: Boolean) {
        _detailShowChapters.value = enabled
        scope.launch { context.biliDataStore.edit { it[KEY_DETAIL_SHOW_CHAPTERS] = enabled } }
    }

    fun setDetailChapterThumbnails(enabled: Boolean) {
        _detailChapterThumbnails.value = enabled
        scope.launch { context.biliDataStore.edit { it[KEY_DETAIL_CHAPTER_THUMBNAILS] = enabled } }
    }

    fun setDetailPartsLayout(layout: DetailPartsLayout) {
        _detailPartsLayout.value = layout
        scope.launch { context.biliDataStore.edit { it[KEY_DETAIL_PARTS_LAYOUT] = layout.code } }
    }

    fun setDetailPartsDefaultExpanded(expanded: Boolean) {
        _detailPartsDefaultExpanded.value = expanded
        scope.launch { context.biliDataStore.edit { it[KEY_DETAIL_PARTS_DEFAULT_EXPANDED] = expanded } }
    }

    fun setDynamicAutoPlay(mode: DynamicAutoPlayMode) {
        _dynamicAutoPlay.value = mode
        scope.launch { context.biliDataStore.edit { it[KEY_DYNAMIC_AUTO_PLAY] = mode.code } }
    }

    fun setTripleLikeStyle(style: TripleLikeStyle) {
        _tripleLikeStyle.value = style
        scope.launch { context.biliDataStore.edit { it[KEY_TRIPLE_LIKE_STYLE] = style.code } }
    }

    fun setMessageBadgeMode(mode: MessageBadgeMode) {
        _messageBadgeMode.value = mode
        scope.launch { context.biliDataStore.edit { it[KEY_MESSAGE_BADGE_MODE] = mode.code } }
    }

    fun setMessageUnreadType(category: MessageUnreadCategory, enabled: Boolean) {
        val next = if (enabled) {
            _messageUnreadTypes.value + category
        } else {
            _messageUnreadTypes.value - category
        }
        if (next == _messageUnreadTypes.value) return
        _messageUnreadTypes.value = next
        val encoded = MessageUnreadCategory.entries
            .filter { it in next }
            .joinToString(",") { it.id }
        scope.launch { context.biliDataStore.edit { it[KEY_MESSAGE_UNREAD_TYPES] = encoded } }
    }

    fun unlockBackup() {
        if (_backupUnlocked.value) return
        _backupUnlocked.value = true
        scope.launch { context.biliDataStore.edit { it[KEY_BACKUP_UNLOCKED] = true } }
    }

    fun setReturnBounce(enabled: Boolean) {
        _returnBounce.value = enabled
        scope.launch { context.biliDataStore.edit { it[KEY_RETURN_BOUNCE] = enabled } }
    }

    fun setPredictiveBackFollow(enabled: Boolean) {
        _predictiveBackFollow.value = enabled
        scope.launch { context.biliDataStore.edit { it[KEY_PREDICTIVE_BACK_FOLLOW] = enabled } }
    }

    fun setPredictiveBackBackdropStyle(style: PredictiveBackBackdropStyle) {
        _predictiveBackBackdropStyle.value = style
        scope.launch { context.biliDataStore.edit { it[KEY_PREDICTIVE_BACK_BACKDROP_STYLE] = style.id } }
    }

    fun setInAppBackgroundPlay(enabled: Boolean) {
        _inAppBackgroundPlay.value = enabled
        scope.launch { context.biliDataStore.edit { it[KEY_IN_APP_BACKGROUND_PLAY] = enabled } }
    }

    fun setBackgroundPlay(enabled: Boolean) {
        _backgroundPlay.value = enabled
        scope.launch { context.biliDataStore.edit { it[KEY_BACKGROUND_PLAY] = enabled } }
    }

    fun setDetailAutoPlay(enabled: Boolean) {
        _detailAutoPlay.value = enabled
        scope.launch { context.biliDataStore.edit { it[KEY_DETAIL_AUTO_PLAY] = enabled } }
    }

    fun setAutoPlayNext(enabled: Boolean) {
        setPlaybackEndMode(if (enabled) PlaybackEndMode.AUTO_NEXT else PlaybackEndMode.OFF)
    }

    fun setPlaybackEndMode(mode: PlaybackEndMode) {
        _playbackEndMode.value = mode
        _autoPlayNext.value = mode == PlaybackEndMode.AUTO_NEXT
        scope.launch {
            context.biliDataStore.edit {
                it[KEY_PLAYBACK_END_MODE] = mode.code
                it[KEY_AUTO_PLAY_NEXT] = mode == PlaybackEndMode.AUTO_NEXT
            }
        }
    }

    fun setAutoPip(enabled: Boolean) {
        _autoPip.value = enabled
        scope.launch { context.biliDataStore.edit { it[KEY_AUTO_PIP] = enabled } }
    }

    fun setAutoCheckUpdate(enabled: Boolean) {
        _autoCheckUpdate.value = enabled
        scope.launch { context.biliDataStore.edit { it[KEY_AUTO_CHECK_UPDATE] = enabled } }
    }

    fun setAcceptPrerelease(enabled: Boolean) {
        _acceptPrerelease.value = enabled
        scope.launch { context.biliDataStore.edit { it[KEY_ACCEPT_PRERELEASE] = enabled } }
    }

    fun setInAppUpdate(enabled: Boolean) {
        _inAppUpdate.value = enabled
        scope.launch { context.biliDataStore.edit { it[KEY_IN_APP_UPDATE] = enabled } }
    }

    fun setUpdateCheckedAt(epochMs: Long) {
        _updateCheckedAt.value = epochMs
        scope.launch { context.biliDataStore.edit { it[KEY_UPDATE_CHECKED_AT] = epochMs } }
    }

    fun setSkippedUpdateVersion(version: String) {
        _skippedUpdateVersion.value = version
        scope.launch { context.biliDataStore.edit { it[KEY_SKIPPED_UPDATE] = version } }
    }

    fun setDanmakuEnabled(enabled: Boolean) {
        syncDanmakuState(_danmakuSettings.value.copy(enabled = enabled))
        scope.launch { context.biliDataStore.edit { it[KEY_DANMAKU_ENABLED] = enabled } }
    }

    fun setAdvancedPlusOne(enabled: Boolean) {
        _advancedPlusOne.value = enabled
        scope.launch { context.biliDataStore.edit { it[KEY_ADVANCED_PLUS_ONE] = enabled } }
    }

    fun setSpeedLock(locked: Boolean, currentSpeed: Float) {
        val clamped = currentSpeed.coerceIn(0.25f, 4f)
        _speedLocked.value = locked
        if (locked) _lockedSpeed.value = clamped
        scope.launch {
            context.biliDataStore.edit { prefs ->
                prefs[KEY_SPEED_LOCKED] = locked
                if (locked) prefs[KEY_LOCKED_SPEED] = clamped
            }
        }
    }

    fun setLockedSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.25f, 4f)
        _lockedSpeed.value = clamped
        scope.launch { context.biliDataStore.edit { it[KEY_LOCKED_SPEED] = clamped } }
    }

    fun setDanmakuAllowScroll(allow: Boolean) {
        syncDanmakuState(_danmakuSettings.value.copy(allowScroll = allow))
        scope.launch { context.biliDataStore.edit { it[KEY_DM_ALLOW_SCROLL] = allow } }
    }

    fun setDanmakuAllowTop(allow: Boolean) {
        syncDanmakuState(_danmakuSettings.value.copy(allowTop = allow))
        scope.launch { context.biliDataStore.edit { it[KEY_DM_ALLOW_TOP] = allow } }
    }

    fun setDanmakuAllowBottom(allow: Boolean) {
        syncDanmakuState(_danmakuSettings.value.copy(allowBottom = allow))
        scope.launch { context.biliDataStore.edit { it[KEY_DM_ALLOW_BOTTOM] = allow } }
    }

    fun setDanmakuAllowColorful(allow: Boolean) {
        syncDanmakuState(_danmakuSettings.value.copy(allowColorful = allow))
        scope.launch { context.biliDataStore.edit { it[KEY_DM_ALLOW_COLORFUL] = allow } }
    }

    fun setDanmakuAllowSpecial(allow: Boolean) {
        syncDanmakuState(_danmakuSettings.value.copy(allowSpecial = allow))
        scope.launch { context.biliDataStore.edit { it[KEY_DM_ALLOW_SPECIAL] = allow } }
    }

    fun setDanmakuMergeDuplicates(merge: Boolean) {
        syncDanmakuState(_danmakuSettings.value.copy(mergeDuplicates = merge))
        scope.launch { context.biliDataStore.edit { it[KEY_DM_MERGE_DUP] = merge } }
    }

    fun setDanmakuMassiveMode(massive: Boolean) {
        syncDanmakuState(_danmakuSettings.value.copy(massiveMode = massive))
        scope.launch { context.biliDataStore.edit { it[KEY_DM_MASSIVE] = massive } }
    }

    fun setDanmakuOpacity(value: Int) {
        val v = value.coerceIn(10, 100)
        syncDanmakuState(_danmakuSettings.value.copy(opacity = v))
        scope.launch { context.biliDataStore.edit { it[KEY_DANMAKU_OPACITY] = v } }
    }

    fun setDanmakuFontScale(value: Int) {
        val v = value.coerceIn(DanmakuSettings.MIN_FONT_SCALE, DanmakuSettings.MAX_FONT_SCALE)
        val currentFs = _danmakuSettings.value.fontScaleFullscreen
        val isLoaded = _loaded.value
        syncDanmakuState(_danmakuSettings.value.copy(fontScale = v))
        scope.launch {
            context.biliDataStore.edit {
                if (it[KEY_DANMAKU_FONT_FS] == null) {
                    val inheritedFs = if (isLoaded) currentFs else (it[KEY_DANMAKU_FONT] ?: currentFs)
                    it[KEY_DANMAKU_FONT_FS] = inheritedFs.coerceIn(
                        DanmakuSettings.MIN_FONT_SCALE,
                        DanmakuSettings.MAX_FONT_SCALE,
                    )
                }
                it[KEY_DANMAKU_FONT] = v
            }
        }
    }

    fun setDanmakuFontScaleFullscreen(value: Int) {
        val v = value.coerceIn(DanmakuSettings.MIN_FONT_SCALE, DanmakuSettings.MAX_FONT_SCALE)
        syncDanmakuState(_danmakuSettings.value.copy(fontScaleFullscreen = v))
        scope.launch { context.biliDataStore.edit { it[KEY_DANMAKU_FONT_FS] = v } }
    }

    fun setDanmakuArea(value: Int) {
        val v = value.coerceIn(0, 3)
        syncDanmakuState(_danmakuSettings.value.copy(area = v))
        scope.launch { context.biliDataStore.edit { it[KEY_DANMAKU_AREA] = v } }
    }

    fun setDanmakuSpeed(value: Int) {
        val v = value.coerceIn(50, 200)
        syncDanmakuState(_danmakuSettings.value.copy(speed = v))
        scope.launch { context.biliDataStore.edit { it[KEY_DM_SPEED] = v } }
    }

    fun setDanmakuStrokeWidth(value: Int) {
        val v = value.coerceIn(0, 30)
        syncDanmakuState(_danmakuSettings.value.copy(strokeWidth = v))
        scope.launch { context.biliDataStore.edit { it[KEY_DM_STROKE] = v } }
    }

    fun setDanmakuFontWeight(value: Int) {
        val v = value.coerceIn(1, 9)
        syncDanmakuState(_danmakuSettings.value.copy(fontWeight = v))
        scope.launch { context.biliDataStore.edit { it[KEY_DM_WEIGHT] = v } }
    }

    fun setDanmakuLineHeight(value: Int) {
        val v = value.coerceIn(100, 200)
        syncDanmakuState(_danmakuSettings.value.copy(lineHeight = v))
        scope.launch { context.biliDataStore.edit { it[KEY_DM_LINE_HEIGHT] = v } }
    }

    fun resetDanmakuSettings() {
        val defaults = DanmakuSettings(enabled = _danmakuSettings.value.enabled)
        syncDanmakuState(defaults)
        scope.launch {
            context.biliDataStore.edit {
                it[KEY_DM_ALLOW_SCROLL] = defaults.allowScroll
                it[KEY_DM_ALLOW_TOP] = defaults.allowTop
                it[KEY_DM_ALLOW_BOTTOM] = defaults.allowBottom
                it[KEY_DM_ALLOW_COLORFUL] = defaults.allowColorful
                it[KEY_DM_ALLOW_SPECIAL] = defaults.allowSpecial
                it[KEY_DM_MERGE_DUP] = defaults.mergeDuplicates
                it[KEY_DM_MASSIVE] = defaults.massiveMode
                it[KEY_DANMAKU_AREA] = defaults.area
                it[KEY_DANMAKU_OPACITY] = defaults.opacity
                it[KEY_DANMAKU_FONT] = defaults.fontScale
                it[KEY_DANMAKU_FONT_FS] = defaults.fontScaleFullscreen
                it[KEY_DM_SPEED] = defaults.speed
                it[KEY_DM_STROKE] = defaults.strokeWidth
                it[KEY_DM_WEIGHT] = defaults.fontWeight
                it[KEY_DM_LINE_HEIGHT] = defaults.lineHeight
            }
        }
    }

    fun setDarkMode(mode: Int) {
        _darkMode.value = mode.coerceIn(0, 2)
        scope.launch { context.biliDataStore.edit { it[KEY_DARK_MODE] = _darkMode.value } }
    }

    fun setPureBlackMode(enabled: Boolean) {
        if (enabled == _pureBlackMode.value) return
        _pureBlackMode.value = enabled
        scope.launch { context.biliDataStore.edit { it[KEY_PURE_BLACK_MODE] = enabled } }
    }

    fun setBlurEffectsEnabled(enabled: Boolean) {
        if (enabled == _blurEffectsEnabled.value) return
        _blurEffectsEnabled.value = enabled
        KeyValueStore(context, "bilico").putBoolean(KEY_BLUR_EFFECTS_ENABLED.name, enabled)
        scope.launch { context.biliDataStore.edit { it[KEY_BLUR_EFFECTS_ENABLED] = enabled } }
    }

    fun setAllowLandscape(enabled: Boolean) {
        _allowLandscape.value = enabled
        KeyValueStore(context, "bilico").putBoolean(KEY_ALLOW_LANDSCAPE.name, enabled)
        scope.launch { context.biliDataStore.edit { it[KEY_ALLOW_LANDSCAPE] = enabled } }
    }

    fun setLandscapeAutoFullscreen(enabled: Boolean) {
        _landscapeAutoFullscreen.value = enabled
        KeyValueStore(context, "bilico").putBoolean(KEY_LANDSCAPE_AUTO_FULLSCREEN.name, enabled)
        scope.launch { context.biliDataStore.edit { it[KEY_LANDSCAPE_AUTO_FULLSCREEN] = enabled } }
    }

    fun setLandscapeSplitLayout(layout: LandscapeSplitLayout) {
        if (layout == _landscapeSplitLayout.value) return
        _landscapeSplitLayout.value = layout
        KeyValueStore(context, "bilico").putInt(KEY_LANDSCAPE_SPLIT_LAYOUT.name, layout.code)
        scope.launch { context.biliDataStore.edit { it[KEY_LANDSCAPE_SPLIT_LAYOUT] = layout.code } }
    }

    fun setPortraitVideoSplitLayout(layout: LandscapeSplitLayout) {
        if (layout == _portraitVideoSplitLayout.value) return
        _portraitVideoSplitLayout.value = layout
        KeyValueStore(context, "bilico").putInt(KEY_PORTRAIT_VIDEO_SPLIT_LAYOUT.name, layout.code)
        scope.launch { context.biliDataStore.edit { it[KEY_PORTRAIT_VIDEO_SPLIT_LAYOUT] = layout.code } }
    }

    fun setFoldableMode(enabled: Boolean) {
        _foldableMode.value = enabled
        KeyValueStore(context, "bilico").putBoolean(KEY_FOLDABLE_MODE.name, enabled)
        scope.launch { context.biliDataStore.edit { it[KEY_FOLDABLE_MODE] = enabled } }
    }

    fun setDuoVideoRailFullscreen(enabled: Boolean) {
        _duoVideoRailFullscreen.value = enabled
        KeyValueStore(context, "bilico").putBoolean(KEY_DUO_VIDEO_RAIL_FULLSCREEN.name, enabled)
        scope.launch { context.biliDataStore.edit { it[KEY_DUO_VIDEO_RAIL_FULLSCREEN] = enabled } }
    }

    fun setDuoVideoRailShare(enabled: Boolean) {
        _duoVideoRailShare.value = enabled
        KeyValueStore(context, "bilico").putBoolean(KEY_DUO_VIDEO_RAIL_SHARE.name, enabled)
        scope.launch { context.biliDataStore.edit { it[KEY_DUO_VIDEO_RAIL_SHARE] = enabled } }
    }

    fun setDuoVideoRailQueue(enabled: Boolean) {
        _duoVideoRailQueue.value = enabled
        KeyValueStore(context, "bilico").putBoolean(KEY_DUO_VIDEO_RAIL_QUEUE.name, enabled)
        scope.launch { context.biliDataStore.edit { it[KEY_DUO_VIDEO_RAIL_QUEUE] = enabled } }
    }

    fun setDuoVideoRailDownload(enabled: Boolean) {
        _duoVideoRailDownload.value = enabled
        KeyValueStore(context, "bilico").putBoolean(KEY_DUO_VIDEO_RAIL_DOWNLOAD.name, enabled)
        scope.launch { context.biliDataStore.edit { it[KEY_DUO_VIDEO_RAIL_DOWNLOAD] = enabled } }
    }

    fun setStatusBarPill(pill: StatusBarPillSettings, persist: Boolean = true) {
        val resolved = pill.clamped()
        _statusBarPill.value = resolved
        if (!persist) return
        scope.launch {
            context.biliDataStore.edit {
                it[KEY_STATUS_BAR_PILL_WIDTH] = resolved.widthDp
                it[KEY_STATUS_BAR_PILL_HEIGHT] = resolved.heightDp
                it[KEY_STATUS_BAR_PILL_CORNER_RADIUS] = resolved.cornerRadiusDp
                it[KEY_STATUS_BAR_PILL_END_INSET] = resolved.endInsetDp
                it[KEY_STATUS_BAR_PILL_TOP_OFFSET] = resolved.topOffsetDp
            }
        }
    }

    fun resetStatusBarPill() {
        setStatusBarPill(StatusBarPillSettings(), persist = true)
    }

    fun setAccentColor(argb: Int) {
        val normalized = normalizeAccentColor(argb)
        _accentColor.value = normalized
        scope.launch { context.biliDataStore.edit { it[KEY_ACCENT_COLOR] = normalized } }
    }

    fun setAccentHyperlink(enabled: Boolean) {
        _accentHyperlink.value = enabled
        scope.launch { context.biliDataStore.edit { it[KEY_ACCENT_HYPERLINK] = enabled } }
    }

    fun setMeIconColorMode(mode: Int) {
        val resolved = mode.coerceIn(0, 2)
        _meIconColorMode.value = resolved
        scope.launch { context.biliDataStore.edit { it[KEY_ME_ICON_COLOR_MODE] = resolved } }
    }

    private fun normalizeAccentColor(argb: Int): Int = when (argb) {
        0, 1 -> argb
        else -> argb or 0xFF000000.toInt()
    }

    fun setDefaultQuality(quality: Int) {
        val resolved = DefaultQuality.fromId(quality).id
        _defaultQuality.value = resolved
        scope.launch { context.biliDataStore.edit { it[KEY_QUALITY] = resolved } }
    }

    fun setSuperResolutionEnabled(enabled: Boolean) {
        val current = _superResolution.value
        val nextMode = if (enabled && current.mode == SuperResolutionMode.OFF) {
            SuperResolutionMode.EFFICIENCY
        } else {
            current.mode
        }
        _superResolution.value = current.copy(enabled = enabled, mode = nextMode)
        scope.launch {
            context.biliDataStore.edit {
                it[KEY_SUPER_RESOLUTION_ENABLED] = enabled
                it[KEY_SUPER_RESOLUTION_MODE] = nextMode.id
            }
        }
    }

    fun setSuperResolutionMode(mode: SuperResolutionMode) {
        _superResolution.value = _superResolution.value.copy(mode = mode)
        scope.launch { context.biliDataStore.edit { it[KEY_SUPER_RESOLUTION_MODE] = mode.id } }
    }

    fun setCdnOption(id: String) {
        val value = CdnOption.fromId(id).id
        _cdnOption.value = value
        scope.launch { context.biliDataStore.edit { it[KEY_CDN] = value } }
    }

    fun setLineSwitchHint(enabled: Boolean) {
        _lineSwitchHint.value = enabled
        scope.launch { context.biliDataStore.edit { it[KEY_LINE_SWITCH_HINT] = enabled } }
    }

    fun setFeedSource(mode: Int) {
        val resolved = mode.coerceIn(0, 1)
        _feedSource.value = resolved
        scope.launch { context.biliDataStore.edit { it[KEY_FEED_SOURCE] = resolved } }
    }

    fun setSearchHotGrid(grid: Boolean) {
        _searchHotGrid.value = grid
        scope.launch { context.biliDataStore.edit { it[KEY_SEARCH_HOT_GRID] = grid } }
    }

    fun setSearchResultGrid(grid: Boolean) {
        _searchResultGrid.value = grid
        scope.launch { context.biliDataStore.edit { it[KEY_SEARCH_RESULT_GRID] = grid } }
    }

    fun setSearchHideHot(hide: Boolean) {
        _searchHideHot.value = hide
        KeyValueStore(context, "bilico").putBoolean(KEY_SEARCH_HIDE_HOT.name, hide)
        scope.launch { context.biliDataStore.edit { it[KEY_SEARCH_HIDE_HOT] = hide } }
    }

    fun setSearchHideSuggest(hide: Boolean) {
        _searchHideSuggest.value = hide
        KeyValueStore(context, "bilico").putBoolean(KEY_SEARCH_HIDE_SUGGEST.name, hide)
        scope.launch { context.biliDataStore.edit { it[KEY_SEARCH_HIDE_SUGGEST] = hide } }
    }

    fun addSearchHistory(keyword: String) {
        val trimmed = keyword.trim()
        if (trimmed.isEmpty()) return
        _searchHistory.value = (listOf(trimmed) + _searchHistory.value.filterNot { it == trimmed })
            .take(HISTORY_LIMIT)
        persistHistory()
    }

    fun removeSearchHistory(keyword: String) {
        _searchHistory.value = _searchHistory.value.filterNot { it == keyword }
        persistHistory()
    }

    fun clearSearchHistory() {
        _searchHistory.value = emptyList()
        persistHistory()
    }

    private fun persistHistory() {
        val encoded = _searchHistory.value.joinToString("\u0001")
        scope.launch { context.biliDataStore.edit { it[KEY_SEARCH_HISTORY] = encoded } }
    }

    fun recordToyVisit(url: String, title: String) {
        if (!isToyGamePageUrl(url)) return
        val resolvedTitle = title.trim().takeIf {
            it.isNotBlank() && !it.startsWith("http") && !it.contains("bilibili.com/")
        } ?: toyGameIdentity(url).substringAfterLast('/')
        val entry = ToyGameEntry(url = url, title = resolvedTitle)
        val nextHistory = recordToyGameVisit(_toyGameHistory.value, entry)
        val identity = toyGameIdentity(url)
        val nextFavorites = _toyGameFavorites.value.map { favorite ->
            if (toyGameIdentity(favorite.url) == identity && favorite.title != resolvedTitle) {
                favorite.copy(url = url, title = resolvedTitle)
            } else {
                favorite
            }
        }
        if (nextHistory != _toyGameHistory.value || nextFavorites != _toyGameFavorites.value) {
            _toyGameHistory.value = nextHistory
            _toyGameFavorites.value = nextFavorites
            persistToyGameLists()
        }
    }

    fun toggleToyFavorite(entry: ToyGameEntry) {
        val updated = toggleToyGameFavorite(_toyGameFavorites.value, entry)
        if (updated == _toyGameFavorites.value) return
        _toyGameFavorites.value = updated
        persistToyGameLists()
    }

    fun removeToyHistory(url: String) {
        val updated = removeToyGameEntry(_toyGameHistory.value, url)
        if (updated == _toyGameHistory.value) return
        _toyGameHistory.value = updated
        persistToyGameLists()
    }

    fun clearToyHistory() {
        if (_toyGameHistory.value.isEmpty()) return
        _toyGameHistory.value = emptyList()
        persistToyGameLists()
    }

    fun removeToyFavorite(url: String) {
        val updated = removeToyGameEntry(_toyGameFavorites.value, url)
        if (updated == _toyGameFavorites.value) return
        _toyGameFavorites.value = updated
        persistToyGameLists()
    }

    private fun decodeToyGameEntries(raw: String?): List<ToyGameEntry> = raw
        ?.takeIf(String::isNotBlank)
        ?.let { encoded ->
            runCatching { toyGameEntriesJson.decodeFromString<List<ToyGameEntry>>(encoded) }
                .getOrDefault(emptyList())
        }
        .orEmpty()
        .filter { isToyGamePageUrl(it.url) }
        .distinctBy { toyGameIdentity(it.url) }
        .take(100)

    private fun persistToyGameLists() {
        scope.launch {
            val history = toyGameEntriesJson.encodeToString(_toyGameHistory.value)
            val favorites = toyGameEntriesJson.encodeToString(_toyGameFavorites.value)
            context.biliDataStore.edit {
                it[KEY_TOY_HISTORY] = history
                it[KEY_TOY_FAVORITES] = favorites
            }
        }
    }
}
