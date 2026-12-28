package erl.bilico

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import erl.bilico.platform.generateQrCodeBitmap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class WebQrScannerActivity : ComponentActivity() {
    private lateinit var rootView: FrameLayout
    private lateinit var previewView: PreviewView
    private lateinit var statusText: TextView
    private val cameraExecutor = Executors.newSingleThreadExecutor()
    private val resultDelivered = AtomicBoolean(false)
    private var cameraProvider: ProcessCameraProvider? = null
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
            textSize = 15f
            gravity = Gravity.CENTER
            setPadding(24, 18, 24, 18)
            setBackgroundColor(0x99000000.toInt())
            visibility = View.GONE
        }
        rootView.addView(
            statusText,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER,
            ),
        )

        val cardButton = createScannerActionButton("我的名片", android.R.drawable.ic_menu_myplaces) {
            showMyCard()
        }
        val galleryButton = createScannerActionButton("相册", android.R.drawable.ic_menu_gallery) {
            cameraProvider?.unbindAll()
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
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                    .also { useCase -> useCase.setAnalyzer(cameraExecutor, ::analyzeFrame) }
                provider.unbindAll()
                provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                statusMessage?.let(::showStatus)
            }.onFailure {
                showStatus("无法启动相机，请稍后重试")
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun analyzePickedImage(uri: Uri) {
        cameraProvider?.unbindAll()
        showStatus("正在识别相册图片…")
        cameraExecutor.execute {
            val image = runCatching { InputImage.fromFilePath(this, uri) }.getOrNull()
            if (image == null) {
                ContextCompat.getMainExecutor(this).execute {
                    startCamera("无法读取所选图片，请重选或使用相机扫描")
                }
            } else {
                scanner.process(image)
                    .addOnSuccessListener(ContextCompat.getMainExecutor(this)) { barcodes ->
                        val value = barcodes.firstOrNull {
                            it.format == Barcode.FORMAT_QR_CODE && !it.rawValue.isNullOrBlank()
                        }?.rawValue
                        if (value != null) {
                            deliverQrValue(value)
                        } else {
                            startCamera("图片中没有识别到二维码，可重选图片或使用相机扫描")
                        }
                    }
                    .addOnFailureListener(ContextCompat.getMainExecutor(this)) {
                        startCamera("图片识别失败，请重选图片或使用相机扫描")
                    }
            }
        }
    }

    private fun analyzeFrame(proxy: androidx.camera.core.ImageProxy) {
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
        } catch (_: Exception) {
            proxy.close()
            return
        }
        task
            .addOnSuccessListener(ContextCompat.getMainExecutor(this)) { barcodes ->
                val value = barcodes.firstOrNull {
                    it.format == Barcode.FORMAT_QR_CODE && !it.rawValue.isNullOrBlank()
                }?.rawValue
                if (value != null) deliverQrValue(value)
            }
            .addOnCompleteListener { proxy.close() }
    }

    private fun deliverQrValue(value: String) {
        if (value.isBlank() || !resultDelivered.compareAndSet(false, true)) return
        cameraProvider?.unbindAll()
        setResult(RESULT_OK, Intent().putExtra(EXTRA_SCANNED_QR_TEXT, value))
        finish()
    }

    private fun showCameraPermissionRequired() {
        showStatus("需要相机权限才能扫描二维码")
    }

    private fun showStatus(message: String) {
        if (isFinishing || isDestroyed) return
        statusText.text = message
        statusText.visibility = View.VISIBLE
    }

    override fun onDestroy() {
        cameraProvider?.unbindAll()
        if (::previewView.isInitialized) {
            runCatching { scanner.close() }
        }
        cameraExecutor.shutdown()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_SCANNED_QR_TEXT = "erl.bilico.extra.SCANNED_WEB_QR_TEXT"
        const val EXTRA_PROFILE_MID = "erl.bilico.extra.WEB_QR_PROFILE_MID"
        const val EXTRA_PROFILE_NAME = "erl.bilico.extra.WEB_QR_PROFILE_NAME"
    }
}

private class ScanReticleView(context: Context) : View(context) {
    private val density = context.resources.displayMetrics.density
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

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val inset = 4f * density
        val frame = RectF(inset, inset, width - inset, height - inset)
        val radius = 18f * density
        canvas.drawRoundRect(frame, radius, radius, framePaint)
        val beamY = height / 2f
        canvas.drawLine(inset + 12f * density, beamY, width - inset - 12f * density, beamY, laserPaint)
    }
}
