package erl.bilico.platform

import erl.bilico.data.model.TripleData
import erl.bilico.data.model.VideoRelationData
import kotlin.test.Test
import kotlin.test.assertEquals

class ToyTripleStateMergeTest {
    @Test
    fun tripleSuccessWinsOverStaleRelationReadAndKeepsExistingFavorite() {
        val merged = mergeToyTripleState(
            previous = VideoRelationData(like = false, coin = 0, favorite = true),
            refreshed = VideoRelationData(like = false, coin = 0, favorite = false),
            result = TripleData(like = true, coin = true, fav = false, multiply = 2),
        )

        assertEquals(true, merged.relation.like)
        assertEquals(2, merged.relation.coin)
        assertEquals(true, merged.relation.favorite)
        assertEquals(1L, merged.addedLikes)
        assertEquals(2, merged.addedCoins)
        assertEquals(0L, merged.addedFavorites)
    }

    @Test
    fun preexistingInteractionStateIsNotClearedByStaleReadOrNoopResult() {
        val merged = mergeToyTripleState(
            previous = VideoRelationData(like = true, coin = 1, favorite = true),
            refreshed = VideoRelationData(like = false, coin = 0, favorite = false),
            result = TripleData(like = false, coin = false, fav = false, multiply = 0),
        )

        assertEquals(true, merged.relation.like)
        assertEquals(1, merged.relation.coin)
        assertEquals(true, merged.relation.favorite)
        assertEquals(0L, merged.addedLikes)
        assertEquals(0, merged.addedCoins)
        assertEquals(0L, merged.addedFavorites)
    }
}
