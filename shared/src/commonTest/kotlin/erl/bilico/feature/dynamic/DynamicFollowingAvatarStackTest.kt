package erl.bilico.feature.dynamic

import erl.bilico.data.model.FollowingUser
import kotlin.test.Test
import kotlin.test.assertEquals

class DynamicFollowingAvatarStackTest {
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
