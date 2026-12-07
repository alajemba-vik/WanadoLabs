# WanadoLabs social and community backend

The single source of truth for challenges, leagues, the community library, identity, progression,
activity and safety. Every area agent builds from this file; when a decision here changes, change
it here first.

## 0. Ground rules

- **Firebase Spark plan, no server code.** Firestore through its REST API (Ktor), Firebase Auth
  REST, Firebase Hosting. No Cloud Functions, no other provider.
- **The security rules are the authority** (`firebase/firestore.rules`). The app is never trusted:
  every protected write is checked by rules, using
  - atomic commits (`FirestoreClient.commit`): several writes apply together or not at all;
  - deterministic document ids, so a retry or a duplicate hits the same document (idempotency);
  - `getAfter()` / `existsAfter()` to check one document against another in the same commit;
  - `request.time` for every timestamp (`FieldTransform.ServerTime`), never the device clock;
  - field whitelists (`hasOnlyKeys`, `changesOnly`), size limits, regexes;
  - rate limits through per-learner window documents (`withinRateLimit`);
  - an `admins/{uid}` allowlist that only the Firebase console writes.
- **Deny by default.** A path no rule matches is refused.
- **Nothing social enters `core/` or `fields/`.** Challenges reuse `LabRunner` as is.
- **No production users.** Development data may be reset; no migrations, no compatibility code.
- **Words never stored.** Documents hold ids, codes and numbers; the app words them with string
  resources (`strings_social.xml`). Activity entries, challenge themes and rank names included.
- **Email never leaves Firebase Auth.** No document stores an email address.

### Rules budget (Firestore limits that shape the design)

- At most 10 `get`/`exists`/`getAfter`/`existsAfter` calls per single-document request, and 20 per
  commit in total. Repeated calls for the same document are cheap but still count. Every commit
  below is designed to stay under 20; an area adding checks must count them.
- Rules can't query, loop, or read a document whose path they can't compute. Every cross-document
  check therefore goes through a path built from ids the rules already know (hence the
  deterministic ids).
- Free plan quota: 50k reads, 20k writes, 1 GiB stored per day. Lists are paginated (20 per page),
  counters are stored rather than counted, unread badges use a count aggregation (1 read per 1,000
  entries).

## 1. Foundation (built, in `backend/foundation`)

| Piece | File |
|---|---|
| Firestore REST client: get, batch get, query with cursor pages, count, atomic commit with preconditions and transforms; auth token injection; typed failures | `data/remote/firestore/FirestoreClient.kt` |
| Typed documents: kotlinx.serialization ↔ Firestore values (Int/Long → integer, Double → double, `kotlin.time.Instant` → timestamp, lists, maps) | `data/remote/firestore/FirestoreValues.kt` |
| Queries (`FirestoreQuery`, `Filter`, `Order`, `QueryScope`, `Page`, `PageCursor`) | `data/remote/firestore/FirestoreQuery.kt` |
| Writes (`DocumentWrite.set/transform/delete`, `SetMode`, `Precondition`, `FieldTransform`) | `data/remote/firestore/FirestoreWrite.kt` |
| `FirestoreProblem` / `FirestoreException` | `data/remote/firestore/FirestoreProblem.kt` |
| Secure ids and invitation tokens (`DocumentIds`) on `secureRandomBytes` (SecureRandom, SecRandomCopyBytes, crypto.getRandomValues) | `data/remote/firestore/DocumentIds.kt`, `data/Platform*.kt` |
| Rate-limit windows (`RateLimits`, `RateWindow`) | `data/remote/firestore/RateLimits.kt` |
| Progression numbers (`RewardPolicy`, `LevelPolicy`, `Rank`, `LeaguePointsPolicy`) | `data/progression/ProgressionPolicy.kt` |
| Challenge sequence, generator, ranking order (shared by B and C) | `data/challenge/ChallengeSequence.kt` |
| `InvitationProblem` / `InvitationException` (shared by B and C) | `data/invitation/InvitationProblem.kt` |
| Rules helpers, policy constants, `admins`, `accounts`, `limits`, attempt functions | `firebase/firestore.rules` (foundation part) |
| Composite indexes for every query in this document | `firebase/firestore.indexes.json` |
| Tests: client encoding/queries/commits/errors, policy, rules mirror, sequence | `androidHostTest/.../FirestoreClientTest.kt`, `ProgressionPolicyTest.kt`, `RulesMirrorTest.kt`, `ChallengeSequenceTest.kt` |
| Test helpers: `TestFirestore` (client on a mock server, recorded requests), `TestAuth` | `androidHostTest/.../TestFirestore.kt` |

`UserLabsRepositoryImpl` now runs on `FirestoreClient` with the same behaviour. Its database
failures are `FirestoreException`s; the account-only `AccountProblem`s stay.

### How to use the client

```kotlin
class LeagueRepositoryImpl(private val auth: AuthRepository, private val firestore: FirestoreClient) {
    suspend fun league(id: String): Result<League?> = networkResult {
        firestore.get<LeagueDocument>("leagues/$id")?.toLeague()
    }

    suspend fun standings(id: String, after: PageCursor?): Result<Page<MemberDocument>> =
        networkResult {
            firestore.query<MemberDocument>(
                FirestoreQuery(
                    "members",
                    parent = "leagues/$id",
                    orderBy = listOf(Order("points", Direction.DESCENDING)),
                ),
                after,
            )
        }

    suspend fun leave(id: String) = networkResult {
        val uid = auth.account?.uid ?: throw LeagueException(LeagueProblem.SIGN_IN_FIRST)
        firestore.commit(
            DocumentWrite.delete("leagues/$id/members/$uid", Precondition.Exists(true)),
            DocumentWrite.transform(
                "leagues/$id",
                listOf(FieldTransform.Increment("memberCount", -1)),
            ),
        )
    }
}
```

- Documents are `@Serializable` classes in the area's package, named `…Document`, `internal` to
  the data layer. Repositories map them to models; screens never see a DTO.
- Optional fields are nullable with a `null` default; nulls are never written (absent = none). To
  remove a field use `SetMode.MERGE` with `remove`.
- Server-set timestamps are nullable `Instant?` properties left null when writing, with a
  `FieldTransform.ServerTime` for the field.
- `SetMode.MERGE` replaces a top-level map whole: change one counter in a map with
  `FieldTransform.Increment("stats.likes", 1)`.
- Every query with filters plus a sort needs its index in `firestore.indexes.json` (section 11).
  An inequality filter's field must be the first `Order`.
- Retrying after an interrupted commit: read the documents again, then decide. A commit either
  applied whole or not at all; deterministic ids and preconditions make a blind retry fail with
  `CONFLICT` or `PERMISSION_DENIED` rather than apply twice.
- A refusal by a rate limit in the rules arrives as `PERMISSION_DENIED`. Read the learner's
  `RateWindow` first and check `RateLimits.isSpent` to tell people why.

### Failures

Each repository returns `Result<T>`; the failure is one typed exception, never swallowed:

| Family | Owner | Used for |
|---|---|---|
| `NetworkException` | existing | the server can't be reached |
| `AccountException(AccountProblem)` | existing | signed out, sign-in can't be renewed, Auth codes |
| `FirestoreException(FirestoreProblem)` | foundation | PERMISSION_DENIED, NOT_FOUND, NO_DATABASE, CONFLICT, MISSING_INDEX, RATE_LIMITED, UNAVAILABLE, UNEXPECTED |
| `InvitationException(InvitationProblem)` | foundation (B, C use) | INVALID, EXPIRED, REVOKED, USED_UP, NOT_FOR_YOU, CLOSED, SIGN_IN_FIRST |
| `ProfileException(ProfileProblem)` | A | username taken / invalid / reserved, display name refused, change too soon, identity not set up |
| `ChallengeException(ChallengeProblem)` | B | closed, full, expired, cancelled, already joined, out of order, wrong lab version, not a participant |
| `LeagueException(LeagueProblem)` | C | full, not a member, owner can't leave, round already active, round closed |
| `CommunityException(CommunityProblem)` | D | not publishable (with the checker's findings), withdrawn, restricted, moderation unavailable |
| `ActivityException(ActivityProblem)` | E | only if something can't be a `FirestoreProblem`; prefer none |

Each family follows `AccountException`'s shape (`problem`, optional `status`, `detail`; the message
is for logs). Its words go in `ui/components/ProblemWords.kt`, one `is XException ->` branch inside
the area's markers, with the strings in the area's section of `strings_social.xml`. A repository
turns a `FirestoreProblem` into its own problem only when it knows more (a `CONFLICT` on a username
reservation is `USERNAME_TAKEN`).

## 2. Collections at a glance

Paths from the database root. `{uid}` is the Firebase Auth uid. "Random id" is
`DocumentIds.newDocumentId()` (20 URL-safe characters, 120 bits); "token" is
`DocumentIds.newToken()` (22 characters, 132 bits).

| Path | Id | Area | Read | Write |
|---|---|---|---|---|
| `admins/{uid}` | uid | console | self | console only |
| `accounts/{uid}` | uid | foundation (A creates, E deletes) | self | self, status transitions only |
| `limits/{uid}/actions/{action}` | action name | foundation | self | self, one counting step per commit |
| `profiles/{uid}` | uid | A | anyone (`get` only, no listing) | self; admin for contribution XP |
| `usernames/{username}` | normalised username | A | signed in (`get`) | self, with the profile |
| `progress/{uid}` | uid | A | self | self |
| `progress/{uid}/labs/{labKey}` | lab key | A | self | self |
| `progress/{uid}/rewards/{rewardId}` | reward id | A | self | self (admin: contribution) |
| `progress/{uid}/days/{day}` | day number | A | self | self |
| `challenges/{challengeId}` | random id | B | signed in (`get`); creator lists own | creator; counters by participants |
| `challenges/{cid}/attempts/{uid}` | uid | B | participants | self |
| `challengeInvitations/{invitationId}` | token, or `{cid}~{recipient}` | B | holder of the token; inviter; recipient | inviter; recipient accepts/declines |
| `leagues/{leagueId}` | random id | C | members | owner; counters by members |
| `leagues/{lid}/members/{uid}` | uid | C | members | self (join/leave/points), owner (remove, roles) |
| `leagues/{lid}/rounds/{roundId}` | random id | C | members | owner opens; counters by entrants |
| `leagues/{lid}/rounds/{rid}/attempts/{uid}` | uid | C | members | self |
| `leagues/{lid}/points/{rid}~{uid}` | round + uid | C | members | self, once per round |
| `leagueInvitations/{invitationId}` | token, or `{lid}~{recipient}` | C | holder; inviter; recipient | inviter; recipient |
| `users/{uid}/labs/{labId}` | random id | D (exists; gains `communityLabId`) | self | self |
| `users/{uid}/saved/{communityLabId}` | community lab id | D | self | self |
| `communityLabs/{labId}` | random id | D | by visibility (section 7) | author; admin moderates; counters by anyone signed in |
| `communityLabs/{id}/versions/{n}` | version number | D | as its lab | author, once |
| `communityLabs/{id}/likes/{uid}` | uid | D | self (`get`, own collection-group `list`) | self |
| `communityLabs/{id}/learners/{uid}` | uid | D | self | self, never the author |
| `moderation/{entryId}` | random id | D | admins | admins |
| `users/{uid}/activity/{entryId}` | dedup id | E | self | self (read state); actors create with proof |
| `users/{uid}/blocks/{blockedUid}` | blocked uid | E | self | self |
| `users/{uid}/settings/preferences` | fixed | E | self | self |
| `reports/{reporterUid}~{kind}~{targetId}` | deterministic | E | admins; reporter `get` | reporter creates; admins close |

Every document that a collection-group query looks up by learner carries `uid` as a field as well
as in its id (`attempts`, `members`, `likes`).

## 3. Identity (area A)

### `accounts/{uid}` (foundation rules, A creates)

`{status: 'active' | 'deleting' | 'deleted', createdAt: timestamp}`. Created at identity setup with
`status: 'active'`. E moves it to `deleting` when deletion starts and `deleted` when it ends; it is
never removed, so a deleted uid can't return with fresh rate limits. `isActiveLearner()` in the
rules reads it; every social write requires it.

Private preferences live in `users/{uid}/settings/preferences` (E).

### `profiles/{uid}`: the public learner profile

| Field | Type | Rule |
|---|---|---|
| `username` | string | normalised, `^[a-z0-9_]{3,20}$`, not reserved, equals a `usernames/{username}` held by this uid |
| `displayName` | string | 2–24 characters, `^[A-Za-z0-9][A-Za-z0-9 ._'-]*$`, no `@`, no run of 5+ digits, no `http`/`www`, not on the blocked-words list |
| `avatarId` | string | from the avatar catalogue (`^puff-[a-z0-9-]{1,24}$`, list in A's Kotlin `AvatarCatalogue`) |
| `xp` | int | only changes with a reward (section 4) |
| `lastRewardId` | string | the ledger id of the latest XP change |
| `createdAt` | timestamp | `request.time` |
| `usernameChangedAt` | timestamp | `request.time` at every username change; at most one change per 30 days |

No level, no rank: both are derived from `xp` by `LevelPolicy` / `Rank` and never stored.

Visibility contexts, all from this one document (it holds nothing private):
- *own profile*: the profile plus `progress/{uid}` (streak, stars) and `accounts/{uid}`;
- *community attribution*, *league-member summary*, *challenge-participant summary*:
  `username`, `displayName`, `avatarId`, level and rank from `xp`.
A missing profile (deleted account) is shown as "Former learner".

Rules: `get` to anyone (signed-out library browsers see authors); `list` never (no directory).
Create: owner, active account, `xp == 0`, no `lastRewardId`, and `getAfter(usernames/{username}).uid
== uid` in the same commit. Updates are one of: identity edit (`displayName`, `avatarId`); username
change (`username`, `usernameChangedAt`, with the new reservation created and the old one deleted
in the same commit); reward (`xp`, `lastRewardId`, section 4). Delete: owner while `deleting`.

### `usernames/{username}`: reservations

`{uid, createdAt}`. The document id is the normalised username, so uniqueness is Firestore's.
Normalisation (A's `UsernamePolicy`, mirrored in rules): trim, lower-case; the app refuses
anything outside `[a-z0-9_]` instead of transliterating. Reserved names (rules list mirrored in
Kotlin, checked by A's addition to `RulesMirrorTest`): `admin`, `administrator`, `moderator`,
`mod`, `support`, `help`, `system`, `official`, `staff`, `root`, `wanadolabs`, `wanado`,
`puffpuff`, `puff_puff`, `null`, `undefined`.

Rules: `get` signed in (availability check); create when `request.resource.data.uid == me()` and
`getAfter(profiles/me).username == username`; delete when the reservation is mine and
`getAfter(profiles/me)` is gone or has another username; never update.

Reserve or change (one commit): `usernames/{new}` create with `Precondition.Exists(false)` +
profile create/update + (change) `usernames/{old}` delete. A taken name fails with `CONFLICT`
→ `ProfileProblem.USERNAME_TAKEN`.

Identity setup is optional and comes after sign-in; nothing in the official labs needs it.

### As built (area A, identity)

- `data/identity/`: `ProfileRepository(+Impl)`, `OwnProfile`, `LearnerSummary`, `IdentityChoice`,
  `Avatar`, `UsernamePolicy`, `DisplayNamePolicy` with `BlockedWords`, `ProfileProblem` /
  `ProfileException`, documents (`IdentityDocuments.kt`). Words: `IdentityProblemWords.kt`.
- Setup is one commit: `accounts/{uid}` (only when missing), `usernames/{u}`, `profiles/{uid}`,
  `progress/{uid}`, each with `Precondition.Exists(false)`. The profile and progress rules read
  the account with `getAfter`, since it is created in the same commit. A retry after an applied
  setup finds the profile and returns it; a `CONFLICT` otherwise means `USERNAME_TAKEN`.
- Shapes per visibility context: `OwnProfile` (owner) and `LearnerSummary` (community attribution,
  league member, challenge participant). The three public contexts show the same fields, so they
  share one shape; `ProfileRepository.learners(uids)` returns null for a deleted learner ("Former
  learner"). Level and rank are computed properties from `xp`.
- Avatars: the rules accept exactly the catalogue's ids (`avatarIds()`), not the pattern above, so
  no unknown id can be stored. The catalogue is Puff-Puff (`puff-puff`) and six colour cousins
  (`puff-orange` … `puff-red`), the hue turns the profile avatar already uses. Adding one means
  adding it to `Avatar` and the rules, and deploying the rules first.
- Display names: the rules check length, characters, a run of `displayNameMaxDigitRun() + 1`
  digits and `http`/`www`; the app also refuses domain endings (`.com` …) and `BlockedWords`
  (folded for look-alike digits; short words only as whole words, so "Scunthorpe" and "grape"
  pass).
- The first username change is free; after that one per `usernameChangeDays()`.
- Mirrors: numbers in `RulesMirrorTest`; reserved names, avatar ids, character patterns, the
  official lab key pattern, reward source names and rate-limit action names in
  `IdentityRulesMirrorTest`.
- No composite index: area A reads documents by id, and its one query (official lab stars,
  `kind ==`) uses Firestore's automatic single-field index.

## 4. Progression (area A)

### Today's economy (before this work)

Stars come from `LabScore`: hints and mistakes together decide them. 3 with no hint and no
mistake, 2 with one or two, 1 with more. A mistake is anything `LabScore.mistakes` counts: a wrong
prediction, a wrong pick, a bench status the field calls a mistake (a short, a burning or reversed
LED) and a broken part. The result sheet names what cost a star; the Hint button says it costs one
until the learner first takes a hint. The device keeps the best stars per lab and a daily streak
(`ProgressRepositoryImpl`), and XP was simply stars × 10. Nothing was synced.

### The policy (`data/progression/ProgressionPolicy.kt`)

| Source | XP | Limit | Ledger id |
|---|---|---|---|
| Official lab, first completion or improvement | 10 per star newly earned | none (best stars only rise) | `lab~{labKey}~{stars}` |
| Ranked challenge finished | 10 per lab (30 or 50) | 3 a day | `challenge~{challengeId}` |
| Someone else's community lab, first completion | 10 | 5 a day | `community~{communityLabId}` |
| Own lab approved for the public library | 50 | once per lab | `contribution~{communityLabId}` |
| Creating labs, repeats, likes, joining, invitations, opening the app, league rounds | 0 | | |

Levels: reaching level *n* takes 50 × n(n−1)/2 XP (50, 150, 300, 500, 750, 1,050, …), no cap.
Ranks: Apprentice 0, Curious Explorer 100, Experimenter 300, Inventor 600, Master Scientist 1,000,
Grand Master 2,000, Science Legend 4,000. The 36 official labs give 1,080 XP (level 7, Master
Scientist) on their own; the two ranks above come from ranked challenges (a solo learner can play
them) and community labs, about three weeks of daily challenges past the official labs. League
points never become XP. Insignia asset ids: `rank-apprentice` … `rank-science-legend`.

The rules repeat every number as a constant function (`xpPerStar()` …). `RulesMirrorTest` fails if
a rules constant differs from Kotlin or is missing from the test's list.

### `progress/{uid}`

`{utcOffsetMinutes: int, offsetChangedAt: timestamp, streak: {current, longest, lastDay}}`, owner
only. Created with identity setup.

### `progress/{uid}/labs/{labKey}`: stars per lab

`labKey`: an official lab id with `/` replaced by `~` (`electronics~p1~01`), or `c~{communityLabId}`.
`{labId, version, stars: 1..3, firstCompletedAt, lastCompletedAt, kind: 'official' | 'community'}`.
Stars never go down; a replay with fewer stars only moves `lastCompletedAt`. Challenge attempts
never write here: they keep their own stars, so official completion counts official labs only and
community stars never touch the official maximum.

### `progress/{uid}/rewards/{rewardId}`: the reward ledger

`{source: 'lab' | 'challenge' | 'community' | 'contribution', entityId, xp: int, createdAt}`.
Immutable. Created only together with the matching XP change:

- `profiles/{uid}` update changes exactly `xp` and `lastRewardId`, with
  `!exists(rewards/{new lastRewardId})`, `existsAfter(...)` and
  `xp == old xp + getAfter(rewards/{id}).xp`.
- The ledger entry's own rule checks its amount against the source, in the same commit:
  - `lab`: id is `lab~{labKey}~{after.stars}`, the lab key is official
    (`^(electronics|hardware)~p[0-9]+~[0-9]+$`), `getAfter(progress/uid/labs/key).stars` rose from
    `get(...)` (0 when absent), `xp == (after − before) × xpPerStar()`.
  - `challenge`: `getAfter(challenges/{cid}/attempts/{uid}).state == 'finished'` and was not before,
    the challenge is `ranked`, `xp == labs.size() × challengeXpPerLab()`,
    `withinRateLimit('challengeXp', challengeRewardsPerDay())`.
  - `community`: `getAfter(communityLabs/{id}/learners/{uid}).state == 'completed'` and was not
    before, author ≠ uid, lab readable (unlisted or public, not restricted/withdrawn),
    `xp == communityLabXp()`, `withinRateLimit('communityXp', communityRewardsPerDay())`.
  - `contribution`: `isAdmin()`, written by the moderator's approval commit (section 7),
    `xp == contributionXp()`.
- One reward per commit (the profile names one `lastRewardId`).

So XP only ever changes with a ledger entry whose amount the rules recomputed, and a ledger id
can exist once: rewards are idempotent and can't be replayed.

The commit for a finished official lab (≤ 6 writes, ≤ 10 rule calls):
`progress/uid/labs/{key}` (stars up) + `rewards/{id}` + `profiles/uid` (xp) + streak writes below.
A replay that improves nothing writes only the lab document (`lastCompletedAt`).

### Streaks and days

A qualifying completion (official lab, someone else's community lab, a challenge lab) may count
the day. Opening the app never does.

- The day is `dayOf(request.time, utcOffsetMinutes)`: whole days since 1970 in the learner's
  stored offset. Rules know no time zones, so the learner keeps a fixed UTC offset (−720…+840,
  a multiple of 15), set from the device's current offset at identity setup.
- The offset may change at most once every 7 days, and only to one that gives the same day number
  at that moment. Following daylight saving takes one change twice a year; jumping time zones to
  gain a day is refused. Across a daylight-saving change the day boundary can sit an hour off for
  up to 7 days; that is the accepted cost.
- `progress/{uid}/days/{day}` `{createdAt}` is created at the first qualifying completion of a day;
  its id must equal `string(dayOf(request.time, offset))`. Daily activity is these documents.
- The streak changes only in the commit that creates today's day document
  (`!exists(days/today) && existsAfter(days/today)`): `current = lastDay == today − 1 ? current + 1
  : 1`, `longest = max(longest, current)`, `lastDay = today`. At most one increment a day, by
  construction.
- The streak shown is `current` while `lastDay >= today − 1`, else 0.

Challenge and league repositories ask A's `ProgressionRepository.recordActiveDay()` after a result
is confirmed; it is its own commit, so they never depend on A's documents in their own commits.

### Offline and pending results

Official labs stay fully offline. The device copy (`ProgressRepository`) remains the immediate
record; A's `ProgressionRepository` keeps an explicit outbox of completions not yet synced
(PreferencesManager, keyed per account) and flushes it in order when signed in and online. Each
flush is idempotent (deterministic ids, stars only rise). Screens show unsynced XP as pending,
never as final. On first sign-in the outbox is seeded from the device's best stars, so existing
progress is rewarded once.

### As built (area A, progression)

- `data/progression/`: `ProgressionRepository(+Impl)`, `Progression`, `Streak`, `LearnerDay` (the
  day, the offset policy, `deviceUtcOffset()` per platform), `PendingCompletion` and its outbox
  `PendingCompletions`, `RewardClaim`, `RewardOutcome`, `RewardSource`, `LabKind`, the writes
  (`ProgressWrites`, `RewardLedger`), `CompletionSender`, `ProgressPaths`, documents.
- API for other areas (call after your own commit is confirmed):
  - `suspend fun recordActiveDay(): Result<Streak>`: idempotent, its own commit.
  - `suspend fun reward(claim: RewardClaim): Result<RewardOutcome>` with
    `RewardClaim.Challenge(challengeId, labCount)` or `RewardClaim.CommunityLab(communityLabId)`;
    `GRANTED`, `ALREADY_GRANTED`, `DAILY_LIMIT_REACHED`, or `PENDING` when it couldn't be answered
    yet and waits in the outbox (below). It fails only on a refusal for good, or signed out.
  - `fun submitCommunityCompletion(communityLabId, version, stars)`: the learner's stars in a
    community lab (`c~{id}` document), through the outbox.
  - `internal fun RewardLedger.contributionWrites(authorUid, communityLabId): List<DocumentWrite>`
    for D's moderator approval commit.
- Challenge and community rewards: the ledger rule checks the attempt is `finished` / the learner
  entry `completed`, but not that it changed in the same commit, because the reward is its own
  commit after B's or D's (as above). A reward still exists once: its id is deterministic and the
  profile step requires `!exists(rewards/{id})`. The rules read B's `challenges/{cid}`
  (`kind`, `sequence.labs`) and `attempts/{uid}.state`, and D's `communityLabs/{id}`
  (`authorId`, `visibility`, `status`) and `learners/{uid}.state`, by the shapes in this file.
- Two invariants beyond the text above: an official lab's stars rise only with the
  `lab~{key}~{stars}` ledger entry in the same commit (so XP always equals stars × 10 for official
  labs), and a day document is created only with the streak step (each needs the other). The
  contribution reward also checks, with `getAfter`, that the lab is the author's and `published`.
- Rule calls: the official-lab commit (lab + ledger + profile + day + streak) uses about 12 of the
  20 allowed (accounts, the lab before and after, the ledger before and after, the profile after,
  progress before and after, the day before and after); a reward commit about 10.
- Outbox: one list per account (`progression.pending.account.{uid}`, kept by a reset) and one for
  the device (`LearnerKeys.PENDING_ON_DEVICE`): completions made signed out, and the device's
  stars seeded once (`LearnerKeys.PROGRESS_SEEDED`, once per device, not per account), go to the
  next account that syncs. A completion counts today in the streak only if it was finished today
  (`completedAt`); seeded progress never does. Entries for one lab merge (best stars, latest
  version). Sends run on the main thread, in order, one at a time; a failure stops the sync,
  keeps the rest waiting and sets `syncProblem`. Without identity setup they simply wait.
- Reward claims wait in the outbox too, so earned XP is never lost to a dropped connection: one
  list per account (`progression.claims.account.{uid}`, `PendingClaims`; a claim needs a signed-in
  learner, so there is no device list), shown as `pendingRewards`. `reward(claim)` keeps the claim
  before sending it, then sends the claims waiting in order, after the completions, in the same
  sync. A claim is removed only on a definite answer: `GRANTED`, `ALREADY_GRANTED` (the ledger id is
  deterministic, so a retry never pays twice) or `DAILY_LIMIT_REACHED`, or a rules refusal
  (`PERMISSION_DENIED`), which can't change by trying again: the attempt stays finished and the
  challenge ranked, and a community lab that became private, restricted or withdrawn, or an account
  being deleted, no longer earns XP, so that claim is dropped and the refusal reported
  (`syncProblem`, and `reward`'s failure). A refusal after another device spent the day's limit
  meanwhile is read back as `DAILY_LIMIT_REACHED`. Every other failure (offline, Firestore busy,
  no identity yet) keeps the claim (`PENDING`) for the next sync: `sync()`, `syncOnSignIn()` and
  each finished lab. A claim sent on a later day counts against that later day's limit, and
  past it is answered `DAILY_LIMIT_REACHED` and dropped.
- Sync starts when a lab is finished signed in and whenever someone signs in (`syncOnSignIn()`,
  started by Koin); screens may call `sync()` to retry.
- The day offset follows the device automatically (before sending, and in `recordActiveDay`) when
  `LearnerDay.canMoveOffset` allows; a refusal there keeps the stored offset.
- Rank promotion: `Progression.newRank` is the rank above the one last shown on this device
  (`acknowledgeRank`); the activity entry is E's (`rank_promotion`, dedup id per rank).
- Creator achievements are D's (section 7), not A's.
- The device's stars and streak belong to one account at a time (`DeviceProgress`, owner in
  `progress.owner`): a guest's progress goes to the first account that signs in, as the seeding
  above does. When a different account signs in, the device's stars and streak are put aside under
  the previous owner (`progress.account.{uid}.…`) and the new account's own come back, so no
  learner sees another's local progress. A reset forgets what was put aside too; account deletion
  removes that account's.
- Reset WanadoLabs (`ProgressRepository.reset`) is about this device only: device stars, streak,
  tips and the device outbox go; the server's stars, XP, rank and streak stay, since the rules only
  let XP rise and only account deletion removes it. Completions and reward claims already queued
  for an account are still sent. Account deletion removes that account's outbox from the device
  (`OutboxKeys`), once the sign-in account is gone.

## 5. Challenges (area B)

### Challenge sequence (shared with leagues)

`ChallengeSequence {scope, difficulty, labs: [{id, version}], seed}` in
`data/challenge/ChallengeSequence.kt`:
- `ChallengeGenerator.generate(catalog, manifest, scope, difficulty, length, seed)`: labs of the
  scope's active workshops from the chapter matching the difficulty (1–4 = chapter 1–4) and the
  one before it, each once, sorted in path order (a later chapter builds on earlier ones, so the
  order respects prerequisites; the catalog has no other prerequisite data). Versions are the
  chapter pack's version. No AI call. Stored permanently with the challenge.
- `variantAt(position, variantCount)`: the starting variant every participant gets, from the seed,
  passed to `LabRunner.start(lab.versions[i])`.
- Themes (`theme` field, words in strings): `circuit-sprint` (Electronics), `operation-overheat`
  (PC Hardware), `science-gauntlet` (mixed), `custom` (a community lab).
- Ranking: `ChallengeScore(completedLabs, totalStars, time)`: most labs, then most stars, then the
  shortest total time (`playTime`: `finishedAt − startedAt` in whole seconds, both server times the
  rules force, so no device reports a duration). Equal results share a place (`standingPlaces`:
  1, 1, 3; shown as "=1st"). Only finished attempts have a time. No query can sort by a
  difference of two fields, so standings read every attempt in one page (at most 8 for a
  challenge, 30 for a round) and the app sorts them. Unfinished attempts show as in progress.

### `challenges/{challengeId}`

| Field | Type | Rule |
|---|---|---|
| `creatorId` | string | `me()` |
| `kind` | `'ranked' \| 'friendly'` | ranked: generated from official labs (scope ≠ custom, 3 or 5 labs); friendly: generated the same way (no places, no XP), `custom` with 1 community lab, or a rematch replay |
| `sequence` | map | the `ChallengeSequence`; immutable |
| `theme` | string | from the list above |
| `maxParticipants` | int | 2–8 |
| `participantCount`, `finishedCount` | int | ±1 with an attempt join / finish |
| `status` | `'open' \| 'cancelled'` | cancelled by the creator only while `finishedCount == 0` |
| `createdAt` | timestamp | `request.time` |
| `rematchOf` | string? | the earlier challenge, for history |

Expiry is derived, not stored: `createdAt + challengeDays()` (7, a rules constant B adds and
mirrors). States shown (`ChallengeState`, derived in B's Kotlin): *awaiting participants*
(open, one participant), *active*, *completed* (every participant finished or withdrawn),
*expired* (`request.time ≥ createdAt + 7 days` before completion), *cancelled*, and *created*
only before the first commit. Writes after expiry or cancellation are refused.

Rules: `get` signed in (the id is random and only reaches participants); `list` where
`creatorId == me()`. Create: with the creator's attempt in the same commit
(`existsAfter(attempts/me)`, `participantCount == 1`), `withinRateLimit('challenge', 10)`.

### `challenges/{cid}/attempts/{uid}`: participation, attempt and results in one

`{uid, state: 'joined' | 'playing' | 'finished' | 'withdrawn', joinedAt, startedAt?, finishedAt?,
stars: [int], totalStars, completedLabs, invitation?}`. One per learner per challenge (id = uid),
so there is exactly one ranked attempt; practice replays are ordinary lab runs and write nothing
here. The shared rules functions `isAttemptJoin` and `isAttemptStep(before, after, labCount)`
enforce: join empty; start once; each result is the next lab (`stars` grows by one, 1–3 stars,
totals recomputed); finishing exactly at the last lab; withdrawing before finishing; nothing after.
A declined invitee never has an attempt, so they can't submit.

Join: by the creator at creation, or with an invitation in the same commit (below);
`participantCount + 1 ≤ maxParticipants` checked with `getAfter(challenge)`.
Read and list: anyone with an attempt in the challenge (standings), plus the creator. Collection
group (`attempts` where `uid == me()`, newest first) lists my challenges.

Submitting a lab result (one commit): attempt step + (when finishing) `finishedCount + 1` on the
challenge + (ranked, finishing) the reward commit of section 4 as a separate commit afterwards.
The lab version is pinned in the sequence; the app refuses to run another version and says so.
Offline: results are kept in order per attempt and sent in order; a duplicate send fails the step
check, and the client re-reads the attempt and treats an applied result as success.

### Invitations (`challengeInvitations/{id}`)

| Field | Type |
|---|---|
| `challengeId`, `inviterId` | string |
| `recipientId` | string? (direct invitations only) |
| `state` | link: `'active' \| 'revoked'`; direct: `'pending' \| 'accepted' \| 'declined' \| 'revoked'` |
| `maxUses`, `uses` | int (link ≤ `maxParticipants − 1`; direct 1) |
| `preview` | `{theme, scope, labCount}` for the invitation screen |
| `createdAt` | timestamp; expiry derived: `createdAt + invitationDays()` (7) |

- **Link invitation**: id = token (`/c/{token}`). Anyone holding it may `get` it (signed out too:
  the preview shows before sign-in); the token is the capability.
- **Direct invitation**: id `{cid}~{recipientUid}`, so there is never more than one pending per
  recipient and challenge. Allowed only to a permitted recipient: a co-member of a league
  (`exists(leagues/{lid}/members/{recipient})` with `lid` named in the write) or a previous
  opponent (both have attempts in `rematchOf`) whose `users/{recipient}/settings/preferences`
  doesn't refuse rematches, and who hasn't blocked the inviter
  (`!exists(users/{recipient}/blocks/{me})`). `withinRateLimit('invite', 30)`.
- Accept (one commit): invitation `uses + 1` (direct: `state 'accepted'`) + attempt created with
  `invitation == id` + challenge `participantCount + 1` + optional activity entry for the inviter.
  The attempt rule checks the invitation's `uses` rose in the same commit, it is not revoked or
  expired, and (direct) the recipient is me. Accepting twice fails on the existing attempt:
  idempotent. Revoked grants nothing.
- Decline (direct): recipient sets `state 'declined'`. Revoke: inviter sets `'revoked'`.
- Errors map to `InvitationProblem` (INVALID when the document is missing, EXPIRED, REVOKED,
  USED_UP, NOT_FOR_YOU, CLOSED when the challenge is full, cancelled or expired).

### Rematch

`ChallengeRepository.rematch(previous, mode)`: a new challenge with `rematchOf = previous` and
either a new generated sequence (ranked) or the same sequence as an explicitly friendly replay
(`kind 'friendly'`, no XP). The opponent gets a direct invitation (previous-opponent rule) and
must accept; history is never overwritten.

### As built (area B)

Code: `data/challenge/` (`ChallengeRepository`, `ChallengeInvitationRepository`, `ChallengePlay`,
models, `ChallengeProblem`, `ChallengePolicy`), words in `ui/components/ChallengeWords.kt`, rules
in area B of `firestore.rules`. Where it differs from the text above, and why:

- **`withdrawnCount`** on the challenge (±1 with an attempt moved to `withdrawn`), so *completed*
  is derived without reading attempts. States: *cancelled*; *completed* when everyone who joined
  finished or withdrew and the challenge is full or its time is up; *expired* when the time ran
  out first; *awaiting participants* with the creator alone; else *active*. *Created* is never
  stored (a challenge exists only once its first commit applied).
- **Kinds.** `ranked`: the rules check scope, theme, difficulty 1–4, 3 or 5 distinct lab ids of
  the scope's workshops (each place named, rules have no loops) and integer versions; they can't
  check that the labs come from the right chapters, their order or the pack version
  (client-reported, like results). `friendly`: one community lab (scope `custom`, theme `custom`;
  the lab `unlisted` or `public`, not withdrawn or restricted, version ≤ `version` when unlisted or
  ≤ `approvedVersion` when public, `difficulty` equal to the author's or 0 when none), a replay
  whose `sequence` equals its `rematchOf`'s exactly, or a fresh draw of official labs checked like
  a ranked one (the creator picks Ranked or Friendly in the challenge form; league rounds are always
  ranked). Only `ranked` pays XP (`progressIsChallengeReward`). A rematch needs the creator's attempt in the
  earlier challenge.
- **No challenge listing.** "My challenges" is the collection-group query on `attempts`
  (`uid == me()`). Its rule (`match /{path=**}/attempts/{uid}`, list own only) sits in area B and
  covers league round attempts too, so area C needn't add one. Round attempts come back from the
  same query and are left out, so a history page can hold fewer than 20 challenges.
- **Own attempt always readable** (`get` on `attempts/{me}`), so accepting can see an earlier
  accept and return it (idempotent) instead of a refusal.
- **Invitations.** Only the creator invites. The preview also carries `kind` and `difficulty`
  (the template words need them). Links count in `withinRateLimit('challengeLink', 30)`; direct
  invitations need no limit of their own (one per recipient and challenge, ever; at most 7 per
  challenge and 10 challenges a day), and dropping it keeps each write within 10 rule calls. A
  declined direct invitation can still be accepted until it expires; the inviter may revoke a
  pending or declined one. Rematch invitations are refused when
  `users/{recipient}/settings/preferences.allowRematchInvites == false` (absent: allowed) or the
  recipient blocked the creator; the app says only "can't be invited" (`RECIPIENT_UNAVAILABLE`).
- **Rematch is two commits**: the new challenge, then `invitePreviousOpponent` per opponent. In
  one commit the two rule sets would pass 20 calls.
- **Results on the device first.** `submitResult` keeps each result per account (preferences key
  `challenge.pending.{uid}`) and sends them in order; a result the server already holds is
  dropped as sent, one that can never be taken (challenge closed, attempt finished or withdrawn, a
  gap) is dropped with its reason. `pendingResults` lets screens show them as unconfirmed;
  `syncPending` sends what waited offline. A joined attempt is started before its first result.
- **Engine use.** `ChallengePlay` (not in `core/`) gives the next lab, starts `LabRunner` on the
  shared variant (`variantAt`), refuses any version but the pinned one (`WRONG_LAB_VERSION`), and
  records `LabRunner.stars` (LabScore) as the result.
- **Time.** Nothing but the two server times is stored: `startedAt` (Play on the first lab) and
  `finishedAt` (the last result). Their difference breaks ties on labs and stars; it is the whole
  attempt, pauses included.
- **Blocks.** Nobody joins a challenge across a block between them and its creator, either way
  (`blockedEitherWay` on the attempt create; the same check guards league joins and every direct
  challenge or league invitation). The app says "You blocked {name}" on the
  invitation when it can see its own block, and "You can't join this one" (`UNAVAILABLE`) when
  the rules refuse for the other learner's block.
- **After expiry or cancelling** nothing changes except withdrawing, which stays allowed so no
  attempt is left in play.
- **Previous-opponent invitations** (a rematch, a league invitation via a challenge) follow one
  rule, `takesRematchInvites`: welcome unless `allowRematchInvites` is `false`; a missing
  preferences document or field means on.
- **Rule-call counts**: create ≤ 9, join by invitation ≤ 12, a result or withdrawal ≤ 8, a link 7,
  a direct invitation 7.

## 6. Leagues (area C)

### `leagues/{leagueId}`

`{name: 3–40, description: ≤280, emblemId (approved catalogue), ownerId, createdAt,
memberLimit: 2–30, memberCount, status: 'active' | 'closed', activeRoundId?, roundCount}`.
Private and invitation-only: only members read it. Create (one commit): league + owner's member
document (`role 'owner'`) with `memberCount == 1`, `withinRateLimit('league', 3)`. The owner edits
name, description, emblem. `memberCount` moves ±1 only with a member document created or deleted
in the same commit and never above `memberLimit`.

### `leagues/{lid}/members/{uid}`

`{uid, role: 'owner' | 'member', joinedAt, points: int, lastPointsId?}`. Join with a league
invitation (same pattern as challenges: `leagueInvitations/{token}` for links `/l/{token}`, or
`{lid}~{recipient}` direct to a previous opponent). Leave: delete own document (refused for the
owner). Remove: the owner deletes another's. Transfer ownership (one commit): league `ownerId` →
an existing member, both member documents' roles swapped.

When the owner leaves or deletes their account: ownership first passes to the longest-standing
member (oldest `joinedAt`); a league whose owner is its only member is closed and deleted. A
league never lacks a valid owner.

### Rounds

`leagues/{lid}/rounds/{roundId}`: `{number, sequence, theme, openedAt, eligible: [uid],
participantCount, finishedCount}`. Only the owner opens one, only when `activeRoundId` is absent
or that round has closed (`openedAt + roundDays()`, 7, a constant C adds). `eligible` is the member
list when the round opens (`size() == memberCount`, owner included). A member who joined later adds
themselves as they enter, while the round is open: the entry commit appends exactly `me()`
(`appendMissingElements`) beside the `participantCount` increment.
The league's `activeRoundId` is set in the same commit. Rules can't prove `eligible` lists exactly
the members (they can't query); they check its size and that each entrant is in it and a member.

`leagues/{lid}/rounds/{rid}/attempts/{uid}`: the same attempt shape and functions as challenges;
join requires `me()` in the round's `eligible` after the commit, and membership.

### League points

`leagues/{lid}/points/{rid}~{uid}`: `{uid, roundId, points, createdAt}`, created by the member
when they finish the round, before it closes: `points == leagueFinishPoints() +
leaguePointsPerStar() × attempt.totalStars` (5 + 1 per star: up to 10 for 3 labs, 20 for 5), and
in the same commit `members/{uid}.points` rises by exactly that with `lastPointsId` set (the
reward-ledger pattern). One per member per round (deterministic id), never changed afterwards,
nothing for unfinished rounds or rounds outside a league.

Why points come from one's own result, not placement: placement points need someone to finalise
a round after everyone finishes, which needs either a trusted server (not on Spark) or a closing
write whose correctness rules would have to verify by reading every attempt (up to 30 reads, over
the 20-call budget). Own-result points are final when written, checkable, can't be changed later
by others' results, and still reward relative performance: standings sort by them, so more stars
places higher. Ties are shown as ties.

### Standings

- Current round: the round's attempts ranked like a challenge (`ChallengeScore`: labs, stars,
  then total time), one page, sorted by the app. League points stay 5 for finishing plus a point a
  star; time decides only the round's places.
- Overall: members by `points` (descending), paginated.
- History: rounds by `number` descending; each round's standings on demand.
Members only. Never downloaded whole.

### As built (area C)

Code: `data/league/` (models in `League.kt` and `LeagueInvitation.kt`, documents and paths in
`LeagueDocuments.kt`, numbers in `LeaguePolicy.kt`, `LeagueProblem`), three repositories split by
journey: `LeagueRepository` (create, edit, my leagues, details, leave, remove, transfer),
`LeagueInvitationRepository` (link, direct, preview, accept, decline, revoke, received, sent) and
`LeagueRoundRepository` (open, current, history, attempt, start, submit, standings, a member's
points). Words: `ui/components/LeagueProblemWords.kt`, strings in area C of `strings_social.xml`.
Tests: `androidHostTest/.../league/`.

Deviations from the text above, and why:
- **`memberChangeId` on the league.** A commit that moves `memberCount` names the member who
  joined or left, so the league's rule can check that exactly that member document appeared or
  disappeared in the same commit (rules can't see which other documents a commit writes). Without
  it an owner could move the count without a membership change.
- **No `visibility` field.** Every league is private and invitation-only; a field with one possible
  value would only invite drift. Privacy is enforced by the read rules (members only).
- **A league whose owner is its last member is closed, not deleted.** Leaving sets `status
  'closed'` and `memberCount 0` in the commit that deletes the membership; the document stays as a
  tombstone nobody can read (no members), so its invitations answer `CLOSED` instead of `INVALID`.
  Firestore doesn't delete subcollections with their parent, so deleting the league would leave its
  rounds and points behind anyway. A closed league never changes again. While a league has members,
  its owner is always one of them.
- **Owner-only invitations that speak for that owner.** Only the owner invites, and an invitation
  lets someone in only while its inviter is still the owner: handing over a league retires the old
  owner's links (the new owner makes their own). This keeps membership under one person's control
  and lets the owner list everything that can still let someone in (`sent`: `inviterId == me`).
- **Direct invitations name the challenge that permits them** (`viaChallengeId`): the rules check
  both learners have an attempt in it, the recipient isn't a member, hasn't blocked the owner, and
  hasn't turned off invitations from previous opponents (`allowRematchInvites`, absent = allowed).
  A declined invitation is final; a withdrawn, expired, former-owner or accepted-then-left one may be
  sent again (same id, replaced with a precondition and counted in the rate limit). Rate limit:
  `leagueInvite`, 30 a day; leagues: `league`, 3 a day.
- **Invitation preview** is `{name, emblemId, description?, memberCount?}` as the league was when
  invited (the rules compare each with the league; the last two are optional so older invitations
  stay valid). The invitee reads them from the invitation, since they can't read the league.
- **Blocks** (`blockedEitherWay`): a link join is refused when the owner and the joiner have blocked
  each other either way, and so is a direct invitation (challenge or league) between inviter and
  recipient.
- **Round labs are distinct**: 3 or 5 different lab ids (`toSet().size()`).
- **Rounds have no `theme` field.** For a generated sequence the theme follows from
  `sequence.scope`; storing it twice would let them disagree. Only official scopes (`electronics`,
  `hardware`, `mixed`) and 3 or 5 official labs are accepted, so every round is an official one.
- **A round also closes when every eligible member has finished** (`finishedCount ==
  eligible.size()`), so the next can open without waiting out the 7 days.
- **Points are written in the commit that finishes the attempt**, and the rules require it both
  ways: a finish needs the points record, a points record needs the finish. Points therefore exist
  exactly for finished attempts, before the round closes, once.
- **Standings carry their places across pages.** `StandingsCursor` remembers the last result and
  its place, so a tie split between pages still shares one place. Members who left drop out of the
  overall standings; their round attempts stay in the round standings. A member who leaves and
  rejoins starts at 0 points and can't earn twice for a round they already finished (the points id).

Rule budgets (calls per commit, counting repeats): create 11, join 12, owner leaves with handover
10, open round 7, finishing result 16, direct invitation 13.

## 7. Community library (area D)

Kotlin: `data/community/` (models, documents, `Keywords`, `LibraryQueries`, `PublicationPlan`,
`LearnerRecord`, three repositories), `ui/screens/studio/StudioPublishing.kt` (Lab Studio's side),
`ui/components/CommunityProblemWords.kt`. Rules: area D of `firestore.rules`.

In the app all of this is one destination, the **Library** (`ui/screens/library/`), with three
tabs: Explore (the community library: search and filters, `ui/screens/community/`), Mine (each
private lab once, with its publication's status as a chip: Draft, Link only, In review, Published,
Not approved, Withdrawn, Unavailable, plus "Older version shared" when the saved lab changed since;
`MineList.kt`) and Saved (the learner's saves). A published lab is the same lab with public
access, never a second entry. Share links (`/lab/{id}`, `/community-lab/{id}`) open Explore on
that lab.

### `users/{uid}/labs/{labId}`: private labs

Lab Studio's own labs, owner only, unchanged except one optional field: `communityLabId`, the
community lab the lab was shared as (a document id). Only publishing writes it, in the commit that
creates the community lab; `UserLabsRepository.save` merges, so a save never drops it. The private
lab stays the author's working copy; deleting it leaves its community lab (whose versions are copies).
Its `blurb` (the description written in Lab Studio) holds up to 5,000 characters, the same as a
community lab's `description` it becomes (`LAB_DESCRIPTION_MAX`, mirrored as `labBlurbMax()`).

### `communityLabs/{labId}`: a shared lab's card, state and counters

| Field | Type | Rule |
|---|---|---|
| `authorId` | string | `me()` at creation; never changes |
| `sourceLabId` | string | the author's `users/{uid}/labs` id; that lab's `communityLabId` names this lab after the creating commit |
| `listing` | map | what the author wrote, equal to a version's `listing` (below) |
| `version` | int | the latest version written (≥ 1) |
| `checksum` | string | SHA-256 of version `version`'s lab file (Lab Studio tells whether the private lab changed since) |
| `approvedVersion` | int? | the version moderators approved for the library |
| `status` | `draft \| pending_moderation \| published \| rejected \| withdrawn \| restricted` | |
| `visibility` | `private \| unlisted \| public` | `private` or `unlisted` until approved |
| `moderation` | `{entryId, outcome, reason?}` | admins only; `entryId` is the log entry written in the same commit |
| `moderatedAt` | timestamp | admins only, `request.time` |
| `stats` | `{likes, saves, opens, starts, learners, completers}` | counters only (below) |
| `createdAt`, `updatedAt`, `publishedAt?` | timestamp | `request.time`; `publishedAt` at the first approval, kept after |

`listing` (one map, so a lab and a version compare with one equality in the rules):
`{title: 3–80, summary: 1–160 (cards), description?: 1–5,000 (detail page; paragraphs kept, never
truncated), objectives: ≤ 6 (each ≤ 160, app-checked), workshop: 'electronics' | 'hardware',
difficulty?: 1–4, estimatedMinutes?: 1–120, stepCount: 1–60, engineVersion: 1..current,
artworkId: 'circuit' | 'meter' | 'computer', keywords: ≤ 40}`. Difficulty and duration are only
there when the author gave them; the app never guesses. Every limit is a rules constant
(`communityTitleMax()` …) mirrored in `CommunityLimits` and checked by `RulesMirrorTest`; the
choice lists are checked against the Kotlin enums by `CommunityRulesTest`.

`stats` is its own map so content edits and counting never mix; it lives in the lab document
because the popular list sorts by `stats.likes`.

Visibility (rules, not UI):
- `private`: author and admins only. Every lab starts private or unlisted.
- `unlisted`: anyone with the link `/lab/{labId}` may `get` it, signed out too (the id is 120
  random bits); never in a list query. Every version carries the checker's report, so no separate
  validation flag is needed.
- `public`: listed in the library. Only an admin's approval sets it.
- `withdrawn` and `restricted` are *locked*: they force `visibility 'private'` and nothing reads
  them but their author and admins, even where saved or pinned by a challenge (the version rule
  goes through the lab's).

`list` is allowed only when the query guarantees `visibility == 'public'`, or
`authorId == me()`, or for admins. `get` of a missing lab answers "missing" (not refused).

Publication states (`PublicationPlan` in Kotlin, the `communityIs…` functions in the rules):

| Who | Move |
|---|---|
| author, first share | create with version 1: `draft` + `unlisted` (share by link) or `pending_moderation` + `private` (submit) |
| author, new version (lab file or listing changed) | not yet approved: `draft` or `pending_moderation`, `private` or `unlisted`, the lab shows the new listing; approved: `pending_moderation`, visibility unchanged, the lab keeps the approved listing |
| author, no new version | link on/off (`private` ↔ `unlisted`, status unchanged, never for an approved lab); `draft → pending_moderation`; withdraw (`withdrawn`, `private`) |
| admin | approve `pending_moderation` → `published`, `public`, `approvedVersion = version`, listing = that version's; reject → `rejected` (or back to `published` for an approved lab's update); restrict anything → `restricted`, `private` |

Nothing moves after `withdrawn` or `restricted`. Sharing a withdrawn lab again creates a new
community lab (old links stay dead); a restricted one can't be shared again
(`CommunityProblem.RESTRICTED`). A rejected lab may keep its link; re-submitting needs a change
(`UNCHANGED_SINCE_REJECTED`). If no admin exists, submitted labs stay `pending_moderation`: public
publishing is reviewed-only, private and unlisted sharing keep working. The app can't tell (admins
aren't readable), so there is no "moderation unavailable" problem.

`pending_validation` is a status the app shows (`PublishStep.VALIDATING` in `StudioPublishing`)
while Lab Studio's checker runs before a send. It is never stored: the rules accept a version only
together with the checker's report, so there is nothing to store in between.

### `communityLabs/{id}/versions/{n}`

`{listing, spec: ≤ labFileMax(), checksum, solutionRuns: int ≥ 1, createdAt}`. Created by the author
with the lab's `version == n` and `version − 1` before (`getAfter`/`get`), and
`withinRateLimit('labVersion', communityVersionsPerDay())` (20 a day). Never updated or deleted.
The rules recompute `checksum == hashing.sha256(spec).toHexString().lower()`; the app checks it
again before running a version (`CommunityProblem.DAMAGED`) and refuses a newer `engineVersion`
(`NEEDS_NEWER_APP`). `spec` is the private lab's file byte for byte: no second lab format.
Readable by the author and admins (any version), and by others while the lab is shared: up to
`approvedVersion` when public, up to `version` when unlisted. The lab file is read only when a
learner starts the lab (`CommunityRepository.start`); cards and detail pages read only the lab.

Validation (`StudioPublishing.validate`): `LabAuthor.check` on the saved lab file, the same checker
Lab Studio runs on every AI answer (format, parts, sockets, steps, conditions, guidance, and a
replay of the lab's own solution for every starting variant). `solutionRuns` is that report. This
is structural validation, not scientific review; nothing may label a lab verified. Moderation by a
person is the check before the library.

### Saves and likes

- `users/{uid}/saved/{labId}` `{labId, savedAt}`: a reference, never a copy; it follows the version
  the lab serves (approved, or latest by link). Created only for a shared lab that isn't the
  saver's, with `stats.saves + 1`; deleted with `stats.saves − 1`. Removing a save never touches
  the lab. Saving twice, or removing what isn't saved, writes nothing.
- `communityLabs/{id}/likes/{uid}` `{uid, createdAt}`: one per learner, not the author, removable,
  no XP, with `stats.likes ± 1`. A collection-group `list` of one's own likes is allowed (account
  deletion).

### Learners and stats

`communityLabs/{id}/learners/{uid}` `{uid, state: 'opened' | 'started' | 'completed', starts,
openedAt, startedAt?, completedAt?}`, never for the author, only while the lab is shared. The state
only moves forward, `starts` rises by at most one per commit, each time is set once by the server.
The lab's counters move in the same commit exactly as the record did (`communityLearnerCounted`
in the rules, `learnerWrites` in Kotlin; both directions are checked):

| Stat | Means | Moves |
|---|---|---|
| `opens` | learners who opened its detail page; repeat visits never count | +1 with a learner's first record |
| `starts` | times it was started, repeats included | +1 with each start |
| `learners` | unique learners who started it: the learners it reached | +1 when a learner first gets past opening |
| `completers` | unique learners who completed it (completions by others) | +1 with a learner's first completion |
| `likes`, `saves` | as above | |

Opens are counted once per learner (one write each), not per visit: a per-visit counter could be
raised by anyone without a record to check it against.

### Discovery

All cursor-paginated, 20 per page (`LibraryQueries`), each with its index: recent
(`visibility == public`, `publishedAt` desc); by workshop (+ `listing.workshop ==`); popular
(`stats.likes` desc, optionally by workshop); by creator (`authorId ==`, public, `publishedAt`
desc); my publications (`authorId == me()`, `updatedAt` desc); moderation queue
(`status == pending_moderation`, `updatedAt` asc, admins); my saved labs (`savedAt` desc).

Search: Firestore has no full-text search. Each listing stores `keywords` (`Keywords.forLab`):
the lower-cased, accent-folded words of its title with each title word's prefixes of 3+ letters,
then the summary's words, then the description's, stop words dropped, at most 40. A search asks
`listing.keywords array-contains <the longest word typed>` (public, newest first) and keeps the
labs whose keywords hold or begin with every other word typed. A blank search asks nothing.

Detail (`CommunityRepository.detail`): the lab document plus, for a signed-in learner who isn't
the author, their saved, like and learner documents (three reads at once), giving saved, liked,
progress and permissions (`START`, `SAVE`, `LIKE`, `REPORT` for others; `START`, `EDIT` for the
author; none signed out). A refused, missing or locked lab is `CommunityProblem.UNAVAILABLE`.

### Creator recognition

`creatorSummary(authorId)`: the newest 50 public labs of the author (one query), adding up labs
published, learners reached (`learners`), completions by others (`completers`), saves and likes.
A learner who used two of the author's labs counts in both. Achievements reward help, not volume:
`FIRST_LAB_APPROVED`, `LEARNERS_10`/`50`/`200` (completions by others), `SAVES_25`. Unlocking writes
the author's own `creator_achievement` activity entry when their app notices (area E's writer).

### Moderation

`moderation/{entryId}` `{labId, version, adminId, outcome: 'approved' | 'rejected' | 'restricted',
reason?, at}`, admins only (read and create; never changed). `reason` is a code (`inappropriate`,
`harassment`, `personal_info`, `promotion`, `harmful`, `misleading_science`, `broken`), absent for an
approval, worded by strings. Each decision is one commit: the entry (created, random id) and the
lab, whose `moderation.entryId` names it. Approval commit: lab `published`, `public`,
`approvedVersion`, the version's listing, `publishedAt` (first time), the log entry, and (first
approval of this lab, when the author has a profile) the author's contribution reward, which area
A's rules allow admins to write. `publication_approved` and `publication_rejected` reach the author's
feed in their own commit afterwards (see Integration).

Reports are area E's (`reports/{reporter}~lab~{labId}`); restricting a reported lab is
`ModerationRepository.restrict`.

In the app, an admin (an `admins/{uid}` document, set in the console) sees a Moderation page: on
Profile, and in the account menu at the top right on a desktop. It lists `queue()`, opens the version waiting
(`versionToReview`), which can be played on the bench without recording anything, and approves,
rejects or restricts with one of the reason codes above.

### Lab Studio integration

`StudioPublishing` (a Koin single beside `StudioSession`, exposed by `StudioViewModel.publishing`)
works on the saved lab open in Studio: `load()` reads its publication (`publicationOf`), then
`shareByLink(listing)`, `submitToLibrary(listing)`, `update(listing)`, `stopSharing()`,
`withdraw()`. Each send refuses unsaved changes (`SAVE_FIRST`), runs the checker off the main
thread (`VALIDATING`), then writes (`SENDING`). `startingListing()` gives a form its first values
(the publication's listing, or the saved lab's title and description; difficulty and duration
empty). `hasUnsharedChanges` compares the saved lab's checksum with the latest version's.
"Challenge a friend" from a shared lab is area B's friendly challenge (scope `custom`, one lab, its
current version). No remixing, no second lab format.

### As built: deviations from the first design

- `listing` is one map in the lab and each version (was flat fields), so the rules compare them
  with one equality; the workshop and keyword indexes use `listing.workshop`, `listing.keywords`.
- Versions carry `listing` and `solutionRuns` (the checker's report) instead of a `validation` map
  on the lab: validation belongs to a version.
- The lab gains `checksum` (of the latest version) and `moderatedAt`; `moderation` gains
  `entryId` and loses `at` (a merge can't set one field of a map it replaces).
- `pending_validation` is never stored (above). There is no "moderation unavailable" problem.
- Opens are recorded once per learner, and stats are `opens`, `starts`, `learners`,
  `completers` (was `starters`, `completers`, opens not recorded), as the brief asked for opens,
  starts, completions and unique learners.
- Saved entries have no `pinnedVersion`: a saved lab follows the version its lab serves.
- `users/{uid}/labs` gains `communityLabId` (the brief's "minimum metadata"), and saves merge.
- Publishing is its own `PublishingRepository` (authors), beside `CommunityRepository`
  (learners) and `ModerationRepository` (admins).

## 8. Activity, blocking, reports, deletion, links (area E)

### `users/{uid}/activity/{entryId}`

`{category, resourceKind: 'challenge' | 'league' | 'communityLab' | 'profile', resourceId,
actorId?, createdAt, read: bool, action?: 'pending' | 'accepted' | 'declined'}`. Id =
`{category}~{resourceId}~{actorId or 'self'}`, so a retried or repeated event lands on the same
entry. No sentences: the app words each category.

Categories and the proof the rules require when someone else writes into a learner's feed (the
recipient must not have blocked the actor, `!exists(users/{recipient}/blocks/{actor})`):

| Category | Writer | Proof |
|---|---|---|
| `challenge_invitation` | inviter | direct invitation `{cid}~{recipient}` by `me()` exists after the commit |
| `challenge_accepted`, `challenge_declined` | invitee | that invitation's state is accepted / declined after the commit |
| `challenge_completed` | finisher | finisher's attempt finished; recipient has an attempt |
| `league_invitation` | inviter | direct league invitation exists |
| `league_member_joined` | joiner | joiner's member document created; recipient is the owner |
| `league_ownership` | former owner | recipient owns the league, `memberChangeId` is the writer and the writer's member document is gone (the owner left and handed it on) |
| `league_round_started` | owner | round created; recipient in `eligible` |
| `league_round_completed` | last finisher | round `finishedCount == eligible.size()` after the commit |
| `publication_approved`, `publication_rejected` | admin | `isAdmin()` |
| `rank_promotion`, `creator_achievement` | the learner | recipient is `me()` |

Results available = `challenge_completed` from the last finisher. Only the recipient reads, marks
read (`read`, `action` only), or deletes. Feed: newest first, paginated; unread count with
`FirestoreClient.count` (`read == false`); mark all read pages through unread entries in commits
of ≤ 500. No push notifications: there is no messaging infrastructure; the feed works without it.

### Blocking and preferences

`users/{uid}/blocks/{blockedUid}` `{createdAt}`: the rules refuse direct invitations and activity
from a blocked learner; the app hides their community labs and results from the blocker.
`users/{uid}/settings/preferences` `{allowRematchInvites: bool, activity: {category: bool}}`:
rules read `allowRematchInvites` for previous-opponent invitations (rules `get` is not limited by
read rules).

### Reports

`reports/{reporterUid}~{kind}~{targetId}` `{reporterId, kind: 'lab' | 'learner', targetId,
reason: code, note: ≤ 500, createdAt, status: 'open' | 'closed', outcome?}`: one per reporter and
target; `withinRateLimit('report', 10)`. Admins list open reports oldest first and close them with
an outcome; restricting a lab is D's moderation commit.

### Account deletion (client-driven, resumable)

1. `accounts/{uid}.status → 'deleting'` (from then on the rules allow removing the ledger and
   limits).
2. Challenges: withdraw unfinished attempts; cancel open challenges where I'm the only participant.
   Finished results, and league round attempts (a round takes no withdrawals and closes by its
   time), stay: they hold only my uid, shown as "Former learner".
3. Leagues: leave each one through `LeagueRepository.leave`, which hands a league I own to its
   longest-standing member, or closes it when I'm alone, in the same commit as my departure.
4. Community labs: every lab of mine → `withdrawn`, `private` (no consent remains to keep
   publishing; old challenge references become unplayable, which their screens explain). My
   likes and saves are removed with their counters (likes found by a collection-group query on
   `uid`). `learners` entries stay: anonymous counts.
5. Private data: `users/{uid}/**`, `progress/{uid}/**`, `limits/{uid}/**`, `profiles/{uid}`,
   `usernames/{mine}` (the username becomes free).
6. `accounts/{uid}.status → 'deleted'` (kept as a tombstone with no personal data).
7. Firebase Auth `accounts:delete` (E adds `deleteAccount` to `AuthRepository`; Firebase may ask
   for a recent sign-in, `CREDENTIAL_TOO_OLD_LOGIN_AGAIN`, so the screen asks for the password).
   Then the account's progression outbox on the device (completions and reward claims still
   waiting) is removed: nothing is left to send them to.
If the app stops midway, the next launch sees `deleting` and continues. No email is stored
anywhere in Firestore, so nothing remains to anonymise.

### Share links and deep links

| Route | Opens |
|---|---|
| `https://wanadolabs.web.app/c/{token}` | a challenge invitation |
| `https://wanadolabs.web.app/l/{token}` | a league invitation |
| `https://wanadolabs.web.app/lab/{labId}` | a community lab (public or unlisted) |
| `https://wanadolabs.web.app/lab/{address}` | an official lab, by its web address (`electronics-p1-01`); a 20-character id is always a community lab |

No emails, uids or other ids in links beyond the resource's own random id or token.

- Hosting: rewrites `/c/**`, `/l/**`, `/lab/**` → `/index.html`; the web app reads the path at
  start and navigates.
- Android App Links: `firebase/public/.well-known/assetlinks.json` with package
  `com.alajemba.wanadolabs` and the SHA-256 fingerprints of the signing certificates (the debug
  key today; the Play app-signing key is added when the app is published, see section 13); an
  `intent-filter android:autoVerify="true"` for `https://wanadolabs.web.app` with those path
  prefixes.
- iOS Universal Links: `firebase/public/.well-known/apple-app-site-association` (served as
  `application/json`, no redirect) with `applinks.details[].appIDs = ["{TEAM_ID}.{bundle id}"]`
  and the three paths; the Associated Domains entitlement `applinks:wanadolabs.web.app`. The
  bundle id is `com.alajemba.wanadolabs` (the App ID registered on team `V55B2X66T7`, with
  Associated Domains on), set with `TEAM_ID=V55B2X66T7` in `Config.xcconfig`, so the app id is
  `V55B2X66T7.com.alajemba.wanadolabs`.
- `firebase.json` currently ignores `**/.*`, which would drop `.well-known`; E narrows the ignore
  list and adds the JSON content-type header. `tools/deploy_site.sh` must copy `.well-known` into
  `firebase/build/site`.
- Pending invitation through sign-in: the parsed `ShareLink` (`Challenge(token)`,
  `League(token)`, `Lab(id)`) is kept in PreferencesManager under one key until it is used; after
  sign-in and the optional identity setup the app opens it. Signed-out learners can already read
  the invitation preview and an unlisted lab's card.

### As built (area E)

Kotlin: `data/activity` (`ActivityRepository`, `ActivityNotice`, `ActivityCategory`), `data/safety`
(`SafetyRepository`, `AccountDeletion`, `SafetyPolicy`), `data/link` (`ShareLink`,
`PendingLinkStore`). Rules: area E's section of `firestore.rules`; `reportsPerDay()` and
`reportNoteMax()` are mirrored (RulesMirrorTest), and `ActivityRulesListsTest` checks the rules'
category and reason lists against the Kotlin enums. No new indexes: every query uses one listed in
section 11 or a single-field index.

Deviations from the text above, and why:
- **Entry id** is `{category}~{resourceId}~{detail or -}~{actorId or self}`. `detail` (optional,
  `^[A-Za-z0-9_~-]{1,64}$`) narrows the event: the invitation id for `challenge_accepted`, the round
  id for `league_round_*`, the version for `publication_*`, the rank for `rank_promotion`, the
  achievement id for `creator_achievement`. Without it a second round, version or rank would land on
  the first one's entry.
- **Delivery after the event, one commit per recipient.** Other areas call
  `ActivityRepository.deliver(notices)` after their own commit succeeds, instead of adding the entry
  to that commit. A round fans out to up to 29 members, and each entry's checks read the recipient's
  account, blocks and preferences: in one commit that passes the 20-call budget. So proofs are about
  state, not about the commit (an invitation by me exists and is pending; my attempt is finished; I
  am in the round's `eligible`), and each entry is created with `exists: false`. A delivery that
  finds the entry already there, or that the recipient's rules refuse (blocked, category turned off,
  account not active), is skipped on purpose; any other failure is returned.
- **Every entry also needs** the recipient's `accounts/{uid}` to be `active`, and the category not
  turned off in their preferences (`activityWanted`, enforced for every writer). Moderator entries
  carry no `actorId`, so moderators stay anonymous; the rules check the lab's `authorId` is the
  recipient. Self entries (`rank_promotion`, `creator_achievement`) need `resourceId == uid`.
- **Answering an invitation from the feed**: invitation entries start with `action: 'pending'`;
  after B or C accepts or declines, `ActivityRepository.recordAnswer(entryId, action)` sets it.
  `ActivityEntry.invitationId` is the direct invitation's id, `{resourceId}~{reader}`.
- **Blocks** may be written again (`create, update`); blocking again only moves its time.
- **Preferences** store only muted categories (`activity: {code: false}`); absent means on, and an
  absent document means rematch invitations allowed.
- **Reports**: closing adds `closedAt`; outcomes are `no_action` and `action_taken`; a learner can't be
  reported for the lab-only reasons `misleading_science` and `broken`; the reporter may `get` a report
  by its id (to tell "already reported" before writing). A lab report is `SafetyRepository.reportLab`;
  D's library screens call it rather than keeping a second report path.
- **Account deletion** (`AccountDeletion.delete(password)`): the password is checked by signing in
  before anything changes and again just before `accounts:delete`, so Firebase always sees a recent
  sign-in. Challenge attempts are withdrawn (or a challenge the learner is alone in cancelled) with
  area B's own writes, which count the withdrawal on the challenge as its rules require; league
  round attempts are left as they are. A withdrawal the rules refuse because the challenge has
  closed is left as it is (it can't change and holds only the uid). Leagues are left through
  `LeagueRepository.leave` and labs withdrawn through `PublishingRepository.withdraw` (restricted
  labs stay locked), so their rules see the same commits as from their own screens.
  A learner who never set up an identity (no `accounts/{uid}`) has only `users/{uid}` collections,
  which are removed without status changes. Kept: `limits/{uid}/actions/*` (owners may only `get`
  them, so the app can't list them; they hold a count and a time), reports the learner filed (the
  moderation record), and activity they caused in others' feeds (a uid, shown as "Former learner").
  On the device, signing out removes the saved account and its email.
- **Hosting**: the web app's `index.html` has `<base href="/">`, so the page served for
  `/c/{token}` still loads `webApp.js`, its WebAssembly and resources from the root; the routes are
  served `no-cache` like the page itself. `ShareLink.parse` accepts any host (the platform hands the
  app only its own domain's links, and the web app passes its own address, which may be a test host).
- **iOS**: `iosApp/iosApp/iosApp.entitlements` holds `applinks:wanadolabs.web.app` and is the
  target's `CODE_SIGN_ENTITLEMENTS` (set in `Config.xcconfig` with `TEAM_ID=V55B2X66T7`); the App
  ID `com.alajemba.wanadolabs` has the Associated Domains capability on that team. The
  entitlements file is excluded from the synchronized group's resources. The bundle id no longer
  ends in the Team ID: it is the registered App ID, the same as the Android package.
- **Android**: the `autoVerify` intent filter is in the manifest; `assetlinks.json` lists the
  debug key's fingerprint, the only signing key so far. When the app is published on Google Play,
  add the Play app-signing SHA-256 (Play Console, App integrity) to `sha256_cert_fingerprints`, or
  release builds will open links in the browser.
- **Opening a link** is left to navigation: Android's `MainActivity` (intent data, `onNewIntent`),
  iOS `onOpenURL`, and the web app's address at start each pass the URL to `ShareLink.parse`, keep
  it with `PendingLinkStore.keep`, open it at once, and `clear()` it once it has opened for a
  signed-in learner (an invitation opened signed out opens again after sign-in).

Rules other areas must allow for deletion (status `deleting`, so `isActiveLearner()` is false):
B: withdrawing one's own attempt and cancelling one's own open challenge; C: transferring
ownership, leaving (member delete + `memberCount − 1`), and closing a league when its owner is
alone (all through `leave`); D: withdrawing one's own lab (`status 'withdrawn'`,
`visibility 'private'`, `updatedAt`), and deleting one's own like or saved entry with its counter
whatever the lab's state; A: deleting `progress/{uid}` with `labs`, `rewards`, `days`, the profile and
the username. Collection-group `list` on `attempts`, `members` and `likes` where `uid == me()`.

## Integration

The five areas were built apart and joined in `backend/integration`. What one area's confirmed event
sets off in another goes through one place, `data/social/SocialFollowUps` (the `FollowUps`
interface the repositories take):

- **Every follow-up is its own commit, after the event's commit succeeded.** No event's commit grows
  past the rules' budget, and the rules check each follow-up against state, not against the event's
  commit: a challenge reward needs the attempt `finished`, a community reward the learner record
  `completed`, an activity entry its relationship proof. Each is idempotent (deterministic ids), so
  a result sent again after a lost reply is followed up again safely. A failed follow-up doesn't fail
  the event (it happened): it is kept in `SocialFollowUps.problem` for the screens, like
  `ProgressionRepository.syncProblem`. Being signed out or without an identity isn't a failure.
  A reward that couldn't be sent isn't one either: the claim waits in the progression outbox and
  is paid at a later sync (section 4, "As built"); only a claim the rules refused for good is.
- **`labPlayed(reward)`** after each lab result the server holds: `recordActiveDay()`, then
  `reward(claim)` when the result earned one, then the rank. Called from `ChallengeResults` (every
  confirmed result; a ranked challenge's last one claims `RewardClaim.Challenge`),
  `LeagueRoundRepositoryImpl.submitResult` (no XP: rounds earn league points) and, through
  `communityLabCompleted`, `CommunityRepositoryImpl.recordCompletion`, which now takes the version
  played and the stars: it queues `submitCommunityCompletion` and claims
  `RewardClaim.CommunityLab` on the first completion.
- **Ranks**: a rank reached is delivered as `rank_promotion` to the learner's own feed but not
  acknowledged; the screens still show the promotion and call `acknowledgeRank`. The entry id names
  the rank, so it is written once. Ranks reached through official labs, or through a reward paid
  late, are announced each time the progression outbox changes (`announceRanksAfterSyncs`, started
  from Koin).
- **Activity** (`notify`): `challenge_invitation`, `challenge_accepted` (links and direct
  invitations), `challenge_declined`, `challenge_completed` (to the other participants, after the
  finishing result), `league_invitation`, `league_member_joined` (to the owner), `league_ownership` (to the member an
  owner's leave handed the league to), `league_round_started`
  (to each eligible member but the owner), `league_round_completed` (sent by the last finisher, to the
  others), `publication_approved` and `publication_rejected` (from the moderator).
- **Contribution reward**: the one cross-area write inside an event's commit, because its rule
  reads the lab as published with `getAfter`; it is added only when the author has a profile.
- **Shared types**: `AttemptState`, `AttemptDocument`, `AttemptResult` and `AttemptStep` live once in
  `data/challenge/AttemptRecord.kt` for challenges and rounds; lists that repositories page through
  are `ItemPage<T>` (`data/remote/firestore`).
- **Account deletion** uses B's writes, C's `leave` and D's `withdraw` (section 8); the rules let an
  author withdraw their lab while their account is `deleting`.
- **Reports**: a lab is reported with `SafetyRepository.reportLab`; area D has no report path.

## 9. Aggregates

Every counter changes by exactly ±1 in the same commit as the document it counts, and the rules
check both sides:

| Counter | Changes with |
|---|---|
| `challenges.participantCount` | attempt created (+1) |
| `challenges.finishedCount` | attempt moved to `finished` (+1) |
| `leagues.memberCount` | member created (+1) / deleted (−1) |
| `rounds.participantCount`, `finishedCount` | round attempt created / finished |
| `communityLabs.stats.likes` | like created / deleted |
| `communityLabs.stats.saves` | saved entry created / deleted (in the saver's `users/{uid}/saved`) |
| `communityLabs.stats.opens`, `starts`, `learners`, `completers` | learner record created / each start / first start / first completion |

Pattern (likes): the like's rule requires `getAfter(lab).stats.likes == get(lab).stats.likes + 1`
on create (− 1 on delete); the lab's rule allows a non-author update that changes only `stats`, by
`movedBy(before.stats, after.stats, 'likes', ±1)` and nothing else, and only with
`existsAfter(likes/me) != exists(likes/me)` matching the sign. Use
`FieldTransform.Increment`, never a computed value, so concurrent likes don't overwrite each
other; a conflicting commit fails and is retried after a read.

## 10. What the rules can't prove

- **Results are reported by the client.** Stars, completion, the lab version actually played and
  time come from the learner's own app. `LabRunner` is deterministic given the lab, its starting
  variant, the ordered learner actions (`place`, `rest`, `setPin`, `act`, `answer`, `pick`,
  `tapSocket`, `takeHint`, `recover`, `next`) and the `tick` durations, so an action log could in
  principle be replayed. But replaying needs the engine running somewhere trusted, and on this
  infrastructure there is nowhere: rules can't run Kotlin, Spark has no Cloud Functions, and
  another learner's device is not trusted either. **Server-side verification is not possible
  without server code; results are client-reported.** A modified client can claim 3 stars on
  every lab. WanadoLabs never calls its challenges or leagues cheat-proof.
- What the rules do guarantee: results are bounded (1–3 stars), in order, one lab at a time, once
  per attempt, one attempt per learner per challenge, only by participants, only while the
  challenge is open; XP only with a ledger entry whose amount the rules recomputed; daily caps on
  repeatable rewards; no retroactive league points; counters consistent with their documents.
- League `eligible` lists are written by the owner's app; rules check their size and that each
  entrant is in it, not that it lists every member.
- Validation of a community lab (`LabAuthor.check`, a test run) runs in the author's app; the
  rules see only its report. Moderation by a person is the real check before public listing.
- Keywords, objectives' lengths and display-name word lists are checked by the app; the rules
  check sizes and patterns only.
- Rate limits count per learner; one person with many accounts gets many limits (Auth has no
  per-person identity).
- The rules are compiled with `firebase deploy --only firestore --dry-run`, and exercised in the
  emulator by `firebase/test` (`@firebase/rules-unit-testing`, mocha): challenge results (the
  first one included), the streak day and lab completion, join, withdraw, cancel, blocks, league
  rounds and points, community publishing and approval, and Chapter 0 lab ids refused in
  challenges and rounds. Run `firebase/test/run.sh` (it starts a throwaway Firestore emulator), or
  `npm --prefix firebase/test test` against one already running on port 8181.

## 11. Indexes (`firebase/firestore.indexes.json`)

Composite indexes for every query above (single-field ones are automatic):

| Collection (scope) | Fields | Query |
|---|---|---|
| `attempts` (group) | `uid` ↑, `joinedAt` ↓ | my challenges (and league rounds) |
| `attempts` | `completedLabs` ↓, `totalStars` ↓ | challenge and round standings |
| `challengeInvitations` | `recipientId`, `state`, `createdAt` ↓ | my pending challenge invitations |
| `challengeInvitations` | `challengeId`, `inviterId`, `createdAt` ↓ | invitations I sent for a challenge (B) |
| `members` (group) | `uid` ↑, `joinedAt` ↓ | my leagues |
| `leagueInvitations` | `recipientId`, `state`, `createdAt` ↓ | my pending league invitations |
| `points` | `uid`, `createdAt` ↓ | a member's round points |
| `communityLabs` | `visibility`, `publishedAt` ↓ | recent |
| `communityLabs` | `visibility`, `listing.workshop`, `publishedAt` ↓ | by workshop |
| `communityLabs` | `visibility`, `stats.likes` ↓ | popular |
| `communityLabs` | `visibility`, `listing.workshop`, `stats.likes` ↓ | popular by workshop |
| `communityLabs` | `visibility`, `listing.keywords` (contains), `publishedAt` ↓ | search |
| `communityLabs` | `authorId`, `visibility`, `publishedAt` ↓ | by creator |
| `communityLabs` | `authorId`, `updatedAt` ↓ | my publications |
| `communityLabs` | `status`, `updatedAt` ↑ | moderation queue |
| `activity` | `read`, `createdAt` ↓ | unread first |
| `reports` | `status`, `createdAt` ↑ | open reports |
| `leagueInvitations` | `inviterId`, `leagueId`, `state`, `createdAt` ↓ | a league owner's open invitations (C) |
| field override `likes.uid` (collection and group) | | account deletion |

JSON allows no comments, so this file has no area markers: an area that needs another index
appends it and notes it in this table. Deploy with
`cd firebase && firebase deploy --only firestore` (rules and indexes; never part of
`deploy_site.sh`, which deploys hosting only). Validate without deploying:
`firebase deploy --only firestore --dry-run`.

## 12. Kotlin layout and the work split

Feature packages keep an area's models, documents, repository and problems together, so parallel
areas never touch the same files. Existing repositories stay where they are.

```
data/
  remote/firestore/       foundation (client, values, queries, writes, ids, rate limits, problems)
  progression/            ProgressionPolicy.kt (foundation; A may change numbers with the rules)
                          + A: ProgressionRepository(+Impl), streak day, outbox, models, documents
  identity/               A: ProfileRepository(+Impl), Profile, UsernamePolicy, AvatarCatalogue,
                             ProfileProblem, documents
  challenge/              ChallengeSequence.kt (foundation)
                          + B: ChallengeRepository(+Impl), Challenge, ChallengeState, attempts,
                             ChallengeInvitations, ChallengeProblem, documents
  invitation/             InvitationProblem.kt (foundation)
  league/                 C: LeagueRepository(+Impl), League, Member, Round, points, standings,
                             LeagueInvitations, LeagueProblem, documents
  community/              D: CommunityRepository(+Impl), CommunityLab, versions, Keywords,
                             ModerationRepository, CommunityProblem, documents
  activity/               E: ActivityRepository(+Impl), ActivityEntry, categories, documents
  safety/                 E: SafetyRepository(+Impl) (blocks, reports, preferences),
                             AccountDeletion
  link/                   E: ShareLink (parse/build routes), PendingLinkStore
```

Repositories: interface + `…Impl`, constructor-injected `AuthRepository`, `FirestoreClient`
and what else they need; `Result` with typed failures; KDoc on every public member saying which
journey uses it. Only operations used by real journeys (brief §17).

### Ownership

| Area | Owns (new or existing files) | Shared files: its section only |
|---|---|---|
| **A** identity + progression | `data/identity/**`; `data/progression/**` (policy numbers together with the rules constants); `data/repository/ProgressRepository.kt`, `ProgressRepositoryImpl.kt`; `data/local/LearnerKeys.kt`; `data/model/LabProgress.kt`; tests `androidHostTest/.../identity/**`, `.../progression/**` | rules A, `strings_social.xml` A, `socialModule` A, `ProblemWords.kt` A, `RulesMirrorTest` A |
| **B** challenges, challenge invitations, rematch | `data/challenge/**` except `ChallengeSequence.kt`; tests `.../challenge/**` | rules B, strings B, DI B, words B, mirror B |
| **C** leagues, rounds, points, standings | `data/league/**`; tests `.../league/**` | rules C, strings C, DI C, words C, mirror C |
| **D** community library + Lab Studio integration | `data/community/**`; `data/repository/UserLabsRepository.kt`, `UserLabsRepositoryImpl.kt`; `data/model/UserLab.kt`; `data/remote/dto/FirestoreDtos.kt`; tests `.../community/**` | rules D (includes `users/{uid}/labs`), strings D, DI D, words D, mirror D |
| **E** activity, blocking, reports, deletion, links | `data/activity/**`, `data/safety/**`, `data/link/**`; `data/repository/AuthRepository.kt`, `AuthRepositoryImpl.kt`, `data/remote/dto/FirebaseAuthDtos.kt` (account deletion); `firebase/firebase.json` (hosting part); `firebase/public/.well-known/**`; `tools/deploy_site.sh`; `androidApp/src/main/AndroidManifest.xml`; iOS entitlements; tests `.../activity/**`, `.../safety/**`, `.../link/**` | rules E, strings E, DI E, words E, mirror E |
| **foundation** | everything in section 1, this document's sections 0–2 and 9–13 | |

Shared files and their markers (create nothing outside your own pair; leave the markers):
- `firebase/firestore.rules`: `// area X (…): begin` … `// area X: end`. An area's rules functions
  are prefixed with its subject (`challenge…`, `league…`) so names never clash. Foundation
  functions are used, never edited; a change goes through the integrator.
- `shared/src/commonMain/kotlin/com/wanadolabs/di/AppModules.kt`: `socialModule` markers.
- `shared/src/commonMain/kotlin/com/wanadolabs/ui/components/ProblemWords.kt`: markers in
  `dataProblemWords`; the area's `words()` function goes at the end of the file under a
  `// area X` comment, or in a new file `ui/components/<Area>ProblemWords.kt` (preferred).
- `shared/src/commonMain/composeResources/values/strings_social.xml`: markers.
- `shared/src/androidHostTest/.../RulesMirrorTest.kt`: markers in `mirrored` (every rules constant
  an area adds must be listed).
- `firebase/firestore.indexes.json`: append only (section 11).
- This document: each area may add "As built" notes at the end of its own section.

Dependencies between areas, kept to interfaces named here so areas can be built in parallel:
- B and C use `ChallengeSequence`/`ChallengeGenerator`/`ChallengeScore` (foundation) and
  `InvitationProblem` (foundation).
- B, C, D call A's `ProgressionRepository.recordActiveDay()` and `reward(…)` after their own
  commit; until A is merged, they leave a `// after A: …` call site out rather than stub it.
- E's activity proofs read B/C/D documents by the shapes in this file.
- UI and navigation are built later by another agent; repositories must be complete and
  documented enough to wire screens without this file.

## 13. Unresolved infrastructure

- **Android App Links**: `assetlinks.json` lists the debug key only. When the app is published on
  Google Play, add the Play app-signing SHA-256 (Play Console, App integrity); until then release
  builds open links in the website.
- **iOS Universal Links**: resolved: team `V55B2X66T7`, App ID `com.alajemba.wanadolabs` with
  Associated Domains on.
- **Moderators**: one `admins/{uid}` document exists (created in the Firebase console), so
  moderation is live. More moderators are added the same way.
- **Deploying rules and indexes**: `cd firebase && firebase deploy --only firestore`. Composite
  indexes take minutes to build; queries fail with `MISSING_INDEX` until they are ready.
- **Push notifications**: none (no messaging set up); activity is in-app only.
- **Free-plan quotas**: 50k reads / 20k writes a day; heavy use pauses Firestore until the next day.
