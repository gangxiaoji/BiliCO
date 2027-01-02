package erl.bilico.data.repository

import erl.bilico.data.network.BILI_USER_AGENT
import erl.bilico.platform.formatFixedDecimal
import erl.bilico.platform.ioDispatcher
import io.ktor.client.HttpClient
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import io.ktor.utils.io.cancel
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.time.TimeSource

/** 单条 CDN 测速状态。 */
enum class CdnSpeedTestStatus {
    Idle,
    Queued,
    Testing,
    Success,
    Error,
}

/** 单条 CDN 测速结果。 */
data class CdnSpeedResult(
    val status: CdnSpeedTestStatus = CdnSpeedTestStatus.Idle,
    /** 下载吞吐速度（十进制 MB/s，与 PiliPlus `downloadedBytes / elapsedMicros` 一致）。 */
    val speedMbPerSec: Double? = null,
    val downloadedBytes: Long = 0L,
    val errorMessage: String? = null,
)

internal const val CDN_SPEED_TEST_MAX_BYTES: Long = 8L * 1024L * 1024L
internal const val CDN_SPEED_TEST_TIMEOUT_MS: Long = 15_000L
private const val CDN_SPEED_TEST_TIMEOUT_MICROS: Long = CDN_SPEED_TEST_TIMEOUT_MS * 1_000L
private const val CDN_SPEED_TEST_PROGRESS_INTERVAL_MS: Long = 200L
private const val CDN_SPEED_TEST_READ_BUFFER_BYTES: Int = 64 * 1024

/** 按十进制 MB/s（1 byte / 1 µs = 1 MB/s）计算吞吐速度，与 PiliPlus 实现保持一致。 */
internal fun computeCdnSpeedMbPerSec(downloadedBytes: Long, elapsedMicros: Long): Double {
    if (downloadedBytes <= 0L) return 0.0
    val safeMicros = elapsedMicros.coerceAtLeast(1L)
    return downloadedBytes.toDouble() / safeMicros.toDouble()
}

/** 将 MB/s 格式化为简洁可读的速度文本（近似 3 位有效数字）。 */
internal fun formatCdnSpeed(mbPerSec: Double): String {
    if (!mbPerSec.isFinite() || mbPerSec <= 0.0) return "0 MB/s"
    return when {
        mbPerSec >= 100.0 -> "${formatFixedDecimal(mbPerSec, 0)} MB/s"
        mbPerSec >= 10.0 -> "${formatFixedDecimal(mbPerSec, 1)} MB/s"
        mbPerSec >= 0.01 -> "${formatFixedDecimal(mbPerSec, 2)} MB/s"
        else -> "<0.01 MB/s"
    }
}

internal fun classifyCdnHttpStatusError(statusCode: Int): String =
    if (statusCode in 400..499) {
        "此视频可能无法替换为该 CDN"
    } else {
        "HTTP $statusCode"
    }

internal fun isCdnTimeoutThrowable(error: Throwable): Boolean {
    if (error is TimeoutCancellationException ||
        error is HttpRequestTimeoutException ||
        error is ConnectTimeoutException ||
        error is SocketTimeoutException
    ) {
        return true
    }
    val msg = error.message?.lowercase().orEmpty()
    return "timeout" in msg || "timed out" in msg
}

internal fun classifyCdnThrowableError(error: Throwable): String {
    if (isCdnTimeoutThrowable(error)) return "测速超时"
    val raw = error.message?.trim().orEmpty()
    return if (raw.isNotEmpty() && raw.length <= 48) raw else "连接失败"
}

/** 从已完成的结果里找出最快节点及其速度。 */
internal fun findFastestCdn(results: Map<CdnOption, CdnSpeedResult>): Pair<CdnOption, Double>? =
    results.entries
        .mapNotNull { (option, result) ->
            val speed = result.speedMbPerSec?.takeIf {
                result.status == CdnSpeedTestStatus.Success && it > 0.0
            } ?: return@mapNotNull null
            option to speed
        }
        .maxByOrNull { it.second }

/**
 * 参考 PiliPlus `CdnSelectDialog` 的 CDN 测速器：
 * 串行对每条线路发起有界 Range（0..8MiB-1）下载测速，单节点上限 8 MiB 或 15 秒，
 * 避免并发抢占带宽导致测速失真，并避免 Akamai 等节点对开放式 Range 返回 403。
 */
internal object CdnSpeedTester {

    suspend fun testAll(
        sampleUrls: List<String>,
        options: List<CdnOption> = CdnOption.entries,
        onUpdate: suspend (CdnOption, CdnSpeedResult) -> Unit,
    ) = withContext(ioDispatcher) {
        val cleanUrls = sampleUrls.filter { it.isNotBlank() }
        if (cleanUrls.isEmpty()) return@withContext

        val client = HttpClient {
            followRedirects = true
            install(HttpTimeout) {
                connectTimeoutMillis = CDN_SPEED_TEST_TIMEOUT_MS
                socketTimeoutMillis = CDN_SPEED_TEST_TIMEOUT_MS
                requestTimeoutMillis = CDN_SPEED_TEST_TIMEOUT_MS + 5_000L
            }
        }
        try {
            for (option in options) {
                currentCoroutineContext().ensureActive()
                onUpdate(option, CdnSpeedResult(status = CdnSpeedTestStatus.Testing))
                val targetUrl = PlaybackCdn.resolve(cleanUrls, option)
                if (targetUrl.isBlank()) {
                    onUpdate(
                        option,
                        CdnSpeedResult(
                            status = CdnSpeedTestStatus.Error,
                            errorMessage = "无法解析线路地址",
                        ),
                    )
                    continue
                }
                val result = measureUrl(
                    client = client,
                    url = targetUrl,
                    onProgress = { liveSpeed, downloaded ->
                        onUpdate(
                            option,
                            CdnSpeedResult(
                                status = CdnSpeedTestStatus.Testing,
                                speedMbPerSec = liveSpeed,
                                downloadedBytes = downloaded,
                            ),
                        )
                    },
                )
                onUpdate(option, result)
            }
        } finally {
            client.close()
        }
    }

    private suspend fun measureUrl(
        client: HttpClient,
        url: String,
        onProgress: suspend (speedMbPerSec: Double, downloadedBytes: Long) -> Unit,
    ): CdnSpeedResult {
        val startMark = TimeSource.Monotonic.markNow()
        var downloaded = 0L
        var lastReportMs = 0L

        return try {
            withTimeout(CDN_SPEED_TEST_TIMEOUT_MS) {
                client.prepareGet(url) {
                    header(HttpHeaders.UserAgent, BILI_USER_AGENT)
                    header(HttpHeaders.Referrer, "https://www.bilibili.com/")
                    // 使用有界 Range 请求，避免 Akamai 等节点对开放式 Range 返回 403。
                    header(HttpHeaders.Range, "bytes=0-${CDN_SPEED_TEST_MAX_BYTES - 1}")
                }.execute { response ->
                    if (!response.status.isSuccess()) {
                        return@execute CdnSpeedResult(
                            status = CdnSpeedTestStatus.Error,
                            errorMessage = classifyCdnHttpStatusError(response.status.value),
                        )
                    }
                    val channel = response.bodyAsChannel()
                    val buffer = ByteArray(CDN_SPEED_TEST_READ_BUFFER_BYTES)
                    try {
                        while (!channel.isClosedForRead) {
                            currentCoroutineContext().ensureActive()
                            val bytesRead = channel.readAvailable(buffer)
                            if (bytesRead < 0) break
                            if (bytesRead == 0) continue
                            downloaded += bytesRead
                            val elapsedMicros = startMark.elapsedNow().inWholeMicroseconds
                            val elapsedMs = elapsedMicros / 1_000L
                            if (downloaded >= CDN_SPEED_TEST_MAX_BYTES ||
                                elapsedMicros >= CDN_SPEED_TEST_TIMEOUT_MICROS
                            ) {
                                channel.cancel()
                                break
                            }
                            if (elapsedMs - lastReportMs >= CDN_SPEED_TEST_PROGRESS_INTERVAL_MS &&
                                elapsedMicros > 0L
                            ) {
                                lastReportMs = elapsedMs
                                onProgress(
                                    computeCdnSpeedMbPerSec(downloaded, elapsedMicros),
                                    downloaded,
                                )
                            }
                        }
                    } finally {
                        if (!channel.isClosedForRead) {
                            channel.cancel()
                        }
                    }

                    val finalMicros = startMark.elapsedNow().inWholeMicroseconds
                    if (downloaded > 0L) {
                        CdnSpeedResult(
                            status = CdnSpeedTestStatus.Success,
                            speedMbPerSec = computeCdnSpeedMbPerSec(downloaded, finalMicros),
                            downloadedBytes = downloaded,
                        )
                    } else {
                        CdnSpeedResult(
                            status = CdnSpeedTestStatus.Error,
                            errorMessage = if (finalMicros >= CDN_SPEED_TEST_TIMEOUT_MICROS) {
                                "测速超时"
                            } else {
                                "测速失败"
                            },
                        )
                    }
                }
            }
        } catch (_: TimeoutCancellationException) {
            val elapsedMicros = startMark.elapsedNow().inWholeMicroseconds
            if (downloaded > 0L) {
                CdnSpeedResult(
                    status = CdnSpeedTestStatus.Success,
                    speedMbPerSec = computeCdnSpeedMbPerSec(downloaded, elapsedMicros),
                    downloadedBytes = downloaded,
                )
            } else {
                CdnSpeedResult(
                    status = CdnSpeedTestStatus.Error,
                    errorMessage = "测速超时",
                )
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (t: Throwable) {
            val elapsedMicros = startMark.elapsedNow().inWholeMicroseconds
            if (downloaded > 0L && isCdnTimeoutThrowable(t)) {
                CdnSpeedResult(
                    status = CdnSpeedTestStatus.Success,
                    speedMbPerSec = computeCdnSpeedMbPerSec(downloaded, elapsedMicros),
                    downloadedBytes = downloaded,
                )
            } else {
                CdnSpeedResult(
                    status = CdnSpeedTestStatus.Error,
                    errorMessage = classifyCdnThrowableError(t),
                )
            }
        }
    }
}
