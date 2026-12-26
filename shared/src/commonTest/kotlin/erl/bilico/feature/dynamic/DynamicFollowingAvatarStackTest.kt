package erl.bilico.feature.dynamic

import erl.bilico.data.model.FollowingUser
import kotlin.test.Test
import kotlin.test.assertEquals

class DynamicFollowingAvatarStackTest {
    @Test
    fun avatarPlacementsAreSpreadStableAndLimitedToTheVisiblePreview() {
        val expected = listOf(
            AvatarPlacement(x = -13, y = -9, size = 22),
            AvatarPlacement(x = 11, y = -13, size = 22),
            AvatarPlacement(x = -1, y = 0, size = 24),
            AvatarPlacement(x = 13, y = 10, size = 22),
            AvatarPlacement(x = -12, y = 13, size = 22),
        )

        assertEquals(expected, allDynamicsAvatarPlacements(5))
        assertEquals(expected, allDynamicsAvatarPlacements(5))
        assertEquals(expected.take(3), allDynamicsAvatarPlacements(3))
    }

    @Test
    fun avatarPreviewPreservesTheCurrentFollowingOrderAndUsesTheFirstFive() {
        val orderedUsers = listOf(31L, 7L, 42L, 19L, 55L, 3L).mapIndexed { index, mid ->
            DynamicFollowUser(
                user = FollowingUser(
                    mid = mid,
                    name = "UP $mid",
                    face = "https://example.com/$mid.jpg",
                    sign = "",
                ),
                isLive = index == 0,
            )
        }

        assertEquals(
            listOf(31L, 7L, 42L, 19L, 55L),
            allDynamicsAvatarPreviewUsers(orderedUsers).map { it.user.mid },
        )
    }
}
