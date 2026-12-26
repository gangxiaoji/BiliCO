package erl.bilico.player

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlaybackBackgroundResumeLogicTest {
    @Test
    fun restoresOnlyWhenTheSameAndroidSessionWasPausedByLifecycle() {
        assertTrue(
            shouldRestorePlaybackAfterBackground(
                platformSupportsRestore = true,
                pausedByLifecycle = true,
                sameSession = true,
                sameMedia = true,
                activeRoute = true,
                routeExiting = false,
                pipActive = false,
            ),
        )
    }

    @Test
    fun doesNotResumeAPlaybackThatWasAlreadyPaused() {
        assertFalse(
            shouldRestorePlaybackAfterBackground(
                platformSupportsRestore = true,
                pausedByLifecycle = false,
                sameSession = true,
                sameMedia = true,
                activeRoute = true,
                routeExiting = false,
                pipActive = false,
            ),
        )
    }

    @Test
    fun doesNotResumeWhenSessionMediaRouteOrPipHasChanged() {
        assertFalse(
            shouldRestorePlaybackAfterBackground(
                platformSupportsRestore = true,
                pausedByLifecycle = true,
                sameSession = false,
                sameMedia = true,
                activeRoute = true,
                routeExiting = false,
                pipActive = false,
            ),
        )
        assertFalse(
            shouldRestorePlaybackAfterBackground(
                platformSupportsRestore = true,
                pausedByLifecycle = true,
                sameSession = true,
                sameMedia = false,
                activeRoute = true,
                routeExiting = false,
                pipActive = false,
            ),
        )
        assertFalse(
            shouldRestorePlaybackAfterBackground(
                platformSupportsRestore = true,
                pausedByLifecycle = true,
                sameSession = true,
                sameMedia = true,
                activeRoute = false,
                routeExiting = false,
                pipActive = false,
            ),
        )
        assertFalse(
            shouldRestorePlaybackAfterBackground(
                platformSupportsRestore = true,
                pausedByLifecycle = true,
                sameSession = true,
                sameMedia = true,
                activeRoute = true,
                routeExiting = false,
                pipActive = true,
            ),
        )
        assertFalse(
            shouldRestorePlaybackAfterBackground(
                platformSupportsRestore = false,
                pausedByLifecycle = true,
                sameSession = true,
                sameMedia = true,
                activeRoute = true,
                routeExiting = false,
                pipActive = false,
            ),
        )
    }
}
