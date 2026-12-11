package com.ranjan.somiq.core.domain.sync

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

class EntityStoreTest {

    private data class Item(
        val id: String,
        val title: String,
        val liked: Boolean = false,
        val saved: Boolean = false,
        val likes: Long = 0L,
    )

    @Test
    fun `concurrent pending mutations commit and rollback independently`(): Unit = runBlocking {
        val store = EntityStore<String, Item>(clock = { 1_000L })
        store.setCollection("feed", listOf("1" to Item(id = "1", title = "Post 1", likes = 10L)))

        val likeMut = store.applyOptimistic("1") { it.copy(liked = true, likes = it.likes + 1) }
        val saveMut = store.applyOptimistic("1") { it.copy(saved = true) }
        assertNotNull(likeMut)
        assertNotNull(saveMut)

        val bothApplied = store.observe("1").first()!!
        assertTrue(bothApplied.liked)
        assertTrue(bothApplied.saved)
        assertEquals(11L, bothApplied.likes)

        // Rollback save while like stays pending
        store.rollbackMutation("1", saveMut)
        val afterSaveRollback = store.observeList("feed").first().first()
        assertTrue(afterSaveRollback.liked)
        assertFalse(afterSaveRollback.saved)
        assertEquals(11L, afterSaveRollback.likes)

        // Commit like -> confirmed snapshot updates cleanly
        store.commitMutation("1", likeMut) { it.copy(liked = true, likes = 11L) }
        val finalState = store.getIfFresh("1", CachePolicy.CacheOnly)!!
        assertTrue(finalState.liked)
        assertFalse(finalState.saved)
        assertEquals(11L, finalState.likes)
    }

    @Test
    fun `cache policy and fetch helpers skip network until stale or NetworkOnly`(): Unit = runBlocking {
        var nowMs = 1_000L
        var singleFetches = 0
        var listFetches = 0
        val store = EntityStore<String, Item>(clock = { nowMs })

        store.getListOrFetch("user:u1", CachePolicy.CacheFirst(5.minutes), Item::id) {
            listFetches++
            Result.success(listOf(Item(id = "1", title = "A")))
        }
        assertEquals(1, listFetches)

        // CacheFirst hits within 5 minutes
        nowMs = 60_000L
        assertEquals("A", store.getListOrFetch("user:u1", CachePolicy.CacheFirst(5.minutes), Item::id) {
            listFetches++
            Result.success(emptyList())
        }.getOrThrow().first().title)
        assertEquals(1, listFetches)

        store.getOrFetch("1", CachePolicy.CacheFirst(5.minutes)) {
            singleFetches++
            Result.success(Item(id = "1", title = "Refetched"))
        }
        assertEquals(0, singleFetches)

        // NetworkOnly always bypasses cache
        assertNull(store.getIfFresh("1", CachePolicy.NetworkOnly))
        assertNull(store.getListIfFresh("user:u1", CachePolicy.NetworkOnly))

        // Expired after 5 minutes for CacheFirst, still returned for CacheOnly
        nowMs = 1_000L + 5.minutes.inWholeMilliseconds
        assertNull(store.getIfFresh("1", CachePolicy.CacheFirst(5.minutes)))
        assertNull(store.getListIfFresh("user:u1", CachePolicy.CacheFirst(5.minutes)))
        assertNotNull(store.getIfFresh("1", CachePolicy.CacheOnly))
        assertNotNull(store.getListIfFresh("user:u1", CachePolicy.CacheOnly))
    }

    @Test
    fun `runOptimistic commits on success and rolls back on failure`(): Unit = runBlocking {
        val store = EntityStore<String, Item>(clock = { 1_000L })
        store.upsert("1", Item(id = "1", title = "Post", likes = 5L))

        val failed = store.runOptimistic(
            id = "1",
            transform = { it.copy(liked = true, likes = it.likes + 1) },
            block = { Result.failure<Unit>(RuntimeException("boom")) },
        )
        assertTrue(failed.isFailure)
        assertEquals(Item(id = "1", title = "Post", likes = 5L), store.observe("1").first())

        val succeeded = store.runOptimistic(
            id = "1",
            transform = { it.copy(liked = true, likes = it.likes + 1) },
            block = { Result.success(9L) },
            commit = { confirmed, serverCount -> confirmed.copy(liked = true, likes = serverCount) },
        )
        assertTrue(succeeded.isSuccess)
        assertEquals(Item(id = "1", title = "Post", liked = true, likes = 9L), store.observe("1").first())
    }
}
