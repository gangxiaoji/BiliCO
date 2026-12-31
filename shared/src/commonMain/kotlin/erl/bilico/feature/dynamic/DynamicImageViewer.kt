package erl.bilico.feature.dynamic

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size as ComposeSize
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as colorLerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import erl.bilico.data.model.DynamicImage
import erl.bilico.data.network.BiliClient
import erl.bilico.data.util.Formatters
import erl.bilico.di.LocalAppContainer
import erl.bilico.platform.LocalPlatformContext
import erl.bilico.platform.LocalScreenConfig
import erl.bilico.platform.PlatformBackHandler
import erl.bilico.platform.PlatformContext
import erl.bilico.platform.PlatformPredictiveBackHandler
import erl.bilico.platform.saveImageBytesToPhotos
import erl.bilico.platform.showToast
import erl.bilico.platform.useEdgeSwipeBackOverlay
import erl.bilico.ui.BlurEffectsEnabled
import erl.bilico.ui.ExpandEasing
import erl.bilico.ui.ImageViewerHost
import erl.bilico.ui.ImageViewerSession
import erl.bilico.ui.ImageZoomMillis
import erl.bilico.ui.LocalImageOrigins
import erl.bilico.ui.LocalImageViewerHost
import io.github.suqi8.coui.kmp.basic.BottomFloatingToolbarDefaults
import io.github.suqi8.coui.kmp.basic.CapsuleOutlineShape
import io.github.suqi8.coui.kmp.basic.HighlightedIconButton
import io.github.suqi8.coui.kmp.basic.HighlightedIconButtonDefaults
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.MetaBallParticle
import io.github.suqi8.coui.kmp.basic.MetaBallSurface
import io.github.suqi8.coui.kmp.basic.SpotLightDefaults
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.basic.couiTouchMotion
import io.github.suqi8.coui.kmp.basic.rememberCOUITouchMotionState
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Back
import io.github.suqi8.coui.kmp.icon.extended.Download
import io.github.suqi8.coui.kmp.squircle.isSquircleEnabled
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.theme.LocalContentColor
import io.github.suqi8.coui.kmp.utils.CouiSystemBarsEffect
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsBytes
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

private val MediaControlHeight = 36.dp
private val ChromeScrim = Brush.verticalGradient(
    0f to Color.Black.copy(alpha = 0.55f),
    0.62f to Color.Black.copy(alpha = 0.32f),
    1f to Color.Transparent,
)
private val ScrimTail = 34.dp
private val ViewerChromeEnterEasing = CubicBezierEasing(0.18f, 0.9f, 0.2f, 1f)
private val ViewerChromeExitEasing = CubicBezierEasing(0.4f, 0f, 0.8f, 1f)

/** 挂到根节点看图宿主：与列表、详情、评论弹窗同处一个窗口坐标系，才能从原缩略图原地长出并缩回。 */
@Composable
fun DynamicImageViewer(
    images: List<DynamicImage>,
    initialIndex: Int,
    onDismiss: () -> Unit,
) {
    if (images.isEmpty()) return
    val host = LocalImageViewerHost.current ?: return
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val session = remember(images, initialIndex) {
        ImageViewerSession(
            images = images,
            initialIndex = initialIndex,
            onDismiss = { currentOnDismiss() },
        )
    }
    DisposableEffect(host, session) {
        host.show(session)
        onDispose { host.release(session) }
    }
}

@Composable
internal fun ImageViewerOverlay(
    host: ImageViewerHost,
    session: ImageViewerSession,
) {
    val images = session.images
    if (images.isEmpty()) return

    val origins = LocalImageOrigins.current
    val context = LocalPlatformContext.current
    val biliClient = LocalAppContainer.current?.client
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current.density
    val configuration = LocalScreenConfig.current
    val widthPx = remember(configuration.screenWidthDp, density) {
        (configuration.screenWidthDp * density * 1.5f).toInt().coerceAtLeast(1080)
    }

    val urls = remember(images) { images.map { Formatters.normalizeImageUrl(it.url) } }
    val frame = remember(session) {
        ViewerFrame().apply {
            images.forEach { image ->
                if (image.width > 0 && image.height > 0) {
                    val key = Formatters.normalizeImageUrl(image.url)
                    aspects[key] = image.width.toFloat() / image.height.toFloat()
                }
            }
        }
    }
    val progress: () -> Float = remember(session) { { session.progress.value } }

    LaunchedEffect(session) {
        if (!session.exiting && !session.previewing) {
            session.progress.animateTo(1f, tween(ImageZoomMillis, easing = ExpandEasing))
        }
    }

    var chrome by remember(session) { mutableStateOf(true) }
    val originalPages = remember(session) { mutableStateMapOf<Int, Boolean>() }
    var downloading by remember(session) { mutableStateOf(false) }

    val start = session.initialIndex.coerceIn(0, urls.lastIndex)
    val pagerState = rememberPagerState(initialPage = start) { urls.size }
    val current = urls.getOrNull(pagerState.currentPage).orEmpty()

    SideEffect {
        origins.viewing = current
        session.onPrepareClose = {
            origins.alignOriginBelowBar(current, frame.host)
        }
    }
    LaunchedEffect(current, session.progress.isRunning, session.exiting, session.previewing) {
        if (!session.exiting && !session.previewing && !session.progress.isRunning && session.progress.value >= 0.999f) {
            origins.alignOriginBelowBar(current, frame.host)
        }
    }
    DisposableEffect(session) {
        onDispose { origins.viewing = null }
    }

    CouiSystemBarsEffect(
        darkStatusBarIcons = false,
        darkNavigationBarIcons = false,
        statusBarVisible = chrome,
        navigationBarVisible = chrome,
        active = {
            val d = frame.dismiss
            val bgAlpha = when {
                d.exiting -> d.exitBgAlpha.value
                d.active -> d.currentBgAlpha()
                else -> progress()
            }
            !session.exiting && !d.exiting && bgAlpha >= 0.5f
        },
    )

    // 拖拽退出动画播放期间拦截返回键，防止重复触发收起。
    PlatformBackHandler(enabled = frame.dismiss.exiting) { }

    if (useEdgeSwipeBackOverlay) {
        PlatformBackHandler(enabled = !frame.dismiss.exiting) {
            host.close(session)
        }
    } else {
        // Android 预测返回跟手随手指进度实时缩回原缩略图。
        // 注意：手势结束时系统会补一个 progress = 1 的终止事件，如果直接 snapTo(0)，
        // 画面会在一帧内塌到缩略图，in-flight 的收尾就没有任何可动画的剩余距离，
        // 看起来就是「点了返回、图直接消失」。所以终止事件不跟随，留最后一次真实进度，交给收尾动画补完。
        PlatformPredictiveBackHandler(enabled = !frame.dismiss.exiting) { events ->
            var lastProgress = 1f
            var moved = false
            session.previewing = true
            try {
                events.collect { event ->
                    val value = (1f - event.progress).coerceIn(0f, 1f)
                    if (value < 0.98f) moved = true
                    if (value > 0.02f) {
                        lastProgress = value
                        session.progress.snapTo(value)
                    }
                }
                if (moved && lastProgress < 0.98f) {
                    // 手指已经带走一段：按剩余距离快速收尾。
                    host.completePredictiveClose(session)
                } else {
                    // 快速返回/返回键：回到起点，补一段完整的缩回动画（与点左上角返回一致）。
                    session.previewing = false
                    host.close(session)
                }
            } catch (cancelled: CancellationException) {
                if (lastProgress <= 0.2f && moved) {
                    host.completePredictiveClose(session)
                    return@PlatformPredictiveBackHandler
                }
                withContext(NonCancellable) {
                    session.progress.animateTo(1f, tween(180, easing = ExpandEasing))
                    session.previewing = false
                }
                throw cancelled
            }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .onPlaced { frame.host = it }
            .onSizeChanged { frame.dismiss.boxSize = it },
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .drawBehind {
                    val d = frame.dismiss
                    val bgAlpha = when {
                        d.exiting -> d.exitBgAlpha.value
                        d.active -> d.currentBgAlpha()
                        else -> progress()
                    }
                    if (bgAlpha > 0f) drawRect(Color.Black, alpha = bgAlpha)
                },
        )

        HorizontalPager(
            state = pagerState,
            pageSpacing = 16.dp,
            beyondViewportPageCount = 1,
            userScrollEnabled = urls.size > 1 && !frame.dismiss.active && !frame.dismiss.exiting,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val d = frame.dismiss
                    val clipFraction = when {
                        d.exiting && d.exitHasThumb -> d.exitProgress.value.coerceIn(0f, 1f)
                        !d.active && !d.exiting && progress() < 1f -> (1f - progress()).coerceIn(0f, 1f)
                        else -> 0f
                    }
                    val limits = if (clipFraction > 0f && size.height > 0f) {
                        origins.viewportLimitsInHost(current, frame.host)
                    } else {
                        null
                    }
                    if (limits != null) {
                        val (vpTop, vpBottom) = limits
                        val top = lerp(0f, vpTop, clipFraction)
                        val bottom = if (vpBottom < Float.MAX_VALUE) {
                            lerp(size.height, vpBottom, clipFraction)
                        } else {
                            size.height
                        }
                        shape = VerticalViewportShape(top, bottom)
                        clip = true
                    } else {
                        clip = false
                    }
                },
        ) { page ->
            val keyUrl = urls[page]
            val requestUrl = if (originalPages[page] == true) {
                keyUrl
            } else {
                Formatters.widthImageUrl(images[page].url, widthPx)
            }
            ZoomableImage(
                keyUrl = keyUrl,
                requestUrl = requestUrl,
                thumbModel = origins.modelOf(keyUrl),
                original = originalPages[page] == true,
                sourceWidth = images[page].width,
                sourceHeight = images[page].height,
                previewTargetWidthPx = widthPx,
                biliClient = biliClient,
                isCurrent = pagerState.currentPage == page,
                isSettledElsewhere = pagerState.settledPage != page,
                canPage = urls.size > 1,
                isPagerScrolling = { abs(pagerState.currentPageOffsetFraction) > 0.01f },
                canStartDismiss = {
                    !session.exiting && !session.previewing && progress() >= 0.98f
                },
                progress = progress,
                origins = origins,
                frame = frame,
                onTap = { if (!frame.dismiss.exiting) chrome = !chrome },
                onDismissRelease = { velocity, imageSize, imageTopLeft, crossfadeLongImageThumb ->
                    handleDismissRelease(
                        velocity = velocity,
                        dismiss = frame.dismiss,
                        frame = frame,
                        origins = origins,
                        url = urls.getOrNull(pagerState.currentPage),
                        density = density,
                        scope = scope,
                        imageSize = imageSize,
                        imageTopLeft = imageTopLeft,
                        crossfadeLongImageThumb = crossfadeLongImageThumb,
                        onCloseImmediate = { host.closeImmediate(session) },
                    )
                },
            )
        }

        val chromeAlphaState = animateFloatAsState(
            targetValue = if (chrome) 1f else 0f,
            animationSpec = tween(
                durationMillis = if (chrome) 280 else 420,
                easing = if (chrome) ViewerChromeEnterEasing else ViewerChromeExitEasing,
            ),
            label = "imageViewerChromeAlpha",
        )
        val dismissChromeAlphaState = animateFloatAsState(
            targetValue = if (frame.dismiss.dragging || frame.dismiss.exiting) 0f else 1f,
            animationSpec = tween(140),
            label = "dismissChromeAlpha",
        )
        val chromeMounted by remember(chromeAlphaState) {
            derivedStateOf { chrome || chromeAlphaState.value > 0.001f }
        }
        val chromeFade: () -> Float = {
            ((progress() - ChromeFadeStart) / (1f - ChromeFadeStart)).coerceIn(0f, 1f) *
                dismissChromeAlphaState.value *
                chromeAlphaState.value
        }

        if (chromeMounted) {
            val topInsets = WindowInsets.statusBars.union(WindowInsets.displayCutout)
            val currentPage = pagerState.currentPage
            val isOriginal = originalPages[currentPage] == true

            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .graphicsLayer {
                        alpha = chromeFade()
                        translationY = -12.dp.toPx() * (1f - chromeAlphaState.value)
                    }
                    .background(ChromeScrim)
                    .windowInsetsPadding(topInsets)
                    .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = ScrimTail)
                    .then(if (!chrome) Modifier.clearAndSetSemantics {} else Modifier),
            ) {
                Box(Modifier.align(Alignment.CenterStart)) {
                    HighlightedIconButton(
                        size = MediaControlHeight,
                        enabled = chrome,
                        onClick = {
                            if (chrome && !frame.dismiss.exiting && !frame.dismiss.dragging) {
                                frame.dismiss.cancelActive()
                                host.close(session)
                            }
                        },
                    ) {
                        Icon(COUIIcons.Back, "返回", Modifier.size(18.dp))
                    }
                }

                if (urls.size > 1) {
                    Box(Modifier.align(Alignment.Center)) {
                        MediaMaterialPill {
                            Text(
                                text = "${pagerState.currentPage + 1} / ${urls.size}",
                                color = LocalContentColor.current,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.align(Alignment.CenterEnd),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MediaMaterialPill(
                        onClick = if (chrome) {
                            {
                                if (!frame.dismiss.exiting && !frame.dismiss.dragging) {
                                    originalPages[currentPage] = !isOriginal
                                }
                            }
                        } else {
                            null
                        },
                    ) {
                        Text(
                            text = "原图",
                            color = if (isOriginal) COUITheme.colorScheme.primary else LocalContentColor.current,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    HighlightedIconButton(
                        size = MediaControlHeight,
                        enabled = chrome,
                        onClick = {
                            if (chrome && !downloading && !frame.dismiss.exiting && !frame.dismiss.dragging) {
                                downloading = true
                                val saveUrl = urls[currentPage]
                                scope.launch {
                                    val ok = saveImageToGallery(context, saveUrl, biliClient)
                                    downloading = false
                                    showToast(context, if (ok) "已保存到相册" else "保存失败")
                                }
                            }
                        },
                    ) {
                        Icon(COUIIcons.Download, "下载", Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun MediaMaterialPill(
    modifier: Modifier = Modifier,
    height: Dp = MediaControlHeight,
    horizontalPadding: Dp = 14.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val scheme = COUITheme.colorScheme
    val isDark = scheme.background.luminance() < 0.5f
    val blurOn = BlurEffectsEnabled
    val density = LocalDensity.current
    val squircleEnabled = isSquircleEnabled()
    val capsuleShape = remember(squircleEnabled) { CapsuleOutlineShape(squircleEnabled = squircleEnabled) }
    val touchMotion = rememberCOUITouchMotionState()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressProgress by animateFloatAsState(
        targetValue = if (onClick != null && pressed) 1f else 0f,
        animationSpec = HighlightedIconButtonDefaults.PressSpring,
        label = "mediaMaterialPillPress",
    )
    val scale = 1f - (1f - HighlightedIconButtonDefaults.PressedScale) * pressProgress
    val brighten = HighlightedIconButtonDefaults.PressedFillBrighten * pressProgress
    val baseFill = if (blurOn) {
        HighlightedIconButtonDefaults.fillCenter(isDark).copy(alpha = HighlightedIconButtonDefaults.FillAlpha)
    } else if (isDark) {
        Color(0xFF2C2C2C)
    } else {
        Color.White
    }
    val fillColor = colorLerp(baseFill, Color.White, brighten).copy(
        alpha = if (blurOn) HighlightedIconButtonDefaults.FillAlpha else 1f,
    )
    val contentColor = colorLerp(
        scheme.onBackground,
        Color.White,
        HighlightedIconButtonDefaults.PressedContentBrighten * pressProgress,
    )
    val currentOnClick by rememberUpdatedState(onClick)
    var pillWidthPx by remember { mutableIntStateOf(0) }
    val pillWidth = with(density) { pillWidthPx.toDp() }
    val clickableModifier = remember(onClick != null, interactionSource) {
        if (onClick != null) {
            Modifier.clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = { currentOnClick?.invoke() },
            )
        } else {
            Modifier
        }
    }

    CompositionLocalProvider(LocalContentColor provides contentColor) {
        Box(
            modifier = modifier
                .height(height)
                .onSizeChanged { pillWidthPx = it.width }
                .couiTouchMotion(
                    enabled = onClick != null,
                    motionState = touchMotion,
                    pressScaleEnabled = false,
                    shape = capsuleShape,
                    lightParams = SpotLightDefaults.circleParams1(isDark),
                    lightEnabled = onClick != null,
                    extraTransform = {
                        scaleX += scale - 1f
                        scaleY += scale - 1f
                    },
                )
                .then(clickableModifier),
            contentAlignment = Alignment.Center,
        ) {
            if (!isDark && pillWidthPx > 0) {
                Box(
                    modifier = Modifier
                        .size(pillWidth, height)
                        .dropShadow(shape = capsuleShape, shadow = BottomFloatingToolbarDefaults.Shadow),
                )
            }
            if (blurOn) {
                MetaBallSurface(
                    particles = if (pillWidthPx > 0) {
                        listOf(
                            MetaBallParticle(
                                centerX = pillWidth / 2,
                                centerY = height / 2,
                                width = pillWidth,
                                height = height,
                                cornerRadius = height / 2,
                            ),
                        )
                    } else {
                        emptyList()
                    },
                    modifier = Modifier.matchParentSize(),
                    color = fillColor,
                    backdrop = null,
                    rimColor = Color.White.copy(
                        alpha = HighlightedIconButtonDefaults.stroke(isDark).edgeAlpha * (1f - pressProgress).coerceIn(0f, 1f),
                    ),
                    rimBottomScale = 1f,
                    bottomGlowColor = if (isDark) {
                        HighlightedIconButtonDefaults.DarkHaloColor.copy(
                            alpha = HighlightedIconButtonDefaults.DarkHaloColor.alpha * (1f - pressProgress).coerceIn(0f, 1f),
                        )
                    } else {
                        null
                    },
                    continuousCurve = squircleEnabled,
                )
            } else {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clip(capsuleShape)
                        .background(fillColor),
                )
            }
            Box(
                modifier = Modifier
                    .height(height)
                    .padding(horizontal = horizontalPadding),
                contentAlignment = Alignment.Center,
                content = content,
            )
        }
    }
}

private class VerticalViewportShape(
    private val top: Float,
    private val bottom: Float,
) : Shape {
    override fun createOutline(
        size: ComposeSize,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val clippedTop = top.coerceIn(0f, size.height)
        val clippedBottom = bottom.coerceIn(clippedTop, size.height)
        return Outline.Rectangle(Rect(0f, clippedTop, size.width, clippedBottom))
    }
}

private suspend fun saveImageToGallery(
    context: PlatformContext,
    url: String,
    biliClient: BiliClient?,
): Boolean = withContext(erl.bilico.platform.ioDispatcher) {
    if (url.isBlank()) return@withContext false
    val bytes = if (biliClient != null) {
        runCatching { biliClient.fetchBytes(url) }.getOrNull()
    } else {
        val client = HttpClient()
        try {
            val resp = client.get(url)
            if (!resp.status.isSuccess()) null else resp.bodyAsBytes()
        } catch (_: Throwable) {
            null
        } finally {
            client.close()
        }
    } ?: return@withContext false
    if (bytes.isEmpty()) return@withContext false
    saveImageBytesToPhotos(context, bytes).isSuccess
}
