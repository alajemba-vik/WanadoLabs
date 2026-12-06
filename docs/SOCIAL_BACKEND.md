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
| `users/{uid}/labs/{labId}` | random id | D (exists) | self | self |
| `users/{uid}/saved/{communityLabId}` | community lab id | D | self | self |
| `communityLabs/{labId}` | random id | D | by visibility (section 7) | author; admin moderates; counters by anyone signed in |
| `communityLabs/{id}/versions/{n}` | version number | D | as its lab | author, once |
| `communityLabs/{id}/likes/{uid}` | uid | D | signed in | self |
| `communityLabs/{id}/learners/{uid}` | uid | D | self | self |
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

Stars come from `LabScore` (1 for finishing, +1 for breaking nothing, +1 for needing no hint or
second guess; 3 at most). The device keeps the best stars per lab and a daily streak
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
    `GRANTED`, `ALREADY_GRANTED` or `DAILY_LIMIT_REACHED`.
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
- Sync starts when a lab is finished signed in and whenever someone signs in (`syncOnSignIn()`,
  started by Koin); screens may call `sync()` to retry.
- The day offset follows the device automatically (before sending, and in `recordActiveDay`) when
  `LearnerDay.canMoveOffset` allows; a refusal there keeps the stored offset.
- Rank promotion: `Progression.newRank` is the rank above the one last shown on this device
  (`acknowledgeRank`); the activity entry is E's (`rank_promotion`, dedup id per rank).
- Creator achievements are D's (section 7), not A's.
- Reset WanadoLabs (`ProgressRepository.reset`) is about this device only: device stars, streak,
  tips and the device outbox go; the server's stars, XP, rank and streak stay, since the rules only
  let XP rise and only account deletion removes it. Completions already queued for an account are
  still sent.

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
- Ranking: `ChallengeScore(completedLabs, totalStars)`, higher first; ties share a place
  (`standingPlaces`: 1, 1, 3). Time is not ranked: the app can't measure it reliably, and speed
  would reward rushing. Unfinished attempts show as in progress.

### `challenges/{challengeId}`

| Field | Type | Rule |
|---|---|---|
| `creatorId` | string | `me()` |
| `kind` | `'ranked' \| 'friendly'` | ranked: generated from official labs (scope ≠ custom, 3 or 5 labs); friendly: `custom`, 1 community lab |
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
  ≤ `approvedVersion` when public, `difficulty` equal to the author's or 0 when none), or a replay
  whose `sequence` equals its `rematchOf`'s exactly. A rematch needs the creator's attempt in the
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
- **Time.** No active time is stored or ranked: `startedAt`/`finishedAt` are server times for the
  record only. Ties stay ties.
- **After expiry** nothing changes, withdrawing included (account deletion skips expired
  attempts).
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
list when the round opens (`size() == memberCount`, owner included); later joiners can't enter it.
The league's `activeRoundId` is set in the same commit. Rules can't prove `eligible` lists exactly
the members (they can't query); they check its size and that each entrant is in it and a member.

`leagues/{lid}/rounds/{rid}/attempts/{uid}`: the same attempt shape and functions as challenges;
join requires `me() in round.eligible` and membership.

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

- Current round: the round's attempts by `completedLabs`, `totalStars` (descending), with
  `standingPlaces`; paginated.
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
- **Invitation preview** is `{name, emblemId}` as the league was when invited (the rules compare it
  with the league).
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

### `users/{uid}/labs/{labId}`: private labs (exists)

Unchanged: Lab Studio's own labs, owner only. Publishing never changes this document's format.

### `communityLabs/{labId}`: a published lab's card and state

| Field | Type | Rule |
|---|---|---|
| `authorId` | string | `me()` at creation; never changes |
| `sourceLabId` | string | the author's `users/{uid}/labs` id |
| `title` | string | 3–80 |
| `summary` | string | 1–160 (cards) |
| `description` | string | 1–5,000 (detail page; paragraphs kept, never truncated) |
| `objectives` | list of string | ≤ 6 (each ≤ 160, checked by the app; rules check the list size) |
| `workshop` | `'electronics' \| 'hardware'` | |
| `difficulty` | int? | 1–4, only if the author gave one |
| `estimatedMinutes` | int? | 1–120, only if known |
| `stepCount` | int | 1–60, from the lab file |
| `engineVersion` | int | the lab format version the app writes |
| `artworkId` | string | approved artwork id (no uploads in public cards) |
| `version` | int | the latest version written (≥ 1) |
| `approvedVersion` | int? | the version moderators approved for the public library |
| `status` | `draft \| pending_validation \| pending_moderation \| published \| rejected \| withdrawn \| restricted` | |
| `visibility` | `private \| unlisted \| public` | default `private` |
| `keywords` | list of string | ≤ 40, search (below) |
| `validation` | `{checkedAt, checker: int}` | the client's report that `LabAuthor.check` and a test run passed |
| `moderation` | `{outcome, reason, at}` | admins only |
| `stats` | `{likes, saves, starters, completers}` | counters only (section 9) |
| `createdAt`, `updatedAt`, `publishedAt?` | timestamp | `request.time` |

`stats` is a separate part of the document so content edits and counters never mix; it lives in
the same document because the popular list sorts by `stats.likes`, and Firestore can't sort by
another document's field.

Visibility (rules, not UI):
- `private`: author and admins only.
- `unlisted`: anyone with the link `/lab/{labId}` may `get` it (the id is 120 random bits); never
  in a list query. Needs `validation` but not moderation.
- `public`: listed in the library. Only when `status == 'published'`, which only an admin sets.
- `restricted` or `withdrawn` force `visibility 'private'`; such a lab stays unreadable to
  others even where saved or referenced by a challenge.

`list` queries are allowed only when the query itself guarantees `visibility == 'public'`, or
`authorId == me()`, or for admins.

Publication states: author moves `draft → pending_validation → pending_moderation` (or straight to
`unlisted` sharing after validation); admins move `pending_moderation → published | rejected`,
and anything to `restricted`; the author may `withdraw` at any time. If no admin exists or
moderation is switched off (`admins` empty), labs simply stay `pending_moderation`: public
publishing is reviewed-only, private and unlisted sharing keep working.

### `communityLabs/{id}/versions/{n}`

`{spec: string ≤ labFileMax(), checksum: SHA-256 hex of spec, engineVersion, title, stepCount,
createdAt}`. Created by the author together with the lab's `version == n` (`getAfter`); immutable.
Editing a published lab writes version n+1 and moves the lab to `pending_moderation`; the library
keeps serving `approvedVersion` until it is approved. Challenges keep the version they pinned.
Readable when the lab is readable to that learner (author, admin, unlisted: any version ≤
`version`, public: ≤ `approvedVersion`). The executable spec is read only when a learner starts
or saves the lab; cards and detail pages need only the lab document.

Validation reuses Lab Studio: `LabAuthor.check` (schema, workshop, parts, steps, conditions,
scoring, sizes) and a run of the lab's solution; the rules can only see the client's report.
Structural validation is never shown as scientific review.

### Saves and likes

- `users/{uid}/saved/{labId}` `{labId, savedAt, pinnedVersion?}`: a reference, never a copy;
  without `pinnedVersion` it follows the approved version. With `stats.saves ± 1` in the same
  commit. Removing a save never touches the lab.
- `communityLabs/{id}/likes/{uid}` `{uid, createdAt}`: one per learner, removable, no XP. With
  `stats.likes ± 1`.

### Learners and completions

`communityLabs/{id}/learners/{uid}` `{uid, state: 'started' | 'completed', startedAt,
completedAt?}`, never for the author. Created at the first start (`stats.starters + 1`), moved to
`completed` at the first completion (`stats.completers + 1`). Stats shown:
- *starters*: learners who started it at least once;
- *completers*: learners who completed it at least once (completions by others; repeats never
  count again);
- *likes*, *saves*. Opens are not recorded (each would cost a write and tells little).

### Discovery

All cursor-paginated, 20 per page, each with its index:
recent (`visibility == public`, `publishedAt` desc); by workshop (+ `workshop ==`); popular
(`stats.likes` desc, optionally by workshop); by creator (`authorId ==`, public); my publications
(`authorId == me()`, `updatedAt` desc); moderation queue (`status == pending_moderation`,
`updatedAt` asc, admins).

Search: Firestore has no full-text search. Each lab stores `keywords`: the lower-cased,
accent-folded words of its title and summary (and the first words of its description), each
word's prefixes of 3+ letters for the title, stop words dropped, at most 40. A search asks
`keywords array-contains <the longest word typed>` (with `visibility == public`, newest first) and
filters the page by the other words on the device. Firestore allows one `array-contains` per
query, and prefixes make typing-as-you-go work without a search service. D's `Keywords` builds
both sides with one function.

### Creator recognition

Computed from the author's public labs (a bounded query, ≤ 50 labs per author): labs published,
learners reached (sum of `completers`), saves, likes. Achievements reward help, not volume:
first lab approved; 10, 50 and 200 learners completed your labs; 25 saves. Unlocking writes the
author's own activity entry (dedup id) when their app notices.

### Moderation

`moderation/{id}` `{labId, version, adminId, outcome: 'approved' | 'rejected' | 'restricted',
reason: code, at}`, admins only. Approval commit: lab `status 'published'`, `approvedVersion`,
`publishedAt` (first time), `visibility 'public'` if the author asked for public, the log entry,
and (first approval of this lab) the author's contribution reward: ledger + profile XP (admins may
write those for `source 'contribution'` only) + an activity entry `publication_approved`.
Reasons are codes (`inappropriate`, `harassment`, `personal_info`, `promotion`, `harmful`,
`misleading_science`, `broken`), worded by strings.

### Lab Studio integration

Save private (exists) → share unlisted (creates the community lab and version 1 with
`visibility 'unlisted'`, gives the `/lab/{id}` link) → submit for publication (`public` wanted,
`pending_moderation`) → update (new version) → publication status → withdraw. "Challenge a friend"
from an eligible lab: a friendly challenge (scope `custom`, one lab, its current version).
No remixing, no second lab format.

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
2. Leagues: for each league I own, transfer ownership to the longest-standing member, or close
   and delete it if I'm alone; then delete my memberships (`memberCount − 1`).
3. Challenges: withdraw unfinished attempts; cancel open challenges where I'm the only participant.
   Finished results stay: they hold only my uid, shown as "Former learner".
4. Community labs: every lab of mine → `withdrawn`, `private` (no consent remains to keep
   publishing; old challenge references become unplayable, which their screens explain). My
   likes and saves are removed with their counters (likes found by a collection-group query on
   `uid`). `learners` entries stay: anonymous counts.
5. Private data: `users/{uid}/**`, `progress/{uid}/**`, `limits/{uid}/**`, `profiles/{uid}`,
   `usernames/{mine}` (the username becomes free).
6. `accounts/{uid}.status → 'deleted'` (kept as a tombstone with no personal data).
7. Firebase Auth `accounts:delete` (E adds `deleteAccount` to `AuthRepository`; Firebase may ask
   for a recent sign-in, `CREDENTIAL_TOO_OLD_LOGIN_AGAIN`, so the screen asks for the password).
If the app stops midway, the next launch sees `deleting` and continues. No email is stored
anywhere in Firestore, so nothing remains to anonymise.

### Share links and deep links

| Route | Opens |
|---|---|
| `https://wanadolabs.web.app/c/{token}` | a challenge invitation |
| `https://wanadolabs.web.app/l/{token}` | a league invitation |
| `https://wanadolabs.web.app/lab/{labId}` | a community lab (public or unlisted) |

No emails, uids or other ids in links beyond the resource's own random id or token.

- Hosting: rewrites `/c/**`, `/l/**`, `/lab/**` → `/index.html`; the web app reads the path at
  start and navigates.
- Android App Links: `firebase/public/.well-known/assetlinks.json` with package
  `com.alajemba.wanadolabs` and the SHA-256 fingerprints of the signing certificates (release
  and debug: **unresolved**, see section 13); an `intent-filter android:autoVerify="true"` for
  `https://wanadolabs.web.app` with those path prefixes.
- iOS Universal Links: `firebase/public/.well-known/apple-app-site-association` (served as
  `application/json`, no redirect) with `applinks.details[].appIDs = ["{TEAM_ID}.{bundle id}"]`
  and the three paths; the Associated Domains entitlement `applinks:wanadolabs.web.app`. The
  bundle id is `com.alajemba.wanadolabs.WanaDoLabs{TEAM_ID}` and `TEAM_ID` is empty in
  `Config.xcconfig` (**unresolved**).
- `firebase.json` currently ignores `**/.*`, which would drop `.well-known`; E narrows the ignore
  list and adds the JSON content-type header. `tools/deploy_site.sh` must copy `.well-known` into
  `firebase/build/site`.
- Pending invitation through sign-in: the parsed `ShareLink` (`Challenge(token)`,
  `League(token)`, `Lab(id)`) is kept in PreferencesManager under one key until it is used; after
  sign-in and the optional identity setup the app opens it. Signed-out learners can already read
  the invitation preview and an unlisted lab's card.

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
| `communityLabs.stats.starters`, `completers` | learner entry created / completed |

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
- The rules are compiled with `firebase deploy --only firestore --dry-run`; they are not exercised
  in the emulator in this project's tests.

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
| `communityLabs` | `visibility`, `workshop`, `publishedAt` ↓ | by workshop |
| `communityLabs` | `visibility`, `stats.likes` ↓ | popular |
| `communityLabs` | `visibility`, `workshop`, `stats.likes` ↓ | popular by workshop |
| `communityLabs` | `visibility`, `keywords` (contains), `publishedAt` ↓ | search |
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

- **Android App Links**: SHA-256 fingerprints of the release and debug signing certificates for
  `assetlinks.json` (`keytool -list -v -keystore …`). Until set, links open the website.
- **iOS Universal Links**: the Apple Team ID (empty `TEAM_ID` in
  `iosApp/Configuration/Config.xcconfig`), which also completes the bundle id; the Associated
  Domains capability on that team.
- **Moderators**: at least one `admins/{uid}` document, created by hand in the Firebase console.
  Until then public publishing stays pending (reviewed-only); private and unlisted sharing work.
- **Deploying rules and indexes**: `cd firebase && firebase deploy --only firestore`. Composite
  indexes take minutes to build; queries fail with `MISSING_INDEX` until they are ready.
- **Push notifications**: none (no messaging set up); activity is in-app only.
- **Free-plan quotas**: 50k reads / 20k writes a day; heavy use pauses Firestore until the next day.
