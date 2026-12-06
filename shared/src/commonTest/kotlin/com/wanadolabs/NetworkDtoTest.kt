package com.wanadolabs

import com.wanadolabs.data.model.Account
import com.wanadolabs.data.model.UserLab
import com.wanadolabs.data.remote.NetworkJson
import com.wanadolabs.data.remote.dto.AuthReplyDto
import com.wanadolabs.data.remote.dto.ErrorReplyDto
import com.wanadolabs.data.remote.dto.TokenRefreshReplyDto
import com.wanadolabs.data.remote.dto.UserLabDocument
import com.wanadolabs.data.remote.dto.toDocument
import com.wanadolabs.data.remote.dto.toUserLab
import com.wanadolabs.data.remote.firestore.FirestoreValues
import com.wanadolabs.studio.ChatReplyDto
import com.wanadolabs.studio.ClaudeReplyDto
import com.wanadolabs.studio.ImageReplyDto
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.serialization.json.JsonObject

/** Replies as the services really send them, read through the app's DTOs. */
class NetworkDtoTest {
    @Test
    fun firebaseSignInReplyDecodes() {
        val reply =
            NetworkJson.decodeFromString<AuthReplyDto>(
                """
                {
                  "kind": "identitytoolkit#VerifyPasswordResponse",
                  "localId": "ZY1rJK0eYLg",
                  "email": "ada@example.com",
                  "displayName": "Ada",
                  "idToken": "eyJhbGciOi.id",
                  "registered": true,
                  "refreshToken": "AEu4IL2.refresh",
                  "expiresIn": "3600"
                }
                """
            )
        assertEquals("ZY1rJK0eYLg", reply.localId)
        assertEquals("Ada", reply.displayName)
        assertEquals("3600", reply.expiresIn)
    }

    @Test
    fun tokenRefreshReplyReadsSnakeCase() {
        val reply =
            NetworkJson.decodeFromString<TokenRefreshReplyDto>(
                """{"expires_in":"3600","token_type":"Bearer","refresh_token":"r2",
                "id_token":"i2","user_id":"u","project_id":"1"}"""
            )
        assertEquals("i2", reply.idToken)
        assertEquals("r2", reply.refreshToken)
    }

    @Test
    fun errorRepliesGiveTheirMessage() {
        val firebase =
            """{"error":{"code":400,"message":"EMAIL_EXISTS",
            "errors":[{"message":"EMAIL_EXISTS","domain":"global","reason":"invalid"}]}}"""
        assertEquals("EMAIL_EXISTS", NetworkJson.decodeFromString<ErrorReplyDto>(firebase).message)
        val anthropic =
            """{"type":"error","error":{"type":"authentication_error","message":"invalid x-api-key"}}"""
        assertEquals(
            "invalid x-api-key",
            NetworkJson.decodeFromString<ErrorReplyDto>(anthropic).message,
        )
        // Ollama sends the error as plain text.
        val ollama = """{"error":"model 'llama9' not found"}"""
        assertEquals(
            "model 'llama9' not found",
            NetworkJson.decodeFromString<ErrorReplyDto>(ollama).message,
        )
        assertEquals("", NetworkJson.decodeFromString<ErrorReplyDto>("{}").message)
    }

    @Test
    fun firestoreDocumentBecomesAUserLab() {
        val fields =
            NetworkJson.decodeFromString<JsonObject>(
                """
                {
                  "title": {"stringValue": "Blink"},
                  "field": {"stringValue": "electronics"},
                  "activity": {"stringValue": "build"},
                  "json": {"stringValue": "{\"title\":\"Blink\"}"},
                  "updatedAt": {"integerValue": "1764590000000"},
                  "blurb": {"stringValue": "An LED that blinks."}
                }
                """
            )
        val lab = FirestoreValues.decode(UserLabDocument.serializer(), fields).toUserLab("abc123")!!
        assertEquals("abc123", lab.id)
        assertEquals("Blink", lab.title)
        assertEquals(1764590000000L, lab.updatedAt)
        assertEquals("", lab.picture)
        // A document without a lab file is skipped.
        assertNull(UserLabDocument(title = "Empty").toUserLab("empty"))
    }

    @Test
    fun userLabRoundTripsThroughFirestore() {
        val lab = UserLab("id1", "Title", "hardware", "fix", "{}", 42L, "blurb", "cGlj")
        val fields = FirestoreValues.encode(UserLabDocument.serializer(), lab.toDocument())
        assertEquals(
            lab,
            FirestoreValues.decode(UserLabDocument.serializer(), fields).toUserLab("id1"),
        )
        // The document carries no id (it is the document's own) and tags numbers as text.
        val sent = NetworkJson.encodeToString(fields)
        assertEquals(false, sent.contains("\"id\""))
        assertEquals(true, sent.contains("\"updatedAt\":{\"integerValue\":\"42\"}"))
    }

    @Test
    fun claudeReplyJoinsItsTextBlocks() {
        val reply =
            NetworkJson.decodeFromString<ClaudeReplyDto>(
                """
                {
                  "id": "msg_01", "type": "message", "role": "assistant", "model": "claude-opus-5-5",
                  "content": [
                    {"type": "thinking", "thinking": "..."},
                    {"type": "text", "text": "Here is a lab. "},
                    {"type": "text", "text": "```json\n{}\n```"}
                  ],
                  "stop_reason": "end_turn",
                  "usage": {"input_tokens": 10, "output_tokens": 20}
                }
                """
            )
        assertEquals("end_turn", reply.stopReason)
        assertEquals("Here is a lab. ```json\n{}\n```", reply.text)
    }

    @Test
    fun openAiStyleRepliesDecode() {
        val chat =
            NetworkJson.decodeFromString<ChatReplyDto>(
                """{"id":"chatcmpl-1","object":"chat.completion","choices":[{"index":0,
                "message":{"role":"assistant","content":"Hello","refusal":null},
                "finish_reason":"stop"}]}"""
            )
        assertEquals("Hello", chat.choices.single().message?.content)
        assertEquals("stop", chat.choices.single().finishReason)
        val image =
            NetworkJson.decodeFromString<ImageReplyDto>(
                """{"created":1,"data":[{"b64_json":"aGk="}]}"""
            )
        assertEquals("aGk=", image.data.single().base64)
    }

    @Test
    fun copiesSavedByEarlierVersionsStillRead() {
        // Earlier versions wrote numbers in the device copy as text.
        val account =
            NetworkJson.decodeFromString<Account>(
                """{"uid":"u","email":"e","name":"n","idToken":"i","refreshToken":"r",
                "expiresAt":"1764590000000"}"""
            )
        assertEquals(1764590000000L, account.expiresAt)
        val labs =
            NetworkJson.decodeFromString<List<UserLab>>(
                """[{"id":"a","title":"t","field":"f","activity":"build","json":"{}",
                "updatedAt":"7","blurb":"","picture":""}]"""
            )
        assertEquals(7L, labs.single().updatedAt)
    }
}
