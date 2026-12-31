package erl.bilico.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.SingletonImageLoader
import erl.bilico.data.settings.MessageBadgeMode
import erl.bilico.data.settings.MessageUnreadCategory
import erl.bilico.data.settings.PinchReflowStyle
import erl.bilico.data.settings.SuperResolutionMode
import erl.bilico.data.settings.messageUnreadTypesSummary
import erl.bilico.data.util.Formatters
import erl.bilico.di.AppContainer
import erl.bilico.platform.LocalPlatformContext
import erl.bilico.platform.currentAppVersionName
import erl.bilico.ui.NavState
import erl.bilico.ui.Route
import io.github.suqi8.coui.kmp.basic.BasicComponent
import kotlinx.coroutines.launch

internal data class SettingsCategoryEntry(
    val key: String,
    val group: SettingsGroup,
)

@Stable
internal class SettingsHubState(
    val groups: List<SettingsGroupSection>,
    val categoryCardGroups: List<List<SettingsCategoryEntry>>,
    private val dialogsContent: @Composable () -> Unit,
) {
    fun categoryTitle(key: String): String =
        SettingsGroup.entries.firstOrNull { it.name.equals(key, ignoreCase = true) }?.title
            ?: groups.firstOrNull { it.headerGroupKey == key }?.let { it.group?.title ?: it.title }
            ?: "设置"

    fun sectionsForCategory(key: String): List<SettingsGroupSection> =
        groups.filter { it.headerGroupKey == key }

    @Composable
    fun Dialogs() {
        dialogsContent()
    }
}

@Composable
internal fun rememberSettingsHub(
    container: AppContainer,
    nav: NavState,
): SettingsHubState {
    val context = LocalPlatformContext.current
    val coilContext = coil3.compose.LocalPlatformContext.current
    val appVersionName = remember(context) { currentAppVersionName(context) }
    val scope = rememberCoroutineScope()

    val darkMode by container.settings.darkMode.collectAsStateWithLifecycle()
    val pureBlackMode by container.settings.pureBlackMode.collectAsStateWithLifecycle()
    val blurEffectsEnabled by container.settings.blurEffectsEnabled.collectAsStateWithLifecycle()
    val allowLandscape by container.settings.allowLandscape.collectAsStateWithLifecycle()
    val landscapeAutoFullscreen by container.settings.landscapeAutoFullscreen.collectAsStateWithLifecycle()
    val landscapeSplitLayout by container.settings.landscapeSplitLayout.collectAsStateWithLifecycle()
    val foldableMode by container.settings.foldableMode.collectAsStateWithLifecycle()
    val accentColor by container.settings.accentColor.collectAsStateWithLifecycle()
    val accentHyperlink by container.settings.accentHyperlink.collectAsStateWithLifecycle()
    val meIconColorMode by container.settings.meIconColorMode.collectAsStateWithLifecycle()
    val returnBounce by container.settings.returnBounce.collectAsStateWithLifecycle()
    val predictiveBackFollow by container.settings.predictiveBackFollow.collectAsStateWithLifecycle()
    val predictiveBackBackdropStyle by container.settings.predictiveBackBackdropStyle.collectAsStateWithLifecycle()
    val quality by container.settings.defaultQuality.collectAsStateWithLifecycle()
    val cdnOption by container.settings.cdnOption.collectAsStateWithLifecycle()
    val feedSource by container.settings.feedSource.collectAsStateWithLifecycle()
    val inAppBackgroundPlay by container.settings.inAppBackgroundPlay.collectAsStateWithLifecycle()
    val backgroundPlay by container.settings.backgroundPlay.collectAsStateWithLifecycle()
    val autoPip by container.settings.autoPip.collectAsStateWithLifecycle()
    val gestureHaptic by container.settings.gestureHaptic.collectAsStateWithLifecycle()
    val longPressSpeed by container.settings.longPressSpeed.collectAsStateWithLifecycle()
    val adjustableLongPressSpeed by container.settings.adjustableLongPressSpeed.collectAsStateWithLifecycle()
    val swipeDownLockLongPressSpeed by container.settings.swipeDownLockLongPressSpeed.collectAsStateWithLifecycle()
    val autoRotateMode by container.settings.autoRotateMode.collectAsStateWithLifecycle()
    val autoRotateAngleDegrees by container.settings.autoRotateAngleDegrees.collectAsStateWithLifecycle()
    val autoRotateDelayMs by container.settings.autoRotateDelayMs.collectAsStateWithLifecycle()
    val autoRotateIgnoreSystemLock by container.settings.autoRotateIgnoreSystemLock.collectAsStateWithLifecycle()
    val iosFullscreenMode by container.settings.iosFullscreenMode.collectAsStateWithLifecycle()
    val androidFullscreenMode by container.settings.androidFullscreenMode.collectAsStateWithLifecycle()
    val portraitFullscreen by container.settings.portraitFullscreen.collectAsStateWithLifecycle()
    val portraitVideoAutoExpand by container.settings.portraitVideoAutoExpand.collectAsStateWithLifecycle()
    val gestureVolBright by container.settings.gestureVolumeBrightness.collectAsStateWithLifecycle()
    val gestureStep by container.settings.gestureStep.collectAsStateWithLifecycle()
    val doubleTapSeek by container.settings.doubleTapSeek.collectAsStateWithLifecycle()
    val doubleTapSeekSeconds by container.settings.doubleTapSeekSeconds.collectAsStateWithLifecycle()
    val superResolution by container.settings.superResolution.collectAsStateWithLifecycle()
    val fullscreenGestureHint by container.settings.fullscreenGestureHint.collectAsStateWithLifecycle()
    val playerConicLight by container.settings.playerConicLight.collectAsStateWithLifecycle()
    val playerLoadingStyle by container.settings.playerLoadingStyle.collectAsStateWithLifecycle()
    val lineSwitchHint by container.settings.lineSwitchHint.collectAsStateWithLifecycle()
    val showVideoDislike by container.settings.showVideoDislike.collectAsStateWithLifecycle()
    val messageBadgeMode by container.settings.messageBadgeMode.collectAsStateWithLifecycle()
    val messageUnreadTypes by container.settings.messageUnreadTypes.collectAsStateWithLifecycle()
    val tripleLikeStyle by container.settings.tripleLikeStyle.collectAsStateWithLifecycle()
    val relatedVideoCardFrame by container.settings.relatedVideoCardFrame.collectAsStateWithLifecycle()
    val detailShowChapters by container.settings.detailShowChapters.collectAsStateWithLifecycle()
    val detailChapterThumbnails by container.settings.detailChapterThumbnails.collectAsStateWithLifecycle()
    val detailPartsLayout by container.settings.detailPartsLayout.collectAsStateWithLifecycle()
    val detailPartsDefaultExpanded by container.settings.detailPartsDefaultExpanded.collectAsStateWithLifecycle()
    val spaceLastPlayedLocateEnabled by container.settings.spaceLastPlayedLocateEnabled.collectAsStateWithLifecycle()
    val spaceLastPlayedCapsuleStyle by container.settings.spaceLastPlayedCapsuleStyle.collectAsStateWithLifecycle()
    val autoNextRecommendPopup by container.settings.autoNext.recommendPopup.collectAsStateWithLifecycle()
    val autoNextPopupIncludesSelections by container.settings.autoNext.popupIncludesSelections.collectAsStateWithLifecycle()
    val autoNextCountdownSec by container.settings.autoNext.countdownSeconds.collectAsStateWithLifecycle()
    val coverAspect by container.settings.feed.coverAspect.collectAsStateWithLifecycle()
    val feedColumns by container.settings.feed.columns.collectAsStateWithLifecycle()
    val feedTextScale by container.settings.feed.textScale.collectAsStateWithLifecycle()
    val dynamicColumns by container.settings.feed.dynamicColumns.collectAsStateWithLifecycle()
    val dynamicAutoPlay by container.settings.dynamicAutoPlay.collectAsStateWithLifecycle()
    val dynamicCards by container.settings.dynamicCards.state.collectAsStateWithLifecycle()
    val pinchReflowStyle by container.settings.feed.pinchReflowStyle.collectAsStateWithLifecycle()
    val feedRefreshCount by container.settings.feed.refreshCount.collectAsStateWithLifecycle()
    val feedRefreshOnLaunch by container.settings.feed.refreshOnLaunch.collectAsStateWithLifecycle()
    val searchHideHot by container.settings.searchHideHot.collectAsStateWithLifecycle()
    val searchHideSuggest by container.settings.searchHideSuggest.collectAsStateWithLifecycle()
    val searchHotGrid by container.settings.searchHotGrid.collectAsStateWithLifecycle()
    val searchResultGrid by container.settings.searchResultGrid.collectAsStateWithLifecycle()
    val homeTabsLayout by container.settings.feed.homeTabs.collectAsStateWithLifecycle()
    val homeTopBarShortcuts by container.settings.feed.homeTopBarShortcuts.collectAsStateWithLifecycle()
    val singleRowTopBar by container.settings.feed.singleRowTopBar.collectAsStateWithLifecycle()
    val rankingSectionStyle by container.settings.feed.rankingSectionStyle.collectAsStateWithLifecycle()
    val rankingSectionArrow by container.settings.feed.rankingSectionArrow.collectAsStateWithLifecycle()
    val topBarLayoutFullscreen by container.settings.playerTopBar.fullscreen.collectAsStateWithLifecycle()
    val topBarLayoutPortrait by container.settings.playerTopBar.portrait.collectAsStateWithLifecycle()
    val danmakuEnabled by container.settings.danmakuEnabled.collectAsStateWithLifecycle()
    val danmakuSettings by container.settings.danmakuSettings.collectAsStateWithLifecycle()
    val advancedPlusOne by container.settings.advancedPlusOne.collectAsStateWithLifecycle()
    val sponsorBlockEnabled by container.settings.sponsorBlockEnabled.collectAsStateWithLifecycle()
    val sponsorBadgeEnabled by container.settings.sponsorBadgeEnabled.collectAsStateWithLifecycle()
    val promotionBadgeEnabled by container.settings.promotionBadgeEnabled.collectAsStateWithLifecycle()
    val sponsorSkipMode by container.settings.sponsorSkipMode.collectAsStateWithLifecycle()
    val sponsorCategories by container.settings.sponsorCategories.collectAsStateWithLifecycle()
    val sponsorServerUrl by container.settings.sponsorServerUrl.collectAsStateWithLifecycle()
    val statsOverlayEnabled by container.settings.statsOverlay.enabled.collectAsStateWithLifecycle()
    val statsOverlayX by container.settings.statsOverlay.xFraction.collectAsStateWithLifecycle()
    val statsOverlayY by container.settings.statsOverlay.yFraction.collectAsStateWithLifecycle()
    val statsOverlayFields by container.settings.statsOverlay.visibleFields.collectAsStateWithLifecycle()
    val autoCheckUpdate by container.settings.autoCheckUpdate.collectAsStateWithLifecycle()
    val acceptPrerelease by container.settings.acceptPrerelease.collectAsStateWithLifecycle()
    val inAppUpdate by container.settings.inAppUpdate.collectAsStateWithLifecycle()
    val account by container.session.account.collectAsStateWithLifecycle()
    val sessions by container.session.sessions.collectAsStateWithLifecycle()
    val downloadTasks by container.downloads.tasks.collectAsStateWithLifecycle()
    val downloadBytes by container.downloads.totalCachedBytes.collectAsStateWithLifecycle()
    val backupUnlocked by container.settings.backupUnlocked.collectAsStateWithLifecycle()

    val backupActions = rememberLocalBackupActions(container)

    var pickAccentColor by remember { mutableStateOf(false) }
    var pickCdn by remember { mutableStateOf(false) }
    var showDanmakuSettings by remember { mutableStateOf(false) }
    var showTopBarSettings by remember { mutableStateOf(false) }
    var showHomeTabsSettings by remember { mutableStateOf(false) }
    var showHomeTopBarShortcuts by remember { mutableStateOf(false) }
    var showMessageUnreadTypes by remember { mutableStateOf(false) }
    var showSponsorCategories by remember { mutableStateOf(false) }
    var showSponsorServerDialog by remember { mutableStateOf(false) }
    var confirmLogout by remember { mutableStateOf(false) }
    var switchAccounts by remember { mutableStateOf(false) }
    var cacheCleared by remember { mutableIntStateOf(0) }

    val doneCount = remember(downloadTasks) { downloadTasks.count { it.isCompleted } }
    val activeCount = remember(downloadTasks) { downloadTasks.count { it.isActive } }
    val downloadSummary = when {
        activeCount > 0 -> "$activeCount 个下载中 · 占用 ${Formatters.formatFileSize(downloadBytes)}"
        doneCount > 0 -> "已缓存 $doneCount 个视频 · 占用 ${Formatters.formatFileSize(downloadBytes)}"
        else -> "暂无缓存视频"
    }
    val homeTabsSummary = homeTabsLayout.visibleTabs().joinToString(" · ") { it.label }
    val homeTopBarShortcutsSummary = homeTopBarShortcuts.summaryText()
    val cacheSummary = if (cacheCleared > 0) "已清除" else "只清本地图片，不影响账号"

    val groups = buildList {
        addAll(
            displaySettingsSections(
                darkMode = darkMode,
                pureBlackMode = pureBlackMode,
                blurEffectsEnabled = blurEffectsEnabled,
                allowLandscape = allowLandscape,
                landscapeAutoFullscreen = landscapeAutoFullscreen,
                landscapeSplitLayout = landscapeSplitLayout,
                foldableMode = foldableMode,
                accentColor = accentColor,
                accentHyperlink = accentHyperlink,
                meIconColorMode = meIconColorMode,
                coverAspect = coverAspect,
                feedColumns = feedColumns,
                feedTextScale = feedTextScale,
                dynamicColumns = dynamicColumns,
                dynamicAutoPlay = dynamicAutoPlay,
                dynamicCards = dynamicCards,
                feedRefreshCount = feedRefreshCount,
                feedRefreshOnLaunch = feedRefreshOnLaunch,
                searchHideHot = searchHideHot,
                searchHideSuggest = searchHideSuggest,
                searchHotGrid = searchHotGrid,
                searchResultGrid = searchResultGrid,
                homeTabsSummary = homeTabsSummary,
                homeTopBarShortcutsSummary = homeTopBarShortcutsSummary,
                singleRowTopBar = singleRowTopBar,
                rankingSectionStyle = rankingSectionStyle,
                rankingSectionArrow = rankingSectionArrow,
                showVideoDislike = showVideoDislike,
                messageBadgeMode = messageBadgeMode,
                messageUnreadTypesSummary = messageUnreadTypesSummary(messageUnreadTypes),
                tripleLikeStyle = tripleLikeStyle,
                relatedVideoCardFrame = relatedVideoCardFrame,
                detailShowChapters = detailShowChapters,
                detailChapterThumbnails = detailChapterThumbnails,
                detailPartsLayout = detailPartsLayout,
                detailPartsDefaultExpanded = detailPartsDefaultExpanded,
                spaceLastPlayedLocateEnabled = spaceLastPlayedLocateEnabled,
                spaceLastPlayedCapsuleStyle = spaceLastPlayedCapsuleStyle,
                returnBounce = returnBounce,
                predictiveBackFollow = predictiveBackFollow,
                predictiveBackBackdropStyle = predictiveBackBackdropStyle,
                onDarkModeChange = container.settings::setDarkMode,
                onPureBlackModeChange = container.settings::setPureBlackMode,
                onBlurEffectsEnabledChange = container.settings::setBlurEffectsEnabled,
                onOpenWideScreenSettings = { nav.push(Route.WideScreenSettings) },
                onPickAccentColor = { pickAccentColor = true },
                onAccentHyperlinkChange = container.settings::setAccentHyperlink,
                onMeIconColorModeChange = container.settings::setMeIconColorMode,
                onCoverAspectChange = container.settings.feed::setCoverAspect,
                onFeedColumnsChange = container.settings.feed::setColumns,
                onFeedTextScaleChange = container.settings.feed::setTextScale,
                onDynamicColumnsChange = container.settings.feed::setDynamicColumns,
                onDynamicAutoPlayChange = container.settings::setDynamicAutoPlay,
                onDynamicCardsEnabledChange = container.settings.dynamicCards::setEnabled,
                onDynamicCardKindChange = container.settings.dynamicCards::setKindEnabled,
                onFeedRefreshCountChange = container.settings.feed::setRefreshCount,
                onFeedRefreshOnLaunchChange = container.settings.feed::setRefreshOnLaunch,
                onSearchHideHotChange = container.settings::setSearchHideHot,
                onSearchHideSuggestChange = container.settings::setSearchHideSuggest,
                onSearchHotGridChange = container.settings::setSearchHotGrid,
                onSearchResultGridChange = container.settings::setSearchResultGrid,
                onOpenHomeTabs = { showHomeTabsSettings = true },
                onOpenHomeTopBarShortcuts = { showHomeTopBarShortcuts = true },
                onSingleRowTopBarChange = container.settings.feed::setSingleRowTopBar,
                onRankingSectionStyleChange = container.settings.feed::setRankingSectionStyle,
                onRankingSectionArrowChange = container.settings.feed::setRankingSectionArrow,
                onShowVideoDislikeChange = container.settings::setShowVideoDislike,
                onMessageBadgeModeChange = container.settings::setMessageBadgeMode,
                onOpenMessageUnreadTypes = { showMessageUnreadTypes = true },
                onTripleLikeStyleChange = container.settings::setTripleLikeStyle,
                onRelatedVideoCardFrameChange = container.settings::setRelatedVideoCardFrame,
                onDetailShowChaptersChange = container.settings::setDetailShowChapters,
                onDetailChapterThumbnailsChange = container.settings::setDetailChapterThumbnails,
                onDetailPartsLayoutChange = container.settings::setDetailPartsLayout,
                onDetailPartsDefaultExpandedChange = container.settings::setDetailPartsDefaultExpanded,
                onSpaceLastPlayedLocateEnabledChange = container.settings::setSpaceLastPlayedLocateEnabled,
                onSpaceLastPlayedCapsuleStyleChange = container.settings::setSpaceLastPlayedCapsuleStyle,
                onReturnBounceChange = container.settings::setReturnBounce,
                onPredictiveBackFollowChange = container.settings::setPredictiveBackFollow,
                onPredictiveBackBackdropStyleChange = container.settings::setPredictiveBackBackdropStyle,
            ),
        )
        addAll(
            playerSettingsSections(
                quality = quality,
                cdnOption = cdnOption,
                lineSwitchHint = lineSwitchHint,
                inAppBackgroundPlay = inAppBackgroundPlay,
                backgroundPlay = backgroundPlay,
                autoPip = autoPip,
                autoRotateMode = autoRotateMode,
                autoRotateAngleDegrees = autoRotateAngleDegrees,
                autoRotateDelayMs = autoRotateDelayMs,
                autoRotateIgnoreSystemLock = autoRotateIgnoreSystemLock,
                iosFullscreenMode = iosFullscreenMode,
                androidFullscreenMode = androidFullscreenMode,
                portraitFullscreen = portraitFullscreen,
                portraitVideoAutoExpand = portraitVideoAutoExpand,
                longPressSpeed = longPressSpeed,
                adjustableLongPressSpeed = adjustableLongPressSpeed,
                swipeDownLockLongPressSpeed = swipeDownLockLongPressSpeed,
                gestureVolBright = gestureVolBright,
                gestureStep = gestureStep,
                doubleTapSeek = doubleTapSeek,
                doubleTapSeekSeconds = doubleTapSeekSeconds,
                superResolutionEnabled = superResolution.enabled,
                superResolutionMode = superResolution.mode,
                fullscreenGestureHint = fullscreenGestureHint,
                gestureHaptic = gestureHaptic,
                playerConicLight = playerConicLight,
                playerLoadingStyle = playerLoadingStyle,
                statsOverlayEnabled = statsOverlayEnabled,
                statsOverlayX = statsOverlayX,
                statsOverlayY = statsOverlayY,
                statsOverlayVisibleCount = statsOverlayFields.size,
                autoNextRecommendPopup = autoNextRecommendPopup,
                autoNextPopupIncludesSelections = autoNextPopupIncludesSelections,
                autoNextCountdownSeconds = autoNextCountdownSec,
                onQualityChange = container.settings::setDefaultQuality,
                onPickCdn = { pickCdn = true },
                onLineSwitchHintChange = container.settings::setLineSwitchHint,
                onInAppBackgroundPlayChange = container.settings::setInAppBackgroundPlay,
                onBackgroundPlayChange = container.settings::setBackgroundPlay,
                onAutoPipChange = container.settings::setAutoPip,
                onAutoRotateModeChange = container.settings::setAutoRotateMode,
                onAutoRotateAngleDegreesChange = container.settings::setAutoRotateAngleDegrees,
                onAutoRotateDelayMsChange = container.settings::setAutoRotateDelayMs,
                onAutoRotateIgnoreSystemLockChange = container.settings::setAutoRotateIgnoreSystemLock,
                onIosFullscreenModeChange = container.settings::setIosFullscreenMode,
                onAndroidFullscreenModeChange = container.settings::setAndroidFullscreenMode,
                onPortraitFullscreenChange = container.settings::setPortraitFullscreen,
                onPortraitVideoAutoExpandChange = container.settings::setPortraitVideoAutoExpand,
                onLongPressSpeedChange = container.settings::setLongPressSpeed,
                onAdjustableLongPressSpeedChange = container.settings::setAdjustableLongPressSpeed,
                onSwipeDownLockLongPressSpeedChange = container.settings::setSwipeDownLockLongPressSpeed,
                onGestureVolBrightChange = container.settings::setGestureVolumeBrightness,
                onGestureStepCustomChange = container.settings::setGestureStepCustom,
                onGestureSeekModeChange = container.settings::setGestureSeekMode,
                onGestureSeekSecondsChange = container.settings::setGestureSeekSeconds,
                onGestureSeekPercentChange = container.settings::setGestureSeekPercent,
                onGestureVolumePercentChange = container.settings::setGestureVolumePercent,
                onGestureBrightnessPercentChange = container.settings::setGestureBrightnessPercent,
                onDoubleTapSeekChange = container.settings::setDoubleTapSeek,
                onDoubleTapSeekSecondsChange = container.settings::setDoubleTapSeekSeconds,
                onSuperResolutionEnabledChange = container.settings::setSuperResolutionEnabled,
                onSuperResolutionModeChange = container.settings::setSuperResolutionMode,
                onFullscreenGestureHintChange = container.settings::setFullscreenGestureHint,
                onGestureHapticChange = container.settings::setGestureHaptic,
                onOpenTopBarSettings = { showTopBarSettings = true },
                onOpenStatsOverlaySettings = { nav.push(Route.StatsOverlaySettings) },
                onPlayerConicLightChange = container.settings::setPlayerConicLight,
                onPlayerLoadingStyleChange = container.settings::setPlayerLoadingStyle,
                onAutoNextRecommendPopupChange = container.settings.autoNext::setRecommendPopup,
                onAutoNextPopupIncludesSelectionsChange = container.settings.autoNext::setPopupIncludesSelections,
                onAutoNextCountdownSecondsChange = container.settings.autoNext::setCountdownSeconds,
            ),
        )
        add(
            SettingsGroupSection(
                key = "sponsor",
                title = SettingsGroup.Sponsor.title,
                group = SettingsGroup.Sponsor,
                entries = sponsorSettingsEntries(
                    enabled = sponsorBlockEnabled,
                    skipMode = sponsorSkipMode,
                    skipModeOptions = SPONSOR_SKIP_MODES,
                    selectedCategoryCount = sponsorCategories.size,
                    serverUrl = sponsorServerUrl,
                    sponsorBadgeEnabled = sponsorBadgeEnabled,
                    promotionBadgeEnabled = promotionBadgeEnabled,
                    onEnabledChange = container.settings::setSponsorBlockEnabled,
                    onSkipModeChange = container.settings::setSponsorSkipMode,
                    onOpenCategories = { showSponsorCategories = true },
                    onOpenServerDialog = { showSponsorServerDialog = true },
                    onSponsorBadgeChange = container.settings::setSponsorBadgeEnabled,
                    onPromotionBadgeChange = container.settings::setPromotionBadgeEnabled,
                ),
            ),
        )
        add(
            SettingsGroupSection(
                key = "danmaku",
                title = SettingsGroup.Danmaku.title,
                group = SettingsGroup.Danmaku,
                entries = listOf(
                    SettingsEntry(
                        id = "danmaku",
                        title = "弹幕",
                        keywords = "开关 显示 隐藏",
                    ) { pos ->
                        SettingsSwitchRow(
                            checked = danmakuEnabled,
                            onCheckedChange = container.settings::setDanmakuEnabled,
                            title = "弹幕",
                            modifier = Modifier.testTag("settings_danmaku"),
                            cardListPosition = pos,
                        )
                    },
                    SettingsEntry(
                        id = "danmaku_detail",
                        title = "弹幕设置",
                        summary = "不透明度 · 字号 · 显示区域 · 类型屏蔽 · 速度",
                        keywords = "描边 字体 行高 合并 重复 彩色",
                    ) { pos ->
                        SettingsArrowRow(
                            title = "弹幕设置",
                            modifier = Modifier.testTag("settings_danmaku_detail"),
                            summary = "不透明度 · 字号 · 显示区域 · 类型屏蔽 · 速度",
                            cardListPosition = pos,
                            onClick = { showDanmakuSettings = true },
                        )
                    },
                    SettingsEntry(
                        id = "danmaku_advanced_plus_one",
                        title = "高级+1",
                        summary = "开启后，直播间点击弹幕时在 +1 右侧显示 @+1",
                        keywords = "直播 粉丝牌 +1",
                    ) { pos ->
                        SettingsSwitchRow(
                            checked = advancedPlusOne,
                            onCheckedChange = container.settings::setAdvancedPlusOne,
                            title = "高级+1",
                            summary = "开启后，直播间点击弹幕时在 +1 右侧显示 @+1",
                            modifier = Modifier.testTag("settings_danmaku_advanced_plus_one"),
                            cardListPosition = pos,
                        )
                    },
                ),
            ),
        )
        add(
            SettingsGroupSection(
                key = "block",
                title = SettingsGroup.Block.title,
                showDividers = true,
                group = SettingsGroup.Block,
                entries = listOf(
                    SettingsEntry(
                        id = "feed_source",
                        title = "推荐信息流来源",
                        summary = "切换首页推荐为 App 端或网页端；云端黑名单与「我不想看」偏好按当前账号同步",
                        keywords = "App 网页 推荐 接口",
                    ) { pos ->
                        SettingsDropdownRow(
                            items = FEED_SOURCE_OPTIONS,
                            selectedIndex = feedSource.coerceIn(0, FEED_SOURCE_OPTIONS.lastIndex),
                            title = "推荐信息流来源",
                            summary = "切换首页推荐为 App 端或网页端；云端黑名单与「我不想看」偏好按当前账号同步",
                            modifier = Modifier.testTag("settings_feed_source"),
                            cardListPosition = pos,
                            onSelectedIndexChange = { selected ->
                                if (selected != 0) {
                                    container.settings.setFeedSource(selected)
                                } else {
                                    scope.launch {
                                        val accessKey = container.session.readTokens().first
                                        if (accessKey.isNullOrBlank()) {
                                            nav.push(Route.AppLogin)
                                        } else {
                                            container.settings.setFeedSource(0)
                                        }
                                    }
                                }
                            },
                        )
                    },
                    SettingsEntry(
                        id = "block_manager",
                        title = "屏蔽管理",
                        summary = "关键词、UP 主、黑名单、视频与推荐过滤",
                        keywords = "正则 时长 播放量 点赞率 过滤",
                    ) { pos ->
                        SettingsArrowRow(
                            title = "屏蔽管理",
                            summary = "关键词、UP 主、黑名单、视频与推荐过滤",
                            cardListPosition = pos,
                            onClick = { nav.push(Route.BlockManager) },
                        )
                    },
                ),
            ),
        )
        add(
            SettingsGroupSection(
                key = "storage",
                title = SettingsGroup.Storage.title,
                showDividers = true,
                group = SettingsGroup.Storage,
                entries = listOf(
                    SettingsEntry(
                        id = "downloads",
                        title = "离线缓存",
                        summary = downloadSummary,
                        keywords = "下载 视频 空间 占用",
                    ) { pos ->
                        SettingsArrowRow(
                            title = "离线缓存",
                            modifier = Modifier.testTag("settings_downloads"),
                            summary = downloadSummary,
                            cardListPosition = pos,
                            onClick = { nav.push(Route.Downloads) },
                        )
                    },
                    SettingsEntry(
                        id = "cache",
                        title = "清除图片缓存",
                        summary = cacheSummary,
                        keywords = "清理 缓存 图片 磁盘 cache clear storage",
                    ) { pos ->
                        SettingsArrowRow(
                            title = "清除图片缓存",
                            modifier = Modifier.testTag("settings_cache"),
                            summary = cacheSummary,
                            cardListPosition = pos,
                            onClick = {
                                scope.launch {
                                    val loader = SingletonImageLoader.get(coilContext)
                                    loader.diskCache?.clear()
                                    loader.memoryCache?.clear()
                                    cacheCleared++
                                }
                            },
                        )
                    },
                ),
            ),
        )
        add(
            SettingsGroupSection(
                key = "update",
                title = SettingsGroup.Update.title,
                showDividers = true,
                group = SettingsGroup.Update,
                entries = updateSettingsEntries(
                    versionName = appVersionName,
                    checkingUpdate = container.updater.checkingUpdate,
                    autoCheckUpdate = autoCheckUpdate,
                    acceptPrerelease = acceptPrerelease,
                    inAppUpdate = inAppUpdate,
                    onCheckUpdate = { scope.launch { container.updater.checkUpdate(manual = true) } },
                    onOpenChangelog = { nav.push(Route.Update) },
                    onAutoCheckUpdateChange = container.settings::setAutoCheckUpdate,
                    onAcceptPrereleaseChange = container.settings::setAcceptPrerelease,
                    onInAppUpdateChange = container.settings::setInAppUpdate,
                ),
            ),
        )
        add(
            SettingsGroupSection(
                key = "about",
                title = SettingsGroup.About.title,
                group = SettingsGroup.About,
                entries = aboutSettingsEntries(
                    context = context,
                    versionName = appVersionName,
                    onOpenAbout = { nav.push(Route.About) },
                ),
            ),
        )
        add(
            SettingsGroupSection(
                key = "backup",
                title = SettingsGroup.Backup.title,
                showDividers = true,
                group = SettingsGroup.Backup,
                entries = buildList {
                    add(
                        SettingsEntry(
                            id = "export_preferences",
                            title = "导出本地数据",
                            summary = "仅包含设置偏好，不含登录数据",
                            keywords = "备份 迁移 导出 配置 设置 偏好 本地数据 export backup",
                        ) { pos ->
                            SettingsArrowRow(
                                title = "导出本地数据",
                                modifier = Modifier.testTag("settings_export_preferences"),
                                summary = "仅包含设置偏好，不含登录数据",
                                cardListPosition = pos,
                                onClick = backupActions.exportPreferences,
                            )
                        },
                    )
                    add(
                        SettingsEntry(
                            id = "import_preferences",
                            title = "导入本地数据",
                            summary = "从配置备份恢复设置偏好，不含登录数据",
                            keywords = "备份 迁移 导入 配置 设置 偏好 本地数据 import restore backup",
                        ) { pos ->
                            SettingsArrowRow(
                                title = "导入本地数据",
                                modifier = Modifier.testTag("settings_import_preferences"),
                                summary = "从配置备份恢复设置偏好，不含登录数据",
                                cardListPosition = pos,
                                onClick = backupActions.importPreferences,
                            )
                        },
                    )
                    if (backupUnlocked) {
                        add(
                            SettingsEntry(
                                id = "export_full_backup",
                                title = "导出完整配置",
                                summary = "包含设置偏好与登录凭据",
                                keywords = "备份 迁移 导出 账号 登录 凭证 全部数据 full backup export",
                            ) { pos ->
                                SettingsArrowRow(
                                    title = "导出完整配置",
                                    modifier = Modifier.testTag("settings_export_full_backup"),
                                    summary = "包含设置偏好与登录凭据",
                                    cardListPosition = pos,
                                    onClick = backupActions.exportFull,
                                )
                            },
                        )
                        add(
                            SettingsEntry(
                                id = "import_full_backup",
                                title = "导入完整配置",
                                summary = "从完整配置备份恢复设置偏好与登录状态",
                                keywords = "恢复 导入 备份 迁移 import restore backup",
                            ) { pos ->
                                SettingsArrowRow(
                                    title = "导入完整配置",
                                    modifier = Modifier.testTag("settings_import_full_backup"),
                                    summary = "从完整配置备份恢复设置偏好与登录状态",
                                    cardListPosition = pos,
                                    onClick = backupActions.requestImport,
                                )
                            },
                        )
                    }
                },
            ),
        )
        if (backupUnlocked) {
            add(
                SettingsGroupSection(
                    key = "lab",
                    title = SettingsGroup.Lab.title,
                    showDividers = true,
                    group = SettingsGroup.Lab,
                    entries = listOf(
                        SettingsEntry(
                            id = "lab_notice",
                            title = "实验室说明",
                            summary = LAB_DISCLAIMER_TEXT,
                            keywords = "实验室 说明 测试 实验 不维护 未知",
                        ) { pos ->
                            BasicComponent(
                                title = "实验室说明",
                                summary = LAB_DISCLAIMER_TEXT,
                                cardListPosition = pos,
                            )
                        },
                        SettingsEntry(
                            id = "lab_pinch_reflow_style",
                            title = "横屏双指缩放动效",
                            summary = pinchReflowStyle.summary,
                            keywords = "横屏 双指 缩放 捏合 列数 动效 动画 弹性 跟手 直线 实验室 测试 pinch zoom",
                        ) { pos ->
                            SettingsDropdownRow(
                                items = LAB_PINCH_STYLE_LABELS,
                                selectedIndex = LAB_PINCH_STYLE_OPTIONS.indexOf(pinchReflowStyle).coerceAtLeast(0),
                                title = "横屏双指缩放动效",
                                summary = pinchReflowStyle.summary,
                                modifier = Modifier.testTag("settings_lab_pinch_reflow_style"),
                                cardListPosition = pos,
                                onSelectedIndexChange = { index ->
                                    LAB_PINCH_STYLE_OPTIONS.getOrNull(index)
                                        ?.let(container.settings.feed::setPinchReflowStyle)
                                },
                            )
                        },
                    ),
                ),
            )
        }
        val accountEntries = accountSettingsEntries(
            account = account,
            sessions = sessions,
            onSwitchAccount = { switchAccounts = true },
            onLogout = { confirmLogout = true },
        )
        if (accountEntries.isNotEmpty()) {
            add(
                SettingsGroupSection(
                    key = "account",
                    title = SettingsGroup.Account.title,
                    group = SettingsGroup.Account,
                    entries = accountEntries,
                ),
            )
        }
    }

    val categoryCardGroups = buildList {
        add(
            listOf(
                SettingsCategoryEntry("display", SettingsGroup.Display),
                SettingsCategoryEntry("player", SettingsGroup.Player),
                SettingsCategoryEntry("danmaku", SettingsGroup.Danmaku),
                SettingsCategoryEntry("sponsor", SettingsGroup.Sponsor),
            ),
        )
        add(
            listOf(
                SettingsCategoryEntry("block", SettingsGroup.Block),
                SettingsCategoryEntry("storage", SettingsGroup.Storage),
            ),
        )
        add(
            buildList {
                add(SettingsCategoryEntry("update", SettingsGroup.Update))
                add(SettingsCategoryEntry("about", SettingsGroup.About))
                add(SettingsCategoryEntry("backup", SettingsGroup.Backup))
                if (backupUnlocked) {
                    add(SettingsCategoryEntry("lab", SettingsGroup.Lab))
                }
            },
        )
        if (account != null || sessions.isNotEmpty()) {
            add(listOf(SettingsCategoryEntry("account", SettingsGroup.Account)))
        }
    }

    return SettingsHubState(
        groups = groups,
        categoryCardGroups = categoryCardGroups,
        dialogsContent = {
            SettingsDialogsHost(
                container = container,
                nav = nav,
                darkMode = darkMode,
                accentColor = accentColor,
                cdnOption = cdnOption,
                danmakuSettings = danmakuSettings,
                topBarLayoutFullscreen = topBarLayoutFullscreen,
                topBarLayoutPortrait = topBarLayoutPortrait,
                homeTabsLayout = homeTabsLayout,
                homeTopBarShortcuts = homeTopBarShortcuts,
                sponsorCategories = sponsorCategories,
                sponsorServerUrl = sponsorServerUrl,
                account = account,
                sessions = sessions,
                pickAccentColor = pickAccentColor,
                pickCdn = pickCdn,
                showDanmakuSettings = showDanmakuSettings,
                showTopBarSettings = showTopBarSettings,
                showHomeTabsSettings = showHomeTabsSettings,
                showHomeTopBarShortcuts = showHomeTopBarShortcuts,
                messageUnreadTypes = messageUnreadTypes,
                showMessageUnreadTypes = showMessageUnreadTypes,
                showSponsorCategories = showSponsorCategories,
                showSponsorServerDialog = showSponsorServerDialog,
                switchAccounts = switchAccounts,
                confirmLogout = confirmLogout,
                onDismissAccentColor = { pickAccentColor = false },
                onDismissCdn = { pickCdn = false },
                onDismissDanmaku = { showDanmakuSettings = false },
                onDismissTopBar = { showTopBarSettings = false },
                onDismissHomeTabs = { showHomeTabsSettings = false },
                onDismissHomeTopBarShortcuts = { showHomeTopBarShortcuts = false },
                onDismissMessageUnreadTypes = { showMessageUnreadTypes = false },
                onDismissSponsorCategories = { showSponsorCategories = false },
                onDismissSponsorServerDialog = { showSponsorServerDialog = false },
                onDismissSwitchAccounts = { switchAccounts = false },
                onDismissLogout = { confirmLogout = false },
            )
            backupActions.Dialogs()
        },
    )
}

private val FEED_SOURCE_OPTIONS = listOf("App 端推荐", "网页端推荐")
private val SPONSOR_SKIP_MODES = listOf("自动跳过", "手动提示", "仅标记片段")
private const val LAB_DISCLAIMER_TEXT =
    "这里存放的是一些不维护、有疑惑或尚未决定的功能，大概率是不维护或者用来测试的。"
private val LAB_PINCH_STYLE_OPTIONS = listOf(
    PinchReflowStyle.COLOROS_GALLERY,
    PinchReflowStyle.FOCAL_CONTINUOUS,
    PinchReflowStyle.DOKAR3_CONTINUOUS,
    PinchReflowStyle.ALDEFY_BREATH,
    PinchReflowStyle.UIKIT_TRANSITION,
    PinchReflowStyle.CLASSIC_BOUNCE,
    PinchReflowStyle.GENTLE_ELASTIC,
    PinchReflowStyle.MICRO_SYNC,
    PinchReflowStyle.LINEAR_NO_BOUNCE,
)
private val LAB_PINCH_STYLE_LABELS = LAB_PINCH_STYLE_OPTIONS.map { style ->
    if (style == PinchReflowStyle.COLOROS_GALLERY) "${style.label}（默认）" else style.label
}
