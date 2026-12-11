package com.ranjan.somiq.core.domain.sync

import com.ranjan.somiq.core.util.currentTimeMillis
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Duration

/**
 * Pure optimistic transform layered on top of a confirmed entity snapshot.
 */
data class PendingMutation<T>(
    val id: String,
    val transform: (T) -> T,
)

sealed interface EntityEvent<out ID, out T> {
    data class Created<ID, T>(val id: ID, val entity: T) : EntityEvent<ID, T>
    data class Updated<ID, T>(val id: ID, val entity: T) : EntityEvent<ID, T>
    data class Deleted<ID>(val id: ID) : EntityEvent<ID, Nothing>
}

private data class StoredRecord<T>(
    val confirmed: T,
    val fetchedAtMs: Long,
    val pendingMutations: List<PendingMutation<T>> = emptyList(),
) {
    val effective: T
        get() = pendingMutations.fold(confirmed) { acc, mutation -> mutation.transform(acc) }
}

private data class StoredCollection<ID>(
    val ids: List<ID>,
    val fetchedAtMs: Long,
)

/**
 * Generic normalized entity and ordered-collection store supporting TTL [CachePolicy] reads,
 * reactive observation, and race-free layered [PendingMutation]s.
 */
class EntityStore<ID : Any, T : Any>(
    private val clock: () -> Long = ::currentTimeMillis,
) {
    private val mutex = Mutex()
    private val records = mutableMapOf<ID, StoredRecord<T>>()
    private val collections = mutableMapOf<String, StoredCollection<ID>>()
    private var nextMutationSeq = 0L

    private val _entities = MutableStateFlow<Map<ID, T>>(emptyMap())
    val entities: StateFlow<Map<ID, T>> = _entities.asStateFlow()

    private val _collectionIds = MutableStateFlow<Map<String, List<ID>>>(emptyMap())

    private val _events = MutableSharedFlow<EntityEvent<ID, T>>(extraBufferCapacity = 64)
    val events: SharedFlow<EntityEvent<ID, T>> = _events.asSharedFlow()

    fun observe(id: ID): Flow<T?> =
        _entities.map { it[id] }.distinctUntilChanged()

    fun observeList(collectionKey: String): Flow<List<T>> =
        combine(_entities, _collectionIds) { entityMap, collectionsMap ->
            collectionsMap[collectionKey].orEmpty().mapNotNull { entityMap[it] }
        }.distinctUntilChanged()

    suspend fun getIfFresh(id: ID, policy: CachePolicy): T? = mutex.withLock {
        val record = records[id] ?: return@withLock null
        if (isPolicyFresh(record.fetchedAtMs, policy)) record.effective else null
    }

    suspend fun getListIfFresh(collectionKey: String, policy: CachePolicy): List<T>? = mutex.withLock {
        val collection = collections[collectionKey] ?: return@withLock null
        if (!isPolicyFresh(collection.fetchedAtMs, policy)) return@withLock null
        val entityMap = _entities.value
        collection.ids.mapNotNull { entityMap[it] }
    }

    suspend fun getOrFetch(
        id: ID,
        policy: CachePolicy,
        fetch: suspend () -> Result<T>,
    ): Result<T> {
        getIfFresh(id, policy)?.let { return Result.success(it) }
        if (policy is CachePolicy.CacheOnly) {
            return Result.failure(NoSuchElementException("No cached entity for $id"))
        }
        return fetch().onSuccess { upsert(id, it) }
    }

    suspend fun getListOrFetch(
        collectionKey: String,
        policy: CachePolicy,
        idOf: (T) -> ID,
        fetch: suspend () -> Result<List<T>>,
    ): Result<List<T>> {
        getListIfFresh(collectionKey, policy)?.let { return Result.success(it) }
        if (policy is CachePolicy.CacheOnly) {
            return Result.failure(NoSuchElementException("No cached collection for $collectionKey"))
        }
        return fetch().onSuccess { items ->
            setCollection(collectionKey, items.map { idOf(it) to it })
        }
    }

    suspend fun upsert(id: ID, entity: T) = upsertAll(listOf(id to entity))

    suspend fun upsertAll(items: List<Pair<ID, T>>) {
        val now = clock()
        val emittedEvents = mutex.withLock { upsertLocked(items, now) }
        emittedEvents.forEach { _events.tryEmit(it) }
    }

    suspend fun create(id: ID, entity: T, prependToCollections: List<String> = emptyList()) {
        val now = clock()
        mutex.withLock {
            val record = StoredRecord(confirmed = entity, fetchedAtMs = now)
            records[id] = record
            _entities.value += (id to record.effective)
            if (prependToCollections.isNotEmpty()) {
                val nextCollections = _collectionIds.value.toMutableMap()
                prependToCollections.forEach { key ->
                    val existing = collections[key] ?: return@forEach
                    val nextIds = listOf(id) + existing.ids.filterNot { it == id }
                    collections[key] = existing.copy(ids = nextIds)
                    nextCollections[key] = nextIds
                }
                _collectionIds.value = nextCollections
            }
        }
        _events.tryEmit(EntityEvent.Created(id, entity))
    }

    suspend fun setCollection(collectionKey: String, items: List<Pair<ID, T>>) {
        val now = clock()
        val updatedEvents = mutex.withLock {
            val events = upsertLocked(items, now)
            val ids = items.map { it.first }
            collections[collectionKey] = StoredCollection(ids = ids, fetchedAtMs = now)
            _collectionIds.value += (collectionKey to ids)
            events
        }
        updatedEvents.forEach { _events.tryEmit(it) }
    }

    suspend fun addToCollection(collectionKey: String, id: ID, prepend: Boolean = false) {
        mutex.withLock {
            val existing = collections[collectionKey] ?: return@withLock
            if (id in existing.ids) return@withLock
            val nextIds = if (prepend) listOf(id) + existing.ids else existing.ids + id
            collections[collectionKey] = existing.copy(ids = nextIds)
            _collectionIds.value += (collectionKey to nextIds)
        }
    }

    suspend fun removeFromCollection(collectionKey: String, id: ID) {
        mutex.withLock {
            val existing = collections[collectionKey] ?: return@withLock
            if (id !in existing.ids) return@withLock
            val nextIds = existing.ids.filterNot { it == id }
            collections[collectionKey] = existing.copy(ids = nextIds)
            _collectionIds.value += (collectionKey to nextIds)
        }
    }

    suspend fun delete(id: ID) {
        mutex.withLock {
            if (records.remove(id) != null) {
                _entities.value -= id
            }
            val nextCollections = _collectionIds.value.toMutableMap()
            collections.keys.toList().forEach { key ->
                val col = collections[key] ?: return@forEach
                if (id in col.ids) {
                    val filtered = col.ids.filterNot { it == id }
                    collections[key] = col.copy(ids = filtered)
                    nextCollections[key] = filtered
                }
            }
            _collectionIds.value = nextCollections
        }
        _events.tryEmit(EntityEvent.Deleted(id))
    }

    suspend fun applyOptimistic(id: ID, transform: (T) -> T): String? {
        var generatedId: String? = null
        val event = mutex.withLock {
            mutateRecordLocked(id) { existing ->
                val nextId = "mut_${++nextMutationSeq}"
                generatedId = nextId
                existing.copy(pendingMutations = existing.pendingMutations + PendingMutation(nextId, transform))
            }
        }
        event?.let { _events.tryEmit(it) }
        return generatedId
    }

    suspend fun commitMutation(
        id: ID,
        mutationId: String?,
        confirmedUpdater: (T) -> T = { it },
    ) {
        val now = clock()
        val event = mutex.withLock {
            mutateRecordLocked(id) { existing ->
                val nextPending = if (mutationId != null) {
                    existing.pendingMutations.filterNot { it.id == mutationId }
                } else {
                    existing.pendingMutations
                }
                existing.copy(
                    confirmed = confirmedUpdater(existing.confirmed),
                    fetchedAtMs = now,
                    pendingMutations = nextPending,
                )
            }
        }
        event?.let { _events.tryEmit(it) }
    }

    suspend fun rollbackMutation(id: ID, mutationId: String?) {
        if (mutationId == null) return
        val event = mutex.withLock {
            mutateRecordLocked(id) { existing ->
                val nextPending = existing.pendingMutations.filterNot { it.id == mutationId }
                if (nextPending.size == existing.pendingMutations.size) return@mutateRecordLocked existing
                existing.copy(pendingMutations = nextPending)
            }
        }
        event?.let { _events.tryEmit(it) }
    }

    suspend fun <R> runOptimistic(
        id: ID,
        transform: (T) -> T,
        block: suspend () -> Result<R>,
        commit: (confirmed: T, response: R) -> T = { confirmed, _ -> confirmed },
        isSuccess: (R) -> Boolean = { true },
        onAfterChange: (suspend EntityStore<ID, T>.(effective: T?) -> Unit)? = null,
    ): Result<R> {
        val mutationId = applyOptimistic(id, transform)
        if (onAfterChange != null) onAfterChange(getIfFresh(id, CachePolicy.CacheOnly))
        val result = block()
        val value = result.getOrNull()
        if (result.isSuccess && value != null && isSuccess(value)) {
            commitMutation(id, mutationId) { confirmed -> commit(confirmed, value) }
        } else {
            rollbackMutation(id, mutationId)
        }
        if (onAfterChange != null) onAfterChange(getIfFresh(id, CachePolicy.CacheOnly))
        return result
    }

    private fun upsertLocked(items: List<Pair<ID, T>>, now: Long): List<EntityEvent<ID, T>> {
        val events = mutableListOf<EntityEvent<ID, T>>()
        val nextMap = _entities.value.toMutableMap()
        items.forEach { (id, confirmedValue) ->
            val existing = records[id]
            val updated = existing?.copy(confirmed = confirmedValue, fetchedAtMs = now)
                ?: StoredRecord(confirmed = confirmedValue, fetchedAtMs = now)
            records[id] = updated
            val effective = updated.effective
            nextMap[id] = effective
            if (existing != null && existing.effective != effective) {
                events.add(EntityEvent.Updated(id, effective))
            }
        }
        _entities.value = nextMap
        return events
    }

    private fun mutateRecordLocked(
        id: ID,
        update: (StoredRecord<T>) -> StoredRecord<T>,
    ): EntityEvent<ID, T>? {
        val existing = records[id] ?: return null
        val updated = update(existing)
        if (updated == existing) return null
        records[id] = updated
        val effective = updated.effective
        _entities.value += (id to effective)
        return if (existing.effective != effective) EntityEvent.Updated(id, effective) else null
    }

    private fun isPolicyFresh(fetchedAtMs: Long, policy: CachePolicy): Boolean = when (policy) {
        CachePolicy.NetworkOnly -> false
        CachePolicy.CacheOnly -> true
        is CachePolicy.CacheFirst -> {
            val maxAge = policy.maxAge
            when {
                maxAge == Duration.INFINITE -> true
                maxAge <= Duration.ZERO -> false
                else -> (clock() - fetchedAtMs) < maxAge.inWholeMilliseconds
            }
        }
    }
}
