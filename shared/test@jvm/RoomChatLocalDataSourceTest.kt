package com.ranjan.somiq.data.db

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.ranjan.somiq.chat.domain.model.ChatConversation
import com.ranjan.somiq.chat.domain.model.ChatMessage
import com.ranjan.somiq.chat.domain.model.ChatParticipant
import com.ranjan.somiq.chat.domain.model.ConversationType
import com.ranjan.somiq.chat.domain.model.MessageReaction
import com.ranjan.somiq.chat.domain.model.MessageStatus
import com.ranjan.somiq.chat.domain.model.MessageType
import com.ranjan.somiq.chat.domain.model.ReplyPreview
import com.ranjan.somiq.db.AppDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RoomChatLocalDataSourceTest {

    private fun createInMemoryDb(): AppDatabase =
        Room.inMemoryDatabaseBuilder<AppDatabase>()
            .setDriver(BundledSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.Default)
            .build()

    @Test
    fun `persists conversations participants messages and replaces optimistic entries`(): Unit = runBlocking {
        val db = createInMemoryDb()
        try {
            val local = RoomChatLocalDataSource(db.chatDao())

            val p2 = ChatParticipant(id = "user-2", name = "Maya Lin", username = "maya")
            val conv = ChatConversation(
                id = "conv-1",
                type = ConversationType.DIRECT,
                createdAt = "2026-12-26T10:00:00Z",
                updatedAt = "2026-12-26T10:00:00Z",
                updatedAtMillis = 1_000L,
                participantIds = listOf("user-1", "user-2"),
                participants = listOf(p2),
                unreadCount = 2,
            )
            local.upsertConversation(conv)

            val storedConvs = local.observeConversations().first()
            assertEquals(1, storedConvs.size)
            assertEquals("Maya Lin", storedConvs.first().displayTitle("user-1"))
            assertNotNull(local.findDirectConversationWithUser("user-2"))

            val searchMatches = local.searchCachedParticipants("may")
            assertEquals(listOf(p2), searchMatches)

            val optimistic = ChatMessage(
                id = "tmp-1",
                clientMessageId = "tmp-1",
                conversationId = "conv-1",
                senderId = "user-1",
                content = "Offline draft",
                type = MessageType.TEXT,
                createdAt = "",
                createdAtMillis = 2_000L,
                status = MessageStatus.SENDING,
                replyTo = ReplyPreview(
                    messageId = "m-0",
                    senderId = "user-2",
                    senderName = "Maya Lin",
                    content = "Original",
                ),
            )
            local.upsertMessage(optimistic)
            assertEquals(1, local.getPendingOutgoingMessages().size)

            val confirmed = optimistic.copy(
                id = "srv-1",
                status = MessageStatus.SENT,
                reactions = listOf(MessageReaction("❤️", listOf("user-2"))),
                isEdited = true,
            )
            local.replaceOptimisticMessage("tmp-1", confirmed)

            val storedMsgs = local.observeMessages("conv-1").first()
            assertEquals(1, storedMsgs.size)
            assertEquals("srv-1", storedMsgs.first().id)
            assertEquals("m-0", storedMsgs.first().replyTo?.messageId)
            assertEquals("❤️", storedMsgs.first().reactions.first().emoji)
            assertTrue(storedMsgs.first().isEdited)
            assertTrue(local.getPendingOutgoingMessages().isEmpty())

            local.clearUnreadCount("conv-1")
            assertEquals(0, local.getConversation("conv-1")?.unreadCount)

            local.clearAll()
            assertTrue(local.getConversationsSnapshot().isEmpty())
            assertNull(local.getConversation("conv-1"))
        } finally {
            db.close()
        }
    }
}
