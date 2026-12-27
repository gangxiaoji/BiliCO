package erl.bilico.feature.video

import erl.bilico.player.PlayerStates
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlaybackHealthSamplerTest {
    @Test
    fun continuousForegroundStallTriggersAtSixSeconds() {
        val primed = primedSampler()

        for (sample in 1..11) {
            assertFalse(
                primed.sampler.sample(
                    nowMs = primed.nowMs + sample * SAMPLE_MS,
                    positionMs = primed.positionMs,
                    playWhenReady = true,
                    playbackState = PlayerStates.STATE_BUFFERING,
                ),
            )
        }
        assertTrue(
            primed.sampler.sample(
                nowMs = primed.nowMs + 12 * SAMPLE_MS,
                positionMs = primed.positionMs,
                playWhenReady = true,
                playbackState = PlayerStates.STATE_BUFFERING,
            ),
        )
    }

    @Test
    fun backgroundGapDoesNotCountTowardStallDuration() {
        val primed = primedSampler()

        for (sample in 1..11) {
            assertFalse(
                primed.sampler.sample(
                    nowMs = primed.nowMs + sample * SAMPLE_MS,
                    positionMs = primed.positionMs,
                    playWhenReady = true,
                    playbackState = PlayerStates.STATE_BUFFERING,
                ),
            )
        }

        primed.sampler.pause()
        val resumedAt = primed.nowMs + 600_000L
        assertFalse(
            primed.sampler.sample(
                nowMs = resumedAt,
                positionMs = primed.positionMs,
                playWhenReady = true,
                playbackState = PlayerStates.STATE_BUFFERING,
            ),
        )
        assertTrue(
            primed.sampler.sample(
                nowMs = resumedAt + SAMPLE_MS,
                positionMs = primed.positionMs,
                playWhenReady = true,
                playbackState = PlayerStates.STATE_BUFFERING,
            ),
        )
    }

    @Test
    fun briefStallsSeparatedByPlaybackProgressDoNotTrigger() {
        val primed = primedSampler()
        var nowMs = primed.nowMs
        var positionMs = primed.positionMs

        repeat(3) {
            repeat(4) {
                nowMs += SAMPLE_MS
                assertFalse(
                    primed.sampler.sample(
                        nowMs = nowMs,
                        positionMs = positionMs,
                        playWhenReady = true,
                        playbackState = PlayerStates.STATE_BUFFERING,
                    ),
                )
            }
            nowMs += SAMPLE_MS
            positionMs += SAMPLE_MS
            assertFalse(
                primed.sampler.sample(
                    nowMs = nowMs,
                    positionMs = positionMs,
                    playWhenReady = true,
                    playbackState = PlayerStates.STATE_READY,
                ),
            )
        }
    }

    private fun primedSampler(): PrimedSampler {
        val sampler = PlaybackHealthSampler()
        sampler.reset(nowMs = 1_000L)
        assertFalse(
            sampler.sample(
                nowMs = 1_800L,
                positionMs = 800L,
                playWhenReady = true,
                playbackState = PlayerStates.STATE_READY,
            ),
        )
        assertFalse(
            sampler.sample(
                nowMs = 3_500L,
                positionMs = 2_500L,
                playWhenReady = true,
                playbackState = PlayerStates.STATE_READY,
            ),
        )
        return PrimedSampler(sampler, nowMs = 3_500L, positionMs = 2_500L)
    }

    private data class PrimedSampler(
        val sampler: PlaybackHealthSampler,
        val nowMs: Long,
        val positionMs: Long,
    )

    private companion object {
        const val SAMPLE_MS = 500L
    }
}
