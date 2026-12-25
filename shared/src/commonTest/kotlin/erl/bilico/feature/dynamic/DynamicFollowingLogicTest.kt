package erl.bilico.feature.dynamic

import erl.bilico.data.model.FollowingUser
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DynamicFollowingLogicTest {
    @Test
    fun liveFollowingsComeFirstAndPreserveOrderWithinEachGroup() {
        val follows = listOf(
            user(10L),
            user(20L),
            user(30L),
            user(40L),
        )

        val sorted = prioritizeLiveFollowings(follows, liveMids = setOf(30L, 10L))

        assertEquals(listOf(10L, 20L, 30L, 40L), follows.map { it.mid })
        assertEquals(listOf(10L, 30L, 20L, 40L), sorted.map { it.user.mid })
        assertEquals(listOf(true, true, false, false), sorted.map { it.isLive })
    }

    @Test
    fun dynamicAtLastReadBoundaryIsNotUnread() {
        assertFalse(isDynamicUnread(latestTimeSec = 1_700_000_000L, lastReadTimeSec = 1_700_000_000L))
        assertFalse(isDynamicUnread(latestTimeSec = 1_699_999_999L, lastReadTimeSec = 1_700_000_000L))
        assertTrue(isDynamicUnread(latestTimeSec = 1_700_000_001L, lastReadTimeSec = 1_700_000_000L))
    }

    private fun user(mid: Long) = FollowingUser(
        mid = mid,
        name = "user-$mid",
        face = "",
        sign = "",
    )
}
