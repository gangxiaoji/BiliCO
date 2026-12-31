package erl.bilico.platform

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import coil3.PlatformContext as CoilPlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import erl.bilico.data.network.BiliClient
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

private const val LONG_IMAGE_CACHE_MAX_BYTES = 64L * 1024L * 1024L

internal actual class LongImageSource(
    private val decoder: BitmapRegionDecoder,
    private val snapshot: DiskCache.Snapshot?,
) {
    actual val width: Int = decoder.width
    actual val height: Int = decoder.height

    private val mutex = Mutex()
    @kotlin.concurrent.Volatile
    private var closed = false
    private var resourcesReleased = false

    actual suspend fun decodeTile(
        srcTop: Int,
        srcBottom: Int,
        outWidth: Int,
        outHeight: Int,
    ): ImageBitmap? = withContext(ioDispatcher) {
        mutex.withLock {
            if (closed || srcBottom <= srcTop || outWidth <= 0 || outHeight <= 0) {
                releaseIfClosedLocked()
                return@withLock null
            }
            val sliceWidth = width
            val sampleSize = (sliceWidth / outWidth).takeHighestOneBit().coerceAtLeast(1)
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val rect = Rect(0, srcTop, sliceWidth, srcBottom)
            val decoded = runCatching { decoder.decodeRegion(rect, opts) }.getOrNull()
            if (decoded == null) {
                releaseIfClosedLocked()
                return@withLock null
            }
            val finalBitmap = if (decoded.width > outWidth + 1 || decoded.height > outHeight + 1) {
                val scaled = runCatching {
                    Bitmap.createScaledBitmap(decoded, outWidth, outHeight, true)
                }.getOrNull()
                if (scaled != null && scaled !== decoded) {
                    decoded.recycle()
                    scaled
                } else {
                    decoded
                }
            } else {
                decoded
            }
            releaseIfClosedLocked()
            finalBitmap.asImageBitmap()
        }
    }

    private fun releaseIfClosedLocked() {
        if (!closed || resourcesReleased) return
        resourcesReleased = true
        runCatching { decoder.recycle() }
        runCatching { snapshot?.close() }
    }

    actual fun close() {
        if (closed) return
        closed = true
        if (mutex.tryLock()) {
            try {
                releaseIfClosedLocked()
            } finally {
                mutex.unlock()
            }
        }
    }
}

internal actual suspend fun openLongImageSource(
    url: String,
    platformContext: PlatformContext,
    coilContext: CoilPlatformContext,
    biliClient: BiliClient?,
): LongImageSource? = withContext(ioDispatcher) {
    if (!url.startsWith("https://") && !url.startsWith("http://")) return@withContext null

    val diskCache = runCatching { SingletonImageLoader.get(coilContext).diskCache }.getOrNull()
    val snapshot = runCatching { diskCache?.openSnapshot(url) }.getOrNull()
    val localFile = if (snapshot != null) {
        snapshot.data.toFile()
    } else {
        fetchToLongImageCache(url)
    }
    if (localFile == null || !localFile.exists() || localFile.length() == 0L) {
        runCatching { snapshot?.close() }
        return@withContext null
    }

    if (isGifFile(localFile)) {
        runCatching { snapshot?.close() }
        return@withContext null
    }

    val decoder = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            BitmapRegionDecoder.newInstance(localFile.absolutePath)
        } else {
            @Suppress("DEPRECATION")
            BitmapRegionDecoder.newInstance(localFile.absolutePath, false)
        }
    }.getOrNull()

    if (decoder == null || !shouldUseLongImageTiles(decoder.width, decoder.height)) {
        runCatching { decoder?.recycle() }
        runCatching { snapshot?.close() }
        return@withContext null
    }

    LongImageSource(decoder = decoder, snapshot = snapshot)
}

private fun longImageCacheDir(): File {
    val dir = File(AndroidPlatformBridge.requireAppContext().cacheDir, "bilico_long_image_cache")
    if (!dir.exists()) dir.mkdirs()
    return dir
}

private fun cacheKeyFile(dir: File, url: String): File {
    val digest = MessageDigest.getInstance("SHA-256").digest(url.toByteArray())
    val name = buildString(digest.size * 2) {
        for (b in digest) {
            val v = b.toInt() and 0xFF
            append("0123456789abcdef"[v ushr 4])
            append("0123456789abcdef"[v and 0x0F])
        }
    }
    return File(dir, name)
}

private fun fetchToLongImageCache(url: String): File? {
    val dir = longImageCacheDir()
    val target = cacheKeyFile(dir, url)
    if (target.exists() && target.length() > 0L) {
        target.setLastModified(System.currentTimeMillis())
        return target
    }
    val tmp = File(dir, "${target.name}.tmp")
    val ok = runCatching {
        val request = Request.Builder().url(url).build()
        imageOkHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@use false
            val body = response.body
            FileOutputStream(tmp).use { out ->
                body.byteStream().use { input -> input.copyTo(out) }
            }
            tmp.length() > 0L
        }
    }.getOrDefault(false)
    if (!ok) {
        runCatching { tmp.delete() }
        return null
    }
    if (!tmp.renameTo(target)) {
        runCatching { tmp.copyTo(target, overwrite = true) }
        runCatching { tmp.delete() }
    }
    trimLongImageCache(dir, keep = target)
    return target.takeIf { it.exists() && it.length() > 0L }
}

private fun trimLongImageCache(dir: File, keep: File) {
    val files = dir.listFiles()?.filter { it.isFile && !it.name.endsWith(".tmp") } ?: return
    var total = files.sumOf { it.length() }
    if (total <= LONG_IMAGE_CACHE_MAX_BYTES) return
    files.filter { it.absolutePath != keep.absolutePath }
        .sortedBy { it.lastModified() }
        .forEach { file ->
            if (total <= LONG_IMAGE_CACHE_MAX_BYTES) return
            val len = file.length()
            if (file.delete()) total -= len
        }
}

private fun isGifFile(file: File): Boolean = runCatching {
    val header = ByteArray(6)
    file.inputStream().use { if (it.read(header) < 6) return false }
    header[0] == 'G'.code.toByte() &&
        header[1] == 'I'.code.toByte() &&
        header[2] == 'F'.code.toByte() &&
        header[3] == '8'.code.toByte() &&
        (header[4] == '7'.code.toByte() || header[4] == '9'.code.toByte()) &&
        header[5] == 'a'.code.toByte()
}.getOrDefault(false)
