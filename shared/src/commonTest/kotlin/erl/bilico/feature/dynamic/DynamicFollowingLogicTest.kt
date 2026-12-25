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
    fun barSortsLiveFirstThenUnreadThenReadByNewestDynamic() {
        val followings = listOf(
            DynamicFollowUser(user(1L), isLive = true),
            DynamicFollowUser(user(2L), isLive = false),
            DynamicFollowUser(user(3L), isLive = false),
            DynamicFollowUser(user(4L), isLive = false),
            DynamicFollowUser(user(5L), isLive = true),
            DynamicFollowUser(user(6L), isLive = false),
        )

        val sorted = sortFollowingsForBar(
            followings = followings,
            unreadMids = setOf(2L, 4L),
            latestDynamicByMid = mapOf(
                1L to 100L,
                2L to 120L,
                3L to 130L,
                4L to 140L,
                5L to 500L,
                6L to 150L,
            ),
        )

        assertEquals(listOf(1L, 5L, 4L, 2L, 6L, 3L), sorted.map { it.user.mid })
    }

    @Test
    fun changingUnreadDotsKeepsTheCurrentFollowingOrder() {
        val users = listOf(
            DynamicFollowUser(user(10L), isLive = false),
            DynamicFollowUser(user(20L), isLive = true),
            DynamicFollowUser(user(30L), isLive = false),
        )
        val current = DynamicFollowingUiState(users = users, unreadMids = setOf(10L, 30L))

        val next = preserveFollowingOrderWithUnread(current, unreadMids = setOf(30L))

        assertEquals(listOf(10L, 20L, 30L), next.users.map { it.user.mid })
        assertEquals(setOf(30L), next.unreadMids)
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
