package erl.bilico.feature.settings

import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import erl.bilico.data.repository.CdnOption
import erl.bilico.data.settings.AndroidFullscreenMode
import erl.bilico.data.settings.AutoNextPreferences
import erl.bilico.data.settings.DefaultQuality
import erl.bilico.data.settings.DoubleTapSeekSettings
import erl.bilico.data.settings.GestureSeekMode
import erl.bilico.data.settings.GestureStepSettings
import erl.bilico.data.settings.IosFullscreenMode
import erl.bilico.data.settings.PlayerLoadingStyle
import erl.bilico.data.settings.StatsOverlayPreferences
import erl.bilico.data.settings.SuperResolutionMode
import erl.bilico.di.LocalAppContainer
import erl.bilico.feature.video.rememberDraftIntSliderState
import erl.bilico.platform.platformSupportsAndroidFullscreenOption
import erl.bilico.platform.platformSupportsInPlaceFullscreenOption
import erl.bilico.platform.platformSupportsOrientationAngleThreshold
import kotlin.math.roundToInt
import io.github.suqi8.coui.kmp.basic.DropdownEntry
import io.github.suqi8.coui.kmp.basic.DropdownItem

/** 设置页「播放器」分组条目，包含播放画质、后台/画中画、手势交互、顶栏/浮窗与自动连播。 */
internal fun playerSettingsSections(
    quality: Int,
    cdnOption: String,
    lineSwitchHint: Boolean,
    inAppBackgroundPlay: Boolean,
    backgroundPlay: Boolean,
    autoPip: Boolean,
    autoRotateMode: Int,
    autoRotateAngleDegrees: Int,
    autoRotateDelayMs: Int,
    autoRotateIgnoreSystemLock: Boolean,
    iosFullscreenMode: IosFullscreenMode,
    androidFullscreenMode: AndroidFullscreenMode,
    portraitFullscreen: Boolean,
    portraitVideoAutoExpand: Boolean,
    longPressSpeed: Int,
    adjustableLongPressSpeed: Boolean,
    swipeDownLockLongPressSpeed: Boolean,
    gestureVolBright: Boolean,
    gestureStep: GestureStepSettings,
    doubleTapSeek: Boolean,
    doubleTapSeekSeconds: Int,
    superResolutionEnabled: Boolean,
    superResolutionMode: SuperResolutionMode,
    fullscreenGestureHint: Boolean,
    gestureHaptic: Boolean,
    playerConicLight: Boolean,
    playerLoadingStyle: PlayerLoadingStyle,
    statsOverlayEnabled: Boolean,
    statsOverlayX: Float,
    statsOverlayY: Float,
    statsOverlayVisibleCount: Int,
    autoNextRecommendPopup: Boolean,
    autoNextPopupIncludesSelections: Boolean,
    autoNextCountdownSeconds: Int,
    onQualityChange: (Int) -> Unit,
    onPickCdn: () -> Unit,
    onLineSwitchHintChange: (Boolean) -> Unit,
    onInAppBackgroundPlayChange: (Boolean) -> Unit,
    onBackgroundPlayChange: (Boolean) -> Unit,
    onAutoPipChange: (Boolean) -> Unit,
    onAutoRotateModeChange: (Int) -> Unit,
    onAutoRotateAngleDegreesChange: (Int) -> Unit,
    onAutoRotateDelayMsChange: (Int) -> Unit,
    onAutoRotateIgnoreSystemLockChange: (Boolean) -> Unit,
    onIosFullscreenModeChange: (IosFullscreenMode) -> Unit,
    onAndroidFullscreenModeChange: (AndroidFullscreenMode) -> Unit,
    onPortraitFullscreenChange: (Boolean) -> Unit,
    onPortraitVideoAutoExpandChange: (Boolean) -> Unit,
    onLongPressSpeedChange: (Int) -> Unit,
    onAdjustableLongPressSpeedChange: (Boolean) -> Unit,
    onSwipeDownLockLongPressSpeedChange: (Boolean) -> Unit,
    onGestureVolBrightChange: (Boolean) -> Unit,
    onGestureStepCustomChange: (Boolean) -> Unit,
    onGestureSeekModeChange: (GestureSeekMode) -> Unit,
    onGestureSeekSecondsChange: (Int) -> Unit,
    onGestureSeekPercentChange: (Int) -> Unit,
    onGestureVolumePercentChange: (Int) -> Unit,
    onGestureBrightnessPercentChange: (Int) -> Unit,
    onDoubleTapSeekChange: (Boolean) -> Unit,
    onDoubleTapSeekSecondsChange: (Int) -> Unit,
    onSuperResolutionEnabledChange: (Boolean) -> Unit,
    onSuperResolutionModeChange: (SuperResolutionMode) -> Unit,
    onFullscreenGestureHintChange: (Boolean) -> Unit,
    onGestureHapticChange: (Boolean) -> Unit,
    onOpenTopBarSettings: () -> Unit,
    onOpenStatsOverlaySettings: () -> Unit,
    onPlayerConicLightChange: (Boolean) -> Unit,
    onPlayerLoadingStyleChange: (PlayerLoadingStyle) -> Unit,
    onAutoNextRecommendPopupChange: (Boolean) -> Unit,
    onAutoNextPopupIncludesSelectionsChange: (Boolean) -> Unit,
    onAutoNextCountdownSecondsChange: (Int) -> Unit,
): List<SettingsGroupSection> {
    val selectedQuality = DefaultQuality.fromId(quality)
    val qualitySummary = if (selectedQuality.needVip) {
        "需要大会员，无权限或片源不支持时自动降到可用最高画质"
    } else {
        ""
    }
    val cdnLabel = CdnOption.fromId(cdnOption).label
    val statsSummary = StatsOverlayPreferences.summary(
        enabled = statsOverlayEnabled,
        xFraction = statsOverlayX,
        yFraction = statsOverlayY,
        visibleCount = statsOverlayVisibleCount,
    )
    val playbackEntries = listOf(
        SettingsEntry(
            id = "quality",
            title = "默认清晰度",
            summary = qualitySummary,
            keywords = "画质 4K 1080P 720P 60帧 大会员 HDR 杜比视界 Vivid Dolby",
        ) { pos ->
            val qualityEntry = remember(selectedQuality) {
                DropdownEntry(
                    DefaultQuality.entries.map { option ->
                        DropdownItem(
                            text = option.label,
                            summary = if (option.needVip) "大会员可用，不可用时自动降级" else null,
                            selected = option == selectedQuality,
                            onClick = { onQualityChange(option.id) },
                        )
                    },
                )
            }
            SettingsDropdownRow(
                entry = qualityEntry,
                title = "默认清晰度",
                summary = qualitySummary.ifEmpty { null },
                modifier = Modifier.testTag("settings_quality"),
                cardListPosition = pos,
            )
        },
        SettingsEntry(
            id = "super_resolution",
            title = "视频超分",
            summary = if (superResolutionEnabled) superResolutionMode.label else "关闭",
            keywords = "超分 Anime4K 锐化 画质 视频",
        ) { pos ->
            SettingsSwitchRow(
                checked = superResolutionEnabled,
                onCheckedChange = onSuperResolutionEnabledChange,
                title = "视频超分",
                summary = "在播放器底栏显示超分按钮并增强低清视频细节",
                modifier = Modifier.testTag("settings_super_resolution"),
                cardListPosition = pos,
            )
        },
        SettingsEntry(
            id = "super_resolution_mode",
            title = "超分档位",
            summary = superResolutionMode.label,
            keywords = "超分 效率 画质 档位",
            visible = superResolutionEnabled,
        ) { pos ->
            val modeEntry = remember(superResolutionMode) {
                DropdownEntry(
                    SuperResolutionMode.entries.filter { it != SuperResolutionMode.OFF }.map { option ->
                        DropdownItem(
                            text = option.label,
                            selected = option == superResolutionMode,
                            onClick = { onSuperResolutionModeChange(option) },
                        )
                    },
                )
            }
            SettingsDropdownRow(
                entry = modeEntry,
                title = "超分档位",
                summary = superResolutionMode.label,
                modifier = Modifier.testTag("settings_super_resolution_mode"),
                cardListPosition = pos,
            )
        },
        SettingsEntry(
            id = "cdn",
            title = "播放线路",
            summary = cdnLabel,
            keywords = "CDN PCDN 节点 镜像 缓冲 加载",
        ) { pos ->
            SettingsArrowRow(
                title = "播放线路",
                modifier = Modifier.testTag("settings_cdn"),
                summary = cdnLabel,
                cardListPosition = pos,
                onClick = onPickCdn,
            )
        },
        SettingsEntry(
            id = "line_switch_hint",
            title = "播放不流畅时切换线路",
            summary = "视频卡顿时在右下角询问是否换线；直播会自动切换",
            keywords = "卡顿 缓冲 换线 CDN 网络 直播 线路",
        ) { pos ->
            SettingsSwitchRow(
                checked = lineSwitchHint,
                onCheckedChange = onLineSwitchHintChange,
                title = "播放不流畅时切换线路",
                summary = "视频卡顿时在右下角询问是否换线；直播会自动切换",
                modifier = Modifier.testTag("settings_line_switch_hint"),
                cardListPosition = pos,
            )
        },
        SettingsEntry(
            id = "detail_auto_play",
            title = "详情页自动播放",
            summary = "关闭后进入视频或番剧详情页不会自动起播",
            keywords = "自动播放 详情页 起播 暂停",
        ) { pos ->
            val settings = LocalAppContainer.current?.settings
            val detailAutoPlay = settings?.detailAutoPlay?.collectAsStateWithLifecycle()?.value ?: true
            SettingsSwitchRow(
                checked = detailAutoPlay,
                onCheckedChange = { settings?.setDetailAutoPlay(it) },
                title = "详情页自动播放",
                summary = "关闭后进入视频或番剧详情页不会自动起播",
                modifier = Modifier.testTag("settings_detail_auto_play"),
                cardListPosition = pos,
            )
        },
        SettingsEntry(
            id = "in_app_bg_play",
            title = "应用内后台播放",
            summary = "返回上一级时缩到底栏融合球继续播放",
            keywords = "融合球 小窗 音频 后台",
        ) { pos ->
            SettingsSwitchRow(
                checked = inAppBackgroundPlay,
                onCheckedChange = onInAppBackgroundPlayChange,
                title = "应用内后台播放",
                summary = "返回上一级时缩到底栏融合球继续播放",
                modifier = Modifier.testTag("settings_in_app_bg_play"),
                cardListPosition = pos,
            )
        },
        SettingsEntry(
            id = "bg_play",
            title = "应用外后台播放",
            summary = "切到桌面或其他应用时继续播放",
            keywords = "锁屏 听视频 音频 后台",
        ) { pos ->
            SettingsSwitchRow(
                checked = backgroundPlay,
                onCheckedChange = onBackgroundPlayChange,
                title = "应用外后台播放",
                summary = "切到桌面或其他应用时继续播放",
                modifier = Modifier.testTag("settings_bg_play"),
                cardListPosition = pos,
            )
        },
        SettingsEntry(
            id = "auto_pip",
            title = "自动画中画",
            keywords = "PiP 小窗 悬浮窗 后台",
        ) { pos ->
            SettingsSwitchRow(
                checked = autoPip,
                onCheckedChange = onAutoPipChange,
                title = "自动画中画",
                modifier = Modifier.testTag("settings_auto_pip"),
                cardListPosition = pos,
            )
        },
    )
    val gestureEntries = listOf(
        SettingsEntry(
            id = "auto_rotate",
            title = "自动横屏",
            summary = if (platformSupportsOrientationAngleThreshold) {
                if (autoRotateMode == 0) "仅手动切换横竖屏" else "按重力感应灵敏度自动切换"
            } else {
                if (autoRotateMode == 0) "仅手动切换横竖屏" else "跟随系统方向锁定"
            },
            keywords = "旋转 重力 方向 全屏 竖屏 灵敏度 迟钝 标准",
        ) { pos ->
            val options = if (platformSupportsOrientationAngleThreshold) {
                AUTO_ROTATE_OPTIONS_ANDROID
            } else {
                AUTO_ROTATE_OPTIONS_IOS
            }
            val selectedIdx = if (platformSupportsOrientationAngleThreshold) {
                autoRotateMode.coerceIn(0, options.lastIndex)
            } else {
                if (autoRotateMode > 0) 1 else 0
            }
            val summary = if (platformSupportsOrientationAngleThreshold) {
                if (autoRotateMode == 0) "仅手动切换横竖屏" else "按重力感应灵敏度自动切换"
            } else {
                if (autoRotateMode == 0) "仅手动切换横竖屏" else "跟随系统方向锁定"
            }
            SettingsDropdownRow(
                items = options,
                selectedIndex = selectedIdx,
                title = "自动横屏",
                summary = summary,
                modifier = Modifier.testTag("settings_auto_rotate"),
                cardListPosition = pos,
                onSelectedIndexChange = onAutoRotateModeChange,
            )
        },
        SettingsEntry(
            id = "auto_rotate_delay_ms",
            title = "重力切换延迟",
            summary = "保持方向超过该时长后切换",
            keywords = "延迟 防抖 误触 重力 毫秒",
            visible = autoRotateMode > 0,
        ) { pos ->
            val clampedDelay = autoRotateDelayMs.coerceIn(0, AUTO_ROTATE_MAX_DELAY_MS)
            val sliderState = rememberDraftIntSliderState(clampedDelay / AUTO_ROTATE_DELAY_STEP_MS)
            val previewMs = sliderState.roundedInt * AUTO_ROTATE_DELAY_STEP_MS
            SettingsSliderRow(
                value = sliderState.draftValue,
                onValueChange = { sliderState.draftValue = it },
                onValueChangeFinished = {
                    val committed = (sliderState.draftValue.roundToInt() * AUTO_ROTATE_DELAY_STEP_MS)
                        .coerceIn(0, AUTO_ROTATE_MAX_DELAY_MS)
                    onAutoRotateDelayMsChange(committed)
                },
                title = "重力切换延迟",
                summary = "保持方向超过该时长后切换",
                valueText = if (previewMs == 0) "无延迟" else "${previewMs} ms",
                valueRange = 0f..(AUTO_ROTATE_MAX_DELAY_MS / AUTO_ROTATE_DELAY_STEP_MS).toFloat(),
                steps = (AUTO_ROTATE_MAX_DELAY_MS / AUTO_ROTATE_DELAY_STEP_MS) - 1,
                modifier = Modifier.testTag("settings_auto_rotate_delay"),
                cardListPosition = pos,
            )
        },
        SettingsEntry(
            id = "auto_rotate_angle_degrees",
            title = "倾斜角度阈值",
            summary = "手机平放抬起超过该角度时切换",
            keywords = "倾斜 角度 阈值 重力 防误触 平放 灵敏度",
            visible = platformSupportsOrientationAngleThreshold && autoRotateMode > 0,
        ) { pos ->
            val sliderState = rememberDraftIntSliderState(
                autoRotateAngleDegrees.coerceIn(
                    AUTO_ROTATE_MIN_ANGLE_DEGREES,
                    AUTO_ROTATE_MAX_ANGLE_DEGREES,
                ),
            )
            SettingsSliderRow(
                value = sliderState.draftValue,
                onValueChange = { sliderState.draftValue = it },
                onValueChangeFinished = { sliderState.commit(onAutoRotateAngleDegreesChange) },
                title = "倾斜角度阈值",
                summary = "手机平放抬起超过该角度时切换",
                valueText = "${sliderState.roundedInt}°",
                valueRange = AUTO_ROTATE_MIN_ANGLE_DEGREES.toFloat()..
                    AUTO_ROTATE_MAX_ANGLE_DEGREES.toFloat(),
                steps = AUTO_ROTATE_MAX_ANGLE_DEGREES - AUTO_ROTATE_MIN_ANGLE_DEGREES - 1,
                modifier = Modifier.testTag("settings_auto_rotate_angle_degrees"),
                cardListPosition = pos,
            )
        },
        SettingsEntry(
            id = "auto_rotate_ignore_system_lock",
            title = "忽略系统方向锁定",
            summary = "系统关闭自动旋转时仍按重力切换",
            keywords = "系统 自动旋转 锁定 强制重力",
            visible = platformSupportsOrientationAngleThreshold && autoRotateMode > 0,
        ) { pos ->
            SettingsSwitchRow(
                checked = autoRotateIgnoreSystemLock,
                onCheckedChange = onAutoRotateIgnoreSystemLockChange,
                title = "忽略系统方向锁定",
                summary = "系统关闭自动旋转时仍按重力切换",
                modifier = Modifier.testTag("settings_auto_rotate_ignore_lock"),
                cardListPosition = pos,
            )
        },
        SettingsEntry(
            id = "ios_fullscreen_mode",
            title = "全屏横屏方式",
            summary = when (iosFullscreenMode) {
                IosFullscreenMode.SMOOTH_SYSTEM -> "缩放旋转进入系统横屏"
                IosFullscreenMode.DIRECT_SYSTEM -> "系统直接横屏"
                IosFullscreenMode.IN_PLACE -> "应用内旋转，不转动系统界面"
                IosFullscreenMode.DUAL_WINDOW -> "竖屏不动，双窗口切入系统横屏"
            },
            keywords = "全屏 横屏 旋转 无缝 状态栏 控制中心 fullscreen rotation",
            visible = platformSupportsInPlaceFullscreenOption,
        ) { pos ->
            val modeEntry = remember(iosFullscreenMode) {
                DropdownEntry(
                    listOf(
                        DropdownItem(
                            text = IosFullscreenMode.SMOOTH_SYSTEM.label,
                            summary = "缩放旋转进入系统横屏",
                            selected = iosFullscreenMode == IosFullscreenMode.SMOOTH_SYSTEM,
                            onClick = { onIosFullscreenModeChange(IosFullscreenMode.SMOOTH_SYSTEM) },
                        ),
                        DropdownItem(
                            text = IosFullscreenMode.DIRECT_SYSTEM.label,
                            summary = "系统直接横屏",
                            selected = iosFullscreenMode == IosFullscreenMode.DIRECT_SYSTEM,
                            onClick = { onIosFullscreenModeChange(IosFullscreenMode.DIRECT_SYSTEM) },
                        ),
                        DropdownItem(
                            text = IosFullscreenMode.IN_PLACE.label,
                            summary = "应用内旋转，不转动系统界面",
                            selected = iosFullscreenMode == IosFullscreenMode.IN_PLACE,
                            onClick = { onIosFullscreenModeChange(IosFullscreenMode.IN_PLACE) },
                        ),
                        DropdownItem(
                            text = IosFullscreenMode.DUAL_WINDOW.label,
                            summary = "竖屏不动，双窗口切入系统横屏",
                            selected = iosFullscreenMode == IosFullscreenMode.DUAL_WINDOW,
                            onClick = { onIosFullscreenModeChange(IosFullscreenMode.DUAL_WINDOW) },
                        ),
                    ),
                )
            }
            SettingsDropdownRow(
                entry = modeEntry,
                title = "全屏横屏方式",
                summary = iosFullscreenMode.label,
                modifier = Modifier.testTag("settings_ios_fullscreen_mode"),
                cardListPosition = pos,
            )
        },
        SettingsEntry(
            id = "android_fullscreen_mode",
            title = "全屏横屏方式",
            summary = when (androidFullscreenMode) {
                AndroidFullscreenMode.SEAMLESS -> "应用内旋转并无缝切横屏"
                AndroidFullscreenMode.SYSTEM -> "系统直接横屏，避免重复旋转"
            },
            keywords = "全屏 横屏 旋转 无缝 系统 多转 动画 fullscreen rotation",
            visible = platformSupportsAndroidFullscreenOption,
        ) { pos ->
            val modeEntry = remember(androidFullscreenMode) {
                DropdownEntry(
                    listOf(
                        DropdownItem(
                            text = AndroidFullscreenMode.SEAMLESS.label,
                            summary = "应用内旋转并无缝切横屏",
                            selected = androidFullscreenMode == AndroidFullscreenMode.SEAMLESS,
                            onClick = { onAndroidFullscreenModeChange(AndroidFullscreenMode.SEAMLESS) },
                        ),
                        DropdownItem(
                            text = AndroidFullscreenMode.SYSTEM.label,
                            summary = "系统直接横屏，避免重复旋转",
                            selected = androidFullscreenMode == AndroidFullscreenMode.SYSTEM,
                            onClick = { onAndroidFullscreenModeChange(AndroidFullscreenMode.SYSTEM) },
                        ),
                    ),
                )
            }
            SettingsDropdownRow(
                entry = modeEntry,
                title = "全屏横屏方式",
                summary = androidFullscreenMode.label,
                modifier = Modifier.testTag("settings_android_fullscreen_mode"),
                cardListPosition = pos,
            )
        },
        SettingsEntry(
            id = "portrait_fullscreen",
            title = "竖屏全屏",
            summary = "开启后全屏保持竖屏显示所有内容；关闭则按视频方向自适应",
            keywords = "竖屏 全屏 不横屏 居中 方向 portrait fullscreen",
        ) { pos ->
            SettingsSwitchRow(
                checked = portraitFullscreen,
                onCheckedChange = onPortraitFullscreenChange,
                title = "竖屏全屏",
                summary = "开启后全屏保持竖屏显示所有内容；关闭则按视频方向自适应",
                modifier = Modifier.testTag("settings_portrait_fullscreen"),
                cardListPosition = pos,
            )
        },
        SettingsEntry(
            id = "portrait_video_auto_expand",
            title = "竖屏视频自动展开",
            summary = "进入竖屏视频时直接按竖屏高度展开",
            keywords = "竖屏 视频 自动展开 高度 下拉 上滑",
        ) { pos ->
            SettingsSwitchRow(
                checked = portraitVideoAutoExpand,
                onCheckedChange = onPortraitVideoAutoExpandChange,
                title = "竖屏视频自动展开",
                summary = "进入竖屏视频时直接按竖屏高度展开",
                modifier = Modifier.testTag("settings_portrait_video_auto_expand"),
                cardListPosition = pos,
            )
        },
        SettingsEntry(
            id = "long_press_speed",
            title = "长按倍速",
            keywords = "速度 加速 变速 下滑锁定 2x 3x speed rate",
        ) { pos ->
            LongPressSpeedPreference(
                speedOptions = LONG_PRESS_SPEED_OPTIONS,
                selectedPercent = longPressSpeed,
                adjustableSpeed = adjustableLongPressSpeed,
                swipeDownLock = swipeDownLockLongPressSpeed,
                onSelectPercent = onLongPressSpeedChange,
                onAdjustableChange = onAdjustableLongPressSpeedChange,
                onSwipeDownLockChange = onSwipeDownLockLongPressSpeedChange,
                modifier = Modifier.testTag("settings_long_press_speed"),
                cardListPosition = pos,
            )
        },
        SettingsEntry(
            id = "gesture_vol_bright",
            title = "手势调节亮度与音量",
            keywords = "滑动 声音 屏幕亮度 手势",
        ) { pos ->
            SettingsSwitchRow(
                checked = gestureVolBright,
                onCheckedChange = onGestureVolBrightChange,
                title = "手势调节亮度与音量",
                modifier = Modifier.testTag("settings_gesture_vol_bright"),
                cardListPosition = pos,
            )
        },
        SettingsEntry(
            id = "gesture_step_custom",
            title = "自定义步进",
            summary = if (gestureStep.custom) "已自定义横滑、音量与亮度的手势步进" else "关闭时使用默认步进",
            keywords = "自定义 步进 灵敏度 横滑 音量 亮度 手势",
            visible = gestureVolBright,
        ) { pos ->
            SettingsSwitchRow(
                checked = gestureStep.custom,
                onCheckedChange = onGestureStepCustomChange,
                title = "自定义步进",
                summary = if (gestureStep.custom) "已自定义横滑、音量与亮度的手势步进" else "关闭时使用默认步进",
                modifier = Modifier.testTag("settings_gesture_step_custom"),
                cardListPosition = pos,
            )
        },
        SettingsEntry(
            id = "gesture_seek_mode",
            title = "横滑快进/快退方式",
            summary = gestureStep.seekMode.label,
            keywords = "横滑 滑动 快进 快退 进度 步进 秒数 百分比",
            visible = gestureVolBright && gestureStep.custom,
        ) { pos ->
            val seekModeEntry = remember(gestureStep.seekMode) {
                DropdownEntry(
                    GestureSeekMode.entries.map { option ->
                        DropdownItem(
                            text = option.label,
                            selected = option == gestureStep.seekMode,
                            onClick = { onGestureSeekModeChange(option) },
                        )
                    },
                )
            }
            SettingsDropdownRow(
                entry = seekModeEntry,
                title = "横滑快进/快退方式",
                summary = gestureStep.seekMode.label,
                modifier = Modifier.testTag("settings_gesture_seek_mode"),
                cardListPosition = pos,
            )
        },
        SettingsEntry(
            id = "gesture_seek_seconds",
            title = "横滑全宽快进时长",
            summary = "从播放器一端滑到另一端快进/快退的时长",
            keywords = "横滑 秒数 时长 快进 快退 步进",
            visible = gestureVolBright && gestureStep.custom && gestureStep.seekMode == GestureSeekMode.SECONDS,
        ) { pos ->
            val sliderState = rememberDraftIntSliderState(
                gestureStep.seekSeconds.coerceIn(
                    GestureStepSettings.MIN_SEEK_SECONDS,
                    GestureStepSettings.MAX_SEEK_SECONDS,
                ),
            )
            SettingsSliderRow(
                value = sliderState.draftValue,
                onValueChange = { sliderState.draftValue = it },
                onValueChangeFinished = { sliderState.commit(onGestureSeekSecondsChange) },
                title = "横滑全宽快进时长",
                summary = "从播放器一端滑到另一端快进/快退的时长",
                valueText = "${sliderState.roundedInt} 秒",
                valueRange = GestureStepSettings.MIN_SEEK_SECONDS.toFloat()..
                    GestureStepSettings.MAX_SEEK_SECONDS.toFloat(),
                steps = GestureStepSettings.MAX_SEEK_SECONDS -
                    GestureStepSettings.MIN_SEEK_SECONDS - 1,
                modifier = Modifier.testTag("settings_gesture_seek_seconds"),
                cardListPosition = pos,
            )
        },
        SettingsEntry(
            id = "gesture_seek_percent",
            title = "横滑全宽快进比例",
            summary = "从播放器一端滑到另一端快进/快退总时长的比例",
            keywords = "横滑 百分比 比例 时长 快进 快退 步进",
            visible = gestureVolBright && gestureStep.custom && gestureStep.seekMode == GestureSeekMode.PERCENT,
        ) { pos ->
            val sliderState = rememberDraftIntSliderState(
                gestureStep.seekPercent.coerceIn(
                    GestureStepSettings.MIN_PERCENT,
                    GestureStepSettings.MAX_PERCENT,
                ),
            )
            SettingsSliderRow(
                value = sliderState.draftValue,
                onValueChange = { sliderState.draftValue = it },
                onValueChangeFinished = { sliderState.commit(onGestureSeekPercentChange) },
                title = "横滑全宽快进比例",
                summary = "从播放器一端滑到另一端快进/快退总时长的比例",
                valueText = "${sliderState.roundedInt}%",
                valueRange = GestureStepSettings.MIN_PERCENT.toFloat()..
                    GestureStepSettings.MAX_PERCENT.toFloat(),
                steps = GestureStepSettings.MAX_PERCENT - GestureStepSettings.MIN_PERCENT - 1,
                modifier = Modifier.testTag("settings_gesture_seek_percent"),
                cardListPosition = pos,
            )
        },
        SettingsEntry(
            id = "gesture_volume_percent",
            title = "音量步进",
            summary = "竖滑多少比例的屏幕高度走完 0 到 100% 音量",
            keywords = "音量 声音 竖滑 步进 灵敏度 百分比",
            visible = gestureVolBright && gestureStep.custom,
        ) { pos ->
            val sliderState = rememberDraftIntSliderState(
                gestureStep.volumePercent.coerceIn(
                    GestureStepSettings.MIN_PERCENT,
                    GestureStepSettings.MAX_PERCENT,
                ),
            )
            SettingsSliderRow(
                value = sliderState.draftValue,
                onValueChange = { sliderState.draftValue = it },
                onValueChangeFinished = { sliderState.commit(onGestureVolumePercentChange) },
                title = "音量步进",
                summary = "竖滑多少比例的屏幕高度走完 0 到 100% 音量",
                valueText = "${sliderState.roundedInt}%",
                valueRange = GestureStepSettings.MIN_PERCENT.toFloat()..
                    GestureStepSettings.MAX_PERCENT.toFloat(),
                steps = GestureStepSettings.MAX_PERCENT - GestureStepSettings.MIN_PERCENT - 1,
                modifier = Modifier.testTag("settings_gesture_volume_percent"),
                cardListPosition = pos,
            )
        },
        SettingsEntry(
            id = "gesture_brightness_percent",
            title = "亮度步进",
            summary = "竖滑多少比例的屏幕高度走完 0 到 100% 亮度",
            keywords = "亮度 屏幕 竖滑 步进 灵敏度 百分比",
            visible = gestureVolBright && gestureStep.custom,
        ) { pos ->
            val sliderState = rememberDraftIntSliderState(
                gestureStep.brightnessPercent.coerceIn(
                    GestureStepSettings.MIN_PERCENT,
                    GestureStepSettings.MAX_PERCENT,
                ),
            )
            SettingsSliderRow(
                value = sliderState.draftValue,
                onValueChange = { sliderState.draftValue = it },
                onValueChangeFinished = { sliderState.commit(onGestureBrightnessPercentChange) },
                title = "亮度步进",
                summary = "竖滑多少比例的屏幕高度走完 0 到 100% 亮度",
                valueText = "${sliderState.roundedInt}%",
                valueRange = GestureStepSettings.MIN_PERCENT.toFloat()..
                    GestureStepSettings.MAX_PERCENT.toFloat(),
                steps = GestureStepSettings.MAX_PERCENT - GestureStepSettings.MIN_PERCENT - 1,
                modifier = Modifier.testTag("settings_gesture_brightness_percent"),
                cardListPosition = pos,
            )
        },
        SettingsEntry(
            id = "double_tap_seek",
            title = "双击快退/快进",
            summary = "左侧双击快退、右侧双击快进，关闭时双击均为播放/暂停",
            keywords = "双击 快进 快退 步进 秒数 手势 暂停 播放",
        ) { pos ->
            SettingsSwitchRow(
                checked = doubleTapSeek,
                onCheckedChange = onDoubleTapSeekChange,
                title = "双击快退/快进",
                summary = "左侧双击快退、右侧双击快进，关闭时双击均为播放/暂停",
                modifier = Modifier.testTag("settings_double_tap_seek"),
                cardListPosition = pos,
            )
        },
        SettingsEntry(
            id = "double_tap_seek_seconds",
            title = "双击快进/快退时长",
            summary = "${DoubleTapSeekSettings.normalizeSeconds(doubleTapSeekSeconds)} 秒",
            keywords = "双击 快进 快退 时长 秒数 5 10 15 20",
            visible = doubleTapSeek,
        ) { pos ->
            val selectedSeconds = DoubleTapSeekSettings.normalizeSeconds(doubleTapSeekSeconds)
            val durationEntry = remember(selectedSeconds) {
                DropdownEntry(
                    DoubleTapSeekSettings.SECONDS_OPTIONS.map { option ->
                        DropdownItem(
                            text = "${option} 秒",
                            selected = option == selectedSeconds,
                            onClick = { onDoubleTapSeekSecondsChange(option) },
                        )
                    },
                )
            }
            SettingsDropdownRow(
                entry = durationEntry,
                title = "双击快进/快退时长",
                summary = "${selectedSeconds} 秒",
                modifier = Modifier.testTag("settings_double_tap_seek_seconds"),
                cardListPosition = pos,
            )
        },
        SettingsEntry(
            id = "fs_hint",
            title = "全屏切换提示",
            keywords = "全屏 提示 手势 上滑 下滑",
        ) { pos ->
            SettingsSwitchRow(
                checked = fullscreenGestureHint,
                onCheckedChange = onFullscreenGestureHintChange,
                title = "全屏切换提示",
                modifier = Modifier.testTag("settings_fs_hint"),
                cardListPosition = pos,
            )
        },
        SettingsEntry(
            id = "gesture_haptic",
            title = "手势震动",
            keywords = "触感 振动 反馈",
        ) { pos ->
            SettingsSwitchRow(
                checked = gestureHaptic,
                onCheckedChange = onGestureHapticChange,
                title = "手势震动",
                modifier = Modifier.testTag("settings_gesture_haptic"),
                cardListPosition = pos,
            )
        },
    )
    val uiEntries = listOf(
        SettingsEntry(
            id = "player_top_bar",
            title = "播放器顶栏",
            summary = "自定义全屏与竖屏顶栏按钮",
            keywords = "按钮 排序 投屏 画中画 顶部栏",
        ) { pos ->
            SettingsArrowRow(
                title = "播放器顶栏",
                summary = "自定义全屏与竖屏顶栏按钮",
                modifier = Modifier.testTag("settings_player_top_bar"),
                cardListPosition = pos,
                onClick = onOpenTopBarSettings,
            )
        },
        SettingsEntry(
            id = "stats_overlay",
            title = "统计信息浮窗",
            summary = statsSummary,
            keywords = "帧率 码率 编码 分辨率 主机 缓冲 调试",
        ) { pos ->
            SettingsArrowRow(
                title = "统计信息浮窗",
                summary = statsSummary,
                modifier = Modifier.testTag("settings_stats_overlay"),
                cardListPosition = pos,
                onClick = onOpenStatsOverlaySettings,
            )
        },
        SettingsEntry(
            id = "player_loading_style",
            title = "加载动画",
            summary = playerLoadingStyle.label,
            keywords = "加载 缓冲 转圈 小电视 封面 动画",
        ) { pos ->
            val loadingStyleEntry = remember(playerLoadingStyle) {
                DropdownEntry(
                    PlayerLoadingStyle.entries.map { option ->
                        DropdownItem(
                            text = option.label,
                            selected = option == playerLoadingStyle,
                            onClick = { onPlayerLoadingStyleChange(option) },
                        )
                    },
                )
            }
            SettingsDropdownRow(
                entry = loadingStyleEntry,
                title = "加载动画",
                summary = playerLoadingStyle.label,
                modifier = Modifier.testTag("settings_player_loading_style"),
                cardListPosition = pos,
            )
        },
        SettingsEntry(
            id = "player_conic_light",
            title = "进度条光感",
            summary = "进度条显示锥形光效",
            keywords = "光效 进度条",
        ) { pos ->
            SettingsSwitchRow(
                checked = playerConicLight,
                onCheckedChange = onPlayerConicLightChange,
                title = "进度条光感",
                summary = "进度条显示锥形光效",
                modifier = Modifier.testTag("settings_player_conic_light"),
                cardListPosition = pos,
            )
        },
        SettingsEntry(
            id = "auto_next_popup",
            title = "推荐视频连播弹窗",
            summary = if (autoNextPopupIncludesSelections) {
                "连播前在右下角弹出下一集提示"
            } else {
                "推荐连播前在右下角弹出提示"
            },
            keywords = "自动连播 下一集 连续播放",
        ) { pos ->
            val summary = if (autoNextPopupIncludesSelections) {
                "连播前在右下角弹出下一集提示"
            } else {
                "推荐连播前在右下角弹出提示"
            }
            SettingsSwitchRow(
                checked = autoNextRecommendPopup,
                onCheckedChange = onAutoNextRecommendPopupChange,
                title = "推荐视频连播弹窗",
                summary = summary,
                modifier = Modifier.testTag("settings_auto_next_popup"),
                cardListPosition = pos,
            )
        },
        SettingsEntry(
            id = "auto_next_popup_includes_selections",
            title = "分P与合集连播弹窗",
            summary = "分P 和合集自动连播前也弹出提示",
            keywords = "自动连播 连播弹窗 分P 分批 合集 选集 下一P 下一集",
            visible = autoNextRecommendPopup,
        ) { pos ->
            SettingsSwitchRow(
                checked = autoNextPopupIncludesSelections,
                onCheckedChange = onAutoNextPopupIncludesSelectionsChange,
                title = "分P与合集连播弹窗",
                summary = "分P 和合集自动连播前也弹出提示",
                enabled = autoNextRecommendPopup,
                modifier = Modifier.testTag("settings_auto_next_popup_includes_selections"),
                cardListPosition = pos,
            )
        },
        SettingsEntry(
            id = "auto_next_countdown",
            title = "连播倒计时",
            summary = "倒计时结束后自动播放下一集",
            keywords = "自动连播 秒数 下一集",
            visible = autoNextRecommendPopup,
        ) { pos ->
            val sliderState = rememberDraftIntSliderState(
                autoNextCountdownSeconds.coerceIn(
                    AutoNextPreferences.MIN_COUNTDOWN_SECONDS,
                    AutoNextPreferences.MAX_COUNTDOWN_SECONDS,
                ),
            )
            SettingsSliderRow(
                value = sliderState.draftValue,
                onValueChange = { sliderState.draftValue = it },
                onValueChangeFinished = { sliderState.commit(onAutoNextCountdownSecondsChange) },
                title = "连播倒计时",
                summary = "倒计时结束后自动播放下一集",
                valueText = "${sliderState.roundedInt} 秒",
                enabled = autoNextRecommendPopup,
                valueRange = AutoNextPreferences.MIN_COUNTDOWN_SECONDS.toFloat()..
                    AutoNextPreferences.MAX_COUNTDOWN_SECONDS.toFloat(),
                steps = AutoNextPreferences.MAX_COUNTDOWN_SECONDS -
                    AutoNextPreferences.MIN_COUNTDOWN_SECONDS - 1,
                modifier = Modifier.testTag("settings_auto_next_countdown"),
                cardListPosition = pos,
            )
        },
    )
    return listOf(
        SettingsGroupSection(
            key = "player_playback",
            title = "画质与播放",
            entries = playbackEntries,
            headerGroupKey = "player",
            group = SettingsGroup.Player,
        ),
        SettingsGroupSection(
            key = "player_gesture",
            title = "横竖屏与手势",
            entries = gestureEntries,
            headerGroupKey = "player",
            group = SettingsGroup.Player,
        ),
        SettingsGroupSection(
            key = "player_ui",
            title = "界面与连播",
            entries = uiEntries,
            headerGroupKey = "player",
            group = SettingsGroup.Player,
        ),
    )
}

private val AUTO_ROTATE_OPTIONS_ANDROID = listOf("关闭", "迟钝 (防误触, ±15°)", "标准 (±25°)", "灵敏 (±35°)")
private val AUTO_ROTATE_OPTIONS_IOS = listOf("关闭", "跟随系统方向")
private const val AUTO_ROTATE_MIN_ANGLE_DEGREES = 10
private const val AUTO_ROTATE_MAX_ANGLE_DEGREES = 90
private const val AUTO_ROTATE_MAX_DELAY_MS = 1500
private const val AUTO_ROTATE_DELAY_STEP_MS = 100
private val LONG_PRESS_SPEED_OPTIONS = listOf(150, 200, 250, 300, 400)
