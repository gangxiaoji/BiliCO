package erl.bilico

import android.animation.ValueAnimator
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.ImageFormat
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.media.ExifInterface
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Size
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.core.content.ContextCompat
import com.google.mlkit.common.MlKitException
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.zxing.BarcodeFormat as ZxingBarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import erl.bilico.data.network.WebQrLoginCode
import erl.bilico.platform.generateQrCodeBitmap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class WebQrScannerActivity : ComponentActivity() {
    private lateinit var rootView: FrameLayout
    private lateinit var previewView: PreviewView
    private lateinit var statusText: TextView
    private val cameraExecutor = Executors.newSingleThreadExecutor()
    private val resultDelivered = AtomicBoolean(false)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var cameraProvider: ProcessCameraProvider? = null
    private var activeCamera: Camera? = null
    private var scanHintRunnable: Runnable? = null
    private var lastScanFailureMessageAt = 0L
    private var lastZxingFallbackAttemptAt = 0L
    private val scanner: BarcodeScanner by lazy {
        val options = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
            .build()
        BarcodeScanning.getClient(options)
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) startCamera() else showCameraPermissionRequired()
    }

    private val galleryPickerLauncher = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri == null) startCamera() else analyzePickedImage(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK
        setContentView(createContent())
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            startCamera()
        } else {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    private fun createContent(): View {
        rootView = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        previewView = PreviewView(this).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.PERFORMANCE
            setOnTouchListener { _, event ->
                if (event.actionMasked == MotionEvent.ACTION_UP) {
                    focusAt(event.x, event.y, notifyUser = true)
                }
                true
            }
        }
        rootView.addView(
            previewView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ),
        )
        rootView.addView(
            View(this).apply { setBackgroundColor(0x26000000) },
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ),
        )
        rootView.addView(
            ScanReticleView(this),
            FrameLayout.LayoutParams(dp(260), dp(260), Gravity.CENTER),
        )

        val header = FrameLayout(this).apply { setBackgroundColor(0x44000000) }
        val title = TextView(this).apply {
            text = "扫描二维码"
            setTextColor(Color.WHITE)
            textSize = 22f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER
        }
        header.addView(
            title,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                dp(56),
                Gravity.CENTER,
            ),
        )
        val back = TextView(this).apply {
            text = "‹"
            contentDescription = "返回"
            setTextColor(Color.WHITE)
            textSize = 44f
            gravity = Gravity.CENTER
            setOnClickListener { finish() }
        }
        header.addView(back, FrameLayout.LayoutParams(dp(56), dp(56), Gravity.START or Gravity.CENTER_VERTICAL))
        rootView.addView(
            header,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                dp(56),
                Gravity.TOP,
            ),
        )
        val instruction = TextView(this).apply {
            text = "仅支持 B 站网页登录二维码，请将二维码放入框内"
            setTextColor(Color.WHITE)
            textSize = 14f
            gravity = Gravity.CENTER
            setShadowLayer(4f, 0f, 1f, Color.BLACK)
        }
        rootView.addView(
            instruction,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                dp(40),
                Gravity.TOP,
            ).apply { topMargin = dp(64) },
        )

        statusText = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 14f
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(12), dp(16), dp(12))
            background = GradientDrawable().apply {
                setColor(0x99000000.toInt())
                cornerRadius = dp(12).toFloat()
            }
            visibility = View.GONE
        }
        rootView.addView(
            statusText,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP,
            ).apply {
                topMargin = dp(108)
                marginStart = dp(24)
                marginEnd = dp(24)
            },
        )

        val cardButton = createScannerActionButton("我的名片", android.R.drawable.ic_menu_myplaces) {
            showMyCard()
        }
        val galleryButton = createScannerActionButton("相册", android.R.drawable.ic_menu_gallery) {
            cameraProvider?.unbindAll()
            activeCamera = null
            cancelScanHint()
            galleryPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
            )
        }
        val footer = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            setPadding(dp(20), dp(12), dp(20), dp(20))
            setBackgroundColor(0x33000000)
            addView(cardButton, LinearLayout.LayoutParams(dp(92), dp(92)).apply { marginEnd = dp(76) })
            addView(galleryButton, LinearLayout.LayoutParams(dp(92), dp(92)))
        }
        rootView.addView(
            footer,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM,
            ),
        )
        return rootView
    }

    private fun createScannerActionButton(label: String, iconResource: Int, onClick: () -> Unit): View {
        val button = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0x77000000)
            }
            isClickable = true
            isFocusable = true
            contentDescription = label
            setOnClickListener { onClick() }
        }
        val icon = ImageView(this).apply {
            setImageResource(iconResource)
            setColorFilter(Color.WHITE)
        }
        button.addView(icon, LinearLayout.LayoutParams(dp(32), dp(32)))
        val caption = TextView(this).apply {
            text = label
            setTextColor(Color.WHITE)
            textSize = 13f
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, 0)
        }
        button.addView(
            caption,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT),
        )
        return button
    }

    private fun showMyCard() {
        val mid = intent.getLongExtra(EXTRA_PROFILE_MID, 0L)
        if (mid <= 0L) {
            showStatus("当前账号信息不可用")
            return
        }
        val profileUrl = "https://space.bilibili.com/$mid"
        val qrBitmap = generateQrCodeBitmap(profileUrl, 512)?.asAndroidBitmap()
        if (qrBitmap == null) {
            showStatus("个人名片二维码生成失败")
            return
        }
        cameraProvider?.unbindAll()
        val overlay = FrameLayout(this).apply { setBackgroundColor(0xCC000000.toInt()) }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(24), dp(24), dp(24), dp(20))
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = dp(24).toFloat()
            }
            isClickable = true
        }
        val name = intent.getStringExtra(EXTRA_PROFILE_NAME).orEmpty().ifBlank { "Bilibili 用户" }
        card.addView(
            TextView(this).apply {
                text = "我的名片"
                setTextColor(Color.rgb(35, 35, 35))
                textSize = 20f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                gravity = Gravity.CENTER
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT),
        )
        card.addView(
            TextView(this).apply {
                text = name
                setTextColor(Color.rgb(75, 75, 75))
                textSize = 16f
                gravity = Gravity.CENTER
                setPadding(0, dp(8), 0, dp(16))
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT),
        )
        card.addView(
            ImageView(this).apply {
                setImageBitmap(qrBitmap)
                setBackgroundColor(Color.WHITE)
                setPadding(dp(8), dp(8), dp(8), dp(8))
                contentDescription = "个人空间二维码"
            },
            LinearLayout.LayoutParams(dp(224), dp(224)),
        )
        card.addView(
            TextView(this).apply {
                text = "扫码访问我的个人空间"
                setTextColor(Color.rgb(110, 110, 110))
                textSize = 14f
                gravity = Gravity.CENTER
                setPadding(0, dp(12), 0, dp(12))
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT),
        )
        val close = TextView(this).apply {
            text = "返回扫码"
            setTextColor(Color.rgb(230, 70, 120))
            textSize = 16f
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(8), dp(16), dp(8))
        }
        card.addView(close, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        overlay.setOnClickListener { closeMyCard(overlay) }
        close.setOnClickListener { closeMyCard(overlay) }
        overlay.addView(card, FrameLayout.LayoutParams(dp(320), FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        rootView.addView(overlay, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
    }

    private fun closeMyCard(overlay: View) {
        rootView.removeView(overlay)
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            startCamera()
        } else {
            showCameraPermissionRequired()
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun startCamera(statusMessage: String? = null) {
        if (isFinishing || isDestroyed) return
        statusText.setOnClickListener(null)
        statusText.isClickable = false
        statusText.isFocusable = false
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            showCameraPermissionRequired()
            return
        }
        statusText.visibility = View.GONE
        val providerFuture = ProcessCameraProvider.getInstance(this)
        providerFuture.addListener({
            if (isFinishing || isDestroyed) return@addListener
            runCatching {
                val provider = providerFuture.get()
                cameraProvider = provider
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val analysis = ImageAnalysis.Builder()
                    .setResolutionSelector(
                        ResolutionSelector.Builder()
                            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY)
                            .setResolutionStrategy(
                                ResolutionStrategy(
                                    Size(1280, 720),
                                    ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER,
                                ),
                            )
                            .build(),
                    )
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                    .also { useCase -> useCase.setAnalyzer(cameraExecutor, ::analyzeFrame) }
                provider.unbindAll()
                activeCamera = provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                previewView.post {
                    if (previewView.width > 0 && previewView.height > 0) {
                        focusAt(previewView.width / 2f, previewView.height / 2f, notifyUser = false)
                    }
                }
                showStatus(statusMessage ?: "正在识别二维码…点按二维码可对焦")
                scheduleScanHint()
            }.onFailure {
                activeCamera = null
                cancelScanHint()
                showStatus("无法启动相机，请稍后重试")
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun analyzePickedImage(uri: Uri) {
        cameraProvider?.unbindAll()
        activeCamera = null
        cancelScanHint()
        showStatus("正在识别相册图片…")
        cameraExecutor.execute {
            val image = runCatching { InputImage.fromFilePath(this, uri) }.getOrNull()
            if (image == null) {
                reportPickedImageResult(decodeValidQrFromSelectedImage(uri), unreadable = true)
            } else {
                scanner.process(image)
                    .addOnSuccessListener(ContextCompat.getMainExecutor(this)) { barcodes ->
                        if (isFinishing || isDestroyed) return@addOnSuccessListener
                        val value = findValidWebQrValue(barcodes)
                        if (value != null) {
                            deliverQrValue(value)
                        } else {
                            cameraExecutor.execute {
                                reportPickedImageResult(decodeValidQrFromSelectedImage(uri))
                            }
                        }
                    }
                    .addOnFailureListener(ContextCompat.getMainExecutor(this)) {
                        if (isFinishing || isDestroyed) return@addOnFailureListener
                        cameraExecutor.execute {
                            reportPickedImageResult(decodeValidQrFromSelectedImage(uri))
                        }
                    }
            }
        }
    }

    private fun findValidWebQrValue(barcodes: Iterable<Barcode>): String? =
        WebQrLoginCode.firstValidCandidate(
            barcodes.asSequence()
                .filter { it.format == Barcode.FORMAT_QR_CODE }
                .mapNotNull { it.rawValue }
                .asIterable(),
        )

    private fun decodeValidQrFromSelectedImage(uri: Uri): String? =
        runCatching { decodeQrWithZxing(uri) }
            .getOrNull()
            ?.let { WebQrLoginCode.firstValidCandidate(listOf(it)) }

    private fun reportPickedImageResult(value: String?, unreadable: Boolean = false) {
        ContextCompat.getMainExecutor(this).execute {
            if (isFinishing || isDestroyed) return@execute
            if (!value.isNullOrBlank()) {
                deliverQrValue(value)
            } else {
                showStillImageResult(if (unreadable) "无法读取所选图片" else "无有效的二维码")
            }
        }
    }

    private fun showStillImageResult(message: String) {
        if (isFinishing || isDestroyed) return
        cameraProvider?.unbindAll()
        activeCamera = null
        cancelScanHint()
        showStatus("$message\n请重选图片，或点按此处返回相机")
        statusText.contentDescription = "$message；点按此处返回相机，或点按相册重选图片"
        statusText.setOnClickListener { resumeCamera() }
        statusText.isClickable = true
        statusText.isFocusable = true
    }

    private fun resumeCamera() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            startCamera()
        } else {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    private fun analyzeFrame(proxy: ImageProxy) {
        if (resultDelivered.get()) {
            proxy.close()
            return
        }
        val mediaImage = proxy.image
        if (mediaImage == null) {
            proxy.close()
            return
        }
        val task = try {
            scanner.process(InputImage.fromMediaImage(mediaImage, proxy.imageInfo.rotationDegrees))
        } catch (error: Exception) {
            val fallbackValue = decodeQrWithZxing(proxy)
            proxy.close()
            ContextCompat.getMainExecutor(this).execute {
                if (fallbackValue != null) deliverQrValue(fallbackValue) else showScanFailure(error)
            }
            return
        }
        task.addOnCompleteListener(cameraExecutor) { completed ->
            var value: String? = null
            var failure: Exception? = null
            try {
                if (completed.isSuccessful) {
                    value = completed.result.firstOrNull {
                        it.format == Barcode.FORMAT_QR_CODE && !it.rawValue.isNullOrBlank()
                    }?.rawValue
                    if (value == null && shouldAttemptZxingFallback()) {
                        value = decodeQrWithZxing(proxy)
                    }
                } else {
                    failure = completed.exception ?: IllegalStateException("ML Kit frame task failed")
                    value = decodeQrWithZxing(proxy)
                }
            } catch (error: Exception) {
                failure = failure ?: error
            } finally {
                proxy.close()
            }
            val resolvedValue = value
            val frameFailure = failure
            ContextCompat.getMainExecutor(this).execute {
                when {
                    resolvedValue != null -> deliverQrValue(resolvedValue)
                    frameFailure != null -> showScanFailure(frameFailure)
                }
            }
        }
    }

    private fun shouldAttemptZxingFallback(): Boolean {
        val now = SystemClock.elapsedRealtime()
        if (now - lastZxingFallbackAttemptAt < ZXING_FALLBACK_INTERVAL_MS) return false
        lastZxingFallbackAttemptAt = now
        return true
    }

    private fun decodeQrWithZxing(uri: Uri): String? {
        val bitmap = decodeBitmapForZxing(uri) ?: return null
        return try {
            val pixelCount = bitmap.width.toLong() * bitmap.height.toLong()
            if (bitmap.width <= 0 || bitmap.height <= 0 || pixelCount > Int.MAX_VALUE) return null
            val pixels = IntArray(pixelCount.toInt())
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            val source = RGBLuminanceSource(bitmap.width, bitmap.height, pixels)
            MultiFormatReader().apply {
                setHints(
                    mapOf(
                        DecodeHintType.POSSIBLE_FORMATS to listOf(ZxingBarcodeFormat.QR_CODE),
                        DecodeHintType.TRY_HARDER to true,
                    ),
                )
            }.decode(BinaryBitmap(HybridBinarizer(source))).text
        } catch (_: ReaderException) {
            null
        } catch (error: RuntimeException) {
            Log.w(TAG, "ZXing selected-image fallback failed: ${error.javaClass.simpleName}")
            null
        } finally {
            bitmap.recycle()
        }
    }

    private fun decodeBitmapForZxing(uri: Uri): Bitmap? {
        val orientation = runCatching {
            contentResolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val boundsStream = contentResolver.openInputStream(uri) ?: return null
        boundsStream.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sampleSize = 1
        while (maxOf(bounds.outWidth / sampleSize, bounds.outHeight / sampleSize) > MAX_ZXING_IMAGE_DIMENSION) {
            sampleSize *= 2
        }
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bitmap = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) } ?: return null
        val rotation = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> -90f
            else -> 0f
        }
        if (rotation == 0f) return bitmap
        val rotated = Bitmap.createBitmap(
            bitmap,
            0,
            0,
            bitmap.width,
            bitmap.height,
            Matrix().apply { postRotate(rotation) },
            true,
        )
        if (rotated !== bitmap) bitmap.recycle()
        return rotated
    }

    private fun decodeQrWithZxing(proxy: ImageProxy): String? {
        if (proxy.format != ImageFormat.YUV_420_888 || proxy.width <= 0 || proxy.height <= 0) return null
        val plane = proxy.planes.firstOrNull() ?: return null
        val width = proxy.width
        val height = proxy.height
        val buffer = plane.buffer.duplicate()
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride
        val baseOffset = buffer.position()
        val lastByteOffset = baseOffset.toLong() + (height - 1L) * rowStride + (width - 1L) * pixelStride
        if (lastByteOffset >= buffer.limit()) return null

        return try {
            val luminance = ByteArray(width * height)
            for (row in 0 until height) {
                val rowOffset = baseOffset + row * rowStride
                val destinationOffset = row * width
                for (column in 0 until width) {
                    luminance[destinationOffset + column] = buffer.get(rowOffset + column * pixelStride)
                }
            }
            val crop = proxy.cropRect
            val left = crop.left.coerceIn(0, width - 1)
            val top = crop.top.coerceIn(0, height - 1)
            val right = crop.right.coerceIn(left + 1, width)
            val bottom = crop.bottom.coerceIn(top + 1, height)
            val source = PlanarYUVLuminanceSource(
                luminance,
                width,
                height,
                left,
                top,
                right - left,
                bottom - top,
                false,
            )
            MultiFormatReader().apply {
                setHints(
                    mapOf(
                        DecodeHintType.POSSIBLE_FORMATS to listOf(ZxingBarcodeFormat.QR_CODE),
                        DecodeHintType.TRY_HARDER to true,
                    ),
                )
            }.decode(BinaryBitmap(HybridBinarizer(source))).text
        } catch (_: ReaderException) {
            null
        } catch (error: RuntimeException) {
            Log.w(TAG, "ZXing frame fallback failed: ${error.javaClass.simpleName}")
            null
        }
    }

    private fun focusAt(x: Float, y: Float, notifyUser: Boolean) {
        val camera = activeCamera ?: return
        val point = previewView.meteringPointFactory.createPoint(x, y)
        val action = FocusMeteringAction.Builder(
            point,
            FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE,
        ).setAutoCancelDuration(3, TimeUnit.SECONDS).build()
        val focusFuture = camera.cameraControl.startFocusAndMetering(action)
        focusFuture.addListener({
            val focusSucceeded = runCatching { focusFuture.get().isFocusSuccessful }.getOrDefault(false)
            if (notifyUser) {
                showStatus(
                    if (focusSucceeded) "已重新对焦，继续识别二维码…"
                    else "对焦未完成，请调整距离；也可从相册选择二维码",
                )
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun scheduleScanHint() {
        cancelScanHint()
        val hint = Runnable {
            if (!resultDelivered.get() && !isFinishing && !isDestroyed) {
                showStatus("暂未识别到二维码：请靠近一些或点按二维码对焦，也可改用相册")
            }
        }
        scanHintRunnable = hint
        mainHandler.postDelayed(hint, 8_000L)
    }

    private fun cancelScanHint() {
        scanHintRunnable?.let(mainHandler::removeCallbacks)
        scanHintRunnable = null
    }

    private fun showScanFailure(error: Throwable) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastScanFailureMessageAt < 3_000L) return
        lastScanFailureMessageAt = now
        val detail = buildString {
            append(error.javaClass.simpleName.ifBlank { "Unknown" })
            (error as? MlKitException)?.let { append(" code=").append(it.errorCode) }
        }
        Log.w(TAG, "ML Kit camera frame failed: $detail")
        showStatus("相机识别异常，备用扫码未能识别；请重新对焦或从相册选择")
    }

    private fun deliverQrValue(value: String) {
        if (value.isBlank() || !resultDelivered.compareAndSet(false, true)) return
        cancelScanHint()
        activeCamera = null
        cameraProvider?.unbindAll()
        setResult(RESULT_OK, Intent().putExtra(EXTRA_SCANNED_QR_TEXT, value))
        finish()
    }

    private fun showCameraPermissionRequired() {
        showStatus("需要相机权限才能扫描二维码")
    }

    private fun showStatus(message: String) {
        if (isFinishing || isDestroyed) return
        statusText.setOnClickListener(null)
        statusText.isClickable = false
        statusText.isFocusable = false
        statusText.contentDescription = message
        statusText.text = message
        statusText.visibility = View.VISIBLE
    }

    override fun onDestroy() {
        cancelScanHint()
        cameraProvider?.unbindAll()
        activeCamera = null
        if (::previewView.isInitialized) {
            runCatching { scanner.close() }
        }
        cameraExecutor.shutdown()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "WebQrScanner"
        private const val ZXING_FALLBACK_INTERVAL_MS = 600L
        private const val MAX_ZXING_IMAGE_DIMENSION = 2048
        const val EXTRA_SCANNED_QR_TEXT = "erl.bilico.extra.SCANNED_WEB_QR_TEXT"
        const val EXTRA_PROFILE_MID = "erl.bilico.extra.WEB_QR_PROFILE_MID"
        const val EXTRA_PROFILE_NAME = "erl.bilico.extra.WEB_QR_PROFILE_NAME"
    }
}

private class ScanReticleView(context: Context) : View(context) {
    private val density = context.resources.displayMetrics.density
    private var beamProgress = 0f
    private val beamAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 1_700L
        repeatCount = ValueAnimator.INFINITE
        repeatMode = ValueAnimator.REVERSE
        interpolator = LinearInterpolator()
        addUpdateListener {
            beamProgress = it.animatedValue as Float
            invalidate()
        }
    }
    private val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        alpha = 150
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
    }
    private val laserPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(250, 84, 130)
        strokeWidth = 3f * density
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        beamAnimator.start()
    }

    override fun onDetachedFromWindow() {
        beamAnimator.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val inset = 4f * density
        val frame = RectF(inset, inset, width - inset, height - inset)
        val radius = 18f * density
        canvas.drawRoundRect(frame, radius, radius, framePaint)
        val scanMargin = inset + 22f * density
        val beamY = scanMargin + beamProgress * (height - scanMargin * 2f)
        canvas.drawLine(inset + 12f * density, beamY, width - inset - 12f * density, beamY, laserPaint)
    }
}
