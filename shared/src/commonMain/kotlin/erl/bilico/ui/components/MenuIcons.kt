package erl.bilico.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * 「三个点」菜单统一线性图标（方案 A：ColorOS 17 实机菜单风格）。
 *
 * 对齐 ColorOS V17.0.0 系统桌面「更多功能」、文件管理与安全中心的 1.50dp 轻盈几何线条、
 * 圆头端点与大曲率超椭圆倒角。
 */
private const val COS17_MENU_STROKE_WIDTH = 1.5f

private fun cos17MenuIcon(
    name: String,
    strokePaths: List<String>,
    fillPaths: List<String> = emptyList(),
): ImageVector = ImageVector.Builder(
    name = name,
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
).apply {
    strokePaths.forEach { path ->
        addPath(
            pathData = addPathNodes(path),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = COS17_MENU_STROKE_WIDTH,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
    }
    fillPaths.forEach { path ->
        addPath(
            pathData = addPathNodes(path),
            fill = SolidColor(Color.Black),
        )
    }
}.build()

/** 稍后再看：大圆盘时钟 + 指针（对齐 ColorOS 17 文件管理最近时钟）。 */
internal val MenuWatchLaterIcon: ImageVector by lazy {
    cos17MenuIcon(
        name = "MenuWatchLater",
        strokePaths = listOf(
            circlePath(12f, 12f, 9.0f),
            "M12,6.6V12.0L15.4,14.8",
        ),
    )
}

/** 离线缓存：圆润云端向下箭头（对齐 ColorOS 17 文件管理下载图标）。 */
internal val MenuDownloadIcon: ImageVector by lazy {
    cos17MenuIcon(
        name = "MenuDownload",
        strokePaths = listOf(
            "M12.0,4.0V14.2",
            "M9.2,11.5L12.0,14.4L14.8,11.5",
            "M9.2,5.6C6.9,6.4 5.5,8.4 5.3,10.6C3.4,11.2 2.4,12.9 2.4,14.9" +
                "C2.4,17.5 4.4,19.4 7.0,19.4H17.0C19.6,19.4 21.6,17.5 21.6,14.9" +
                "C21.6,12.9 20.6,11.2 18.7,10.6C18.5,8.4 17.1,6.4 14.8,5.6",
        ),
    )
}

/** 分享 / 分享动态：三点空心圆连通 `<`（对齐 ColorOS 17 实机桌面「分享」）。 */
internal val MenuShareIcon: ImageVector by lazy {
    cos17MenuIcon(
        name = "MenuShare",
        strokePaths = listOf(
            circlePath(6.2f, 12.0f, 2.55f),
            circlePath(17.5f, 5.6f, 2.55f),
            circlePath(17.5f, 18.4f, 2.55f),
            "M8.42,10.74L15.28,6.86",
            "M8.42,13.26L15.28,17.14",
        ),
    )
}

/** 我不想看：断口斜杠眼（对齐 ColorOS 17 隐藏内容图标）。 */
internal val MenuDislikeIcon: ImageVector by lazy {
    cos17MenuIcon(
        name = "MenuDislike",
        strokePaths = listOf(
            "M3.0,12.0C5.0,7.9 8.2,5.8 12.0,5.8C13.3,5.8 14.5,6.1 15.7,6.6",
            "M18.1,8.3C19.2,9.3 20.2,10.5 21.0,12.0C19.0,16.1 15.8,18.2 12.0,18.2" +
                "C10.6,18.2 9.2,17.9 7.9,17.3",
            "M5.2,15.3C4.3,14.3 3.6,13.2 3.0,12.0",
            "M9.7,10.2A2.9,2.9 0 0,0 13.8,14.3",
            "M14.8,11.6A2.9,2.9 0 0,0 12.4,9.2",
            "M4.0,4.0L20.0,20.0",
        ),
    )
}

/** 关键词屏蔽 / 按关键词屏蔽：超椭圆词条卡 + 右下角禁行圆环。 */
internal val MenuKeywordBlockIcon: ImageVector by lazy {
    cos17MenuIcon(
        name = "MenuKeywordBlock",
        strokePaths = listOf(
            "M16.8,10.8V7.2C16.8,4.8 15.8,3.8 13.4,3.8H6.8C4.4,3.8 3.4,4.8 3.4,7.2" +
                "V14.0C3.4,16.4 4.4,17.4 6.8,17.4H10.6",
            "M7.0,8.6H13.2",
            "M7.0,12.4H10.4",
            circlePath(16.8f, 16.8f, 3.4f),
            "M14.5,14.5L19.1,19.1",
        ),
    )
}

/** 屏蔽 UP 主：圆润人像 + 右下角禁行圆环。 */
internal val MenuBlockUserIcon: ImageVector by lazy {
    cos17MenuIcon(
        name = "MenuBlockUser",
        strokePaths = listOf(
            circlePath(10.2f, 7.2f, 3.4f),
            "M3.6,19.2C3.6,15.6 6.4,13.8 10.2,13.8C11.1,13.8 11.9,13.9 12.6,14.1",
            circlePath(16.8f, 16.8f, 3.4f),
            "M14.5,14.5L19.1,19.1",
        ),
    )
}

/** 举报视频 / 举报动态：圆润警示圆环 `!`（对齐 ColorOS 17 安全中心警示图标）。 */
internal val MenuReportIcon: ImageVector by lazy {
    cos17MenuIcon(
        name = "MenuReport",
        strokePaths = listOf(
            circlePath(12f, 12f, 9.0f),
            "M12,7.6V13.0",
        ),
        fillPaths = listOf(
            circlePath(12f, 16.1f, 0.95f),
        ),
    )
}

/** 删除动态：微收口盖柄垃圾桶 + 三条竖槽（对齐 ColorOS 17 实机「卸载」）。 */
internal val MenuDeleteIcon: ImageVector by lazy {
    cos17MenuIcon(
        name = "MenuDelete",
        strokePaths = listOf(
            "M9.0,5.2L9.5,3.5C9.7,2.9 10.2,2.5 10.9,2.5H13.1C13.8,2.5 14.3,2.9 14.5,3.5L15.0,5.2",
            "M3.6,5.3H20.4",
            "M5.4,5.5L6.1,18.2C6.2,20.2 7.3,21.2 9.3,21.2H14.7C16.7,21.2 17.8,20.2 17.9,18.2L18.6,5.5",
            "M12.0,9.5V17.1",
            "M9.0,9.5L9.2,17.1",
            "M15.0,9.5L14.8,17.1",
        ),
    )
}

/** 编辑资料：右上开口超椭圆方框 + 45° 圆润胶囊画笔（对齐 ColorOS 17 实机桌面「编辑」）。 */
internal val MenuEditIcon: ImageVector by lazy {
    cos17MenuIcon(
        name = "MenuEdit",
        strokePaths = listOf(
            "M12.8,4.0H7.4C4.8,4.0 3.8,5.0 3.8,7.6V16.6C3.8,19.2 4.8,20.2 7.4,20.2" +
                "H16.4C19.0,20.2 20.0,19.2 20.0,16.6V11.2",
            "M17.2,3.7C17.8,3.1 18.7,3.1 19.3,3.7L20.1,4.5C20.7,5.1 20.7,6.0 20.1,6.6" +
                "L12.2,14.5L9.0,14.9L9.4,11.7L17.2,3.7Z",
        ),
    )
}

/** 设置：圆润六齿齿轮 + 中心圆环（对齐 ColorOS 17 安全中心设置图标）。 */
internal val MenuSettingsIcon: ImageVector by lazy {
    cos17MenuIcon(
        name = "MenuSettings",
        strokePaths = listOf(
            "M9.38,6.19Q10.08,5.79 10.20,5.13L10.40,4.09Q10.53,3.43 11.35,3.43L12.65,3.43" +
                "Q13.47,3.43 13.60,4.09L13.80,5.13Q13.92,5.79 14.62,6.19L15.72,6.83" +
                "Q16.42,7.23 17.05,7.01L18.05,6.66Q18.69,6.44 19.10,7.15L19.75,8.27" +
                "Q20.16,8.99 19.65,9.43L18.85,10.12Q18.34,10.56 18.34,11.37L18.34,12.63" +
                "Q18.34,13.44 18.85,13.88L19.65,14.57Q20.16,15.01 19.75,15.73L19.10,16.85" +
                "Q18.69,17.56 18.05,17.34L17.05,16.99Q16.42,16.77 15.72,17.17L14.62,17.81" +
                "Q13.92,18.21 13.80,18.87L13.60,19.91Q13.47,20.57 12.65,20.57L11.35,20.57" +
                "Q10.53,20.57 10.40,19.91L10.20,18.87Q10.08,18.21 9.38,17.81L8.28,17.17" +
                "Q7.58,16.77 6.95,16.99L5.95,17.34Q5.31,17.56 4.90,16.85L4.25,15.73" +
                "Q3.84,15.01 4.35,14.57L5.15,13.88Q5.66,13.44 5.66,12.63L5.66,11.37" +
                "Q5.66,10.56 5.15,10.12L4.35,9.43Q3.84,8.99 4.25,8.27L4.90,7.15" +
                "Q5.31,6.44 5.95,6.66L6.95,7.01Q7.58,7.23 8.28,6.83Z",
            circlePath(12f, 12f, 3.4f),
        ),
    )
}

/** 复制评论 / 复制标题 / 复制简介：双层超椭圆卡片（对齐 ColorOS 17 文件管理「复制」）。 */
internal val MenuCopyIcon: ImageVector by lazy {
    cos17MenuIcon(
        name = "MenuCopy",
        strokePaths = listOf(
            "M15.2,20.8H5.6C4.1,20.8 3.2,19.9 3.2,18.4V9.2C3.2,7.7 4.1,6.8 5.6,6.8" +
                "H15.2C16.7,6.8 17.6,7.7 17.6,9.2V18.4C17.6,19.9 16.7,20.8 15.2,20.8Z",
            "M7.4,5.0V4.9C7.4,3.7 8.3,2.8 9.5,2.8H18.7C19.9,2.8 20.8,3.7 20.8,4.9" +
                "V14.1C20.8,15.3 19.9,16.2 18.7,16.2H18.6",
        ),
    )
}

/** 切换线路：双线反向单钩切换箭（对齐 ColorOS 线性切换图标）。 */
internal val MenuSwitchLineIcon: ImageVector by lazy {
    cos17MenuIcon(
        name = "MenuSwitchLine",
        strokePaths = listOf(
            "M4.6,8.8H19.2",
            "M15.4,5.2L19.2,8.8",
            "M19.4,15.2H4.8",
            "M8.6,18.8L4.8,15.2",
        ),
    )
}

/** 切换 CDN：极简经纬网络地球。 */
internal val MenuCdnIcon: ImageVector by lazy {
    cos17MenuIcon(
        name = "MenuCdn",
        strokePaths = listOf(
            circlePath(12f, 12f, 8.8f),
            "M12.0,3.2C15.2,6.4 15.2,17.6 12.0,20.8",
            "M12.0,3.2C8.8,6.4 8.8,17.6 12.0,20.8",
            "M3.3,12.0H20.7",
        ),
    )
}

/** CDN 测速：极简仪表盘圆弧与指针。 */
internal val MenuSpeedTestIcon: ImageVector by lazy {
    cos17MenuIcon(
        name = "MenuSpeedTest",
        strokePaths = listOf(
            "M4.6,17.2A8.6,8.6 0 1,1 19.4,17.2",
            "M12.0,14.6L16.4,9.8",
            circlePath(12f, 14.6f, 1.3f),
        ),
    )
}

/** 停止 CDN 测速：圆润实心停止方块。 */
internal val MenuSpeedTestStopIcon: ImageVector by lazy {
    cos17MenuIcon(
        name = "MenuSpeedTestStop",
        strokePaths = emptyList(),
        fillPaths = listOf(
            "M8.4,5.2H15.6A3.2,3.2 0 0,1 18.8,8.4V15.6A3.2,3.2 0 0,1 15.6,18.8" +
                "H8.4A3.2,3.2 0 0,1 5.2,15.6V8.4A3.2,3.2 0 0,1 8.4,5.2Z",
        ),
    )
}

/** 重新 CDN 测速：顺时针单箭刷新圆弧。 */
internal val MenuSpeedTestRefreshIcon: ImageVector by lazy {
    cos17MenuIcon(
        name = "MenuSpeedTestRefresh",
        strokePaths = listOf(
            "M20.2,12.0A8.2,8.2 0 1,1 17.8,6.2",
            "M17.8,6.2L19.8,8.2",
            "M19.8,4.2V8.2H15.8",
        ),
    )
}

/** 黑听（仅听音频）：1.50dp 圆弧头梁耳机 + 胶囊耳罩。 */
internal val MenuAudioOnlyIcon: ImageVector by lazy {
    cos17MenuIcon(
        name = "MenuAudioOnly",
        strokePaths = listOf(
            "M4.2,14.2V11.8C4.2,7.3 7.7,4.0 12.0,4.0C16.3,4.0 19.8,7.3 19.8,11.8V14.2",
            "M6.0,12.4C4.9,12.4 4.2,13.1 4.2,14.2V17.4C4.2,18.6 4.9,19.4 6.1,19.4" +
                "H7.1C8.1,19.4 8.7,18.7 8.7,17.7V14.1C8.7,13.1 8.1,12.4 7.1,12.4Z",
            "M18.0,12.4C19.1,12.4 19.8,13.1 19.8,14.2V17.4C19.8,18.6 19.1,19.4 17.9,19.4" +
                "H16.9C15.9,19.4 15.3,18.7 15.3,17.7V14.1C15.3,13.1 15.9,12.4 16.9,12.4Z",
        ),
    )
}

/** 退出黑听（恢复画面）：耳机斜断线关闭。 */
internal val MenuExitAudioOnlyIcon: ImageVector by lazy {
    cos17MenuIcon(
        name = "MenuExitAudioOnly",
        strokePaths = listOf(
            "M4.2,14.2V11.8C4.2,9.7 5.0,7.8 6.4,6.4",
            "M9.4,4.5C10.3,4.2 11.1,4.0 12.0,4.0C16.3,4.0 19.8,7.3 19.8,11.8V14.2",
            "M6.0,12.4C4.9,12.4 4.2,13.1 4.2,14.2V17.4C4.2,18.6 4.9,19.4 6.1,19.4" +
                "H7.1C8.1,19.4 8.7,18.7 8.7,17.7V14.1C8.7,13.1 8.1,12.4 7.1,12.4Z",
            "M18.0,12.4C19.1,12.4 19.8,13.1 19.8,14.2V17.4C19.8,18.6 19.1,19.4 17.9,19.4" +
                "H16.9C15.9,19.4 15.3,18.7 15.3,17.7V17.0",
            "M3.8,3.8L18.2,18.2",
        ),
    )
}

/** 投屏：圆角屏框 + 左下投屏波纹。 */
internal val MenuCastIcon: ImageVector by lazy {
    cos17MenuIcon(
        name = "MenuCast",
        strokePaths = listOf(
            "M3.6,8.4V7.4C3.6,5.4 4.7,4.4 6.7,4.4H17.3C19.3,4.4 20.4,5.4 20.4,7.4" +
                "V16.0C20.4,18.0 19.3,19.0 17.3,19.0H14.4",
            "M3.6,11.6A7.4,7.4 0 0,1 11.0,19.0",
            "M3.6,14.9A4.1,4.1 0 0,1 7.7,19.0",
        ),
        fillPaths = listOf(
            circlePath(4.1f, 18.5f, 0.95f),
        ),
    )
}

/** 定时关闭：顶钮倒计时秒表（区别于首页「稍后再看」圆钟）。 */
internal val MenuSleepTimerIcon: ImageVector by lazy {
    cos17MenuIcon(
        name = "MenuSleepTimer",
        strokePaths = listOf(
            "M9.6,3.0H14.4",
            "M12.0,3.0V5.2",
            circlePath(12.0f, 13.0f, 7.7f),
            "M17.8,7.2L19.1,5.9",
            "M12.0,9.0V13.1L14.8,14.9",
        ),
    )
}

/** 详情页自动播放：超椭圆播放屏 + 圆润播放三角。 */
internal val MenuDetailAutoPlayIcon: ImageVector by lazy {
    cos17MenuIcon(
        name = "MenuDetailAutoPlay",
        strokePaths = listOf(
            "M6.8,4.8H17.2C19.6,4.8 20.6,5.8 20.6,8.2V15.8C20.6,18.2 19.6,19.2 17.2,19.2" +
                "H6.8C4.4,19.2 3.4,18.2 3.4,15.8V8.2C3.4,5.8 4.4,4.8 6.8,4.8Z",
            "M10.2,9.3L15.4,12.0L10.2,14.7Z",
        ),
    )
}

/** 详情页自动播放关闭：超椭圆播放屏 + 斜杠关闭。 */
internal val MenuDetailAutoPlayOffIcon: ImageVector by lazy {
    cos17MenuIcon(
        name = "MenuDetailAutoPlayOff",
        strokePaths = listOf(
            "M10.2,4.8H17.2C19.6,4.8 20.6,5.8 20.6,8.2V15.4",
            "M18.6,18.9C18.2,19.1 17.7,19.2 17.2,19.2H6.8C4.4,19.2 3.4,18.2 3.4,15.8" +
                "V8.2C3.4,7.3 3.5,6.6 3.9,6.0",
            "M13.2,10.9L15.4,12.0L14.2,12.6",
            "M10.2,12.4V14.7L12.0,13.8",
            "M4.0,4.0L20.0,20.0",
        ),
    )
}

/** 画面比例：圆角画框 + 对角缩放角标。 */
internal val MenuAspectRatioIcon: ImageVector by lazy {
    cos17MenuIcon(
        name = "MenuAspectRatio",
        strokePaths = listOf(
            "M6.4,5.0H17.6C19.8,5.0 20.8,6.0 20.8,8.2V15.8C20.8,18.0 19.8,19.0 17.6,19.0" +
                "H6.4C4.2,19.0 3.2,18.0 3.2,15.8V8.2C3.2,6.0 4.2,5.0 6.4,5.0Z",
            "M7.0,11.2V8.6H9.6",
            "M17.0,12.8V15.4H14.4",
        ),
    )
}

/** 自动连播：跑道形双向循环箭。 */
internal val MenuLoopPlayIcon: ImageVector by lazy {
    cos17MenuIcon(
        name = "MenuLoopPlay",
        strokePaths = listOf(
            "M17.2,7.4H8.0C5.3,7.4 3.6,9.2 3.6,11.8C3.6,12.7 3.8,13.5 4.2,14.2",
            "M15.1,5.1L17.6,7.4L15.1,9.7",
            "M6.8,16.6H16.0C18.7,16.6 20.4,14.8 20.4,12.2C20.4,11.3 20.2,10.5 19.8,9.8",
            "M8.9,14.3L6.4,16.6L8.9,18.9",
        ),
    )
}

/** 提交空降片段：跨进度条抛物线跳转箭。 */
internal val MenuSubmitSponsorIcon: ImageVector by lazy {
    cos17MenuIcon(
        name = "MenuSubmitSponsor",
        strokePaths = listOf(
            "M4.8,13.6C7.2,6.8 16.8,6.8 19.2,13.6",
            "M16.4,12.6L19.2,13.8L20.1,10.8",
            "M3.6,18.2H8.6",
            "M11.6,18.2H15.0",
            "M18.0,18.2H20.4",
        ),
    )
}

/** 顶栏设置：ColorOS 双轨空心滑块（区分「我的 → 设置」大齿轮）。 */
internal val MenuTopBarSettingsIcon: ImageVector by lazy {
    cos17MenuIcon(
        name = "MenuTopBarSettings",
        strokePaths = listOf(
            "M3.8,8.2H6.8",
            "M11.4,8.2H20.2",
            circlePath(9.1f, 8.2f, 2.3f),
            "M3.8,15.8H12.6",
            "M17.2,15.8H20.2",
            circlePath(14.9f, 15.8f, 2.3f),
        ),
    )
}

/** 视频信息统计：超椭圆框 + 三柱统计条。 */
internal val MenuStatsIcon: ImageVector by lazy {
    cos17MenuIcon(
        name = "MenuStats",
        strokePaths = listOf(
            "M6.8,3.8H17.2C19.6,3.8 20.6,4.8 20.6,7.2V16.8C20.6,19.2 19.6,20.2 17.2,20.2" +
                "H6.8C4.4,20.2 3.4,19.2 3.4,16.8V7.2C3.4,4.8 4.4,3.8 6.8,3.8Z",
            "M8.3,16.0V12.2",
            "M12.0,16.0V8.0",
            "M15.7,16.0V10.6",
        ),
    )
}

/** 本地屏蔽该 UP 主：圆润人像 + 右下角减号圆环。 */
internal val MenuLocalBlockUserIcon: ImageVector by lazy {
    cos17MenuIcon(
        name = "MenuLocalBlockUser",
        strokePaths = listOf(
            circlePath(10.0f, 7.2f, 3.4f),
            "M3.6,19.2C3.6,15.6 6.2,13.8 10.0,13.8C10.7,13.8 11.3,13.9 11.8,14.0",
            circlePath(16.8f, 16.8f, 3.4f),
            "M15.1,16.8H18.5",
        ),
    )
}

/** 取消本地屏蔽 / 取消屏蔽该 UP 主：圆润人像 + 右下角对勾圆环。 */
internal val MenuUnblockUserIcon: ImageVector by lazy {
    cos17MenuIcon(
        name = "MenuUnblockUser",
        strokePaths = listOf(
            circlePath(10.0f, 7.2f, 3.4f),
            "M3.6,19.2C3.6,15.6 6.2,13.8 10.0,13.8C10.7,13.8 11.3,13.9 11.8,14.0",
            circlePath(16.8f, 16.8f, 3.4f),
            "M15.1,16.8L16.3,18.0L18.6,15.6",
        ),
    )
}

/** 查看全部：圆润超椭圆窗口 + 右上打开箭头。 */
internal val MenuViewAllIcon: ImageVector by lazy {
    cos17MenuIcon(
        name = "MenuViewAll",
        strokePaths = listOf(
            "M13.4,4.2H7.2C4.8,4.2 3.8,5.2 3.8,7.6V16.8C3.8,19.2 4.8,20.2 7.2,20.2H16.4C18.8,20.2 19.8,19.2 19.8,16.8V10.6",
            "M14.6,4.2H19.8V9.4",
            "M11.6,12.4L19.4,4.6",
        ),
    )
}

/** 默认展开：上下双层卡片叠排（回到多区块默认展开视图）。 */
internal val MenuDefaultExpandIcon: ImageVector by lazy {
    cos17MenuIcon(
        name = "MenuDefaultExpand",
        strokePaths = listOf(
            "M6.4,4.0H17.6C19.4,4.0 20.2,4.8 20.2,6.6V8.6C20.2,10.4 19.4,11.2 17.6,11.2H6.4C4.6,11.2 3.8,10.4 3.8,8.6V6.6C3.8,4.8 4.6,4.0 6.4,4.0Z",
            "M6.4,13.6H17.6C19.4,13.6 20.2,14.4 20.2,16.2V17.4C20.2,19.2 19.4,20.0 17.6,20.0H6.4C4.6,20.0 3.8,19.2 3.8,17.4V16.2C3.8,14.4 4.6,13.6 6.4,13.6Z",
        ),
    )
}

/** 横屏列数设置：2×2 圆角方格网格（对齐 ColorOS 17 线性图标）。 */
internal val MenuGridColumnsIcon: ImageVector by lazy {
    cos17MenuIcon(
        name = "MenuGridColumns",
        strokePaths = listOf(
            "M5.4,4.0H8.6C9.7,4.0 10.4,4.7 10.4,5.8V9.0C10.4,10.1 9.7,10.8 8.6,10.8H5.4C4.3,10.8 3.6,10.1 3.6,9.0V5.8C3.6,4.7 4.3,4.0 5.4,4.0Z",
            "M15.4,4.0H18.6C19.7,4.0 20.4,4.7 20.4,5.8V9.0C20.4,10.1 19.7,10.8 18.6,10.8H15.4C14.3,10.8 13.6,10.1 13.6,9.0V5.8C13.6,4.7 14.3,4.0 15.4,4.0Z",
            "M5.4,13.2H8.6C9.7,13.2 10.4,13.9 10.4,15.0V18.2C10.4,19.3 9.7,20.0 8.6,20.0H5.4C4.3,20.0 3.6,19.3 3.6,18.2V15.0C3.6,13.9 4.3,13.2 5.4,13.2Z",
            "M15.4,13.2H18.6C19.7,13.2 20.4,13.9 20.4,15.0V18.2C20.4,19.3 19.7,20.0 18.6,20.0H15.4C14.3,20.0 13.6,19.3 13.6,18.2V15.0C13.6,13.9 14.3,13.2 15.4,13.2Z",
        ),
    )
}
