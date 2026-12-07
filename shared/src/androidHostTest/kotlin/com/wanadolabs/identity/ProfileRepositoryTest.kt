package com.wanadolabs.identity

import com.wanadolabs.TestAuth
import com.wanadolabs.data.identity.AccountDocument
import com.wanadolabs.data.identity.Avatar
import com.wanadolabs.data.identity.IdentityChoice
import com.wanadolabs.data.identity.ProfileDocument
import com.wanadolabs.data.identity.ProfileException
import com.wanadolabs.data.identity.ProfileProblem
import com.wanadolabs.data.identity.ProfileRepositoryImpl
import com.wanadolabs.data.identity.UsernameDocument
import com.wanadolabs.data.progression.Rank
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Identity setup, edits and username changes: the commits they send and how refusals read. */
class ProfileRepositoryTest {
    private val documents = StoredDocuments()
    private val clock = FixedClock(NOW)
    private val profiles =
        ProfileRepositoryImpl(TestAuth.signedIn(UID), documents.client, clock) {
            2.hours
        }

    @Test
    fun setUpCreatesAccountReservationProfileAndProgressInOneCommit() = runBlocking {
        documents.onNextCommit { documents.put("profiles/$UID", PROFILE.copy(username = "ada_l")) }

        val profile =
            profiles
                .setUp(IdentityChoice("  Ada_L ", " Ada   Lovelace ", Avatar.PUFF_GREEN))
                .getOrThrow()

        val writes = documents.commits.single()
        assertEquals(
            listOf("accounts/$UID", "usernames/ada_l", "profiles/$UID", "progress/$UID"),
            writes.map { it.writePath },
        )
        assertTrue(writes.all { it.precondition == """{"exists":false}""" })
        assertEquals(JsonPrimitive("active"), writes[0].writtenFields["status"])
        assertEquals(JsonPrimitive(UID), writes[1].writtenFields["uid"])
        val created = writes[2].writtenFields
        assertEquals(JsonPrimitive("ada_l"), created["username"])
        assertEquals(JsonPrimitive("Ada Lovelace"), created["displayName"])
        assertEquals(JsonPrimitive("puff-green"), created["avatarId"])
        assertEquals(JsonPrimitive(0), created["xp"])
        assertEquals(listOf("createdAt"), writes[2].transformedFields)
        // The device's offset, in minutes, with no streak yet.
        assertEquals(JsonPrimitive(120), writes[3].writtenFields["utcOffsetMinutes"])
        assertEquals("ada_l", profile.username)
        assertEquals(Rank.APPRENTICE, profile.rank)
    }

    @Test
    fun setUpRefusesBadNamesBeforeSendingAnything() = runBlocking {
        assertProblem(ProfileProblem.USERNAME_RESERVED) {
            profiles.setUp(IdentityChoice("Admin", "Ada", Avatar.PUFF_PUFF)).getOrThrow()
        }
        assertProblem(ProfileProblem.DISPLAY_NAME_CONTACT) {
            profiles.setUp(IdentityChoice("ada", "call 0712345678", Avatar.PUFF_PUFF)).getOrThrow()
        }
        assertTrue(documents.commits.isEmpty())
    }

    @Test
    fun aTakenUsernameIsRefusedBeforeAndDuringTheCommit() = runBlocking {
        documents.put("usernames/ada", UsernameDocument("someone-else"))
        assertProblem(ProfileProblem.USERNAME_TAKEN) {
            profiles.setUp(IdentityChoice("ada", "Ada", Avatar.PUFF_PUFF)).getOrThrow()
        }
        assertTrue(documents.commits.isEmpty())

        // Taken between the check and the commit: the reservation's precondition fails.
        documents.remove("usernames/ada")
        documents.failNextCommit(HttpStatusCode.Conflict, "ALREADY_EXISTS")
        assertProblem(ProfileProblem.USERNAME_TAKEN) {
            profiles.setUp(IdentityChoice("ada", "Ada", Avatar.PUFF_PUFF)).getOrThrow()
        }
    }

    @Test
    fun retryingASetUpThatAppliedReturnsTheProfile() = runBlocking {
        documents.put("accounts/$UID", AccountDocument(AccountDocument.ACTIVE))
        documents.put("profiles/$UID", PROFILE)
        val profile = profiles.setUp(IdentityChoice("ada", "Ada", Avatar.PUFF_PUFF)).getOrThrow()
        assertEquals("ada", profile.username)
        assertTrue(documents.commits.isEmpty())

        assertProblem(ProfileProblem.ALREADY_SET_UP) {
            profiles.setUp(IdentityChoice("grace", "Grace", Avatar.PUFF_PUFF)).getOrThrow()
        }
    }

    @Test
    fun anAccountBeingDeletedCantSetUp() = runBlocking {
        documents.put("accounts/$UID", AccountDocument("deleting"))
        assertProblem(ProfileProblem.ACCOUNT_CLOSING) {
            profiles.setUp(IdentityChoice("ada", "Ada", Avatar.PUFF_PUFF)).getOrThrow()
        }
    }

    @Test
    fun changingTheUsernameMovesTheReservationInOneCommit() = runBlocking {
        documents.put("profiles/$UID", PROFILE)
        profiles.changeUsername("Grace").getOrThrow()

        val writes = documents.commits.single()
        assertEquals(
            listOf("usernames/grace", "profiles/$UID", "usernames/ada"),
            writes.map { it.writePath },
        )
        assertEquals("""{"exists":false}""", writes[0].precondition)
        assertEquals(JsonPrimitive("grace"), writes[1].writtenFields["username"])
        assertEquals(listOf("usernameChangedAt"), writes[1].transformedFields)
        assertTrue(writes[2].deletes)
    }

    @Test
    fun aUsernameChangesOnceEveryThirtyDays() = runBlocking {
        documents.put("profiles/$UID", PROFILE.copy(usernameChangedAt = NOW - 29.days))
        documents.put("accounts/$UID", AccountDocument(AccountDocument.ACTIVE))
        assertProblem(ProfileProblem.USERNAME_CHANGE_TOO_SOON) {
            profiles.changeUsername("grace").getOrThrow()
        }
        assertEquals(NOW + 1.days, profiles.ownProfile().getOrThrow()?.nextUsernameChange)

        clock.now = NOW + 1.days
        profiles.changeUsername("grace").getOrThrow()
        assertEquals(1, documents.commits.size)
    }

    @Test
    fun aProfileWithoutAnAccountRecordGetsOneWhenRead() = runBlocking {
        documents.put("profiles/$UID", PROFILE)
        assertNotNull(profiles.ownProfile().getOrThrow())
        val write = documents.commits.single().single()
        assertEquals("accounts/$UID", write.writePath)

        // Once it exists, reading the profile writes nothing more.
        documents.put("accounts/$UID", AccountDocument(AccountDocument.ACTIVE))
        profiles.ownProfile().getOrThrow()
        assertEquals(1, documents.commits.size)
    }

    @Test
    fun editingTheIdentityChangesOnlyNameAndAvatar() = runBlocking {
        profiles.updateIdentity("Ada  L.", Avatar.PUFF_RED).getOrThrow()
        val write = documents.commits.single().single()
        assertEquals(
            JsonObject(
                mapOf(
                    "displayName" to JsonPrimitive("Ada L."),
                    "avatarId" to JsonPrimitive("puff-red"),
                )
            ),
            write.writtenFields,
        )
        assertEquals("""{"exists":true}""", write.precondition)

        documents.failNextCommit(HttpStatusCode.NotFound, "NOT_FOUND")
        assertProblem(ProfileProblem.NOT_SET_UP) {
            profiles.updateIdentity("Ada", Avatar.PUFF_PUFF).getOrThrow()
        }
    }

    @Test
    fun learnersComeInOneBatchAndADeletedOneIsNull() = runBlocking {
        documents.put("profiles/u2", PROFILE.copy(username = "grace", xp = 1_000))
        val learners = profiles.learners(listOf("u2", "gone")).getOrThrow()
        assertEquals(Rank.MASTER_SCIENTIST, learners.getValue("u2")?.rank)
        assertNull(learners.getValue("gone"))
    }

    @Test
    fun availabilityCountsTheLearnersOwnNameAsFree() = runBlocking {
        documents.put("usernames/ada", UsernameDocument(UID))
        documents.put("usernames/grace", UsernameDocument("u2"))
        assertTrue(profiles.isUsernameFree("Ada").getOrThrow())
        assertFalse(profiles.isUsernameFree("grace").getOrThrow())
        assertTrue(profiles.isUsernameFree("linus").getOrThrow())
    }

    @Test
    fun signedOutCallsAskToSignIn() = runBlocking {
        val signedOut = ProfileRepositoryImpl(TestAuth.signedOut, documents.client)
        assertProblem(ProfileProblem.SIGN_IN_FIRST) { signedOut.ownProfile().getOrThrow() }
    }

    private companion object {
        const val UID = "u1"
        val NOW: Instant = Instant.parse("2026-12-06T12:00:00Z")
        val PROFILE = ProfileDocument("ada", "Ada", Avatar.PUFF_PUFF.id, createdAt = NOW)
    }
}

/** A clock that says [now] until a test moves it. */
class FixedClock(var now: Instant) : Clock {
    override fun now() = now
}

/** Runs [call], which must fail with a [ProfileException] for [problem]. */
suspend fun assertProblem(problem: ProfileProblem, call: suspend () -> Any?) {
    val failure = runCatching { call() }.exceptionOrNull()
    assertEquals(problem, (failure as? ProfileException)?.problem, "Failed with $failure")
}
