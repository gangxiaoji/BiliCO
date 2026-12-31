package erl.bilico.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import erl.bilico.data.model.DynamicCommonCardKind
import erl.bilico.data.settings.CoverAspect
import erl.bilico.data.settings.DetailPartsLayout
import erl.bilico.data.settings.DynamicAutoPlayMode
import erl.bilico.data.settings.DynamicCardDisplaySettings
import erl.bilico.data.settings.TripleLikeStyle
import erl.bilico.data.settings.FeedPreferences
import erl.bilico.data.settings.LandscapeSplitLayout
import erl.bilico.data.settings.MessageBadgeMode
import erl.bilico.data.settings.MessageUnreadCategory
import erl.bilico.data.settings.PredictiveBackBackdropStyle
import erl.bilico.data.settings.RankingSectionStyle
import erl.bilico.data.settings.SpaceLastPlayedCapsuleStyle
import erl.bilico.feature.video.rememberDraftIntSliderState
import erl.bilico.ui.accentColorSummary
import io.github.suqi8.coui.kmp.theme.COUITheme
import kotlin.math.roundToInt

/** 设置页「显示」分组条目，包含主题配色、信息流排版与页面返回动效。 */
internal fun displaySettingsSections(
    darkMode: Int,
    pureBlackMode: Boolean,
    blurEffectsEnabled: Boolean,
    allowLandscape: Boolean,
    landscapeAutoFullscreen: Boolean,
    landscapeSplitLayout: LandscapeSplitLayout,
    foldableMode: Boolean,
    accentColor: Int,
    accentHyperlink: Boolean,
    meIconColorMode: Int,
    coverAspect: CoverAspect,
    feedColumns: Int,
    feedTextScale: Float,
    dynamicColumns: Int,
    dynamicAutoPlay: DynamicAutoPlayMode,
    dynamicCards: DynamicCardDisplaySettings,
    feedRefreshCount: Int,
    feedRefreshOnLaunch: Boolean,
    searchHideHot: Boolean,
    searchHideSuggest: Boolean,
    searchHotGrid: Boolean,
    searchResultGrid: Boolean,
    homeTabsSummary: String,
    homeTopBarShortcutsSummary: String,
    singleRowTopBar: Boolean,
    rankingSectionStyle: RankingSectionStyle,
    rankingSectionArrow: Boolean,
    showVideoDislike: Boolean,
    messageBadgeMode: MessageBadgeMode,
    messageUnreadTypesSummary: String,
    tripleLikeStyle: TripleLikeStyle,
    relatedVideoCardFrame: Boolean,
    detailShowChapters: Boolean,
    detailChapterThumbnails: Boolean,
    detailPartsLayout: DetailPartsLayout,
    detailPartsDefaultExpanded: Boolean,
    spaceLastPlayedLocateEnabled: Boolean,
    spaceLastPlayedCapsuleStyle: SpaceLastPlayedCapsuleStyle,
    returnBounce: Boolean,
    predictiveBackFollow: Boolean,
    predictiveBackBackdropStyle: PredictiveBackBackdropStyle,
    onDarkModeChange: (Int) -> Unit,
    onPureBlackModeChange: (Boolean) -> Unit,
    onBlurEffectsEnabledChange: (Boolean) -> Unit,
    onOpenWideScreenSettings: () -> Unit,
    onPickAccentColor: () -> Unit,
    onAccentHyperlinkChange: (Boolean) -> Unit,
    onMeIconColorModeChange: (Int) -> Unit,
    onCoverAspectChange: (CoverAspect) -> Unit,
    onFeedColumnsChange: (Int) -> Unit,
    onFeedTextScaleChange: (Float) -> Unit,
    onDynamicColumnsChange: (Int) -> Unit,
    onDynamicAutoPlayChange: (DynamicAutoPlayMode) -> Unit,
    onDynamicCardsEnabledChange: (Boolean) -> Unit,
    onDynamicCardKindChange: (DynamicCommonCardKind, Boolean) -> Unit,
    onFeedRefreshCountChange: (Int) -> Unit,
    onFeedRefreshOnLaunchChange: (Boolean) -> Unit,
    onSearchHideHotChange: (Boolean) -> Unit,
    onSearchHideSuggestChange: (Boolean) -> Unit,
    onSearchHotGridChange: (Boolean) -> Unit,
    onSearchResultGridChange: (Boolean) -> Unit,
    onOpenHomeTabs: () -> Unit,
    onOpenHomeTopBarShortcuts: () -> Unit,
    onSingleRowTopBarChange: (Boolean) -> Unit,
    onRankingSectionStyleChange: (RankingSectionStyle) -> Unit,
    onRankingSectionArrowChange: (Boolean) -> Unit,
    onShowVideoDislikeChange: (Boolean) -> Unit,
    onMessageBadgeModeChange: (MessageBadgeMode) -> Unit,
    onOpenMessageUnreadTypes: () -> Unit,
    onTripleLikeStyleChange: (TripleLikeStyle) -> Unit,
    onRelatedVideoCardFrameChange: (Boolean) -> Unit,
    onDetailShowChaptersChange: (Boolean) -> Unit,
    onDetailChapterThumbnailsChange: (Boolean) -> Unit,
    onDetailPartsLayoutChange: (DetailPartsLayout) -> Unit,
    onDetailPartsDefaultExpandedChange: (Boolean) -> Unit,
    onSpaceLastPlayedLocateEnabledChange: (Boolean) -> Unit,
    onSpaceLastPlayedCapsuleStyleChange: (SpaceLastPlayedCapsuleStyle) -> Unit,
    onReturnBounceChange: (Boolean) -> Unit,
    onPredictiveBackFollowChange: (Boolean) -> Unit,
    onPredictiveBackBackdropStyleChange: (PredictiveBackBackdropStyle) -> Unit,
): List<SettingsGroupSection> {
    val accentSummary = accentColorSummary(accentColor)
    val wideScreenSummary = buildList {
        if (allowLandscape) add("非视频页面横屏")
        if (landscapeAutoFullscreen) add("横屏自动全屏") else add(landscapeSplitLayout.label)
        if (foldableMode) add("折叠屏模式")
    }.joinToString(" · ").ifEmpty { "全部关闭" }
    val appearanceEntries = listOf(
        SettingsEntry(
            id = "dark",
            title = "深色模式",
            keywords = "暗黑 浅色 夜间 跟随系统 主题 dark night light mode",
        ) { pos ->
            SettingsDropdownRow(
                items = DARK_MODE_OPTIONS,
                selectedIndex = darkMode.coerceIn(0, DARK_MODE_OPTIONS.lastIndex),
                title = "深色模式",
                modifier = Modifier.testTag("settings_dark"),
                cardListPosition = pos,
                onSelectedIndexChange = onDarkModeChange,
            )
        },
        SettingsEntry(
            id = "pure_black",
            title = "纯黑模式",
            summary = "深色模式下把页面背景换成纯黑，不使用灰色；卡片、胶囊与弹窗等其他元素保持不变",
            keywords = "黑屏 纯黑 黑色 背景 OLED 省电 深色 夜间 pure black amoled",
        ) { pos ->
            SettingsSwitchRow(
                checked = pureBlackMode,
                onCheckedChange = onPureBlackModeChange,
                title = "纯黑模式",
                summary = "深色模式下把页面背景换成纯黑，不使用灰色；卡片、胶囊与弹窗等其他元素保持不变",
                modifier = Modifier.testTag("settings_pure_black"),
                cardListPosition = pos,
            )
        },
        SettingsEntry(
            id = "blur_effects_enabled",
            title = "高阶材质",
            summary = "开启模糊与透明材质效果；关闭后全部使用纯色实心显示，可降低性能开销与功耗",
            keywords = "高阶材质 材质 玻璃 毛玻璃 模糊 透明 特效 实心 性能 功耗 流畅 blur glass",
        ) { pos ->
            SettingsSwitchRow(
                checked = blurEffectsEnabled,
                onCheckedChange = onBlurEffectsEnabledChange,
                title = "高阶材质",
                summary = "开启模糊与透明材质效果；关闭后全部使用纯色实心显示，可降低性能开销与功耗",
                modifier = Modifier.testTag("settings_blur_effects_enabled"),
                cardListPosition = pos,
            )
        },
        SettingsEntry(
            id = "wide_screen",
            title = "宽屏模式",
            summary = wideScreenSummary,
            keywords = "横屏 竖屏 旋转 方向 平板 折叠屏 展开 自动全屏 分栏 列数 宽屏 双指 缩放 切换模式 单次切换 连续切换 灵敏度 状态栏 胶囊 WiFi 电量 位置 高度 宽度 landscape portrait foldable pinch zoom",
        ) { pos ->
            SettingsArrowRow(
                title = "宽屏模式",
                summary = wideScreenSummary,
                modifier = Modifier.testTag("settings_wide_screen"),
                cardListPosition = pos,
                onClick = onOpenWideScreenSettings,
            )
        },
        SettingsEntry(
            id = "accent_color",
            title = "主题色",
            summary = accentSummary,
            keywords = "强调色 颜色 配色 Jeb 粉色 彩虹 自定义 theme accent color rainbow",
        ) { pos ->
            SettingsArrowRow(
                title = "主题色",
                summary = accentSummary,
                endActions = {
                    Box(
                        Modifier
                            .padding(end = 6.dp)
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(COUITheme.colorScheme.primary)
                            .border(1.dp, COUITheme.colorScheme.outline, CircleShape),
                    )
                },
                modifier = Modifier.testTag("settings_accent_color"),
                cardListPosition = pos,
                onClick = onPickAccentColor,
            )
        },
        SettingsEntry(
            id = "accent_hyperlink",
            title = "超链接应用主题色",
            summary = "将强调色应用到话题、@提及、网址与回复链接等文本",
            keywords = "强调色 话题 @ 链接 颜色 评论 动态 link url topic mention",
        ) { pos ->
            SettingsSwitchRow(
                checked = accentHyperlink,
                onCheckedChange = onAccentHyperlinkChange,
                title = "超链接应用主题色",
                summary = "将强调色应用到话题、@提及、网址与回复链接等文本",
                modifier = Modifier.testTag("settings_accent_hyperlink"),
                cardListPosition = pos,
            )
        },
        SettingsEntry(
            id = "me_icon_color_mode",
            title = "「我的」页图标颜色",
            summary = "切换「我的」页面各入口左侧图标的配色方案",
            keywords = "彩色 黑白 强调色 ColorOS 图标 主题色 icon color",
        ) { pos ->
            SettingsDropdownRow(
                items = ME_ICON_COLOR_OPTIONS,
                selectedIndex = meIconColorMode.coerceIn(0, ME_ICON_COLOR_OPTIONS.lastIndex),
                title = "「我的」页图标颜色",
                summary = "切换「我的」页面各入口左侧图标的配色方案",
                modifier = Modifier.testTag("settings_me_icon_color_mode"),
                cardListPosition = pos,
                onSelectedIndexChange = onMeIconColorModeChange,
            )
        },
    )
    val feedEntries = listOf(
        SettingsEntry(
            id = "cover_aspect",
            title = "封面比例",
            summary = "推荐流卡片的封面裁切比例",
            keywords = "16:9 4:3 推荐 封面 裁切",
        ) { pos ->
            SettingsDropdownRow(
                items = COVER_ASPECT_OPTIONS,
                selectedIndex = coverAspect.code.coerceIn(0, COVER_ASPECT_OPTIONS.lastIndex),
                title = "封面比例",
                summary = "推荐流卡片的封面裁切比例",
                modifier = Modifier.testTag("settings_cover_aspect"),
                cardListPosition = pos,
                onSelectedIndexChange = { index -> onCoverAspectChange(CoverAspect.fromCode(index)) },
            )
        },
        SettingsEntry(
            id = "feed_columns",
            title = "推荐列数",
            summary = "推荐页面每行显示的视频列数",
            keywords = "单列 双列 首页 排版 网格",
        ) { pos ->
            val sliderState = rememberDraftIntSliderState(
                feedColumns.coerceIn(FeedPreferences.MIN_COLUMNS, FeedPreferences.MAX_COLUMNS),
            )
            SettingsSliderRow(
                value = sliderState.draftValue,
                onValueChange = { sliderState.draftValue = it },
                onValueChangeFinished = { sliderState.commit(onFeedColumnsChange) },
                title = "推荐列数",
                summary = "推荐页面每行显示的视频列数",
                valueText = "${sliderState.roundedInt} 列",
                valueRange = FeedPreferences.MIN_COLUMNS.toFloat()..FeedPreferences.MAX_COLUMNS.toFloat(),
                steps = FeedPreferences.MAX_COLUMNS - FeedPreferences.MIN_COLUMNS - 1,
                modifier = Modifier.testTag("settings_feed_columns"),
                cardListPosition = pos,
            )
        },
        SettingsEntry(
            id = "dynamic_columns",
            title = "动态列数",
            summary = "动态页面每行显示的动态列数",
            keywords = "动态 单列 双列 瀑布流 排版 网格",
        ) { pos ->
            val sliderState = rememberDraftIntSliderState(
                dynamicColumns.coerceIn(FeedPreferences.MIN_COLUMNS, FeedPreferences.MAX_COLUMNS),
            )
            SettingsSliderRow(
                value = sliderState.draftValue,
                onValueChange = { sliderState.draftValue = it },
                onValueChangeFinished = { sliderState.commit(onDynamicColumnsChange) },
                title = "动态列数",
                summary = "动态页面每行显示的动态列数",
                valueText = "${sliderState.roundedInt} 列",
                valueRange = FeedPreferences.MIN_COLUMNS.toFloat()..FeedPreferences.MAX_COLUMNS.toFloat(),
                steps = FeedPreferences.MAX_COLUMNS - FeedPreferences.MIN_COLUMNS - 1,
                modifier = Modifier.testTag("settings_dynamic_columns"),
                cardListPosition = pos,
            )
        },
        SettingsEntry(
            id = "dynamic_auto_play",
            title = "动态自动播放",
            summary = "滑到视野焦点的视频与直播自动静音播放",
            keywords = "动态 视频 直播 自动播放 视线 焦点 预览 静音 WiFi 流量",
        ) { pos ->
            SettingsDropdownRow(
                items = DYNAMIC_AUTO_PLAY_OPTIONS,
                selectedIndex = dynamicAutoPlay.code.coerceIn(0, DYNAMIC_AUTO_PLAY_OPTIONS.lastIndex),
                title = "动态自动播放",
                summary = "滑到视野焦点的视频与直播自动静音播放",
                modifier = Modifier.testTag("settings_dynamic_auto_play"),
                cardListPosition = pos,
                onSelectedIndexChange = { index ->
                    onDynamicAutoPlayChange(DynamicAutoPlayMode.fromCode(index))
                },
            )
        },
        SettingsEntry(
            id = "dynamic_cards_enabled",
            title = "显示动态卡片",
            summary = "显示预约、活动、游戏等附加卡片",
            keywords = "动态 卡片 预约 活动 游戏 番剧 影视 视频 链接 隐藏 显示",
        ) { pos ->
            SettingsSwitchRow(
                checked = dynamicCards.enabled,
                onCheckedChange = onDynamicCardsEnabledChange,
                title = "显示动态卡片",
                summary = "显示预约、活动、游戏等附加卡片",
                modifier = Modifier.testTag("settings_dynamic_cards_enabled"),
                cardListPosition = pos,
            )
        },
        *DynamicCommonCardKind.entries.map { kind ->
            SettingsEntry(
                id = "dynamic_cards_${kind.name.lowercase()}",
                title = kind.label,
                summary = kind.summary,
                keywords = "动态 卡片 ${kind.label} ${kind.summary}",
                visible = dynamicCards.enabled,
            ) { pos ->
                SettingsSwitchRow(
                    checked = dynamicCards.isKindEnabled(kind),
                    onCheckedChange = { checked -> onDynamicCardKindChange(kind, checked) },
                    title = kind.label,
                    summary = kind.summary,
                    modifier = Modifier.testTag("settings_dynamic_cards_${kind.name.lowercase()}"),
                    cardListPosition = pos,
                )
            }
        }.toTypedArray(),
        SettingsEntry(
            id = "feed_text_scale",
            title = "推荐首页字体大小",
            summary = "只调整推荐页面视频卡片的标题、UP 主和数据字体",
            keywords = "推荐 首页 字体 大小 文字 放大 平板 iPad",
        ) { pos ->
            val minPercent = (FeedPreferences.MIN_TEXT_SCALE * 100f).roundToInt()
            val maxPercent = (FeedPreferences.MAX_TEXT_SCALE * 100f).roundToInt()
            val stepCount = (maxPercent - minPercent) / FEED_TEXT_SCALE_STEP_PERCENT
            val initialStep = (
                (feedTextScale.coerceIn(FeedPreferences.MIN_TEXT_SCALE, FeedPreferences.MAX_TEXT_SCALE) * 100f -
                    minPercent) / FEED_TEXT_SCALE_STEP_PERCENT
                ).roundToInt().coerceIn(0, stepCount)
            val sliderState = rememberDraftIntSliderState(initialStep)
            val previewPercent = (minPercent + sliderState.roundedInt * FEED_TEXT_SCALE_STEP_PERCENT)
                .coerceIn(minPercent, maxPercent)
            SettingsSliderRow(
                value = sliderState.draftValue,
                onValueChange = { sliderState.draftValue = it },
                onValueChangeFinished = {
                    sliderState.commit { step ->
                        val percent = (minPercent + step * FEED_TEXT_SCALE_STEP_PERCENT)
                            .coerceIn(minPercent, maxPercent)
                        onFeedTextScaleChange(percent / 100f)
                    }
                },
                title = "推荐首页字体大小",
                summary = "只调整推荐页面视频卡片的标题、UP 主和数据字体",
                valueText = "${previewPercent}%",
                valueRange = 0f..stepCount.toFloat(),
                steps = (stepCount - 1).coerceAtLeast(0),
                modifier = Modifier.testTag("settings_feed_text_scale"),
                cardListPosition = pos,
            )
        },
        SettingsEntry(
            id = "search_hide_hot",
            title = "隐藏热搜",
            summary = "开启后搜索页不显示热搜榜，也不再请求热搜",
            keywords = "搜索 热搜 隐藏 关闭 榜单 发现 推荐 search hot trending",
        ) { pos ->
            SettingsSwitchRow(
                checked = searchHideHot,
                onCheckedChange = onSearchHideHotChange,
                title = "隐藏热搜",
                summary = "开启后搜索页不显示热搜榜，也不再请求热搜",
                modifier = Modifier.testTag("settings_search_hide_hot"),
                cardListPosition = pos,
            )
        },
        SettingsEntry(
            id = "search_hot_grid",
            title = "热搜网格布局",
            summary = "搜索框下的热搜词条以双列网格显示，关闭后为单列排布",
            keywords = "搜索 热搜 词条 网格 列表 双列 单列 排版",
            visible = !searchHideHot,
        ) { pos ->
            SettingsSwitchRow(
                checked = searchHotGrid,
                onCheckedChange = onSearchHotGridChange,
                title = "热搜网格布局",
                summary = "搜索框下的热搜词条以双列网格显示，关闭后为单列排布",
                modifier = Modifier.testTag("settings_search_hot_grid"),
                cardListPosition = pos,
            )
        },
        SettingsEntry(
            id = "search_hide_suggest",
            title = "隐藏搜索建议",
            summary = "开启后输入关键词时不显示联想建议，也不再请求建议",
            keywords = "搜索 建议 联想 提示 隐藏 关闭 search suggest",
        ) { pos ->
            SettingsSwitchRow(
                checked = searchHideSuggest,
                onCheckedChange = onSearchHideSuggestChange,
                title = "隐藏搜索建议",
                summary = "开启后输入关键词时不显示联想建议，也不再请求建议",
                modifier = Modifier.testTag("settings_search_hide_suggest"),
                cardListPosition = pos,
            )
        },
        SettingsEntry(
            id = "search_result_grid",
            title = "搜索结果网格布局",
            summary = "搜索视频结果以双列网格显示，也可在搜索结果页随时切换",
            keywords = "搜索 结果 视频 网格 列表 双列 单列 排版",
        ) { pos ->
            SettingsSwitchRow(
                checked = searchResultGrid,
                onCheckedChange = onSearchResultGridChange,
                title = "搜索结果网格布局",
                summary = "搜索视频结果以双列网格显示，也可在搜索结果页随时切换",
                modifier = Modifier.testTag("settings_search_result_grid"),
                cardListPosition = pos,
            )
        },
        SettingsEntry(
            id = "feed_refresh_count",
            title = "下拉刷新数量",
            summary = "每次下拉刷新推荐流时拉取的视频数",
            keywords = "推荐 数量 刷新",
        ) { pos ->
            val stepCount = (FeedPreferences.MAX_REFRESH_COUNT - FeedPreferences.MIN_REFRESH_COUNT) /
                FEED_REFRESH_COUNT_STEP
            val initialStep = (
                (feedRefreshCount.coerceIn(FeedPreferences.MIN_REFRESH_COUNT, FeedPreferences.MAX_REFRESH_COUNT) -
                    FeedPreferences.MIN_REFRESH_COUNT).toFloat() / FEED_REFRESH_COUNT_STEP
                ).roundToInt().coerceIn(0, stepCount)
            val sliderState = rememberDraftIntSliderState(initialStep)
            val previewCount = (FeedPreferences.MIN_REFRESH_COUNT + sliderState.roundedInt * FEED_REFRESH_COUNT_STEP)
                .coerceIn(FeedPreferences.MIN_REFRESH_COUNT, FeedPreferences.MAX_REFRESH_COUNT)
            SettingsSliderRow(
                value = sliderState.draftValue,
                onValueChange = { sliderState.draftValue = it },
                onValueChangeFinished = {
                    sliderState.commit { step ->
                        val count = (FeedPreferences.MIN_REFRESH_COUNT + step * FEED_REFRESH_COUNT_STEP)
                            .coerceIn(FeedPreferences.MIN_REFRESH_COUNT, FeedPreferences.MAX_REFRESH_COUNT)
                        onFeedRefreshCountChange(count)
                    }
                },
                title = "下拉刷新数量",
                summary = "每次下拉刷新推荐流时拉取的视频数",
                valueText = "${previewCount} 个",
                valueRange = 0f..stepCount.toFloat(),
                steps = (stepCount - 1).coerceAtLeast(0),
                modifier = Modifier.testTag("settings_feed_refresh_count"),
                cardListPosition = pos,
            )
        },
        SettingsEntry(
            id = "feed_refresh_on_launch",
            title = "启动时刷新推荐",
            summary = "关闭后打开 App 先显示上次的推荐，需要新内容时手动下拉刷新",
            keywords = "首页 推荐 缓存 启动 自动刷新 下拉",
        ) { pos ->
            SettingsSwitchRow(
                checked = feedRefreshOnLaunch,
                onCheckedChange = onFeedRefreshOnLaunchChange,
                title = "启动时刷新推荐",
                summary = "关闭后打开 App 先显示上次的推荐，需要新内容时手动下拉刷新",
                modifier = Modifier.testTag("settings_feed_refresh_on_launch"),
                cardListPosition = pos,
            )
        },
        SettingsEntry(
            id = "home_tabs",
            title = "首页分类",
            summary = homeTabsSummary,
            keywords = "标签 排序 关注 热门 排行 番剧 影视 直播",
        ) { pos ->
            SettingsArrowRow(
                title = "首页分类",
                summary = homeTabsSummary,
                modifier = Modifier.testTag("settings_home_tabs"),
                cardListPosition = pos,
                onClick = onOpenHomeTabs,
            )
        },
        SettingsEntry(
            id = "home_top_bar_shortcuts",
            title = "首页顶栏快捷入口",
            summary = homeTopBarShortcutsSummary,
            keywords = "首页 顶栏 快捷 入口 图标 左侧 右侧 头像 搜索 消息 历史 收藏 稍后再看 缓存 设置",
        ) { pos ->
            SettingsArrowRow(
                title = "首页顶栏快捷入口",
                summary = homeTopBarShortcutsSummary,
                modifier = Modifier.testTag("settings_home_top_bar_shortcuts"),
                cardListPosition = pos,
                onClick = onOpenHomeTopBarShortcuts,
            )
        },
        SettingsEntry(
            id = "single_row_top_bar",
            title = "首页顶栏单行显示",
            summary = if (singleRowTopBar) {
                "当前为单行显示：分类标签栏嵌入顶栏空白处"
            } else {
                "当前为双行显示：分类标签栏独立显示在第二行"
            },
            keywords = "首页 推荐 顶栏 单行 双行 标签栏 分类 布局 single row topbar",
        ) { pos ->
            val summary = if (singleRowTopBar) {
                "当前为单行显示：分类标签栏嵌入顶栏空白处"
            } else {
                "当前为双行显示：分类标签栏独立显示在第二行"
            }
            SettingsSwitchRow(
                checked = singleRowTopBar,
                onCheckedChange = onSingleRowTopBarChange,
                title = "首页顶栏单行显示",
                summary = summary,
                modifier = Modifier.testTag("settings_single_row_top_bar"),
                cardListPosition = pos,
            )
        },
        SettingsEntry(
            id = "ranking_section_style",
            title = "排行榜分区样式",
            summary = rankingSectionStyle.label,
            keywords = "排行榜 分区 样式 菜单 标签 展开 微博",
        ) { pos ->
            SettingsDropdownRow(
                items = RANKING_SECTION_STYLE_OPTIONS,
                selectedIndex = rankingSectionStyle.code.coerceIn(0, RANKING_SECTION_STYLE_OPTIONS.lastIndex),
                title = "排行榜分区样式",
                summary = rankingSectionStyle.label,
                modifier = Modifier.testTag("settings_ranking_section_style"),
                cardListPosition = pos,
                onSelectedIndexChange = { index ->
                    onRankingSectionStyleChange(RankingSectionStyle.fromCode(index))
                },
            )
        },
        SettingsEntry(
            id = "ranking_section_arrow",
            title = "显示排行榜箭头",
            summary = "在顶栏「展开菜单」样式下显示切换箭头；关闭后可隐藏箭头，仍可点击标题切换分区",
            keywords = "排行榜 分区 箭头 隐藏 显示 展开 菜单",
            visible = rankingSectionStyle == RankingSectionStyle.MENU,
        ) { pos ->
            SettingsSwitchRow(
                checked = rankingSectionArrow,
                onCheckedChange = onRankingSectionArrowChange,
                title = "显示排行榜箭头",
                summary = "在顶栏「展开菜单」样式下显示切换箭头；关闭后可隐藏箭头，仍可点击标题切换分区",
                modifier = Modifier.testTag("settings_ranking_section_arrow"),
                cardListPosition = pos,
            )
        },
    )
    val messageEntries = listOf(
        SettingsEntry(
            id = "message_badge_mode",
            title = "消息未读标记",
            summary = "消息入口的未读提示样式，默认显示具体数字",
            keywords = "消息 未读 红点 数字 隐藏 角标 提醒 badge unread",
        ) { pos ->
            SettingsDropdownRow(
                items = MESSAGE_BADGE_MODE_OPTIONS,
                selectedIndex = messageBadgeMode.code.coerceIn(0, MESSAGE_BADGE_MODE_OPTIONS.lastIndex),
                title = "消息未读标记",
                summary = "消息入口的未读提示样式，默认显示具体数字",
                modifier = Modifier.testTag("settings_message_badge_mode"),
                cardListPosition = pos,
                onSelectedIndexChange = { index ->
                    onMessageBadgeModeChange(MessageBadgeMode.fromCode(index))
                },
            )
        },
        SettingsEntry(
            id = "message_unread_types",
            title = "消息未读类型",
            summary = messageUnreadTypesSummary,
            keywords = "消息 未读 类型 私信 回复 提及 点赞 系统通知",
            visible = messageBadgeMode != MessageBadgeMode.HIDDEN,
        ) { pos ->
            SettingsArrowRow(
                title = "消息未读类型",
                summary = messageUnreadTypesSummary,
                modifier = Modifier.testTag("settings_message_unread_types"),
                cardListPosition = pos,
                onClick = onOpenMessageUnreadTypes,
            )
        },
    )
    val videoDetailEntries = listOf(
        SettingsEntry(
            id = "detail_show_chapters",
            title = "显示视频分段",
            summary = "在视频详情页操作栏下方显示视频分段",
            keywords = "视频分段 章节 看点 详情页 显示",
        ) { pos ->
            SettingsSwitchRow(
                checked = detailShowChapters,
                onCheckedChange = onDetailShowChaptersChange,
                title = "显示视频分段",
                summary = "在视频详情页操作栏下方显示视频分段",
                modifier = Modifier.testTag("settings_detail_show_chapters"),
                cardListPosition = pos,
            )
        },
        SettingsEntry(
            id = "detail_chapter_thumbnails",
            title = "视频分段显示预览图",
            summary = "在详情页的视频分段卡片与全部列表中显示预览图",
            keywords = "视频分段 章节 预览图 缩略图 封面 详情页",
            visible = detailShowChapters,
        ) { pos ->
            SettingsSwitchRow(
                checked = detailChapterThumbnails,
                onCheckedChange = onDetailChapterThumbnailsChange,
                title = "视频分段显示预览图",
                summary = "在详情页的视频分段卡片与全部列表中显示预览图",
                modifier = Modifier.testTag("settings_detail_chapter_thumbnails"),
                cardListPosition = pos,
            )
        },
        SettingsEntry(
            id = "detail_parts_layout",
            title = "分P展开方向",
            summary = if (detailPartsLayout == DetailPartsLayout.HORIZONTAL) {
                "横向卡片滑动，单行展示当前与相邻分P"
            } else {
                "竖向列表展开，完整展示各分P标题与时长"
            },
            keywords = "分P 分批 选集 横向 竖向 展开 方向 排版 布局",
        ) { pos ->
            val summary = if (detailPartsLayout == DetailPartsLayout.HORIZONTAL) {
                "横向卡片滑动，单行展示当前与相邻分P"
            } else {
                "竖向列表展开，完整展示各分P标题与时长"
            }
            SettingsDropdownRow(
                items = DETAIL_PARTS_LAYOUT_OPTIONS,
                selectedIndex = detailPartsLayout.code.coerceIn(0, DETAIL_PARTS_LAYOUT_OPTIONS.lastIndex),
                title = "分P展开方向",
                summary = summary,
                modifier = Modifier.testTag("settings_detail_parts_layout"),
                cardListPosition = pos,
                onSelectedIndexChange = { index ->
                    onDetailPartsLayoutChange(DetailPartsLayout.fromCode(index))
                },
            )
        },
        SettingsEntry(
            id = "detail_parts_default_expanded",
            title = "默认展开分P",
            summary = if (detailPartsDefaultExpanded) {
                "进入多P视频时直接展开分P；存在合集时同步显示合集条"
            } else {
                "进入多P视频时默认收起分P；有合集时整合进同一选集卡片"
            },
            keywords = "分P 分批 选集 默认 展开 关闭 收起 合集",
        ) { pos ->
            val summary = if (detailPartsDefaultExpanded) {
                "进入多P视频时直接展开分P；存在合集时同步显示合集条"
            } else {
                "进入多P视频时默认收起分P；有合集时整合进同一选集卡片"
            }
            SettingsSwitchRow(
                checked = detailPartsDefaultExpanded,
                onCheckedChange = onDetailPartsDefaultExpandedChange,
                title = "默认展开分P",
                summary = summary,
                modifier = Modifier.testTag("settings_detail_parts_default_expanded"),
                cardListPosition = pos,
            )
        },
        SettingsEntry(
            id = "show_video_dislike",
            title = "显示点踩按钮",
            summary = "在视频详情页操作栏显示点踩",
            keywords = "不喜欢 点踩 操作栏",
        ) { pos ->
            SettingsSwitchRow(
                checked = showVideoDislike,
                onCheckedChange = onShowVideoDislikeChange,
                title = "显示点踩按钮",
                summary = "在视频详情页操作栏显示点踩",
                modifier = Modifier.testTag("settings_show_video_dislike"),
                cardListPosition = pos,
            )
        },
        SettingsEntry(
            id = "triple_like_style",
            title = "长按三连动画",
            summary = tripleLikeStyle.summary,
            keywords = "点赞 一键三连 三连 动画 效果 光环 液态 飞星 礼花",
        ) { pos ->
            SettingsDropdownRow(
                items = TRIPLE_LIKE_STYLE_OPTIONS,
                selectedIndex = tripleLikeStyle.code.coerceIn(0, TRIPLE_LIKE_STYLE_OPTIONS.lastIndex),
                title = "长按三连动画",
                summary = tripleLikeStyle.summary,
                modifier = Modifier.testTag("settings_triple_like_style"),
                cardListPosition = pos,
                onSelectedIndexChange = { index ->
                    onTripleLikeStyleChange(TripleLikeStyle.fromCode(index))
                },
            )
        },
        SettingsEntry(
            id = "related_video_card_frame",
            title = "推荐视频卡片外框",
            summary = "在视频详情页为其他推荐视频显示卡片外框",
            keywords = "推荐 其他推荐视频 卡片 外框 边框 动画",
        ) { pos ->
            SettingsSwitchRow(
                checked = relatedVideoCardFrame,
                onCheckedChange = onRelatedVideoCardFrameChange,
                title = "推荐视频卡片外框",
                summary = "在视频详情页为其他推荐视频显示卡片外框",
                modifier = Modifier.testTag("settings_related_video_card_frame"),
                cardListPosition = pos,
            )
        },
    )
    val motionEntries = listOf(
        SettingsEntry(
            id = "return_bounce",
            title = "返回动画回弹",
            summary = "退回卡片时保留轻压回弹效果",
            keywords = "转场 动画 卡片 回弹",
        ) { pos ->
            SettingsSwitchRow(
                checked = returnBounce,
                onCheckedChange = onReturnBounceChange,
                title = "返回动画回弹",
                summary = "退回卡片时保留轻压回弹效果",
                modifier = Modifier.testTag("settings_return_bounce"),
                cardListPosition = pos,
            )
        },
        SettingsEntry(
            id = "predictive_back_follow",
            title = "返回跟手轨迹",
            summary = "侧滑返回时跟随手指偏移，缩回卡片或融合球时顺着甩出方向回缩",
            keywords = "预测返回 手势 侧滑 融合球 动画",
        ) { pos ->
            SettingsSwitchRow(
                checked = predictiveBackFollow,
                onCheckedChange = onPredictiveBackFollowChange,
                title = "返回跟手轨迹",
                summary = "侧滑返回时跟随手指偏移，缩回卡片或融合球时顺着甩出方向回缩",
                modifier = Modifier.testTag("settings_predictive_back_follow"),
                cardListPosition = pos,
            )
        },
        SettingsEntry(
            id = "predictive_back_backdrop_style",
            title = "返回底层过渡",
            summary = predictiveBackBackdropStyle.label,
            keywords = "返回 底层 过渡 模糊 压暗 遮罩 背景 COUI 风格 无",
        ) { pos ->
            SettingsDropdownRow(
                items = PREDICTIVE_BACK_BACKDROP_OPTIONS,
                selectedIndex = predictiveBackBackdropStyle.id,
                title = "返回底层过渡",
                summary = predictiveBackBackdropStyle.label,
                modifier = Modifier.testTag("settings_predictive_back_backdrop_style"),
                cardListPosition = pos,
                onSelectedIndexChange = { index ->
                    onPredictiveBackBackdropStyleChange(PredictiveBackBackdropStyle.fromId(index))
                },
            )
        },
    )
    val spaceEntries = listOf(
        SettingsEntry(
            id = "space_last_played_locate",
            title = "定位上次播放",
            summary = "在 UP 主投稿页右下角显示定位上次播放的悬浮入口",
            keywords = "UP 主 个人空间 上次播放 定位 胶囊 圆钮 历史 space last played",
        ) { pos ->
            SettingsSwitchRow(
                checked = spaceLastPlayedLocateEnabled,
                onCheckedChange = onSpaceLastPlayedLocateEnabledChange,
                title = "定位上次播放",
                summary = "在 UP 主投稿页右下角显示定位上次播放的悬浮入口",
                modifier = Modifier.testTag("settings_space_last_played_locate"),
                cardListPosition = pos,
            )
        },
        SettingsEntry(
            id = "space_last_played_capsule_style",
            title = "悬浮入口样式",
            summary = spaceLastPlayedCapsuleStyle.summary,
            keywords = "双行进度胶囊 悬浮圆钮 样式 胶囊 圆钮 个人空间 定位上次播放",
            visible = spaceLastPlayedLocateEnabled,
        ) { pos ->
            SettingsDropdownRow(
                items = SPACE_LAST_PLAYED_CAPSULE_STYLE_OPTIONS,
                selectedIndex = spaceLastPlayedCapsuleStyle.code
                    .coerceIn(0, SPACE_LAST_PLAYED_CAPSULE_STYLE_OPTIONS.lastIndex),
                title = "悬浮入口样式",
                summary = spaceLastPlayedCapsuleStyle.summary,
                modifier = Modifier.testTag("settings_space_last_played_capsule_style"),
                cardListPosition = pos,
                onSelectedIndexChange = { index ->
                    onSpaceLastPlayedCapsuleStyleChange(SpaceLastPlayedCapsuleStyle.fromCode(index))
                },
            )
        },
    )
    return listOf(
        SettingsGroupSection(
            key = "display_appearance",
            title = "外观与主题",
            entries = appearanceEntries,
            headerGroupKey = "display",
            group = SettingsGroup.Display,
        ),
        SettingsGroupSection(
            key = "display_feed",
            title = "首页与信息流",
            entries = feedEntries,
            headerGroupKey = "display",
            group = SettingsGroup.Display,
        ),
        SettingsGroupSection(
            key = "display_message",
            title = "消息提醒",
            entries = messageEntries,
            headerGroupKey = "display",
            group = SettingsGroup.Display,
        ),
        SettingsGroupSection(
            key = "display_video_detail",
            title = "视频详情页",
            entries = videoDetailEntries,
            headerGroupKey = "display",
            group = SettingsGroup.Display,
        ),
        SettingsGroupSection(
            key = "display_space",
            title = "个人空间",
            entries = spaceEntries,
            headerGroupKey = "display",
            group = SettingsGroup.Display,
        ),
        SettingsGroupSection(
            key = "display_motion",
            title = "返回与动效",
            entries = motionEntries,
            headerGroupKey = "display",
            group = SettingsGroup.Display,
        ),
    )
}

/** 下标即存储值：0 跟随系统，1 浅色，2 深色。 */
internal val DARK_MODE_OPTIONS = listOf("跟随系统", "浅色", "深色")
/** 下标即存储值：0 默认色（ColorOS 17 彩色），1 黑白色，2 强调色。 */
private val ME_ICON_COLOR_OPTIONS = listOf("默认色", "黑白色", "强调色")
private val PREDICTIVE_BACK_BACKDROP_OPTIONS = PredictiveBackBackdropStyle.entries.map { it.label }
private val RANKING_SECTION_STYLE_OPTIONS = RankingSectionStyle.entries.map { it.label }
private val DETAIL_PARTS_LAYOUT_OPTIONS = DetailPartsLayout.entries.map { it.label }
private val TRIPLE_LIKE_STYLE_OPTIONS = TripleLikeStyle.entries.map { it.label }
private val COVER_ASPECT_OPTIONS = CoverAspect.entries.map { it.label }
private val DYNAMIC_AUTO_PLAY_OPTIONS = DynamicAutoPlayMode.entries.map { it.label }
private val MESSAGE_BADGE_MODE_OPTIONS = MessageBadgeMode.entries.map { it.label }
private val SPACE_LAST_PLAYED_CAPSULE_STYLE_OPTIONS = SpaceLastPlayedCapsuleStyle.entries.map { it.label }
private const val FEED_TEXT_SCALE_STEP_PERCENT = 5
private const val FEED_REFRESH_COUNT_STEP = 2
