package erl.bilico.feature.video

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.util.LruCache
import android.view.Choreographer
import android.view.View
import androidx.media3.common.Player
import erl.bilico.data.model.DanmakuItem
import erl.bilico.data.model.DanmakuType
import erl.bilico.data.model.EmoteImage
import erl.bilico.data.settings.DanmakuSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlin.math.abs
import kotlin.math.max

/**
 * 120Hz 原生高刷弹幕渲染视图：
 * 1. 使用 [Choreographer.FrameCallback] 的纳秒级硬件 VSync 时间戳驱动连续浮点时钟 [renderTimeMs]，
 *    与播放器粗粒度整数毫秒 `currentPosition` 解耦：落后就按比例追、超前就放慢等，
 *    时钟只往前走绝不倒退，只有真跳变（seek / 切线路）才重锚定；
 * 2. 在 Android 15+ 显式投票 120Hz 帧率，防止 VRR 随视频纹理降频至 30/60Hz；
 * 3. 采用 GPU 友好的圆角描边（Stroke）+ 填充（Fill）+ `SUBPIXEL_TEXT_FLAG` 离线精灵图，
 *    先不透明合成为单张 Bitmap 再统一施加透明度，杜绝半透明描边透底与阴影脏边；
 * 4. 缓存文本测量宽度，使横竖屏旋转 `onSizeChanged` 重排耗时降至 0.1ms 以内。
 */
internal class DanmakuSurfaceView(context: Context) : View(context), Choreographer.FrameCallback {

    private val seekListener = object : Player.Listener {
        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int,
        ) {
            if (timeline == null) {
                renderTimeMs = -1.0
                invalidate()
            }
        }
    }

    var player: Player? = null
        set(value) {
            if (field === value) return
            field?.removeListener(seekListener)
            field = value
            if (isAttachedToWindow) value?.addListener(seekListener)
            renderTimeMs = -1.0
            syncLoopState()
            invalidate()
        }

    var timeline: DanmakuTimeline? = null
        set(value) {
            if (field === value) return
            field = value
            lastFrameNanos = 0L
            lastExternalMs = 0L
            renderTimeMs = -1.0
            liveBuffer.reset()
            if (value != null) rebuildFilteredAndLayout()
            invalidate()
        }

    var items: List<DanmakuItem> = emptyList()
        set(value) {
            if (field === value) return
            val previous = field
            field = value
            if (timeline != null) {
                onLiveItemsChanged(previous, value)
            } else {
                rebuildFilteredAndLayout()
            }
        }

    private var settings: DanmakuSettings = DanmakuSettings()
    private var fullscreen: Boolean = false

    var playing: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            updateFrameRateVote()
            syncLoopState()
        }

    var selectedHit: DanmakuHit? = null
        set(value) {
            if (field === value) return
            field = value
            invalidate()
        }

    private val fillPaint = textPaint(Paint.Style.FILL)
    private val strokePaint = textPaint(Paint.Style.STROKE, STROKE_COLOR)
    private val countFillPaint = textPaint(Paint.Style.FILL)
    private val countStrokePaint = textPaint(Paint.Style.STROKE, STROKE_COLOR)
    private val bitmapPaint = Paint(
        Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG or Paint.FILTER_BITMAP_FLAG,
    )
    private val emotePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val emoteRect = RectF()
    private val emoteLoader = DanmakuEmoteLoader(context) { invalidate() }
    private var viewScope: CoroutineScope? = null

    private val selfBoxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = SELF_BOX_COLOR
    }
    private val selectedFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0x552196F3
    }
    private val selectedStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0xCCFFFFFF.toInt()
    }

    private val spriteCache = object : LruCache<SpriteKey, DanmakuSprite>(MAX_SPRITE_CACHE_BYTES) {
        override fun sizeOf(key: SpriteKey, value: DanmakuSprite): Int = value.bitmap.allocationByteCount
    }

    private val widthCache = HashMap<String, Float>(2048)
    private val countWidthCache = HashMap<String, Float>(64)
    private var cachedFontPx: Float = -1f
    private var cachedWeight: Int = -1
    private var cachedSpriteFontPx: Float = -1f
    private var cachedSpriteStrokePx: Float = -1f
    private var cachedSpriteWeight: Int = -1

    private var filteredItems: List<FilteredDanmaku> = emptyList()
    private var hasBottomDanmaku: Boolean = false
    private var placed: List<PlacedDanmaku> = emptyList()
    private var lastLayoutWidth: Int = -1
    private var lastScrollLanes: Int = -1
    private var lastBottomBucket: Int = -1
    private val liveBuffer = LiveDanmakuBuffer()

    private var loopRunning = false
    private var lastFrameNanos = 0L
    private var lastExternalMs = 0L
    private var renderTimeMs = -1.0
    private val highlightRect = RectF()

    init {
        setWillNotDraw(false)
        isClickable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        updateTypeface(settings.fontWeight)
        updateFrameRateVote()
    }

    fun applySettings(newSettings: DanmakuSettings, fullscreen: Boolean = this.fullscreen) {
        val old = settings
        val oldFullscreen = this.fullscreen
        if (old == newSettings && oldFullscreen == fullscreen) return
        settings = newSettings
        this.fullscreen = fullscreen

        val filterChanged = old.allowScroll != newSettings.allowScroll ||
            old.allowTop != newSettings.allowTop ||
            old.allowBottom != newSettings.allowBottom ||
            old.allowColorful != newSettings.allowColorful ||
            old.allowSpecial != newSettings.allowSpecial ||
            old.mergeDuplicates != newSettings.mergeDuplicates

        val fontScaleChanged = old.effectiveFontScale(oldFullscreen) != newSettings.effectiveFontScale(fullscreen)

        val layoutChanged = filterChanged ||
            fontScaleChanged ||
            old.area != newSettings.area ||
            old.speed != newSettings.speed ||
            old.massiveMode != newSettings.massiveMode ||
            old.lineHeight != newSettings.lineHeight ||
            old.fontWeight != newSettings.fontWeight

        val drawChanged = layoutChanged ||
            old.enabled != newSettings.enabled ||
            old.opacity != newSettings.opacity ||
            old.strokeWidth != newSettings.strokeWidth

        if (old.fontWeight != newSettings.fontWeight) {
            updateTypeface(newSettings.fontWeight)
        }
        if (filterChanged) {
            rebuildFilteredAndLayout()
        } else if (layoutChanged) {
            relayout()
        } else if (drawChanged) {
            invalidate()
        }
        if (old.enabled != newSettings.enabled) {
            updateFrameRateVote()
            syncLoopState()
            invalidate()
        }
    }

    private fun updateTypeface(weightStep: Int) {
        val tf = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            Typeface.create(Typeface.DEFAULT, weightStep.coerceIn(1, 9) * 100, false)
        } else {
            if (weightStep >= 6) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }
        fillPaint.typeface = tf
        strokePaint.typeface = tf
        countFillPaint.typeface = tf
        countStrokePaint.typeface = tf
    }

    private fun updateFrameRateVote() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            requestedFrameRate = if (playing && settings.enabled) {
                120f
            } else {
                REQUESTED_FRAME_RATE_CATEGORY_NO_PREFERENCE
            }
        }
    }

    private fun syncLoopState() {
        val shouldRun = isAttachedToWindow && playing && settings.enabled && placed.isNotEmpty()
        if (shouldRun && !loopRunning) {
            loopRunning = true
            lastFrameNanos = 0L
            Choreographer.getInstance().postFrameCallback(this)
        } else if (!shouldRun && loopRunning) {
            loopRunning = false
            lastFrameNanos = 0L
            Choreographer.getInstance().removeFrameCallback(this)
        }
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (!loopRunning) return
        val p = player
        if (!isAttachedToWindow || !settings.enabled || placed.isEmpty() || p == null) {
            loopRunning = false
            lastFrameNanos = 0L
            return
        }

        val external = timeline
        if (external != null) {
            val now = external.source()
            if (renderTimeMs < 0.0) renderTimeMs = external.nowMs.toDouble()
            if (lastExternalMs != 0L) {
                val delta = (now - lastExternalMs).coerceIn(0L, MAX_FRAME_MS.toLong())
                renderTimeMs += delta
            }
            lastExternalMs = now
            external.nowMs = renderTimeMs.toLong()
            lastFrameNanos = frameTimeNanos
            invalidate()
            if (p.isPlaying && playing) {
                Choreographer.getInstance().postFrameCallback(this)
            } else {
                loopRunning = false
                lastFrameNanos = 0L
                lastExternalMs = 0L
            }
            return
        }

        val playerPos = p.currentPosition.coerceAtLeast(0L).toDouble()
        val playSpeed = p.playbackParameters.speed.toDouble().coerceIn(0.25, 4.0)
        val isActuallyPlaying = p.isPlaying && playing

        if (lastFrameNanos == 0L || renderTimeMs < 0.0 || !isActuallyPlaying) {
            renderTimeMs = playerPos
        } else {
            val dtMs = ((frameTimeNanos - lastFrameNanos) / 1_000_000.0).coerceIn(0.0, MAX_FRAME_MS)
            val previous = renderTimeMs
            val advanced = previous + dtMs * playSpeed
            val drift = playerPos - advanced
            renderTimeMs = when {
                abs(drift) > DRIFT_SNAP_THRESHOLD_MS -> playerPos
                drift >= 0.0 -> advanced + drift * DRIFT_CATCHUP_FACTOR
                else -> max(previous, advanced + drift * DRIFT_SLOWDOWN_FACTOR)
            }
        }
        lastFrameNanos = frameTimeNanos
        invalidate()

        if (isActuallyPlaying) {
            Choreographer.getInstance().postFrameCallback(this)
        } else {
            loopRunning = false
            lastFrameNanos = 0L
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        player?.addListener(seekListener)
        CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).also {
            viewScope = it
            emoteLoader.attach(it)
        }
        updateFrameRateVote()
        syncLoopState()
    }

    override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
        super.onSizeChanged(width, height, oldWidth, oldHeight)
        if (timeline == null && width == lastLayoutWidth && width > 0 && height > 0) {
            val fontPx = syncMeasureFontPx()
            val lanes = danmakuScrollLaneCount(height.toFloat(), fontPx, settings.areaFraction, settings.lineHeightRatio, settings.massiveMode)
            val bucket = if (hasBottomDanmaku) (height / (fontPx * settings.lineHeightRatio * 0.5f).coerceAtLeast(1f)).toInt() else 0
            if (lanes == lastScrollLanes && bucket == lastBottomBucket) { invalidate(); return }
        }
        relayout()
    }

    private fun rebuildFilteredAndLayout() {
        if (timeline != null) {
            liveBuffer.reset()
            relayout()
            return
        }
        filteredItems = filterAndMergeDanmaku(items, settings)
        hasBottomDanmaku = filteredItems.any { it.item.type == DanmakuType.BOTTOM }
        relayout()
    }

    private fun onLiveItemsChanged(previous: List<DanmakuItem>, next: List<DanmakuItem>) {
        if (next.isEmpty()) {
            liveBuffer.reset()
            placed = emptyList()
            syncLoopState()
            invalidate()
            return
        }
        val density = resources.displayMetrics.density
        val fontPx = syncMeasureFontPx()
        val nowMs = if (renderTimeMs >= 0.0) renderTimeMs else timeline?.nowMs?.toDouble() ?: 0.0
        placed = liveBuffer.updateIncremental(
            previous = previous,
            next = next,
            settings = settings,
            nowMs = nowMs,
            measure = ::measureDanmakuText,
            widthPx = width.toFloat(),
            heightPx = height.toFloat(),
            fontPx = fontPx,
            bottomInsetPx = BOTTOM_INSET_DP * density,
        )
        syncLoopState()
        invalidate()
    }

    private fun syncMeasureFontPx(): Float {
        val density = resources.displayMetrics.density
        val fontPx = BASE_FONT_DP * density * (settings.effectiveFontScale(fullscreen) / 100f)
        fillPaint.textSize = fontPx
        strokePaint.textSize = fontPx
        if (abs(cachedFontPx - fontPx) > 0.05f || cachedWeight != settings.fontWeight) {
            widthCache.clear()
            countWidthCache.clear()
            cachedFontPx = fontPx
            cachedWeight = settings.fontWeight
        }
        return fontPx
    }

    private fun measureDanmakuText(text: String, scale: Float): Float =
        if (scale == 1f) {
            widthCache.getOrPut(text) { fillPaint.measureText(text) }
        } else {
            countWidthCache.getOrPut(text) {
                countFillPaint.textSize = fillPaint.textSize * scale
                countFillPaint.measureText(text)
            }
        }

    private fun relayout() {
        val liveMode = timeline != null
        val emptySource = if (liveMode) items.isEmpty() else filteredItems.isEmpty()
        if (width <= 0 || height <= 0 || emptySource) {
            if (liveMode) liveBuffer.reset()
            placed = emptyList()
            syncLoopState()
            invalidate()
            return
        }
        val density = resources.displayMetrics.density
        val fontPx = syncMeasureFontPx()
        lastLayoutWidth = width
        lastScrollLanes = danmakuScrollLaneCount(height.toFloat(), fontPx, settings.areaFraction, settings.lineHeightRatio, settings.massiveMode)
        lastBottomBucket = if (hasBottomDanmaku) (height / (fontPx * settings.lineHeightRatio * 0.5f).coerceAtLeast(1f)).toInt() else 0
        placed = if (liveMode) {
            liveBuffer.rebuild(
                items = items,
                settings = settings,
                measure = ::measureDanmakuText,
                widthPx = width.toFloat(),
                heightPx = height.toFloat(),
                fontPx = fontPx,
                bottomInsetPx = BOTTOM_INSET_DP * density,
            )
        } else {
            layoutDanmaku(
                items = filteredItems,
                measure = ::measureDanmakuText,
                widthPx = width.toFloat(),
                heightPx = height.toFloat(),
                fontPx = fontPx,
                areaFraction = settings.areaFraction,
                lineHeightRatio = settings.lineHeightRatio,
                scrollDurationMs = settings.scrollDurationMs,
                massiveMode = settings.massiveMode,
                bottomInsetPx = BOTTOM_INSET_DP * density,
            )
        }
        syncLoopState()
        invalidate()
    }

    fun findDanmakuAt(xPx: Float, yPx: Float): DanmakuHit? {
        if (!settings.enabled || placed.isEmpty() || width <= 0 || height <= 0) return null
        val density = resources.displayMetrics.density
        syncMeasureFontPx()
        val textHeightPx = (-fillPaint.ascent() + fillPaint.descent()).coerceAtLeast(1f)
        return findVisibleDanmakuAt(
            placed = placed,
            nowMs = resolveDisplayTimeMs(),
            screenWidth = width.toFloat(),
            scrollDurationMs = settings.scrollDurationMs,
            textHeightPx = textHeightPx,
            xPx = xPx,
            yPx = yPx,
            slopXPx = 8f * density,
            slopYPx = 8f * density,
        )
    }

    private fun resolveDisplayTimeMs(): Double = when {
        timeline != null -> if (renderTimeMs >= 0.0) renderTimeMs else timeline?.nowMs?.toDouble() ?: 0.0
        loopRunning && renderTimeMs >= 0.0 -> renderTimeMs
        else -> (player?.currentPosition?.coerceAtLeast(0L)?.toDouble() ?: 0.0).also { renderTimeMs = it }
    }

    override fun onDraw(canvas: Canvas) {
        if (!settings.enabled || placed.isEmpty()) return
        val p = player ?: return
        val nowMs = resolveDisplayTimeMs()
        val pinned = selectedHit

        val density = resources.displayMetrics.density
        val fontPx = syncMeasureFontPx()
        val strokePx = settings.strokeWidthDp * density
        if (
            abs(cachedSpriteFontPx - fontPx) > 0.05f ||
            abs(cachedSpriteStrokePx - strokePx) > 0.05f ||
            cachedSpriteWeight != settings.fontWeight
        ) {
            spriteCache.evictAll()
            cachedSpriteFontPx = fontPx
            cachedSpriteStrokePx = strokePx
            cachedSpriteWeight = settings.fontWeight
        }
        val baseOpacity = (settings.opacity / 100f).coerceIn(0.1f, 1f)
        val screenWidth = width.toFloat()
        val scrollDuration = settings.scrollDurationMs.toDouble()
        val fixedDuration = FIXED_DURATION_MS.toDouble()
        val maxDuration = max(scrollDuration, fixedDuration)

        val end = firstAfter(placed, nowMs.toLong() + 1L)
        val minTime = (nowMs - maxDuration - FADE_MS).toLong()

        for (index in end - 1 downTo 0) {
            val entry = placed[index]
            if (pinned != null && entry.item.id == pinned.item.id) continue
            val startTime = entry.item.timeMs
            if (startTime < minTime) break
            val duration = if (entry.type == DanmakuType.SCROLL) scrollDuration else fixedDuration
            val elapsed = nowMs - startTime.toDouble()
            if (elapsed < 0.0 || elapsed > duration) continue
            val fade = fadeAlpha(elapsed, duration)
            if (fade <= 0.01f) continue

            val progress = (elapsed / duration).toFloat()
            val x = if (entry.type == DanmakuType.SCROLL) {
                screenWidth - progress * (screenWidth + entry.width)
            } else {
                (screenWidth - entry.width) * 0.5f
            }
            if (x + entry.width < 0f || x > screenWidth) continue

            val alphaInt = (fade * baseOpacity * 255f).toInt().coerceIn(0, 255)
            val sprite = obtainSprite(
                text = entry.displayText,
                count = entry.count,
                measuredWidth = entry.width,
                rgb = entry.item.color and 0xFFFFFF,
                strokePx = strokePx,
                isSelf = entry.item.isSelf,
                emotes = entry.item.emotes,
            )
            bitmapPaint.alpha = alphaInt
            canvas.drawBitmap(sprite.bitmap, x - sprite.padX, entry.y - sprite.padY, bitmapPaint)
        }

        if (pinned != null) {
            val padH = 6f * density
            val padV = 2f * density
            val r = 6f * density
            selectedStrokePaint.strokeWidth = 1.2f * density
            highlightRect.set(
                pinned.boundsPx.left - padH,
                pinned.boundsPx.top - padV,
                pinned.boundsPx.right + padH,
                pinned.boundsPx.bottom + padV,
            )
            canvas.drawRoundRect(highlightRect, r, r, selectedFillPaint)
            canvas.drawRoundRect(highlightRect, r, r, selectedStrokePaint)
            val sprite = obtainSprite(
                text = pinned.displayText,
                count = pinned.count,
                measuredWidth = pinned.boundsPx.width,
                rgb = pinned.item.color and 0xFFFFFF,
                strokePx = strokePx,
                isSelf = pinned.item.isSelf,
                emotes = pinned.item.emotes,
            )
            bitmapPaint.alpha = (baseOpacity * 255f).toInt().coerceIn(0, 255)
            canvas.drawBitmap(
                sprite.bitmap,
                pinned.boundsPx.left - sprite.padX,
                pinned.boundsPx.top - sprite.padY,
                bitmapPaint,
            )
        }

        if (p.isPlaying && playing && !loopRunning) {
            syncLoopState()
        }
    }

    private fun obtainSprite(
        text: String,
        count: Int,
        measuredWidth: Float,
        rgb: Int,
        strokePx: Float,
        isSelf: Boolean,
        emotes: Map<String, EmoteImage>,
    ): DanmakuSprite {
        val emoteSig = if (emotes.isEmpty()) "" else emotes.entries.joinToString("|") { "${it.key}=${it.value.url}" }
        val key = SpriteKey(text, count, rgb, isSelf, emoteSig)
        spriteCache.get(key)?.let { return it }
        val (sprite, allLoaded) = buildDanmakuSprite(
            text = text,
            count = count,
            measuredWidth = measuredWidth,
            rgb = rgb,
            strokePx = strokePx,
            isSelf = isSelf,
            emotes = emotes,
            density = resources.displayMetrics.density,
            fillPaint = fillPaint,
            strokePaint = strokePaint,
            countFillPaint = countFillPaint,
            countStrokePaint = countStrokePaint,
            selfBoxPaint = selfBoxPaint,
            emoteLoader = emoteLoader,
            emotePaint = emotePaint,
            emoteRect = emoteRect,
        )
        if (allLoaded) spriteCache.put(key, sprite)
        return sprite
    }

    fun evictSpriteCache() {
        spriteCache.evictAll()
    }

    override fun onDetachedFromWindow() {
        loopRunning = false
        lastFrameNanos = 0L
        Choreographer.getInstance().removeFrameCallback(this)
        player?.removeListener(seekListener)
        emoteLoader.detach()
        viewScope?.cancel()
        viewScope = null
        spriteCache.evictAll()
        super.onDetachedFromWindow()
    }

    private companion object {
        const val STROKE_COLOR = 0xE6000000.toInt()
        const val SELF_BOX_COLOR = 0xFF2196F3.toInt()
        const val MAX_FRAME_MS = 120.0
        const val DRIFT_SNAP_THRESHOLD_MS = 500.0
        const val DRIFT_CATCHUP_FACTOR = 0.1
        const val DRIFT_SLOWDOWN_FACTOR = 0.1
        const val MAX_SPRITE_CACHE_BYTES = 48 * 1024 * 1024
    }
}
