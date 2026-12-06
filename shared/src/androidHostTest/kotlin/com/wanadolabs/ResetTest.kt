package com.wanadolabs

import androidx.compose.ui.geometry.Offset
import com.russhwolf.settings.MapSettings
import com.wanadolabs.data.local.LearnerKeys
import com.wanadolabs.data.local.PreferencesManager
import com.wanadolabs.data.model.Account
import com.wanadolabs.data.model.UserLab
import com.wanadolabs.data.model.userLabId
import com.wanadolabs.data.remote.NetworkJson
import com.wanadolabs.data.remote.firestore.FirestoreClient
import com.wanadolabs.data.repository.AuthRepository
import com.wanadolabs.data.repository.ProgressRepositoryImpl
import com.wanadolabs.data.repository.UserLabsRepositoryImpl
import com.wanadolabs.studio.AiPreset
import com.wanadolabs.studio.AiSettings
import com.wanadolabs.ui.screens.lab.Workspace
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respondError
import io.ktor.client.engine.mock.respondOk
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking

/**
 * Resetting WanadoLabs makes the learner new again on this device, and keeps what they made and
 * chose.
 */
class ResetTest {
    private val prefs = PreferencesManager(MapSettings())
    private val progress = ProgressRepositoryImpl(prefs, { _, _ -> }, { DAY })

    @Test
    fun resetForgetsProgressAndKeepsOwnLabsAndSettings() = runBlocking {
        val ownLab = UserLab("abc", "Blink", "electronics", "build", "{}", updatedAt = 1L)
        UserLabsRepositoryImpl(SignedIn, prefs, firestore(online = true)).save(ownLab).getOrThrow()
        actAsAReturningLearner(ownLab)
        assertEquals(2, progress.stars(userLabId(ownLab.id)))
        assertEquals(1, progress.streak())

        progress.reset().getOrThrow()

        assertEquals(0, progress.stars(CATALOG_LAB))
        assertEquals(0, progress.stars(userLabId(ownLab.id)))
        assertEquals(0, progress.streak())
        assertFalse(prefs.hasSeen(LearnerKeys.WELCOME_SEEN))
        assertFalse(prefs.hasSeen(LearnerKeys.ROTATE_HINT_SEEN))
        assertFalse(progress.hasSeenCoach(COACH_TIP))
        assertNull(Workspace(prefs).apply { use(SCREEN_SHAPE, DENSITY) }.trayAt)

        assertFalse(progress.puffPuffOn)
        assertEquals(AI_KEY, AiSettings.load(prefs).apiKey)
        // The device copy of the learner's own labs is still there to open with no connection.
        val offline = UserLabsRepositoryImpl(SignedIn, prefs, firestore(online = false))
        offline.refresh()
        assertEquals(listOf(ownLab.id), offline.labs.map(UserLab::id))
    }

    /** Stars, a streak, tips and hints seen, a moved panel, and settings of their own. */
    private fun actAsAReturningLearner(ownLab: UserLab) {
        progress.record(CATALOG_LAB, 3)
        progress.record(userLabId(ownLab.id), 2)
        prefs.markSeen(LearnerKeys.WELCOME_SEEN)
        prefs.markSeen(LearnerKeys.ROTATE_HINT_SEEN)
        progress.markCoachSeen(COACH_TIP)
        Workspace(prefs).apply {
            use(SCREEN_SHAPE, DENSITY)
            trayAt = Offset(100f, 200f)
            save()
        }
        progress.puffPuffOn = false
        AiSettings(AiPreset.CLAUDE, AI_KEY, "model", "https://example.com").save(prefs)
    }

    /** Firestore that accepts every save, or one that can't be reached when [online] is false. */
    private fun firestore(online: Boolean) =
        FirestoreClient(http(online), SignedIn, projectId = "test")

    private fun http(online: Boolean) =
        HttpClient(
            MockEngine {
                if (online) respondOk() else respondError(HttpStatusCode.ServiceUnavailable)
            }
        ) {
            expectSuccess = false
            install(ContentNegotiation) { json(NetworkJson) }
        }

    private object SignedIn : AuthRepository {
        override val account = Account("uid", "a@b.c", "Ada", "id-token", "refresh", Long.MAX_VALUE)
        override val signedIn = true

        override suspend fun signUp(name: String, email: String, password: String) =
            Result.success(account)

        override suspend fun signIn(email: String, password: String) = Result.success(account)

        override suspend fun sendPasswordReset(email: String) = Result.success(Unit)

        override fun signOut() = Unit

        override suspend fun deleteAccount() = Result.success(Unit)

        override suspend fun token() = Result.success(account.idToken)
    }

    private companion object {
        const val DAY = 100L
        const val CATALOG_LAB = "electronics/p1/01"
        const val COACH_TIP = "arrange"
        const val SCREEN_SHAPE = "upright"
        const val DENSITY = 2f
        const val AI_KEY = "sk-test"
    }
}
