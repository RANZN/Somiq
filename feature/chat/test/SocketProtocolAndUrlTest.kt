package com.ranjan.somiq.chat

import com.ranjan.somiq.chat.data.model.ChatSocketSerializer
import com.ranjan.somiq.chat.data.model.MessageTypeDto
import com.ranjan.somiq.chat.data.model.SocketCommand
import com.ranjan.somiq.chat.data.model.SocketEvent
import com.ranjan.somiq.chat.data.remote.buildChatWebSocketUrl
import com.ranjan.somiq.chat.domain.model.ConversationType
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SocketProtocolAndUrlTest {

    @Test
    fun `encodeCommand serializes send_message with type discriminator and messageType`() {
        val encoded = ChatSocketSerializer.encodeCommand(
            SocketCommand.SendMessage(
                conversationId = "conv-1",
                content = "Hey there!",
                messageType = MessageTypeDto.TEXT,
                clientMessageId = "tmp-123",
            )
        )
        val obj = ChatSocketSerializer.json.parseToJsonElement(encoded).jsonObject
        assertEquals("send_message", obj["type"]?.jsonPrimitive?.content)
        assertEquals("conv-1", obj["conversationId"]?.jsonPrimitive?.content)
        assertEquals("Hey there!", obj["content"]?.jsonPrimitive?.content)
        assertEquals("TEXT", obj["messageType"]?.jsonPrimitive?.content)
        assertEquals("tmp-123", obj["clientMessageId"]?.jsonPrimitive?.content)
    }

    @Test
    fun `encodeCommand serializes typing mark_as_read and ping`() {
        val typingObj = ChatSocketSerializer.json.parseToJsonElement(
            ChatSocketSerializer.encodeCommand(SocketCommand.Typing("c-1", isTyping = true))
        ).jsonObject
        assertEquals("typing", typingObj["type"]?.jsonPrimitive?.content)
        assertEquals("true", typingObj["isTyping"]?.jsonPrimitive?.content)

        val readObj = ChatSocketSerializer.json.parseToJsonElement(
            ChatSocketSerializer.encodeCommand(SocketCommand.MarkAsRead("c-1", "m-9"))
        ).jsonObject
        assertEquals("mark_as_read", readObj["type"]?.jsonPrimitive?.content)
        assertEquals("m-9", readObj["messageId"]?.jsonPrimitive?.content)

        val pingObj = ChatSocketSerializer.json.parseToJsonElement(
            ChatSocketSerializer.encodeCommand(SocketCommand.Ping)
        ).jsonObject
        assertEquals("ping", pingObj["type"]?.jsonPrimitive?.content)
    }

    @Test
    fun `decodeEvent parses all documented SocketEvent variants and ignores unknown types`() {
        val connected = ChatSocketSerializer.decodeEvent("""{"type":"connected","userId":"u-1"}""")
        assertIs<SocketEvent.Connected>(connected)
        assertEquals("u-1", connected.userId)

        val newMsg = ChatSocketSerializer.decodeEvent(
            """
            {
              "type": "new_message",
              "message": {
                "id": "m-1",
                "conversationId": "c-1",
                "senderId": "u-2",
                "content": "Hi!",
                "type": "TEXT",
                "createdAt": "2026-12-12T03:05:00Z"
              },
              "clientMessageId": "tmp-1"
            }
            """.trimIndent()
        )
        assertIs<SocketEvent.NewMessage>(newMsg)
        assertEquals("m-1", newMsg.message.id)
        assertEquals("tmp-1", newMsg.clientMessageId)

        val typing = ChatSocketSerializer.decodeEvent(
            """{"type":"typing","userId":"u-2","conversationId":"c-1","isTyping":true}"""
        )
        assertIs<SocketEvent.Typing>(typing)
        assertTrue(typing.isTyping)

        val receipt = ChatSocketSerializer.decodeEvent(
            """{"type":"read_receipt","userId":"u-2","conversationId":"c-1","messageId":"m-1"}"""
        )
        assertIs<SocketEvent.ReadReceipt>(receipt)
        assertEquals("m-1", receipt.messageId)

        val created = ChatSocketSerializer.decodeEvent(
            """
            {
              "type": "conversation_created",
              "conversation": {
                "id": "c-2",
                "type": "GROUP",
                "title": "Team",
                "createdAt": "2026-12-12T03:00:00Z",
                "updatedAt": "2026-12-12T03:05:00Z",
                "participantIds": ["u-1", "u-2"],
                "lastMessage": null,
                "unreadCount": 0
              }
            }
            """.trimIndent()
        )
        assertIs<SocketEvent.ConversationCreated>(created)
        assertEquals(ConversationType.GROUP.name, created.conversation.type.name)
        assertEquals("Team", created.conversation.title)

        val pong = ChatSocketSerializer.decodeEvent("""{"type":"pong","timestamp":1700000000123}""")
        assertIs<SocketEvent.Pong>(pong)
        assertEquals(1700000000123L, pong.timestamp)

        val err = ChatSocketSerializer.decodeEvent(
            """{"type":"error","code":"VALIDATION_ERROR","message":"Message content cannot be blank"}"""
        )
        assertIs<SocketEvent.Error>(err)
        assertEquals("VALIDATION_ERROR", err.code)

        assertNull(ChatSocketSerializer.decodeEvent("""{"type":"future_event","x":1}"""))
        assertNull(ChatSocketSerializer.decodeEvent("not-json"))
    }

    @Test
    fun `buildChatWebSocketUrl derives wss and ws urls properly`() {
        assertEquals(
            "wss://somiq.development.catalystappsail.in/v1/chat/ws",
            buildChatWebSocketUrl("https://somiq.development.catalystappsail.in"),
        )
        assertEquals(
            "ws://localhost:8080/v1/chat/ws",
            buildChatWebSocketUrl("http://localhost:8080"),
        )
    }
}
