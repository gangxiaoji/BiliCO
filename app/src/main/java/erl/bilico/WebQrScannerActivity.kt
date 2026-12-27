package erl.bilico

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class WebQrScannerActivity : ComponentActivity() {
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
        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        previewView = PreviewView(this).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.PERFORMANCE
        }
        root.addView(
            previewView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ),
        )

        val header = TextView(this).apply {
            text = "仅支持 B 站网页登录二维码\n对准二维码扫描，或点下方“相册”从图片识别"
            setTextColor(Color.WHITE)
            textSize = 16f
            gravity = Gravity.CENTER
            setPadding(24, 24, 24, 24)
            setBackgroundColor(0x99000000.toInt())
        }
        root.addView(
            header,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP,
            ),
        )

        statusText = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 15f
            gravity = Gravity.CENTER
            setPadding(24, 18, 24, 18)
            setBackgroundColor(0x99000000.toInt())
            visibility = View.GONE
        }
        root.addView(
            statusText,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER,
            ),
        )

        val galleryButton = Button(this).apply {
            text = "相册"
            setOnClickListener {
                cameraProvider?.unbindAll()
                galleryPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                )
            }
        }
        val cancelButton = Button(this).apply {
            text = "取消"
            setOnClickListener { finish() }
        }
        val footer = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            setPadding(20, 12, 20, 28)
            setBackgroundColor(0x66000000.toInt())
            val buttonGap = (8 * resources.displayMetrics.density).toInt()
            addView(
                galleryButton,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = buttonGap
                },
            )
            addView(
                cancelButton,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
            )
        }
        root.addView(
            footer,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM,
            ),
        )
        return root
    }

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
    }
}
