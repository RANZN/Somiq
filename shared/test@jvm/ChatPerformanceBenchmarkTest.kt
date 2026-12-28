package com.ranjan.somiq.benchmark

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.ranjan.somiq.chat.data.model.ChatSocketSerializer
import com.ranjan.somiq.chat.data.model.MessageDto
import com.ranjan.somiq.chat.data.model.MessageTypeDto
import com.ranjan.somiq.chat.data.model.SocketCommand
import com.ranjan.somiq.chat.data.model.SocketEvent
import com.ranjan.somiq.chat.domain.model.ChatConversation
import com.ranjan.somiq.chat.domain.model.ChatMessage
import com.ranjan.somiq.chat.domain.model.ChatParticipant
import com.ranjan.somiq.chat.domain.model.ConversationType
import com.ranjan.somiq.chat.domain.model.MessageReaction
import com.ranjan.somiq.chat.domain.model.MessageStatus
import com.ranjan.somiq.chat.domain.model.MessageType
import com.ranjan.somiq.chat.domain.model.ReplyPreview
import com.ranjan.somiq.data.db.RoomChatLocalDataSource
import com.ranjan.somiq.db.AppDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.measureTime

/**
 * JVM / Desktop performance benchmark suite for Somiq's offline-first chat stack
 * (Room SQLite queries, search filtering, WebSocket JSON throughput, and heap usage).
 */
class ChatPerformanceBenchmarkTest {

    private fun createInMemoryDb(): AppDatabase =
        Room.inMemoryDatabaseBuilder<AppDatabase>()
            .setDriver(BundledSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.Default)
            .build()

    @Test
    fun `benchmark room database initialization bulk write and query latency`(): Unit = runBlocking {
        lateinit var db: AppDatabase
        val dbInitTime = measureTime {
            db = createInMemoryDb()
            // Warm up schema creation
            db.chatDao().getAllConversations()
        }

        try {
            val local = RoomChatLocalDataSource(db.chatDao())
            val participants = (1..200).map { idx ->
                ChatParticipant(
                    id = "user-$idx",
                    name = "User $idx",
                    username = "user_$idx",
                    profilePictureUrl = "/uploads/user-$idx/avatar.jpg",
                )
            }
            val conversations = (1..200).map { idx ->
                ChatConversation(
                    id = "conv-$idx",
                    type = ConversationType.DIRECT,
                    createdAt = "2026-12-26T10:00:00Z",
                    updatedAt = "2026-12-26T10:00:00Z",
                    updatedAtMillis = 1_766_000_000_000L + idx,
                    participantIds = listOf("me", "user-$idx"),
                    participants = listOf(participants[idx - 1]),
                    unreadCount = idx % 5,
                )
            }
            val messages = (1..2_000).map { idx ->
                ChatMessage(
                    id = "msg-$idx",
                    conversationId = "conv-1",
                    senderId = if (idx % 2 == 0) "me" else "user-1",
                    content = "Benchmark message payload #$idx with enough text to simulate real chat traffic.",
                    type = MessageType.TEXT,
                    createdAt = "2026-12-26T10:00:00Z",
                    createdAtMillis = 1_766_000_000_000L + idx,
                    status = MessageStatus.SENT,
                    replyTo = if (idx > 1 && idx % 10 == 0) {
                        ReplyPreview("msg-${idx - 1}", "user-1", "User 1", "Previous message")
                    } else null,
                    reactions = if (idx % 7 == 0) listOf(MessageReaction("❤️", listOf("me"))) else emptyList(),
                )
            }

            val bulkInsertTime = measureTime {
                local.upsertConversations(conversations)
                local.upsertMessages("conv-1", messages)
            }

            val convQueryDurations = mutableListOf<Duration>()
            repeat(20) {
                convQueryDurations += measureTime {
                    val list = local.observeConversations().first()
                    assertEquals(200, list.size)
                }
            }

            val msgQueryDurations = mutableListOf<Duration>()
            repeat(20) {
                msgQueryDurations += measureTime {
                    val list = local.observeMessages("conv-1").first()
                    assertEquals(2_000, list.size)
                }
            }

            val convP95Ms = percentile95Ms(convQueryDurations)
            val msgP95Ms = percentile95Ms(msgQueryDurations)
            println(
                "[BENCHMARK:Desktop/JVM] dbInit=${dbInitTime.inWholeMilliseconds}ms, " +
                    "bulkInsert(200 convs + 2000 msgs)=${bulkInsertTime.inWholeMilliseconds}ms, " +
                    "observeConversations p95=${convP95Ms}ms, observeMessages(2000) p95=${msgP95Ms}ms"
            )

            assertTrue(dbInitTime.inWholeMilliseconds < 3_000L, "DB init too slow: $dbInitTime")
            assertTrue(bulkInsertTime.inWholeMilliseconds < 5_000L, "Bulk insert too slow: $bulkInsertTime")
            assertTrue(convP95Ms < 250.0, "observeConversations p95 exceeded 250ms: $convP95Ms")
            assertTrue(msgP95Ms < 400.0, "observeMessages(2000) p95 exceeded 400ms: $msgP95Ms")
        } finally {
            db.close()
        }
    }

    @Test
    fun `benchmark search filtering execution across 2000 cached users`(): Unit = runBlocking {
        val db = createInMemoryDb()
        try {
            val local = RoomChatLocalDataSource(db.chatDao())
            val users = (1..2_000).map { idx ->
                ChatParticipant(
                    id = "u-$idx",
                    name = if (idx % 50 == 0) "Prakash Ranjan $idx" else "Member Person $idx",
                    username = "handle_$idx",
                )
            }
            local.upsertParticipants(users)

            val searchDurations = mutableListOf<Duration>()
            repeat(25) {
                searchDurations += measureTime {
                    val matches = local.searchCachedParticipants("prakash")
                    assertEquals(40, matches.size)
                }
            }

            val p95Ms = percentile95Ms(searchDurations)
            println("[BENCHMARK:Desktop/JVM] searchCachedParticipants(2000 rows) p95=${p95Ms}ms")
            assertTrue(p95Ms < 150.0, "Search query p95 exceeded 150ms: $p95Ms")
        } finally {
            db.close()
        }
    }

    @Test
    fun `benchmark websocket protocol throughput and memory delta`() {
        val runtime = Runtime.getRuntime()
        System.gc()
        val beforeBytes = runtime.totalMemory() - runtime.freeMemory()

        val sampleCommand = SocketCommand.SendMessage(
            conversationId = "conv-1",
            content = "Hello benchmark",
            messageType = MessageTypeDto.TEXT,
            clientMessageId = "tmp-1",
            replyToMessageId = "msg-0",
        )
        val sampleEventJson = ChatSocketSerializer.json.encodeToString(
            SocketEvent.serializer(),
            SocketEvent.NewMessage(
                message = MessageDto(
                    id = "msg-1",
                    conversationId = "conv-1",
                    senderId = "user-2",
                    content = "Hello benchmark",
                    type = MessageTypeDto.TEXT,
                    createdAt = "2026-12-26T10:00:00Z",
                ),
                clientMessageId = "tmp-1",
            ),
        )

        val iterations = 5_000
        val serializeTime = measureTime {
            repeat(iterations) {
                val encoded = ChatSocketSerializer.encodeCommand(sampleCommand)
                assertTrue(encoded.isNotEmpty())
            }
        }
        val deserializeTime = measureTime {
            repeat(iterations) {
                val decoded = ChatSocketSerializer.decodeEvent(sampleEventJson)
                assertTrue(decoded is SocketEvent.NewMessage)
            }
        }

        val afterBytes = runtime.totalMemory() - runtime.freeMemory()
        val deltaMb = ((afterBytes - beforeBytes).coerceAtLeast(0L)) / (1024.0 * 1024.0)

        println(
            "[BENCHMARK:Desktop/JVM] wsSerialize($iterations)=${serializeTime.inWholeMilliseconds}ms, " +
                "wsDeserialize($iterations)=${deserializeTime.inWholeMilliseconds}ms, heapDelta=${"%.2f".format(deltaMb)}MB"
        )

        assertTrue(serializeTime.inWholeMilliseconds < 2_500L, "WS serialize too slow: $serializeTime")
        assertTrue(deserializeTime.inWholeMilliseconds < 2_500L, "WS deserialize too slow: $deserializeTime")
    }

    private fun percentile95Ms(samples: List<Duration>): Double {
        val sorted = samples.map { it.inWholeMicroseconds / 1000.0 }.sorted()
        val idx = ((sorted.size - 1) * 0.95).toInt().coerceIn(0, sorted.lastIndex)
        return sorted[idx]
    }
}
