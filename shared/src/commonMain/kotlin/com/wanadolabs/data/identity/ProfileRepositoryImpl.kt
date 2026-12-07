package com.wanadolabs.data.identity

import com.wanadolabs.data.progression.LearnerDay
import com.wanadolabs.data.progression.ProgressWrites
import com.wanadolabs.data.progression.deviceUtcOffset
import com.wanadolabs.data.remote.firestore.DocumentWrite
import com.wanadolabs.data.remote.firestore.FieldTransform
import com.wanadolabs.data.remote.firestore.FirestoreClient
import com.wanadolabs.data.remote.firestore.FirestoreException
import com.wanadolabs.data.remote.firestore.FirestoreProblem
import com.wanadolabs.data.remote.firestore.Precondition
import com.wanadolabs.data.remote.firestore.SetMode
import com.wanadolabs.data.remote.networkResult
import com.wanadolabs.data.repository.AuthRepository
import kotlin.time.Clock
import kotlin.time.Duration

/**
 * [ProfileRepository] on Firestore: profiles/{uid}, usernames/{username} and accounts/{uid}, with
 * the rules in firebase/firestore.rules (area A) as the authority. [clock] and [deviceOffset] are
 * the device's; tests pass their own.
 */
class ProfileRepositoryImpl(
    private val auth: AuthRepository,
    private val firestore: FirestoreClient,
    private val clock: Clock = Clock.System,
    private val deviceOffset: () -> Duration = ::deviceUtcOffset,
) : ProfileRepository {
    override suspend fun ownProfile(): Result<OwnProfile?> = networkResult {
        val uid = signedInUid()
        val profile =
            firestore.get<ProfileDocument>(IdentityPaths.profile(uid))?.data?.toOwnProfile(uid)
        if (profile != null) ensureAccount(uid)
        profile
    }

    /**
     * Gives a profile made before accounts/{uid} existed its account record, which every like,
     * save, share and challenge needs (the rules' `isActiveLearner`). Without it those are refused
     * as "not allowed". A record that exists, whatever its status, is left alone.
     */
    private suspend fun ensureAccount(uid: String) {
        if (firestore.get<AccountDocument>(IdentityPaths.account(uid)) != null) return
        try {
            firestore.commit(createAccount(uid))
        } catch (refused: FirestoreException) {
            // Another device wrote it first; any other refusal shows up on the next action.
        }
    }

    override suspend fun isUsernameFree(username: String): Result<Boolean> = networkResult {
        val uid = signedInUid()
        holderOf(UsernamePolicy.validated(username)).let { it == null || it == uid }
    }

    override suspend fun setUp(choice: IdentityChoice): Result<OwnProfile> = networkResult {
        val uid = signedInUid()
        val username = UsernamePolicy.validated(choice.username)
        val profile =
            ProfileDocument(
                username,
                DisplayNamePolicy.validated(choice.displayName),
                choice.avatar.id,
            )
        val account = firestore.get<AccountDocument>(IdentityPaths.account(uid))
        if (account != null && account.data.status != AccountDocument.ACTIVE)
            throw ProfileException(ProfileProblem.ACCOUNT_CLOSING)
        existingProfile(uid, username)?.let {
            return@networkResult it
        }
        if (holderOf(username) != null) throw ProfileException(ProfileProblem.USERNAME_TAKEN)
        val writes = buildList {
            if (account == null) add(createAccount(uid))
            add(reserve(uid, username))
            add(
                DocumentWrite.set(
                    IdentityPaths.profile(uid),
                    profile,
                    transforms = listOf(FieldTransform.ServerTime(ProfileDocument::createdAt.name)),
                    precondition = Precondition.Exists(false),
                )
            )
            add(ProgressWrites.create(uid, LearnerDay.offsetFor(deviceOffset())))
        }
        try {
            firestore.commit(writes)
        } catch (refused: FirestoreException) {
            if (refused.problem != FirestoreProblem.CONFLICT) throw refused
            // Either this setup already applied (a retry), or someone took the name meanwhile.
            existingProfile(uid, username)?.let {
                return@networkResult it
            }
            throw ProfileException(ProfileProblem.USERNAME_TAKEN, refused.status, refused.detail)
        }
        requireOwnProfile(uid)
    }

    override suspend fun updateIdentity(displayName: String, avatar: Avatar): Result<Unit> =
        networkResult {
            val uid = signedInUid()
            val edit = IdentityEdit(DisplayNamePolicy.validated(displayName), avatar.id)
            commitToProfile(
                DocumentWrite.set(
                    IdentityPaths.profile(uid),
                    edit,
                    mode = SetMode.MERGE,
                    precondition = Precondition.Exists(true),
                )
            )
        }

    override suspend fun changeUsername(username: String): Result<Unit> = networkResult {
        val uid = signedInUid()
        val wanted = UsernamePolicy.validated(username)
        val current =
            firestore.get<ProfileDocument>(IdentityPaths.profile(uid))?.data
                ?: throw ProfileException(ProfileProblem.NOT_SET_UP)
        if (current.username == wanted) return@networkResult
        val next = current.nextUsernameChange()
        if (next != null && clock.now() < next)
            throw ProfileException(ProfileProblem.USERNAME_CHANGE_TOO_SOON)
        if (holderOf(wanted) != null) throw ProfileException(ProfileProblem.USERNAME_TAKEN)
        try {
            firestore.commit(usernameChange(uid, current.username, wanted))
        } catch (refused: FirestoreException) {
            if (refused.problem != FirestoreProblem.CONFLICT) throw refused
            // A retry of a change that applied finds the profile already moved.
            val stored = firestore.get<ProfileDocument>(IdentityPaths.profile(uid))?.data
            if (stored?.username == wanted) return@networkResult
            if (holderOf(wanted) != null)
                throw ProfileException(
                    ProfileProblem.USERNAME_TAKEN,
                    refused.status,
                    refused.detail,
                )
            throw refused
        }
    }

    override suspend fun learners(uids: Collection<String>): Result<Map<String, LearnerSummary?>> =
        networkResult {
            val paths = uids.distinct().associateBy(IdentityPaths::profile)
            firestore.getAll(paths.keys.toList(), ProfileDocument.serializer()).entries.associate {
                (path, document) ->
                val uid = paths.getValue(path)
                uid to document?.data?.toSummary(uid)
            }
        }

    /** The new reservation, the profile moved to it and the old one released, in one commit. */
    private fun usernameChange(uid: String, old: String, new: String): List<DocumentWrite> =
        listOf(
            reserve(uid, new),
            DocumentWrite.set(
                IdentityPaths.profile(uid),
                UsernameChange(new),
                mode = SetMode.MERGE,
                transforms =
                    listOf(FieldTransform.ServerTime(UsernameChange::usernameChangedAt.name)),
                precondition = Precondition.Exists(true),
            ),
            DocumentWrite.delete(IdentityPaths.username(old), Precondition.Exists(true)),
        )

    private fun reserve(uid: String, username: String) =
        DocumentWrite.set(
            IdentityPaths.username(username),
            UsernameDocument(uid),
            transforms = listOf(FieldTransform.ServerTime(UsernameDocument::createdAt.name)),
            precondition = Precondition.Exists(false),
        )

    private fun createAccount(uid: String) =
        DocumentWrite.set(
            IdentityPaths.account(uid),
            AccountDocument(AccountDocument.ACTIVE),
            transforms = listOf(FieldTransform.ServerTime(AccountDocument::createdAt.name)),
            precondition = Precondition.Exists(false),
        )

    /** Commits a change to an existing profile; a missing profile means no identity yet. */
    private suspend fun commitToProfile(write: DocumentWrite) {
        try {
            firestore.commit(write)
        } catch (refused: FirestoreException) {
            if (refused.problem == FirestoreProblem.NOT_FOUND)
                throw ProfileException(ProfileProblem.NOT_SET_UP, refused.status, refused.detail)
            throw refused
        }
    }

    /**
     * The learner's profile when one exists: itself when it holds [username] (a setup that already
     * applied), else a failure, since a learner sets up once.
     */
    private suspend fun existingProfile(uid: String, username: String): OwnProfile? {
        val existing = firestore.get<ProfileDocument>(IdentityPaths.profile(uid)) ?: return null
        if (existing.data.username != username)
            throw ProfileException(ProfileProblem.ALREADY_SET_UP)
        return existing.data.toOwnProfile(uid)
    }

    private suspend fun requireOwnProfile(uid: String): OwnProfile =
        firestore.get<ProfileDocument>(IdentityPaths.profile(uid))?.data?.toOwnProfile(uid)
            ?: throw ProfileException(ProfileProblem.NOT_SET_UP)

    /** Who holds [username], or null when it is free. */
    private suspend fun holderOf(username: String): String? =
        firestore.get<UsernameDocument>(IdentityPaths.username(username))?.data?.uid

    private fun signedInUid(): String =
        auth.account?.uid ?: throw ProfileException(ProfileProblem.SIGN_IN_FIRST)
}

/** When the username may change again, or null when it never changed. */
private fun ProfileDocument.nextUsernameChange() =
    usernameChangedAt?.plus(UsernamePolicy.CHANGE_INTERVAL)

/**
 * The avatar a profile names. The rules accept only catalogue ids, so an unknown one comes from a
 * newer app with a larger catalogue: it shows as Puff-Puff until this app is updated.
 */
private fun ProfileDocument.avatar() = Avatar.withId(avatarId) ?: Avatar.PUFF_PUFF

private fun ProfileDocument.toOwnProfile(uid: String) =
    OwnProfile(uid, username, displayName, avatar(), xp, createdAt, nextUsernameChange())

private fun ProfileDocument.toSummary(uid: String) =
    LearnerSummary(uid, username, displayName, avatar(), xp)
