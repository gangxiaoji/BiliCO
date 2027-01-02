package erl.bilico.data

import erl.bilico.data.model.Dash
import erl.bilico.data.model.DashTrack
import erl.bilico.data.model.Durl
import erl.bilico.data.model.PlayUrlData
import erl.bilico.data.repository.CdnOption
import erl.bilico.data.repository.CdnSpeedResult
import erl.bilico.data.repository.CdnSpeedTestStatus
import erl.bilico.data.repository.classifyCdnHttpStatusError
import erl.bilico.data.repository.classifyCdnThrowableError
import erl.bilico.data.repository.computeCdnSpeedMbPerSec
import erl.bilico.data.repository.findFastestCdn
import erl.bilico.data.repository.formatCdnSpeed
import erl.bilico.data.repository.toPlaybackSource
import erl.bilico.feature.video.buildCdnPickerStatusSummary
import erl.bilico.feature.video.buildCdnSubmenuHeaderSubtitle
import erl.bilico.feature.video.formatCdnResultSummary
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CdnSpeedTestLogicTest {

    @Test
    fun computeCdnSpeedUsesDecimalMbPerSec() {
        // 8 MiB in 1 second -> 8.388608 MB/s
        val mbPerSec = computeCdnSpeedMbPerSec(
            downloadedBytes = 8L * 1024L * 1024L,
            elapsedMicros = 1_000_000L,
        )
        assertTrue(mbPerSec in 8.38..8.39, "unexpected speed: $mbPerSec")
        assertEquals(0.0, computeCdnSpeedMbPerSec(0L, 1_000_000L))
        assertEquals(0.0, computeCdnSpeedMbPerSec(-10L, 1_000_000L))
        // Non-positive duration safely clamps to 1 microsecond without dividing by zero
        assertEquals(500.0, computeCdnSpeedMbPerSec(500L, 0L))
    }

    @Test
    fun formatCdnSpeedMatchesExpectedPrecisionRanges() {
        assertEquals("125 MB/s", formatCdnSpeed(124.7))
        assertEquals("18.4 MB/s", formatCdnSpeed(18.42))
        assertEquals("3.46 MB/s", formatCdnSpeed(3.456))
        assertEquals("0.45 MB/s", formatCdnSpeed(0.452))
        assertEquals("<0.01 MB/s", formatCdnSpeed(0.004))
        assertEquals("0 MB/s", formatCdnSpeed(0.0))
        assertEquals("0 MB/s", formatCdnSpeed(Double.NaN))
        assertEquals("0 MB/s", formatCdnSpeed(Double.POSITIVE_INFINITY))
    }

    @Test
    fun classifyHttpAndThrowableErrorsMatchesPiliPlusSemantics() {
        assertEquals("此视频可能无法替换为该 CDN", classifyCdnHttpStatusError(403))
        assertEquals("此视频可能无法替换为该 CDN", classifyCdnHttpStatusError(404))
        assertEquals("HTTP 502", classifyCdnHttpStatusError(502))
        assertEquals("HTTP 500", classifyCdnHttpStatusError(500))

        assertEquals("测速超时", classifyCdnThrowableError(RuntimeException("Socket timed out")))
        assertEquals("测速超时", classifyCdnThrowableError(RuntimeException("Request timeout")))
        assertEquals("DNS 解析失败", classifyCdnThrowableError(RuntimeException("DNS 解析失败")))
        assertEquals(
            "连接失败",
            classifyCdnThrowableError(RuntimeException("a".repeat(80))),
        )
    }

    @Test
    fun findFastestCdnPicksHighestSuccessfulSpeed() {
        val results = mapOf(
            CdnOption.Auto to CdnSpeedResult(CdnSpeedTestStatus.Success, speedMbPerSec = 5.2),
            CdnOption.Ali to CdnSpeedResult(CdnSpeedTestStatus.Testing, speedMbPerSec = 99.0),
            CdnOption.Cos to CdnSpeedResult(CdnSpeedTestStatus.Success, speedMbPerSec = 18.4),
            CdnOption.Hw to CdnSpeedResult(CdnSpeedTestStatus.Error, errorMessage = "测速超时"),
            CdnOption.Akamai to CdnSpeedResult(CdnSpeedTestStatus.Success, speedMbPerSec = 11.7),
        )
        val fastest = findFastestCdn(results)
        assertEquals(CdnOption.Cos to 18.4, fastest)
        assertNull(findFastestCdn(emptyMap()))
    }

    @Test
    fun dialogSummariesReflectEveryLifecycleState() {
        assertNull(formatCdnResultSummary(null))
        assertNull(formatCdnResultSummary(CdnSpeedResult(CdnSpeedTestStatus.Idle)))
        assertEquals("等待测速...", formatCdnResultSummary(CdnSpeedResult(CdnSpeedTestStatus.Queued)))
        assertEquals("测速中...", formatCdnResultSummary(CdnSpeedResult(CdnSpeedTestStatus.Testing)))
        assertEquals(
            "测速中 · 12.3 MB/s",
            formatCdnResultSummary(CdnSpeedResult(CdnSpeedTestStatus.Testing, speedMbPerSec = 12.34)),
        )
        assertEquals(
            "18.4 MB/s",
            formatCdnResultSummary(CdnSpeedResult(CdnSpeedTestStatus.Success, speedMbPerSec = 18.42)),
        )
        assertEquals(
            "此视频可能无法替换为该 CDN",
            formatCdnResultSummary(
                CdnSpeedResult(CdnSpeedTestStatus.Error, errorMessage = "此视频可能无法替换为该 CDN"),
            ),
        )

        assertEquals(
            "点击「测速」测试各线路下载速度",
            buildCdnPickerStatusSummary(
                sampleError = null,
                fetchingSample = false,
                isTesting = false,
                stoppedByUser = false,
                completedCount = 0,
                totalCount = 21,
                hasAnyResult = false,
                fastest = null,
            ),
        )
        assertEquals(
            "正在获取测速视频流...",
            buildCdnPickerStatusSummary(
                sampleError = null,
                fetchingSample = true,
                isTesting = true,
                stoppedByUser = false,
                completedCount = 0,
                totalCount = 21,
                hasAnyResult = true,
                fastest = null,
            ),
        )
        assertEquals(
            "正在测速 (4/21)...",
            buildCdnPickerStatusSummary(
                sampleError = null,
                fetchingSample = false,
                isTesting = true,
                stoppedByUser = false,
                completedCount = 4,
                totalCount = 21,
                hasAnyResult = true,
                fastest = CdnOption.Cos to 18.4,
            ),
        )
        assertEquals(
            "测速完成 · 最快：cos · 腾讯云 (18.4 MB/s)",
            buildCdnPickerStatusSummary(
                sampleError = null,
                fetchingSample = false,
                isTesting = false,
                stoppedByUser = false,
                completedCount = 21,
                totalCount = 21,
                hasAnyResult = true,
                fastest = CdnOption.Cos to 18.4,
            ),
        )
        assertEquals(
            "已停止测速 · 当前最快：ali · 阿里云 (9.50 MB/s)",
            buildCdnPickerStatusSummary(
                sampleError = null,
                fetchingSample = false,
                isTesting = false,
                stoppedByUser = true,
                completedCount = 3,
                totalCount = 21,
                hasAnyResult = true,
                fastest = CdnOption.Ali to 9.5,
            ),
        )

        assertEquals(
            "自动（跳过 PCDN）",
            buildCdnSubmenuHeaderSubtitle(
                currentCdnLabel = "自动（跳过 PCDN）",
                sampleError = null,
                fetchingSample = false,
                isTesting = false,
                stoppedByUser = false,
                completedCount = 0,
                totalCount = 21,
                hasAnyResult = false,
                fastest = null,
            ),
        )
        assertEquals(
            "最快：cos (18.4 MB/s)",
            buildCdnSubmenuHeaderSubtitle(
                currentCdnLabel = "自动（跳过 PCDN）",
                sampleError = null,
                fetchingSample = false,
                isTesting = false,
                stoppedByUser = false,
                completedCount = 21,
                totalCount = 21,
                hasAnyResult = true,
                fastest = CdnOption.Cos to 18.4,
            ),
        )
    }

    @Test
    fun toPlaybackSourcePreservesRawVideoUrlsBeforeCdnRewrite() {
        val rawBase = "https://upos-sz-mirrorcos.bilivideo.com/upgcxcode/12/34/video.m4s"
        val rawBackup = "https://upos-sz-mirrorhw.bilivideo.com/upgcxcode/12/34/video.m4s"
        val dashData = PlayUrlData(
            timelength = 60_000L,
            dash = Dash(
                video = listOf(
                    DashTrack(
                        id = 80,
                        baseUrl = rawBase,
                        backupUrl = listOf(rawBackup),
                        codecs = "avc1.640028",
                    ),
                ),
            ),
        )

        val dashSource = dashData.toPlaybackSource(targetQn = 80, cdn = CdnOption.Akamai)
        assertTrue(dashSource.videoUrl.contains("upos-hz-mirrorakam.akamaized.net"))
        assertEquals(listOf(rawBase, rawBackup), dashSource.rawVideoUrls)

        val durlData = PlayUrlData(
            quality = 80,
            durl = listOf(
                Durl(
                    order = 1,
                    length = 30_000L,
                    url = rawBase,
                    backupUrl = listOf(rawBackup),
                ),
            ),
        )
        val durlSource = durlData.toPlaybackSource(targetQn = 80, cdn = CdnOption.Ali)
        assertTrue(durlSource.videoUrl.contains("upos-sz-mirrorali.bilivideo.com"))
        assertEquals(listOf(rawBase, rawBackup), durlSource.rawVideoUrls)
    }
}
