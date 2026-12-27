package erl.bilico.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.dualtone.Bangumi
import io.github.suqi8.coui.kmp.icon.dualtone.Downloads
import io.github.suqi8.coui.kmp.icon.dualtone.Favorites
import io.github.suqi8.coui.kmp.icon.dualtone.Following
import io.github.suqi8.coui.kmp.icon.dualtone.History
import io.github.suqi8.coui.kmp.icon.dualtone.Logout
import io.github.suqi8.coui.kmp.icon.dualtone.Message
import io.github.suqi8.coui.kmp.icon.dualtone.SettingsGear
import io.github.suqi8.coui.kmp.icon.dualtone.SwitchAccount
import io.github.suqi8.coui.kmp.icon.dualtone.WatchLater
import io.github.suqi8.coui.kmp.icon.line.NavDynamic as LineNavDynamic
import io.github.suqi8.coui.kmp.icon.line.NavHome as LineNavHome
import io.github.suqi8.coui.kmp.icon.line.NavMe as LineNavMe
import io.github.suqi8.coui.kmp.icon.solid.NavDynamic as SolidNavDynamic
import io.github.suqi8.coui.kmp.icon.solid.NavHome as SolidNavHome
import io.github.suqi8.coui.kmp.icon.solid.NavMe as SolidNavMe

internal val NavHomeOutlineIcon: ImageVector
    get() = COUIIcons.Line.LineNavHome

internal val NavHomeFilledIcon: ImageVector
    get() = COUIIcons.Solid.SolidNavHome

internal val NavDynamicOutlineIcon: ImageVector
    get() = COUIIcons.Line.LineNavDynamic

internal val NavDynamicFilledIcon: ImageVector
    get() = COUIIcons.Solid.SolidNavDynamic

internal val NavMeOutlineIcon: ImageVector
    get() = COUIIcons.Line.LineNavMe

internal val NavMeFilledIcon: ImageVector
    get() = COUIIcons.Solid.SolidNavMe

internal val MeHistoryIcon: ImageVector
    get() = COUIIcons.DualTone.History

internal val MeMessageIcon: ImageVector
    get() = COUIIcons.DualTone.Message

internal val MeFavoritesIcon: ImageVector
    get() = COUIIcons.DualTone.Favorites

internal val MeWatchLaterIcon: ImageVector
    get() = COUIIcons.DualTone.WatchLater

internal val MeDownloadsIcon: ImageVector
    get() = COUIIcons.DualTone.Downloads

internal val MeBangumiIcon: ImageVector
    get() = COUIIcons.DualTone.Bangumi

internal val MeFollowIcon: ImageVector
    get() = COUIIcons.DualTone.Following

internal val MeSettingsIcon: ImageVector
    get() = COUIIcons.DualTone.SettingsGear

internal val MeSwitchAccountIcon: ImageVector
    get() = COUIIcons.DualTone.SwitchAccount

internal val MeLogoutIcon: ImageVector
    get() = COUIIcons.DualTone.Logout

internal val MeWebQrAuthorizationIcon: ImageVector by lazy {
    unifiedStrokeIcon(
        name = "MeWebQrAuthorization",
        paths = listOf(
            "M4.5,9V5.8C4.5,5.08 5.08,4.5 5.8,4.5H9",
            "M15,4.5H18.2C18.92,4.5 19.5,5.08 19.5,5.8V9",
            "M19.5,15V18.2C19.5,18.92 18.92,19.5 18.2,19.5H15",
            "M9,19.5H5.8C5.08,19.5 4.5,18.92 4.5,18.2V15",
            "M7.4,7.4H10.2V10.2H7.4Z",
            "M13.8,7.4H16.6V10.2H13.8Z",
            "M7.4,13.8H10.2V16.6H7.4Z",
            "M13.4,13.4H15.4V15.4H13.4Z",
            "M16.8,16.8H18.6V18.6H16.8Z",
        ),
    )
}

internal data class VectorLayer(
    val path: String,
    val alpha: Float = 1f,
    val evenOdd: Boolean = false,
    val strokeWidth: Float = 0f,
)

internal fun unifiedStrokeIcon(name: String, paths: List<String>): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        paths.forEach { path ->
            addPath(
                pathData = addPathNodes(path),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = UNIFIED_STROKE_WIDTH,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
    }.build()

internal fun dualToneVector(name: String, layers: List<VectorLayer>): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        layers.forEach { layer ->
            if (layer.strokeWidth > 0f) {
                addPath(
                    pathData = addPathNodes(layer.path),
                    stroke = SolidColor(Color.Black),
                    strokeAlpha = layer.alpha,
                    strokeLineWidth = layer.strokeWidth,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            } else {
                addPath(
                    pathData = addPathNodes(layer.path),
                    fill = SolidColor(Color.Black),
                    fillAlpha = layer.alpha,
                    pathFillType = if (layer.evenOdd) PathFillType.EvenOdd else PathFillType.NonZero,
                )
            }
        }
    }.build()

internal fun circlePath(cx: Float, cy: Float, r: Float): String =
    "M${cx - r},$cy A$r,$r 0 1,0 ${cx + r},$cy A$r,$r 0 1,0 ${cx - r},$cy Z"

internal fun roundedRectPath(x: Float, y: Float, w: Float, h: Float, r: Float): String {
    val rr = r.coerceAtMost(minOf(w, h) / 2f)
    val x2 = x + w
    val y2 = y + h
    return "M${x + rr},$y H${x2 - rr} A$rr,$rr 0 0,1 $x2,${y + rr} V${y2 - rr} " +
        "A$rr,$rr 0 0,1 ${x2 - rr},$y2 H${x + rr} A$rr,$rr 0 0,1 $x,${y2 - rr} " +
        "V${y + rr} A$rr,$rr 0 0,1 ${x + rr},$y Z"
}

internal const val UNIFIED_STROKE_WIDTH = 1.8f
internal const val SECONDARY_ALPHA = 0.38f

// ---------- 设置一级页面 ColorOS 17 双色负空间入口图标（补齐 coui-icons 未覆盖项） ----------

/** 设置·播放器：柔透圆角屏幕 + 实心圆角播放三角。 */
internal val SettingsPlayerIcon: ImageVector by lazy {
    val screen = roundedRectPath(2.4f, 4.2f, 19.2f, 15.6f, 4.4f)
    val play = "M9.75,9.05C9.75,8.28 10.6,7.82 11.24,8.22L16.1,11.17" +
        "C16.72,11.55 16.72,12.45 16.1,12.83L11.24,15.78C10.6,16.18 9.75,15.72 9.75,14.95V9.05Z"
    dualToneVector(
        name = "SettingsPlayer",
        layers = listOf(
            VectorLayer(path = screen + play, alpha = SECONDARY_ALPHA, evenOdd = true),
            VectorLayer(path = play),
        ),
    )
}

/** 设置·弹幕：柔透圆润气泡 + 两条错位实心胶囊弹幕条纹。 */
internal val SettingsDanmakuIcon: ImageVector by lazy {
    val bubble = "M12,3.4C6.7,3.4 2.5,7.05 2.5,11.55C2.5,13.85 3.6,15.92 5.4,17.4" +
        "L4.7,20.3C4.52,21.02 5.25,21.62 5.92,21.28L9.2,19.58C10.1,19.72 11.04,19.8 12,19.8" +
        "C17.3,19.8 21.5,16.1 21.5,11.55C21.5,7.05 17.3,3.4 12,3.4Z"
    val bars = roundedRectPath(7.0f, 8.5f, 10.0f, 2.1f, 1.05f) +
        roundedRectPath(7.0f, 12.6f, 6.8f, 2.1f, 1.05f)
    dualToneVector(
        name = "SettingsDanmaku",
        layers = listOf(
            VectorLayer(path = bubble + bars, alpha = SECONDARY_ALPHA, evenOdd = true),
            VectorLayer(path = bars),
        ),
    )
}

/** 设置·空降助手：柔透圆角方框 + 实心跳过片段双形。 */
internal val SettingsSponsorIcon: ImageVector by lazy {
    val box = roundedRectPath(2.8f, 4.0f, 18.4f, 16.0f, 4.6f)
    val skip = "M6.8,8.55C6.8,7.92 7.52,7.55 8.05,7.9L12.75,11.15" +
        "C13.22,11.48 13.22,12.18 12.75,12.51L8.05,15.76C7.52,16.11 6.8,15.74 6.8,15.11V8.55Z" +
        roundedRectPath(14.5f, 7.8f, 2.3f, 8.1f, 1.15f)
    dualToneVector(
        name = "SettingsSponsor",
        layers = listOf(
            VectorLayer(path = box + skip, alpha = SECONDARY_ALPHA, evenOdd = true),
            VectorLayer(path = skip),
        ),
    )
}

/** 设置·内容过滤与屏蔽：柔透圆润盾牌 + 实心禁行斜圈。 */
internal val SettingsBlockIcon: ImageVector by lazy {
    val shield = "M12,2.7C12.45,2.7 12.9,2.82 13.35,3.02L18.55,5.15" +
        "C19.58,5.58 20.2,6.52 20.2,7.65V12.35C20.2,16.55 16.95,19.45 12.9,21.15" +
        "C12.32,21.39 11.68,21.39 11.1,21.15C7.05,19.45 3.8,16.55 3.8,12.35V7.65" +
        "C3.8,6.52 4.42,5.58 5.45,5.15L10.65,3.02C11.1,2.82 11.55,2.7 12,2.7Z"
    val outer = circlePath(12f, 11.8f, 4.45f)
    val upperCut = "M10.715,9.313 A2.8,2.8 0 0,1 14.487,13.085 Z"
    val lowerCut = "M13.285,14.287 A2.8,2.8 0 0,1 9.513,10.515 Z"
    val forbid = outer + upperCut + lowerCut
    dualToneVector(
        name = "SettingsBlock",
        layers = listOf(
            VectorLayer(path = shield + forbid, alpha = SECONDARY_ALPHA, evenOdd = true),
            VectorLayer(path = forbid, evenOdd = true),
        ),
    )
}

/** 设置·存储：柔透文件夹 + 实心双段存储容量条。 */
internal val SettingsStorageIcon: ImageVector by lazy {
    val folder = "M2.5,7.2C2.5,5.1 4.1,3.5 6.2,3.5H9.1C10.15,3.5 11.1,4.02 11.68,4.88" +
        "L12.4,5.95H17.8C19.9,5.95 21.5,7.55 21.5,9.65V16.8C21.5,18.9 19.9,20.5 17.8,20.5" +
        "H6.2C4.1,20.5 2.5,18.9 2.5,16.8V7.2Z"
    val bars = roundedRectPath(6.5f, 10.5f, 11.0f, 2.2f, 1.1f) +
        roundedRectPath(6.5f, 14.3f, 6.8f, 2.2f, 1.1f)
    dualToneVector(
        name = "SettingsStorage",
        layers = listOf(
            VectorLayer(path = folder + bars, alpha = SECONDARY_ALPHA, evenOdd = true),
            VectorLayer(path = bars),
        ),
    )
}

/** 设置·实验室：柔透圆角锥形烧瓶 + 实心液面与气泡。 */
internal val SettingsLabIcon: ImageVector by lazy {
    val flask = "M9.3,3.2H14.7C15.25,3.2 15.7,3.65 15.7,4.2C15.7,4.75 15.25,5.2 14.7,5.2" +
        "H14.1V8.65L19.1,16.95C19.85,18.2 18.95,19.8 17.48,19.8H6.52" +
        "C5.05,19.8 4.15,18.2 4.9,16.95L9.9,8.65V5.2H9.3C8.75,5.2 8.3,4.75 8.3,4.2" +
        "C8.3,3.65 8.75,3.2 9.3,3.2Z"
    val liquid = "M8.35,13.6H15.65L17.45,16.58C17.75,17.08 17.39,17.72 16.81,17.72" +
        "H7.19C6.61,17.72 6.25,17.08 6.55,16.58L8.35,13.6Z" +
        circlePath(10.8f, 10.6f, 1.05f) +
        circlePath(13.4f, 11.7f, 0.85f)
    dualToneVector(
        name = "SettingsLab",
        layers = listOf(
            VectorLayer(path = flask + liquid, alpha = SECONDARY_ALPHA, evenOdd = true),
            VectorLayer(path = liquid),
        ),
    )
}
