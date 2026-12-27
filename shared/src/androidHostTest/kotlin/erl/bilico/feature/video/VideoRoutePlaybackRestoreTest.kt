package erl.bilico.feature.video

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class VideoRoutePlaybackRestoreTest {
    @Test
    fun capturesPlayingAndBufferingIntentBeforeThePlayerIsPaused() {
        assertTrue(hasRoutePlaybackIntent(isPlaying = true, hasPlayIntent = true))
        assertTrue(hasRoutePlaybackIntent(isPlaying = true, hasPlayIntent = false))
        assertTrue(hasRoutePlaybackIntent(isPlaying = false, hasPlayIntent = true))
        assertFalse(hasRoutePlaybackIntent(isPlaying = false, hasPlayIntent = false))
    }

    @Test
    fun restoresOnlyPreviouslyActivePlaybackForTheSameMedia() {
        assertTrue(
            shouldResumeAfterRouteCover(
                interruptedByNavigation = true,
                sameMedia = true,
                playWhenReady = false,
            ),
        )
        assertFalse(
            shouldResumeAfterRouteCover(
                interruptedByNavigation = false,
                sameMedia = true,
                playWhenReady = false,
            ),
        )
        assertFalse(
            shouldResumeAfterRouteCover(
                interruptedByNavigation = true,
                sameMedia = false,
                playWhenReady = false,
            ),
        )
        assertFalse(
            shouldResumeAfterRouteCover(
                interruptedByNavigation = true,
                sameMedia = true,
                playWhenReady = true,
            ),
        )
    }
}
