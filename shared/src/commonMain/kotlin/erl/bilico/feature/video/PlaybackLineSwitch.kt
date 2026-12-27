package erl.bilico.feature.video

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import erl.bilico.platform.uptimeMillis
import erl.bilico.player.BiliPlayer
import erl.bilico.player.PlayerStates
import erl.bilico.ui.BlurEffectsEnabled
import io.github.suqi8.coui.kmp.basic.ButtonDefaults
import io.github.suqi8.coui.kmp.basic.ButtonSize
import io.github.suqi8.coui.kmp.basic.GradientStrokeStyle
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.InnerShadowStyle
import io.github.suqi8.coui.kmp.basic.MaterialShadowEdgeDefaults
import io.github.suqi8.coui.kmp.basic.MaterialStrokeParams
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.basic.TextButton
import io.github.suqi8.coui.kmp.basic.couiGlassSurface
import io.github.suqi8.coui.kmp.basic.materialShadowEdge
import io.github.suqi8.coui.kmp.blur.LocalBackdrop
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Refresh
import io.github.suqi8.coui.kmp.squircle.SquircleDefaults
import io.github.suqi8.coui.kmp.squircle.SquircleShape
import io.github.suqi8.coui.kmp.squircle.squircleSurface
import io.github.suqi8.coui.kmp.theme.COUITheme
import kotlinx.coroutines.delay

/**
 * 播放健康度采样：前台连续缓冲或播放位置持续不走达到 6 秒，才判定线路不流畅。
 *
 * 只认「用户本来就在播」的情况：暂停、播完、还没真正起播都不计。
 * 起播阶段单独留了预热窗口；后台暂停采样时只重建时间基线，不把后台间隔算作卡顿。
 */
internal class PlaybackHealthSampler {
    private var lastTickAtMs = 0L
    private var lastPositionMs = 0L
    private var warmupUntilMs = 0L
    private var started = false
    private var stallMs = 0L
    private var unhealthy = false

    fun reset(nowMs: Long) {
        lastTickAtMs = nowMs
        lastPositionMs = 0L
        warmupUntilMs = nowMs + WARMUP_MS
        started = false
        stallMs = 0L
        unhealthy = false
    }

    /** 暂停计时但保留已累计的前台卡顿；恢复后的首个样本只建立新基线。 */
    fun pause() {
        lastTickAtMs = 0L
    }

    fun sample(
        nowMs: Long,
        positionMs: Long,
        playWhenReady: Boolean,
        playbackState: Int,
    ): Boolean {
        if (unhealthy) return true
        if (lastTickAtMs == 0L) {
            lastTickAtMs = nowMs
            lastPositionMs = positionMs
            return false
        }
        val elapsed = nowMs - lastTickAtMs
        if (elapsed <= 0L) return false
        val previousPosition = lastPositionMs
        lastTickAtMs = nowMs
        lastPositionMs = positionMs

        if (!playWhenReady ||
            playbackState == PlayerStates.STATE_ENDED ||
            playbackState == PlayerStates.STATE_IDLE
        ) {
            stallMs = 0L
            return false
        }
        if (positionMs >= STARTED_POSITION_MS) started = true
        if (!started || nowMs < warmupUntilMs) {
            stallMs = 0L
            return false
        }

        val advanced = positionMs - previousPosition
        val buffering = playbackState == PlayerStates.STATE_BUFFERING
        val stalled = buffering || advanced < (elapsed * STALL_RATIO).toLong()
        if (stalled) {
            stallMs += elapsed
        } else {
            stallMs = 0L
        }
        if (stallMs >= CONTINUOUS_STALL_MS) unhealthy = true
        return unhealthy
    }

    private companion object {
        const val WARMUP_MS = 2_500L
        const val STARTED_POSITION_MS = 800L
        const val STALL_RATIO = 0.2
        const val CONTINUOUS_STALL_MS = 6_000L
    }
}

/**
 * 监视 [player] 是否不流畅。只有 [active]、应用处于 resumed 状态且开关打开时才采样；
 * 后台只暂停采样基线，不把后台间隔计入卡顿；[resetKey] 变化会清空累计状态并重新计时。
 */
@Composable
internal fun rememberPlaybackUnhealthy(
    player: BiliPlayer?,
    enabled: Boolean,
    active: Boolean,
    resetKey: Any?,
): Boolean {
    var unhealthy by remember { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current
    var appResumed by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    val currentAppResumed by rememberUpdatedState(appResumed)
    val sampler = remember(player) { PlaybackHealthSampler() }
    DisposableEffect(lifecycleOwner, sampler) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> appResumed = true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    appResumed = false
                    sampler.pause()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(player, enabled, active, resetKey) {
        if (player == null) return@LaunchedEffect
        sampler.reset(uptimeMillis())
        unhealthy = false
        if (!enabled || !active) return@LaunchedEffect
        while (true) {
            delay(SAMPLE_INTERVAL_MS)
            if (!currentAppResumed) {
                sampler.pause()
                continue
            }
            val poor = sampler.sample(
                nowMs = uptimeMillis(),
                positionMs = player.currentPosition,
                playWhenReady = player.playWhenReady,
                playbackState = player.playbackState,
            )
            if (poor != unhealthy) unhealthy = poor
        }
    }
    return unhealthy
}

private val PlayerGlassCardColor = Color(0xE016171B)
private val PlayerGlassCardStroke = MaterialStrokeParams(
    edgeAlpha = 0.55f,
    edgeWidth = 1.5.dp,
    edgeAngle = 0f,
    shadowFadeIn = 0.04f,
    shadowFadeOut = 0.9f,
    shadowFadeScale = 1f,
)

/**
 * 播放器右下角浮窗共用的 COUI 光感玻璃容器：
 * 填充与 [materialShadowEdge] 统一使用 [SquircleDefaults.Weight]（2.5f），确保描边 SDF 与圆角轮廓完全重合。
 */
@Composable
internal fun Modifier.playerFloatingGlassCard(cornerRadius: Dp): Modifier {
    val shape = remember(cornerRadius) { SquircleShape(cornerRadius) }
    val blurEnabled = BlurEffectsEnabled
    if (!blurEnabled) {
        return this
            .squircleSurface(
                color = Color(0xFF16171B),
                cornerRadius = cornerRadius,
                weight = SquircleDefaults.Weight,
            )
            .clip(shape)
    }
    val rimBrush = remember {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.22f),
                Color.White.copy(alpha = 0.07f),
            ),
        )
    }
    val backdrop = LocalBackdrop.current
    return this
        .couiGlassSurface(
            backdrop = backdrop,
            shape = shape,
            containerColor = PlayerGlassCardColor,
            fallback = Modifier.squircleSurface(
                color = PlayerGlassCardColor,
                cornerRadius = cornerRadius,
                weight = SquircleDefaults.Weight,
            ),
            containerAlpha = 0.78f,
        )
        .materialShadowEdge(
            stroke = PlayerGlassCardStroke,
            fallback = Modifier.border(0.75.dp, rimBrush, shape),
            cornerWeight = MaterialShadowEdgeDefaults.SquircleCornerWeight,
            cornerRadius = cornerRadius,
            edgeStyle = GradientStrokeStyle.EDGE_STYLE_2,
            shadowStyle = InnerShadowStyle.SHADOW_STYLE_0,
        )
        .clip(shape)
}

/** 播放器右下角的换线提示：视频不流畅时由用户决定是否切换。 */
@Composable
internal fun BoxScope.PlaybackLineSwitchPrompt(
    fullscreen: Boolean,
    bottomPad: Dp,
    endPad: Dp,
    onSwitch: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = COUITheme.colorScheme
    val cornerRadius = if (fullscreen) 20.dp else 18.dp
    val buttonStyle = COUITheme.textStyles.footnote1.copy(fontSize = 12.5.sp)
    val buttonPadding = PaddingValues(horizontal = 8.dp, vertical = 5.dp)

    Column(
        modifier = modifier
            .align(Alignment.BottomEnd)
            .padding(end = endPad, bottom = bottomPad)
            .width(if (fullscreen) 276.dp else 252.dp)
            .playerFloatingGlassCard(cornerRadius = cornerRadius)
            .padding(
                start = if (fullscreen) 14.dp else 12.dp,
                top = if (fullscreen) 13.dp else 11.dp,
                end = if (fullscreen) 14.dp else 12.dp,
                bottom = if (fullscreen) 12.dp else 11.dp,
            )
            .testTag("playback_line_switch_prompt"),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = COUIIcons.Refresh,
                contentDescription = null,
                tint = scheme.primary,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(7.dp))
            Text(
                text = "当前播放不流畅",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
            )
        }
        Spacer(Modifier.height(5.dp))
        Text(
            text = "这条线路可能比较拥挤，切换线路通常会更快",
            fontSize = 12.sp,
            lineHeight = 16.5.sp,
            color = Color.White.copy(alpha = 0.70f),
        )
        Spacer(Modifier.height(11.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(
                text = "暂不",
                onClick = onDismiss,
                size = ButtonSize.Small,
                minWidth = 0.dp,
                minHeight = 32.dp,
                cornerRadius = 16.dp,
                insideMargin = buttonPadding,
                textStyle = buttonStyle.copy(fontWeight = FontWeight.Medium),
                colors = ButtonDefaults.textButtonColors(
                    color = Color.White.copy(alpha = 0.11f),
                    textColor = Color.White.copy(alpha = 0.88f),
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("playback_line_switch_dismiss"),
            )
            TextButton(
                text = "切换线路",
                onClick = onSwitch,
                size = ButtonSize.Small,
                minWidth = 0.dp,
                minHeight = 32.dp,
                cornerRadius = 16.dp,
                insideMargin = buttonPadding,
                textStyle = buttonStyle.copy(fontWeight = FontWeight.SemiBold),
                colors = ButtonDefaults.textButtonColorsPrimary(
                    color = scheme.primary,
                    textColor = scheme.onPrimary,
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("playback_line_switch_confirm"),
            )
        }
    }
}

private const val SAMPLE_INTERVAL_MS = 500L
