package com.ranjan.somiq.core.domain.sync

import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/**
 * Controls how repositories resolve data between the in-memory [EntityStore] and remote APIs.
 */
sealed interface CachePolicy {
    /** Read from local store only; do not issue a network request. */
    data object CacheOnly : CachePolicy

    /** Return cached data if present and fresher than [maxAge]; otherwise fetch from network. */
    data class CacheFirst(val maxAge: Duration = DEFAULT_CACHE_TTL) : CachePolicy

    /** Always fetch fresh data from the network and update the local store. */
    data object NetworkOnly : CachePolicy

    companion object {
        val DEFAULT_CACHE_TTL: Duration = 5.minutes
    }
}
