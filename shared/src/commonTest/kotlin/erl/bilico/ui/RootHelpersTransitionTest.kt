package erl.bilico.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RootHelpersTransitionTest {
    @Test
    fun linearHeightPolicyIsLimitedToAndroidLandscapeTallerCardsThatFitTheStage() {
        assertTrue(
            isAndroidLandscapeTallerCardExit(
                boundsWidth = 500f,
                boundsHeight = 600f,
                stageWidth = 1280f,
                stageHeight = 720f,
                androidOffscreenCompositing = true,
            ),
        )
        assertFalse(
            isAndroidLandscapeTallerCardExit(
                boundsWidth = 500f,
                boundsHeight = 600f,
                stageWidth = 1280f,
                stageHeight = 720f,
                androidOffscreenCompositing = false,
            ),
        )
        assertFalse(
            isAndroidLandscapeTallerCardExit(
                boundsWidth = 1200f,
                boundsHeight = 600f,
                stageWidth = 1280f,
                stageHeight = 720f,
                androidOffscreenCompositing = true,
            ),
        )
        assertFalse(
            isAndroidLandscapeTallerCardExit(
                boundsWidth = 500f,
                boundsHeight = 800f,
                stageWidth = 1280f,
                stageHeight = 720f,
                androidOffscreenCompositing = true,
            ),
        )
        assertFalse(
            isAndroidLandscapeTallerCardExit(
                boundsWidth = 300f,
                boundsHeight = 1200f,
                stageWidth = 1080f,
                stageHeight = 2340f,
                androidOffscreenCompositing = true,
            ),
        )
    }

    @Test
    fun tallerCardExitHeightInterpolatesLinearlyAndClampsProgress() {
        assertEquals(600f, interpolateTallerCardExitHeight(600f, 720f, 0f), 0.0001f)
        assertEquals(660f, interpolateTallerCardExitHeight(600f, 720f, 0.5f), 0.0001f)
        assertEquals(720f, interpolateTallerCardExitHeight(600f, 720f, 1f), 0.0001f)
        assertEquals(600f, interpolateTallerCardExitHeight(600f, 720f, -0.2f), 0.0001f)
        assertEquals(720f, interpolateTallerCardExitHeight(600f, 720f, 1.2f), 0.0001f)
    }

    @Test
    fun tallerCardExitKeepsTheForkScaleContinuousAcrossProgress() {
        val sourceWidth = 500f
        val sourceHeight = 600f
        val stageWidth = 1280f
        val stageHeight = 720f
        var previousScale = Float.POSITIVE_INFINITY

        for (step in 0..100) {
            val progress = 1f - step / 100f
            val frameWidth = sourceWidth + (stageWidth - sourceWidth) * progress
            val frameHeight = interpolateTallerCardExitHeight(sourceHeight, stageHeight, progress)
            val scale = computeExpandLayerScale(frameWidth, frameHeight, stageWidth, stageHeight)

            assertEquals(
                sourceHeight + (stageHeight - sourceHeight) * progress,
                frameHeight,
                0.0001f,
            )
            assertTrue(scale <= previousScale + 0.0001f, "scale should not grow during exit at progress=$progress")
            if (step > 0) {
                assertTrue(
                    previousScale - scale < 0.02f,
                    "scale should remain continuous at progress=$progress: $previousScale -> $scale",
                )
            }
            previousScale = scale
        }
    }
}
