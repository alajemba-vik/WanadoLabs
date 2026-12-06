package com.wanadolabs.data.progression

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import com.wanadolabs.data.identity.IdentityPaths
import com.wanadolabs.data.identity.ProfileDocument
import com.wanadolabs.data.identity.ProfileException
import com.wanadolabs.data.identity.ProfileProblem
import com.wanadolabs.data.local.LearnerKeys
import com.wanadolabs.data.local.PreferencesManager
import com.wanadolabs.data.remote.firestore.Filter
import com.wanadolabs.data.remote.firestore.FirestoreClient
import com.wanadolabs.data.remote.firestore.FirestoreDocument
import com.wanadolabs.data.remote.firestore.FirestoreException
import com.wanadolabs.data.remote.firestore.FirestoreProblem
import com.wanadolabs.data.remote.firestore.FirestoreQuery
import com.wanadolabs.data.remote.firestore.Operator
import com.wanadolabs.data.remote.firestore.PageCursor
import com.wanadolabs.data.remote.firestore.RateLimits
import com.wanadolabs.data.remote.firestore.RateWindow
import com.wanadolabs.data.remote.networkResult
import com.wanadolabs.data.repository.AuthRepository
import com.wanadolabs.data.repository.ContentRepository
import com.wanadolabs.data.repository.bestStars
import kotlin.time.Clock
import kotlin.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * [ProgressionRepository] on Firestore, with the outbox (completions and reward claims) in [prefs].
 * Sends run in [scope], which must run on the main thread: the outbox is changed only there (see
 * [PendingCompletions]). [clock] and [deviceOffset] are the device's; tests pass their own.
 */
class ProgressionRepositoryImpl(
    private val auth: AuthRepository,
    private val firestore: FirestoreClient,
    private val prefs: PreferencesManager,
    private val content: ContentRepository,
    private val scope: CoroutineScope,
    private val clock: Clock = Clock.System,
    deviceOffset: () -> Duration = ::deviceUtcOffset,
) : ProgressionRepository {
    private val outbox = PendingCompletions(prefs)
    private val claims = PendingClaims(prefs)
    private val sender = CompletionSender(firestore, clock, deviceOffset)
    /** One sync at a time, so the outbox is sent in order. */
    private val sending = Mutex()

    override var pending by mutableStateOf(outbox.of(auth.account?.uid))
        private set

    override var pendingRewards by mutableStateOf(auth.account?.uid?.let(claims::of).orEmpty())
        private set

    override var syncProblem by mutableStateOf<Throwable?>(null)
        private set

    /** Sends what is waiting each time someone signs in (and at launch, when already signed in). */
    fun syncOnSignIn() {
        scope.launch {
            snapshotFlow { auth.account?.uid }
                .distinctUntilChanged()
                .filterNotNull()
                .collect { sync() }
        }
    }

    override fun submitOfficialCompletion(labId: String, stars: Int) {
        if (!ProgressPaths.OFFICIAL_LAB_ID.matches(labId)) return
        queue(PendingCompletion(LabKind.OFFICIAL, labId, versionOf(labId), stars, clock.now()))
    }

    override fun submitCommunityCompletion(communityLabId: String, version: Int, stars: Int) =
        queue(PendingCompletion(LabKind.COMMUNITY, communityLabId, version, stars, clock.now()))

    private fun queue(completion: PendingCompletion) {
        val uid = auth.account?.uid
        outbox.add(uid, completion)
        showPending()
        if (uid != null) scope.launch { sync() }
    }

    override suspend fun sync(): Result<Unit> = syncAnswering(HashMap())

    /**
     * [sync], putting each claim the server answered for good in [answered]: its outcome, or the
     * refusal it was dropped for. A refusal fails the sync once everything else was sent.
     */
    private suspend fun syncAnswering(
        answered: MutableMap<RewardClaim, Result<RewardOutcome>>
    ): Result<Unit> = sending.withLock {
        val sent = networkResult { sendWaiting(answered) }
        val refusal = answered.values.firstNotNullOfOrNull { it.exceptionOrNull() }
        val result = if (sent.isSuccess && refusal != null) Result.failure(refusal) else sent
        syncProblem = result.exceptionOrNull()
        showPending()
        result
    }

    /**
     * Sends the signed-in learner's outbox in order, completions first, then reward claims; signed
     * out, there is nothing to send.
     */
    private suspend fun sendWaiting(answered: MutableMap<RewardClaim, Result<RewardOutcome>>) {
        val uid = auth.account?.uid ?: return
        seedDeviceProgress()
        outbox.claimDevice(uid)
        showPending()
        if (outbox.of(uid).isEmpty() && claims.of(uid).isEmpty()) return
        // Before identity setup there is no record to add to: everything keeps waiting.
        val progress = sender.progressOf(uid) ?: return
        if (outbox.of(uid).isNotEmpty()) sendCompletions(uid, sender.alignOffset(uid, progress))
        for (claim in claims.of(uid)) {
            answered[claim] = answer(uid, claim)
            claims.remove(uid, claim)
            showPending()
        }
    }

    private suspend fun sendCompletions(uid: String, aligned: FirestoreDocument<ProgressDocument>) {
        var progress = aligned
        for (completion in outbox.of(uid)) {
            progress = sender.send(uid, completion, progress)
            outbox.remove(uid, completion)
            showPending()
        }
    }

    /**
     * Queues the device's stars from before syncing existed, once, so that progress is rewarded
     * once too. Waits for the catalog, which says which labs there are.
     */
    private fun seedDeviceProgress() {
        if (prefs.hasSeen(LearnerKeys.PROGRESS_SEEDED)) return
        val labs = content.catalog?.labs ?: return
        for (lab in labs) {
            val stars = prefs.bestStars(lab.id)
            if (stars == 0 || !ProgressPaths.OFFICIAL_LAB_ID.matches(lab.id)) continue
            outbox.add(null, PendingCompletion(LabKind.OFFICIAL, lab.id, versionOf(lab.id), stars))
        }
        prefs.markSeen(LearnerKeys.PROGRESS_SEEDED)
    }

    /** The version of an official lab: its chapter pack's, as challenges pin it. */
    private fun versionOf(labId: String): Int =
        content.catalog?.lab(labId)?.let { content.pack(it.pack) }?.version ?: FIRST_VERSION

    private fun showPending() {
        val uid = auth.account?.uid
        pending = outbox.of(uid)
        pendingRewards = uid?.let(claims::of).orEmpty()
    }

    override suspend fun progression(): Result<Progression?> = networkResult {
        val uid = signedInUid()
        val profile =
            firestore.get<ProfileDocument>(IdentityPaths.profile(uid)) ?: return@networkResult null
        val streak =
            sender.progressOf(uid)?.let { progress ->
                val today = LearnerDay.of(clock.now(), progress.data.offset)
                progress.data.toStreak().let { it.copy(current = it.shownOn(today)) }
            } ?: Streak()
        val stars = officialStars(uid)
        val xp = profile.data.xp
        Progression(
            xp = xp,
            streak = streak.current,
            longestStreak = streak.longest,
            officialStars = stars,
            pendingXp = pendingXp(uid, stars),
            newRank = Rank.of(xp).takeIf { it > announcedRank(uid) },
        )
    }

    /** Confirmed stars of every official lab, by lab id; bounded by the catalog's size. */
    private suspend fun officialStars(uid: String): Map<String, Int> {
        val query =
            FirestoreQuery(
                ProgressPaths.LABS,
                parent = ProgressPaths.progress(uid),
                filters = listOf(Filter(KIND_FIELD, Operator.EQUAL, LabKind.OFFICIAL.id)),
                limit = FirestoreQuery.MAX_LIMIT,
            )
        val stars = HashMap<String, Int>()
        var cursor: PageCursor? = null
        do {
            val page = firestore.query<LabStarsDocument>(query, cursor)
            page.items.forEach { stars[it.data.labId] = it.data.stars }
            cursor = page.next
        } while (cursor != null)
        return stars
    }

    /** XP the waiting official completions would add above the [confirmed] stars. */
    private fun pendingXp(uid: String, confirmed: Map<String, Int>): Int =
        outbox
            .of(uid)
            .filter { it.kind == LabKind.OFFICIAL }
            .sumOf { (it.stars - (confirmed[it.labId] ?: 0)).coerceAtLeast(0) } *
            RewardPolicy.XP_PER_STAR

    override suspend fun recordActiveDay(): Result<Streak> = networkResult {
        val uid = signedInUid()
        sending.withLock {
            val progress = sender.alignOffset(uid, sender.requireProgress(uid))
            sender.countToday(uid, progress)
        }
    }

    override suspend fun reward(claim: RewardClaim): Result<RewardOutcome> {
        val uid =
            auth.account?.uid
                ?: return Result.failure(ProfileException(ProfileProblem.SIGN_IN_FIRST))
        claims.add(uid, claim)
        showPending()
        val answered = HashMap<RewardClaim, Result<RewardOutcome>>()
        syncAnswering(answered)
        return answered[claim] ?: Result.success(RewardOutcome.PENDING)
    }

    /**
     * Sends [claim] and returns the server's answer for good: an outcome, or the rules' refusal,
     * which can't change by trying again. Throws on a failure that may pass (offline, the server
     * busy, no identity yet), so the claim stays waiting.
     */
    private suspend fun answer(uid: String, claim: RewardClaim): Result<RewardOutcome> =
        try {
            Result.success(pay(uid, claim))
        } catch (refused: FirestoreException) {
            // The rules check state that doesn't come back: the attempt finished, the challenge
            // ranked, the community lab readable to others, the account active. The daily limit
            // was already ruled out (pay reads it again after a refusal).
            if (refused.problem != FirestoreProblem.PERMISSION_DENIED) throw refused
            Result.failure(refused)
        }

    /** Pays [claim]'s XP to [uid] in one commit, unless it is already paid or the day is spent. */
    private suspend fun pay(uid: String, claim: RewardClaim): RewardOutcome {
        val terms = RewardTerms.of(claim)
        val rewardId = RewardLedger.rewardId(terms.source, terms.entityId)
        val rewardPath = ProgressPaths.reward(uid, rewardId)
        if (firestore.get<RewardDocument>(rewardPath) != null) return RewardOutcome.ALREADY_GRANTED
        val windowPath = RateLimits.path(uid, terms.limitedAction)
        val window = firestore.get<RateWindow>(windowPath)
        val now = clock.now()
        if (RateLimits.isSpent(window, now, terms.perDay)) return RewardOutcome.DAILY_LIMIT_REACHED
        val writes =
            RewardLedger.writes(uid, terms.source, terms.entityId, rewardId, terms.xp) +
                RateLimits.countOne(uid, terms.limitedAction, window, now)
        try {
            firestore.commit(writes)
        } catch (refused: FirestoreException) {
            when (refused.problem) {
                // The profile the XP goes to isn't there: no identity yet.
                FirestoreProblem.NOT_FOUND -> throw ProfileException(ProfileProblem.NOT_SET_UP)
                FirestoreProblem.CONFLICT ->
                    if (firestore.get<RewardDocument>(rewardPath) != null)
                        return RewardOutcome.ALREADY_GRANTED
                // Another device may have spent the day's limit since it was read.
                FirestoreProblem.PERMISSION_DENIED -> {
                    val spent = firestore.get<RateWindow>(windowPath)
                    if (RateLimits.isSpent(spent, clock.now(), terms.perDay))
                        return RewardOutcome.DAILY_LIMIT_REACHED
                }
                else -> Unit
            }
            throw refused
        }
        return RewardOutcome.GRANTED
    }

    override fun acknowledgeRank(rank: Rank) {
        val uid = auth.account?.uid ?: return
        if (rank > announcedRank(uid)) prefs.putString(ANNOUNCED_RANK + uid, rank.name)
    }

    /** The highest rank [uid] was shown on this device; everyone starts as an apprentice. */
    private fun announcedRank(uid: String): Rank =
        prefs.getString(ANNOUNCED_RANK + uid)?.let { name ->
            Rank.entries.firstOrNull { it.name == name }
        } ?: Rank.APPRENTICE

    private fun signedInUid(): String =
        auth.account?.uid ?: throw ProfileException(ProfileProblem.SIGN_IN_FIRST)

    private companion object {
        /** A pack's first version (PackInfo's default), for a lab whose pack isn't known yet. */
        const val FIRST_VERSION = 1
        val KIND_FIELD = LabStarsDocument::kind.name
        /** The rank last shown to an account. Not learner state: a reset doesn't lower a rank. */
        const val ANNOUNCED_RANK = "progression.rank."
    }
}
