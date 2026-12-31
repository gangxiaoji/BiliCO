package erl.bilico.feature.dynamic

import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size as ComposeSize
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import erl.bilico.platform.LocalScreenConfig
import erl.bilico.platform.LocalPlatformContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Size
import erl.bilico.data.network.BiliClient
import erl.bilico.platform.LONG_IMAGE_ORIGINAL_MAX_WIDTH
import erl.bilico.platform.LONG_IMAGE_TILE_THRESHOLD_HEIGHT
import erl.bilico.platform.LONG_IMAGE_TILE_THRESHOLD_WIDTH
import erl.bilico.ui.ImageOrigins
import erl.bilico.ui.ThumbBounds
import io.github.suqi8.coui.kmp.utils.CouiHapticEffect
import io.github.suqi8.coui.kmp.utils.rememberCouiHaptic
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max

/** 看图单页缩放、长图滚动边缘震动、未放大任意方向拖拽退出手势层与独立视觉层。 */
@Composable
internal fun ZoomableImage(
    keyUrl: String,
    requestUrl: String,
    thumbModel: String?,
    original: Boolean,
    sourceWidth: Int,
    sourceHeight: Int,
    previewTargetWidthPx: Int,
    biliClient: BiliClient?,
    isCurrent: Boolean,
    isSettledElsewhere: Boolean,
    canPage: Boolean,
    isPagerScrolling: () -> Boolean,
    canStartDismiss: () -> Boolean,
    progress: () -> Float,
    origins: ImageOrigins,
    frame: ViewerFrame,
    onTap: () -> Unit,
    onDismissRelease: (Velocity, ComposeSize, Offset, Boolean) -> Unit,
) {
    val context = coil3.compose.LocalPlatformContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val currentCanPage by rememberUpdatedState(canPage)
    val currentIsPagerScrolling by rememberUpdatedState(isPagerScrolling)
    val currentCanStartDismiss by rememberUpdatedState(canStartDismiss)
    val currentOnDismissRelease by rememberUpdatedState(onDismissRelease)

    var box by remember { mutableStateOf(IntSize.Zero) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var placed by remember(keyUrl) { mutableStateOf(false) }
    val glide = remember { mutableStateOf<Job?>(null) }
    var loaded by remember(keyUrl, requestUrl) { mutableStateOf(false) }
    var reveal by remember(keyUrl, requestUrl) { mutableFloatStateOf(0f) }
    var tileUnavailable by remember(keyUrl, requestUrl) { mutableStateOf(false) }
    var hasTiledContent by remember(keyUrl) { mutableStateOf(false) }
    var thumbIntrinsicAspect by remember(thumbModel) { mutableStateOf<Float?>(null) }

    val couiHaptic = rememberCouiHaptic()
    var edgeHit by remember(keyUrl) { mutableIntStateOf(0) }

    val effectiveAspect = frame.aspects[keyUrl] ?: origins.aspectOf(keyUrl)
    val thumbAspect = thumbIntrinsicAspect ?: thumbModel?.takeIf { it.contains("_1c.") }?.let { 1f }
    val isLongAspect = effectiveAspect != null && effectiveAspect < LongImageAspect
    val knownLarge = sourceHeight > LONG_IMAGE_TILE_THRESHOLD_HEIGHT || sourceWidth > LONG_IMAGE_TILE_THRESHOLD_WIDTH
    val unknownSourceSize = sourceWidth <= 0 || sourceHeight <= 0
    val useTiled = isLongAspect && (knownLarge || unknownSourceSize) && !tileUnavailable
    val tileTargetWidthPx = if (original) LONG_IMAGE_ORIGINAL_MAX_WIDTH else previewTargetWidthPx

    val screenWidthPx = with(density) { LocalScreenConfig.current.screenWidthDp.dp.roundToPx() }
    val decodeSize = effectiveAspect?.takeIf { it < LongImageAspect }?.let { aspect ->
        val width = screenWidthPx.coerceAtLeast(1)
        val height = (width / aspect).toInt().coerceAtLeast(1)
        Size(width, minOf(height, (MaxDecodePixels / width).coerceAtLeast(1)))
    }

    val model: ImageRequest = remember(requestUrl, original, context, decodeSize) {
        ImageRequest.Builder(context)
            .data(requestUrl)
            .apply {
                if (original) {
                    size(Size.ORIGINAL)
                } else if (decodeSize != null) {
                    size(decodeSize)
                }
            }
            .build()
    }

    fun shown(): ComposeSize {
        val aspect = effectiveAspect ?: return ComposeSize(box.width.toFloat(), box.height.toFloat())
        return restSize(box.width.toFloat(), box.height.toFloat(), aspect)
    }

    fun limit(at: Float): Offset {
        val size = shown()
        return Offset(
            max(0f, (size.width * at - box.width) / 2f),
            max(0f, (size.height * at - box.height) / 2f),
        )
    }

    fun clamp(value: Offset, at: Float): Offset {
        val max = limit(at)
        return Offset(value.x.coerceIn(-max.x, max.x), value.y.coerceIn(-max.y, max.y))
    }

    fun restPosition(): Offset = Offset(0f, limit(1f).y)

    /** 图片左上角在视觉图层坐标系里的位置：居中摆放后叠加当前平移量。 */
    fun imageTopLeft(): Offset {
        val rest = shown()
        if (box == IntSize.Zero) return Offset.Zero
        return Offset(
            (box.width - rest.width) / 2f + offset.x,
            (box.height - rest.height) / 2f + offset.y,
        )
    }

    fun zoomedOffset(from: Offset, by: Float, focus: Offset): Offset {
        val centre = Offset(box.width / 2f, box.height / 2f)
        return from * by + (focus - centre) * (1f - by)
    }

    fun toggleZoom(focus: Offset) {
        val startScale = scale
        val startOffset = offset
        val targetScale = if (startScale > 1f + ZoomEpsilon) 1f else DoubleTapZoom
        val targetOffset = if (targetScale == 1f) {
            clamp(startOffset, 1f)
        } else {
            clamp(zoomedOffset(startOffset, targetScale / startScale, focus), targetScale)
        }
        scope.launch {
            animate(0f, 1f, animationSpec = tween(ZoomMillis)) { t, _ ->
                scale = lerp(startScale, targetScale, t)
                offset = Offset(lerp(startOffset.x, targetOffset.x, t), lerp(startOffset.y, targetOffset.y, t))
            }
        }
    }

    fun flingBy(velocity: Float) {
        val max = limit(scale).y
        if (max <= 0f || abs(velocity) < FlingMinVelocity) return
        if ((offset.y <= -max + 0.5f && velocity < 0f) || (offset.y >= max - 0.5f && velocity > 0f)) return
        glide.value?.cancel()
        glide.value = scope.launch {
            AnimationState(initialValue = offset.y, initialVelocity = velocity)
                .animateDecay(exponentialDecay(frictionMultiplier = 1.2f)) {
                    offset = Offset(offset.x, value.coerceIn(-max, max))
                    when {
                        value <= -max -> {
                            if (edgeHit != -1) {
                                edgeHit = -1
                                couiHaptic(CouiHapticEffect.EdgeList)
                            }
                            cancelAnimation()
                        }
                        value >= max -> {
                            if (edgeHit != 1) {
                                edgeHit = 1
                                couiHaptic(CouiHapticEffect.EdgeList)
                            }
                            cancelAnimation()
                        }
                        value > -max + 2f && value < max - 2f -> edgeHit = 0
                    }
                }
        }
    }

    fun rebound() {
        val from = scale
        if (from >= 1f - ZoomEpsilon) return
        glide.value?.cancel()
        glide.value = scope.launch {
            val settleBack = spring<Float>(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMedium,
            )
            animate(from, 1f, animationSpec = settleBack) { value, _ ->
                scale = value
                offset = clamp(offset, value)
            }
        }
    }

    LaunchedEffect(isCurrent, box, effectiveAspect) {
        if (box == IntSize.Zero || effectiveAspect == null) return@LaunchedEffect
        if (isCurrent && !placed) {
            offset = restPosition()
            placed = true
        } else if (placed) {
            offset = clamp(offset, scale)
        }
    }

    LaunchedEffect(isCurrent, isSettledElsewhere) {
        if (isSettledElsewhere && !isCurrent) {
            glide.value?.cancel()
            scale = 1f
            offset = Offset.Zero
            placed = false
        }
    }

    LaunchedEffect(isCurrent) {
        if (isCurrent) snapshotFlow { scale > 1f + ZoomEpsilon }.collect { frame.zoomed = it }
    }
    LaunchedEffect(loaded, requestUrl) {
        if (!loaded) return@LaunchedEffect
        val aspect = frame.aspects[keyUrl] ?: origins.aspectOf(keyUrl)
        val croppedThumb = thumbAspect != null && aspect != null && abs(thumbAspect - aspect) > 0.02f
        if (croppedThumb) {
            // 裁切缩略图外侧边缘没有底图覆盖，直接切到完整大图避免淡入期间中心亮、两侧暗。
            reveal = 1f
        } else {
            animate(0f, 1f, animationSpec = tween(LoadFadeMillis)) { value, _ -> reveal = value }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val layoutBox = if (constraints.hasBoundedWidth && constraints.hasBoundedHeight) {
            IntSize(constraints.maxWidth, constraints.maxHeight)
        } else {
            box
        }
        val activeBox = if (box != IntSize.Zero) box else layoutBox

        fun activeShown(): ComposeSize {
            val aspect = effectiveAspect ?: return ComposeSize(activeBox.width.toFloat(), activeBox.height.toFloat())
            return restSize(activeBox.width.toFloat(), activeBox.height.toFloat(), aspect)
        }

        fun activeRenderOffset(): Offset {
            if (placed || effectiveAspect == null || activeBox == IntSize.Zero) return offset
            val s = activeShown()
            return Offset(0f, max(0f, (s.height - activeBox.height) / 2f))
        }

        val isOpenOrBackTransition by remember(frame, progress) {
            derivedStateOf {
                !frame.dismiss.active && !frame.dismiss.exiting && progress() < 1f
            }
        }
        var transitionThumb by remember(keyUrl) {
            mutableStateOf(
                frame.host?.let { origins.boundsOf(keyUrl, it, density.density) }
                    ?: origins.rootBoundsOf(keyUrl, density.density),
            )
        }
        LaunchedEffect(keyUrl, isCurrent, isOpenOrBackTransition, frame.host) {
            val host = frame.host
            if (isCurrent && host != null && (isOpenOrBackTransition || transitionThumb == null)) {
                transitionThumb = origins.boundsOf(keyUrl, host, density.density)
                    ?.also { frame.thumbs[keyUrl] = it }
            }
        }
        val activeOverlayThumb: ThumbBounds? = when {
            !useTiled || !isCurrent || thumbModel == null -> null
            frame.dismiss.exiting && frame.dismiss.exitCrossfadeThumb && frame.dismiss.exitMapping != null -> frame.dismiss.exitThumb
            isOpenOrBackTransition && scale <= 1f + ZoomEpsilon -> transitionThumb ?: frame.thumbs[keyUrl]
            else -> null
        }

        // 视觉层独立做进场与拖拽退出变换；手势层留在屏幕静止坐标系内保证距离与速度采样不失真。
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (!isCurrent) {
                        if (frame.dismiss.active || frame.dismiss.exiting || progress() < 1f) {
                            alpha = 0f
                        } else {
                            settle()
                        }
                        return@graphicsLayer
                    }
                    val d = frame.dismiss
                    when {
                        d.exiting -> applyDismissExit(d)
                        d.active -> applyDismissDrag(d)
                        else -> {
                            val p = progress()
                            if (p >= 1f) {
                                settle()
                            } else {
                                val host = frame.host
                                // 放大态也要拿缩略图当落点，否则退场只剩原地淡出；
                                // 但放大时可见窗口不是静止窗口，长图矩形映射会跳，所以只给普通映射的参数。
                                val liveThumb = if (host != null) {
                                    origins.boundsOf(keyUrl, host, density.density)
                                        ?.also { frame.thumbs[keyUrl] = it }
                                } else {
                                    origins.rootBoundsOf(keyUrl, density.density)
                                }
                                val thumb = liveThumb ?: transitionThumb ?: frame.thumbs[keyUrl]
                                val zoomedNow = scale > 1f + ZoomEpsilon
                                val s = activeShown()
                                val o = activeRenderOffset()
                                val topLeft = if (activeBox == IntSize.Zero) {
                                    Offset.Zero
                                } else {
                                    Offset(
                                        (activeBox.width - s.width) / 2f + o.x,
                                        (activeBox.height - s.height) / 2f + o.y,
                                    )
                                }
                                openFrame(
                                    progress = p,
                                    thumb = thumb,
                                    aspect = frame.aspects[keyUrl] ?: thumb?.aspect,
                                    imageSize = if (zoomedNow) null else s,
                                    imageTopLeft = if (zoomedNow) null else topLeft,
                                    crossfadeLongImageThumb = useTiled && !zoomedNow,
                                )
                            }
                        }
                    }
                },
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .onSizeChanged { box = it }
                    .graphicsLayer {
                        // 从放大态进出场时，缩放与平移跟着进度回落到静止态：
                        // 退场才能整幅「缩回缩略图」，而不是放大画面原地淡出。
                        val p = progress()
                        val zoomFade = if (p >= 1f) 1f else p
                        val o = activeRenderOffset()
                        if (zoomFade < 1f && scale > 1f + ZoomEpsilon) {
                            scaleX = lerp(1f, scale, zoomFade)
                            scaleY = scaleX
                            translationX = o.x * zoomFade
                            translationY = o.y * zoomFade
                        } else {
                            scaleX = scale
                            scaleY = scale
                            translationX = o.x
                            translationY = o.y
                        }
                    },
            ) {
                val rest = activeShown()
                val resting = if (activeBox != IntSize.Zero && effectiveAspect != null) {
                    Modifier.requiredSize(
                        with(density) { rest.width.toDp() },
                        with(density) { rest.height.toDp() },
                    )
                } else {
                    Modifier.fillMaxSize()
                }
                Box(Modifier.align(Alignment.Center).then(resting)) {
                    if (thumbModel != null && ((useTiled && !hasTiledContent) || (!useTiled && (!loaded || reveal < 1f)))) {
                        val thumbModifier = if (
                            activeBox != IntSize.Zero &&
                            effectiveAspect != null &&
                            thumbAspect != null &&
                            abs(thumbAspect - effectiveAspect) > 0.02f
                        ) {
                            // 九宫格/评论缩略图多为 1:1 中心裁切，按缩略图比例内切对齐原图中心，避免溢出成断层。
                            val thumbW = minOf(rest.width, rest.height * thumbAspect)
                            val thumbH = minOf(rest.height, rest.width / thumbAspect)
                            Modifier
                                .align(Alignment.Center)
                                .requiredSize(
                                    with(density) { thumbW.toDp() },
                                    with(density) { thumbH.toDp() },
                                )
                        } else {
                            Modifier.fillMaxSize()
                        }
                        AsyncImage(
                            model = thumbModel,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = thumbModifier,
                            onSuccess = { state ->
                                val picture = state.painter.intrinsicSize
                                if (picture.width > 0f && picture.height > 0f) {
                                    thumbIntrinsicAspect = picture.width / picture.height
                                }
                            },
                        )
                    }
                    if (useTiled) {
                        LongImageTiledLayer(
                            keyUrl = keyUrl,
                            requestUrl = requestUrl,
                            targetWidthPx = tileTargetWidthPx,
                            box = activeBox,
                            rest = rest,
                            scale = { scale },
                            offsetY = { activeRenderOffset().y },
                            isCurrent = isCurrent,
                            isSettledElsewhere = isSettledElsewhere,
                            biliClient = biliClient,
                            onDimensions = { w, h ->
                                if (w > 0 && h > 0) {
                                    frame.aspects[keyUrl] = w.toFloat() / h.toFloat()
                                }
                            },
                            onFirstTileReady = { loaded = true },
                            onHasContentChange = { hasTiledContent = it },
                            onUnavailable = { tileUnavailable = true },
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { alpha = if (hasTiledContent) 1f else reveal },
                        )
                    } else {
                        AsyncImage(
                            model = model,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize().graphicsLayer { alpha = reveal },
                            onSuccess = { state ->
                                val picture = state.painter.intrinsicSize
                                if (picture.width > 0f && picture.height > 0f) {
                                    frame.aspects[keyUrl] = picture.width / picture.height
                                }
                                loaded = true
                            },
                        )
                    }
                }
            }
        }

        if (activeOverlayThumb != null && activeBox.width > 0 && activeBox.height > 0) {
            val thumbRect = activeOverlayThumb.rect
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .requiredSize(
                        with(density) { thumbRect.width.toDp() },
                        with(density) { thumbRect.height.toDp() },
                    )
                    .graphicsLayer {
                        val d = frame.dismiss
                        val mapping = d.exitMapping
                        val t: Float
                        val dest: Rect
                        val radius: Float
                        if (d.exiting && d.exitCrossfadeThumb && mapping != null) {
                            t = d.exitProgress.value.coerceIn(0f, 1f)
                            dest = lerpRect(mapping.destStart, mapping.destEnd, t)
                            radius = lerp(0f, activeOverlayThumb.cornerRadius, t)
                        } else {
                            t = (1f - progress()).coerceIn(0f, 1f)
                            dest = lerpRect(Rect(0f, 0f, activeBox.width.toFloat(), activeBox.height.toFloat()), thumbRect, t)
                            radius = lerp(0f, activeOverlayThumb.cornerRadius, t)
                        }
                        transformOrigin = TransformOrigin(0f, 0f)
                        scaleX = dest.width / thumbRect.width.coerceAtLeast(1f)
                        scaleY = dest.height / thumbRect.height.coerceAtLeast(1f)
                        translationX = dest.left
                        translationY = dest.top
                        val avgScale = ((scaleX + scaleY) / 2f).coerceAtLeast(0.001f)
                        shape = rectWindowShape(0f, 0f, size.width, size.height, radius / avgScale)
                        clip = true
                        alpha = smoothStep(0.12f, 0.82f, t)
                    },
            ) {
                AsyncImage(
                    model = thumbModel,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = if (activeOverlayThumb.model?.contains("_1c.") != true) {
                        Alignment.TopCenter
                    } else {
                        Alignment.Center
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(keyUrl) {
                    detectTapGestures(
                        onTap = { if (!frame.dismiss.active && !frame.dismiss.exiting) onTap() },
                        onDoubleTap = { if (!frame.dismiss.active && !frame.dismiss.exiting) toggleZoom(it) },
                    )
                }
                .pointerInput(Unit) {
                    var mode = GestureMode.UNDECIDED
                    detectZoomAndPan(
                        onStart = {
                            mode = GestureMode.UNDECIDED
                            glide.value?.cancel()
                            if (frame.dismiss.active && !frame.dismiss.exiting) {
                                frame.dismiss.animJob?.cancel()
                            }
                        },
                        onRelease = { velocity, taken ->
                            if (mode == GestureMode.DISMISS || (frame.dismiss.active && !frame.dismiss.exiting)) {
                                currentOnDismissRelease(velocity, shown(), imageTopLeft(), useTiled)
                            } else if (scale < 1f - ZoomEpsilon) {
                                rebound()
                            } else if (taken) {
                                flingBy(velocity.y)
                            }
                        },
                    ) { focus, pan, direction, zoom, pointers ->
                        if (mode == GestureMode.UNDECIDED) {
                            if (frame.dismiss.exiting) {
                                mode = GestureMode.PAGER
                                return@detectZoomAndPan false
                            }
                            if (frame.dismiss.active) {
                                mode = GestureMode.DISMISS
                                frame.dismiss.reanchor(focus)
                                frame.dismiss.dragging = true
                            } else if (pointers >= 2 || scale > 1f + ZoomEpsilon) {
                                mode = GestureMode.ZOOM_PAN
                            } else {
                                val moved = clamp(zoomedOffset(offset, 1f, focus) + pan, scale)
                                val longStripScrolls = abs(direction.y) > abs(direction.x) && moved.y != offset.y
                                if (longStripScrolls) {
                                    mode = GestureMode.ZOOM_PAN
                                } else if (
                                    currentCanPage &&
                                    (currentIsPagerScrolling() || abs(direction.x) > abs(direction.y) * 1.25f)
                                ) {
                                    mode = GestureMode.PAGER
                                    return@detectZoomAndPan false
                                } else if (currentCanStartDismiss()) {
                                    mode = GestureMode.DISMISS
                                    frame.dismiss.startDrag(focus)
                                } else {
                                    mode = GestureMode.PAGER
                                    return@detectZoomAndPan false
                                }
                            }
                        }

                        when (mode) {
                            GestureMode.PAGER -> false
                            GestureMode.DISMISS -> {
                                if (pointers == 1) {
                                    frame.dismiss.dragOffset += pan
                                }
                                true
                            }
                            GestureMode.ZOOM_PAN -> {
                                val current = scale
                                val target = (current * zoom).coerceIn(MinZoom, MaxZoom)
                                val next = if (target < current && current <= 1f) {
                                    current + (target - current) * ReboundResistance
                                } else {
                                    target
                                }
                                val moved = clamp(zoomedOffset(offset, next / current, focus) + pan, next)
                                val maxY = limit(next).y
                                if (maxY > 0f) {
                                    when {
                                        moved.y >= maxY - 0.5f && pan.y > 0f -> {
                                            if (edgeHit != 1) {
                                                edgeHit = 1
                                                couiHaptic(CouiHapticEffect.EdgeList)
                                            }
                                        }
                                        moved.y <= -maxY + 0.5f && pan.y < 0f -> {
                                            if (edgeHit != -1) {
                                                edgeHit = -1
                                                couiHaptic(CouiHapticEffect.EdgeList)
                                            }
                                        }
                                        moved.y > -maxY + 2f && moved.y < maxY - 2f -> edgeHit = 0
                                    }
                                }
                                if (pointers == 1) {
                                    val across = abs(pan.x) >= abs(pan.y)
                                    val travels = if (across) moved.x != offset.x else moved.y != offset.y
                                    if (!travels) return@detectZoomAndPan false
                                }
                                scale = next
                                offset = moved
                                true
                            }
                            GestureMode.UNDECIDED -> false
                        }
                    }
                },
        )
    }
}
