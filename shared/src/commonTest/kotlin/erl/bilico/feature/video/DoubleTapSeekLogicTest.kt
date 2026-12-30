package erl.bilico.feature.video

import erl.bilico.data.settings.DoubleTapSeekSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class DoubleTapSeekLogicTest {

    @Test
    fun defaultsKeepDoubleTapSeekDisabledAtTenSeconds() {
        assertFalse(DoubleTapSeekSettings.DEFAULT_ENABLED)
        assertEquals(10, DoubleTapSeekSettings.DEFAULT_SECONDS)
        assertEquals(listOf(5, 10, 15, 20), DoubleTapSeekSettings.SECONDS_OPTIONS)
    }

    @Test
    fun normalizeSecondsValidatesRangeAndAllowedTiers() {
        assertEquals(5, DoubleTapSeekSettings.normalizeSeconds(5))
        assertEquals(10, DoubleTapSeekSettings.normalizeSeconds(10))
        assertEquals(15, DoubleTapSeekSettings.normalizeSeconds(15))
        assertEquals(20, DoubleTapSeekSettings.normalizeSeconds(20))

        assertEquals(5, DoubleTapSeekSettings.normalizeSeconds(-10))
        assertEquals(5, DoubleTapSeekSettings.normalizeSeconds(0))
        assertEquals(5, DoubleTapSeekSettings.normalizeSeconds(3))
        assertEquals(20, DoubleTapSeekSettings.normalizeSeconds(25))
        assertEquals(20, DoubleTapSeekSettings.normalizeSeconds(999))

        assertEquals(10, DoubleTapSeekSettings.normalizeSeconds(7))
        assertEquals(10, DoubleTapSeekSettings.normalizeSeconds(12))
        assertEquals(10, DoubleTapSeekSettings.normalizeSeconds(18))
    }

    @Test
    fun resolveZoneSplitsPlayerIntoQuarterHalfQuarter() {
        val width = 400f
        assertEquals(
            DoubleTapSeekZone.REWIND,
            resolveDoubleTapSeekZone(tapX = 0f, width = width, enabled = true, isLive = false),
        )
        assertEquals(
            DoubleTapSeekZone.REWIND,
            resolveDoubleTapSeekZone(tapX = 99.99f, width = width, enabled = true, isLive = false),
        )
        assertEquals(
            DoubleTapSeekZone.PLAY_PAUSE,
            resolveDoubleTapSeekZone(tapX = 100f, width = width, enabled = true, isLive = false),
        )
        assertEquals(
            DoubleTapSeekZone.PLAY_PAUSE,
            resolveDoubleTapSeekZone(tapX = 200f, width = width, enabled = true, isLive = false),
        )
        assertEquals(
            DoubleTapSeekZone.PLAY_PAUSE,
            resolveDoubleTapSeekZone(tapX = 299.99f, width = width, enabled = true, isLive = false),
        )
        assertEquals(
            DoubleTapSeekZone.FORWARD,
            resolveDoubleTapSeekZone(tapX = 300f, width = width, enabled = true, isLive = false),
        )
        assertEquals(
            DoubleTapSeekZone.FORWARD,
            resolveDoubleTapSeekZone(tapX = 400f, width = width, enabled = true, isLive = false),
        )
    }

    @Test
    fun resolveZoneFallsBackToPlayPauseWhenDisabledLiveOrInvalidSize() {
        assertEquals(
            DoubleTapSeekZone.PLAY_PAUSE,
            resolveDoubleTapSeekZone(tapX = 10f, width = 400f, enabled = false, isLive = false),
        )
        assertEquals(
            DoubleTapSeekZone.PLAY_PAUSE,
            resolveDoubleTapSeekZone(tapX = 390f, width = 400f, enabled = false, isLive = false),
        )
        assertEquals(
            DoubleTapSeekZone.PLAY_PAUSE,
            resolveDoubleTapSeekZone(tapX = 10f, width = 400f, enabled = true, isLive = true),
        )
        assertEquals(
            DoubleTapSeekZone.PLAY_PAUSE,
            resolveDoubleTapSeekZone(tapX = 390f, width = 400f, enabled = true, isLive = true),
        )
        assertEquals(
            DoubleTapSeekZone.PLAY_PAUSE,
            resolveDoubleTapSeekZone(tapX = 0f, width = 0f, enabled = true, isLive = false),
        )
        assertEquals(
            DoubleTapSeekZone.PLAY_PAUSE,
            resolveDoubleTapSeekZone(tapX = -10f, width = -100f, enabled = true, isLive = false),
        )
        assertEquals(
            DoubleTapSeekZone.PLAY_PAUSE,
            resolveDoubleTapSeekZone(tapX = Float.NaN, width = 400f, enabled = true, isLive = false),
        )
        assertEquals(
            DoubleTapSeekZone.PLAY_PAUSE,
            resolveDoubleTapSeekZone(tapX = 50f, width = Float.POSITIVE_INFINITY, enabled = true, isLive = false),
        )
    }

    @Test
    fun computeTargetMsClampsWithinVideoBounds() {
        assertEquals(
            15_000L,
            computeDoubleTapSeekTargetMs(
                currentPositionMs = 25_000L,
                durationMs = 100_000L,
                zone = DoubleTapSeekZone.REWIND,
                stepSeconds = 10,
            ),
        )
        assertEquals(
            0L,
            computeDoubleTapSeekTargetMs(
                currentPositionMs = 4_000L,
                durationMs = 100_000L,
                zone = DoubleTapSeekZone.REWIND,
                stepSeconds = 10,
            ),
        )
        assertEquals(
            70_000L,
            computeDoubleTapSeekTargetMs(
                currentPositionMs = 50_000L,
                durationMs = 100_000L,
                zone = DoubleTapSeekZone.FORWARD,
                stepSeconds = 20,
            ),
        )
        assertEquals(
            100_000L,
            computeDoubleTapSeekTargetMs(
                currentPositionMs = 95_000L,
                durationMs = 100_000L,
                zone = DoubleTapSeekZone.FORWARD,
                stepSeconds = 10,
            ),
        )
    }

    @Test
    fun computeTargetMsHandlesUnknownDurationPlayPauseAndNegativeInputs() {
        assertEquals(
            65_000L,
            computeDoubleTapSeekTargetMs(
                currentPositionMs = 50_000L,
                durationMs = 0L,
                zone = DoubleTapSeekZone.FORWARD,
                stepSeconds = 15,
            ),
        )
        assertEquals(
            0L,
            computeDoubleTapSeekTargetMs(
                currentPositionMs = 5_000L,
                durationMs = 0L,
                zone = DoubleTapSeekZone.REWIND,
                stepSeconds = 15,
            ),
        )
        assertEquals(
            42_000L,
            computeDoubleTapSeekTargetMs(
                currentPositionMs = 42_000L,
                durationMs = 100_000L,
                zone = DoubleTapSeekZone.PLAY_PAUSE,
                stepSeconds = 10,
            ),
        )
        assertEquals(
            0L,
            computeDoubleTapSeekTargetMs(
                currentPositionMs = -5_000L,
                durationMs = 100_000L,
                zone = DoubleTapSeekZone.REWIND,
                stepSeconds = 10,
            ),
        )
        assertEquals(
            10_000L,
            computeDoubleTapSeekTargetMs(
                currentPositionMs = -5_000L,
                durationMs = 100_000L,
                zone = DoubleTapSeekZone.FORWARD,
                stepSeconds = 10,
            ),
        )
        assertEquals(
            20_000L,
            computeDoubleTapSeekTargetMs(
                currentPositionMs = 20_000L,
                durationMs = 100_000L,
                zone = DoubleTapSeekZone.FORWARD,
                stepSeconds = -5,
            ),
        )
    }
}
