package erl.bilico.feature.feed

import erl.bilico.data.model.FeedVideo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FeedRefreshPendingLogicTest {
    private fun video(id: String) = FeedVideo(
        bvid = id,
        aid = 1L,
        title = id,
        cover = "",
        upName = "",
        upMid = 0L,
        playCount = 0L,
        durationSec = 0,
        playCountText = "0",
        durationText = "0",
    )

    @Test
    fun silentRefreshStagesUniqueFreshItemsWithoutReplacingCachedList() {
        val cached = listOf(video("BV1"), video("BV2"))
        val current = FeedUiState(
            items = cached,
            isInitialLoading = false,
            isEnd = true,
            refreshSerial = 3,
        )
        val incoming = listOf(video("BV2"), video("BV3"), video("BV3"))

        val outcome = reduceFeedRefreshSuccess(current, incoming, silent = true)

        assertEquals(cached, outcome.state.items)
        assertEquals(listOf("BV3"), outcome.state.pendingFreshItems.map { it.bvid })
        assertEquals(3, outcome.state.refreshSerial)
        assertTrue(outcome.state.isEnd)
        assertFalse(outcome.state.isInitialLoading)
        assertFalse(outcome.state.isRefreshing)
        assertFalse(outcome.shouldPersist)
        assertTrue(outcome.videosToEnrich.isEmpty())
    }

    @Test
    fun applyingPendingFreshItemsDeduplicatesPrependsAndRequestsPersistence() {
        val cached = listOf(video("BV1"), video("BV2"))
        val current = FeedUiState(
            items = cached,
            pendingFreshItems = listOf(video("BV3"), video("BV2"), video("BV4"), video("BV3")),
            isInitialLoading = false,
            isEnd = true,
            refreshSerial = 5,
        )

        val outcome = reduceApplyPendingFresh(current)

        assertEquals(listOf("BV3", "BV4", "BV1", "BV2"), outcome.state.items.map { it.bvid })
        assertTrue(outcome.state.pendingFreshItems.isEmpty())
        assertEquals(2, outcome.state.refreshInsertedCount)
        assertEquals(6, outcome.state.refreshSerial)
        assertFalse(outcome.state.isEnd)
        assertTrue(outcome.shouldPersist)
        assertEquals(listOf("BV3", "BV4"), outcome.videosToEnrich.map { it.bvid })
    }

    @Test
    fun manualRefreshAppliesNewItemsImmediatelyAndClearsPending() {
        val cached = listOf(video("BV1"), video("BV2"))
        val current = FeedUiState(
            items = cached,
            pendingFreshItems = listOf(video("BV9")),
            isInitialLoading = false,
            isRefreshing = true,
            isEnd = true,
            refreshSerial = 1,
        )
        val incoming = listOf(video("BV2"), video("BV5"), video("BV6"))

        val outcome = reduceFeedRefreshSuccess(current, incoming, silent = false)

        assertEquals(listOf("BV5", "BV6", "BV1", "BV2"), outcome.state.items.map { it.bvid })
        assertTrue(outcome.state.pendingFreshItems.isEmpty())
        assertEquals(2, outcome.state.refreshInsertedCount)
        assertEquals(2, outcome.state.refreshSerial)
        assertFalse(outcome.state.isRefreshing)
        assertFalse(outcome.state.isEnd)
        assertTrue(outcome.shouldPersist)
        assertEquals(incoming, outcome.videosToEnrich)
    }

    @Test
    fun emptyCacheLoadsImmediatelyEvenForSilentRefresh() {
        val current = FeedUiState(isInitialLoading = true, refreshSerial = 0)
        val incoming = listOf(video("BV1"), video("BV2"))

        val outcome = reduceFeedRefreshSuccess(current, incoming, silent = true)

        assertEquals(incoming, outcome.state.items)
        assertTrue(outcome.state.pendingFreshItems.isEmpty())
        assertEquals(1, outcome.state.refreshSerial)
        assertFalse(outcome.state.isInitialLoading)
        assertFalse(outcome.state.isRefreshing)
        assertTrue(outcome.shouldPersist)
        assertEquals(incoming, outcome.videosToEnrich)
    }

    @Test
    fun applyingEmptyOrAlreadyVisiblePendingItemsDoesNotAdvanceRefresh() {
        val cached = listOf(video("BV1"), video("BV2"))
        val empty = FeedUiState(items = cached, isInitialLoading = false, refreshSerial = 4)
        val emptyOutcome = reduceApplyPendingFresh(empty)
        assertEquals(empty, emptyOutcome.state)
        assertFalse(emptyOutcome.shouldPersist)
        assertTrue(emptyOutcome.videosToEnrich.isEmpty())

        val duplicate = empty.copy(pendingFreshItems = listOf(video("BV1"), video("BV2")))
        val duplicateOutcome = reduceApplyPendingFresh(duplicate)
        assertEquals(cached, duplicateOutcome.state.items)
        assertTrue(duplicateOutcome.state.pendingFreshItems.isEmpty())
        assertEquals(4, duplicateOutcome.state.refreshSerial)
        assertFalse(duplicateOutcome.shouldPersist)
        assertTrue(duplicateOutcome.videosToEnrich.isEmpty())
    }
}
