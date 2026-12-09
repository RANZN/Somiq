package com.ranjan.somiq.profile.data.model

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

class ProfileSerializationTest {

    @Test
    fun `ProfileResponseDto deserializes from server account payload`() {
        val json = Json { ignoreUnknownKeys = true }
        val payload = """
            {
              "user": {
                "userId": "11111111-1111-1111-1111-111111111111",
                "name": "Ranjan",
                "username": "ranjan",
                "profilePictureUrl": "/uploads/11111111-1111-1111-1111-111111111111/profile_pic/avatar.jpg"
              },
              "postsCount": 3,
              "reelsCount": 0,
              "followersCount": 12,
              "followingCount": 8,
              "isFollowing": false
            }
        """.trimIndent()

        val dto = json.decodeFromString<ProfileResponseDto>(payload)
        assertEquals("11111111-1111-1111-1111-111111111111", dto.user.id)
        assertEquals("ranjan", dto.user.username)
        assertEquals(3L, dto.postsCount)
    }
}
