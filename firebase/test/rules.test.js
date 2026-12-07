// Tests for firebase/firestore.rules, run in the Firestore emulator (./run.sh starts one).
// Each commit is written the way the Kotlin app writes it (data/challenge/ChallengeWrites.kt,
// data/progression/CompletionSender.kt, data/league/LeagueRoundRepositoryImpl.kt,
// data/community/PublishingRepositoryImpl.kt and ModerationRepositoryImpl.kt), because many
// rules read the whole commit with getAfter/existsAfter.

const fs = require('node:fs');
const path = require('node:path');
const crypto = require('node:crypto');
const {
  initializeTestEnvironment,
  assertSucceeds,
  assertFails,
} = require('@firebase/rules-unit-testing');
const {
  doc,
  setDoc,
  updateDoc,
  writeBatch,
  serverTimestamp,
  increment,
  arrayUnion,
  setLogLevel,
} = require('firebase/firestore');

const PROJECT_ID = 'demo-wanadolabs';

function emulatorHost() {
  const value = process.env.FIRESTORE_EMULATOR_HOST || '127.0.0.1:8181';
  const colon = value.lastIndexOf(':');
  return { host: value.slice(0, colon), port: Number(value.slice(colon + 1)) };
}

// Ids in the app's shapes: 20 URL-safe characters for documents, 22 for invitation tokens.
const id20 = (seed) => (seed + 'x'.repeat(20)).slice(0, 20);
const token22 = (seed) => (seed + 'T'.repeat(22)).slice(0, 22);

const ALICE = 'alice';
const BOB = 'bob';
const CAROL = 'carol';
const MOD = 'moderator1';

const DAY_MS = 86400000;

let testEnv;

// ---- Seeding (rules off) --------------------------------------------------------------------

async function seed(writer) {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await writer(context.firestore());
  });
}

async function seedDocs(entries) {
  await seed(async (db) => {
    for (const [docPath, data] of entries) await setDoc(doc(db, docPath), data);
  });
}

// An active account with a profile and its username, as identity setup leaves them.
function learnerDocs(uid, displayName) {
  return [
    [`accounts/${uid}`, { status: 'active', createdAt: serverTimestamp() }],
    [`profiles/${uid}`, {
      username: uid,
      displayName,
      avatarId: 'puff-puff',
      xp: 0,
      createdAt: serverTimestamp(),
    }],
    [`usernames/${uid}`, { uid, createdAt: serverTimestamp() }],
  ];
}

function db(uid) {
  return testEnv.authenticatedContext(uid).firestore();
}

// ---- Shapes ----------------------------------------------------------------------------------

function officialLabs(ids) {
  return ids.map((id) => ({ id, version: 1 }));
}

function sequence(scope, ids) {
  return { scope, difficulty: 2, labs: officialLabs(ids), seed: 42 };
}

const THEMES = { electronics: 'circuit-sprint', hardware: 'operation-overheat', mixed: 'science-gauntlet' };

const P1_LABS = ['electronics/p1/01', 'electronics/p1/02', 'electronics/p1/03'];

// challenges/{cid} as ChallengeDocument stores it.
function challengeDoc(overrides = {}) {
  const seq = overrides.sequence || sequence('electronics', P1_LABS);
  return {
    creatorId: ALICE,
    kind: 'ranked',
    sequence: seq,
    theme: THEMES[seq.scope],
    maxParticipants: 4,
    participantCount: 1,
    finishedCount: 0,
    withdrawnCount: 0,
    status: 'open',
    createdAt: serverTimestamp(),
    ...overrides,
  };
}

// An attempt (AttemptDocument); `invitation` is omitted for the creator, as the app omits nulls.
function attemptDoc(uid, overrides = {}) {
  return {
    uid,
    state: 'joined',
    stars: [],
    totalStars: 0,
    completedLabs: 0,
    joinedAt: serverTimestamp(),
    ...overrides,
  };
}

function playingAttempt(uid, stars, overrides = {}) {
  return attemptDoc(uid, {
    state: 'playing',
    startedAt: serverTimestamp(),
    stars,
    totalStars: stars.reduce((a, b) => a + b, 0),
    completedLabs: stars.length,
    ...overrides,
  });
}

function challengePreview(challenge) {
  return {
    theme: challenge.theme,
    scope: challenge.sequence.scope,
    kind: challenge.kind,
    labCount: challenge.sequence.labs.length,
    difficulty: challenge.sequence.difficulty,
  };
}

// The calendar day the rules' dayOf() gives for now at UTC offset 0.
function todayUtc() {
  return Math.floor(Date.now() / DAY_MS);
}

// Keeps a test from straddling midnight UTC, where the day computed here and request.time differ.
async function awayFromMidnight() {
  const left = DAY_MS - (Date.now() % DAY_MS);
  if (left < 5000) await new Promise((resolve) => setTimeout(resolve, left + 1000));
}

// ---- Lifecycle -------------------------------------------------------------------------------

before(async () => {
  setLogLevel('error');
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      ...emulatorHost(),
      rules: fs.readFileSync(path.join(__dirname, '..', 'firestore.rules'), 'utf8'),
    },
  });
});

beforeEach(async () => {
  await testEnv.clearFirestore();
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

// =============================================================================================
// 1. Challenge results ("0c")
// =============================================================================================

describe('challenge results (0c)', () => {
  const CID = id20('chalResults');

  async function seedChallenge(bobAttempt) {
    await seedDocs([
      ...learnerDocs(ALICE, 'Alice'),
      ...learnerDocs(BOB, 'Bob'),
      [`challenges/${CID}`, challengeDoc({ participantCount: 2 })],
      [`challenges/${CID}/attempts/${ALICE}`, attemptDoc(ALICE)],
      [`challenges/${CID}/attempts/${BOB}`, bobAttempt],
    ]);
  }

  // ChallengeWrites.result: the attempt merged with AttemptResultFields.
  function result(uid, stars, state = 'playing') {
    return setDoc(
      doc(db(uid), `challenges/${CID}/attempts/${uid}`),
      { stars, totalStars: stars.reduce((a, b) => a + b, 0), completedLabs: stars.length, state },
      { merge: true },
    );
  }

  it('accepts the first lab result: stars [] -> [3]', async () => {
    await seedChallenge(playingAttempt(BOB, []));
    await assertSucceeds(result(BOB, [3]));
  });

  it('accepts the second result after the first', async () => {
    await seedChallenge(playingAttempt(BOB, []));
    await assertSucceeds(result(BOB, [3]));
    await assertSucceeds(result(BOB, [3, 2]));
  });

  it('refuses a 4-star result', async () => {
    await seedChallenge(playingAttempt(BOB, []));
    await assertFails(result(BOB, [4]));
  });

  it('refuses two results at once (skipping a lab)', async () => {
    await seedChallenge(playingAttempt(BOB, []));
    await assertFails(result(BOB, [3, 2]));
  });

  it('refuses rewriting an earlier result', async () => {
    await seedChallenge(playingAttempt(BOB, [1]));
    await assertFails(result(BOB, [3, 2]));
  });

  it('refuses a totalStars that does not add up', async () => {
    await seedChallenge(playingAttempt(BOB, []));
    await assertFails(setDoc(
      doc(db(BOB), `challenges/${CID}/attempts/${BOB}`),
      { stars: [2], totalStars: 3, completedLabs: 1, state: 'playing' },
      { merge: true },
    ));
  });

  it('accepts the last result finishing the attempt with finishedCount +1 in one batch', async () => {
    await seedChallenge(playingAttempt(BOB, [3, 2]));
    const bob = db(BOB);
    const batch = writeBatch(bob);
    batch.set(
      doc(bob, `challenges/${CID}/attempts/${BOB}`),
      { stars: [3, 2, 1], totalStars: 6, completedLabs: 3, state: 'finished', finishedAt: serverTimestamp() },
      { merge: true },
    );
    batch.update(doc(bob, `challenges/${CID}`), { finishedCount: increment(1) });
    await assertSucceeds(batch.commit());
  });

  it('refuses the last result without finishedCount +1', async () => {
    await seedChallenge(playingAttempt(BOB, [3, 2]));
    await assertFails(setDoc(
      doc(db(BOB), `challenges/${CID}/attempts/${BOB}`),
      { stars: [3, 2, 1], totalStars: 6, completedLabs: 3, state: 'finished', finishedAt: serverTimestamp() },
      { merge: true },
    ));
  });

  it('refuses the last result left in state playing', async () => {
    await seedChallenge(playingAttempt(BOB, [3, 2]));
    await assertFails(result(BOB, [3, 2, 1], 'playing'));
  });
});

// =============================================================================================
// 2. Lab completion with the streak day ("0d")
// =============================================================================================

describe('lab completion and streak day (0d)', () => {
  const LAB_ID = 'electronics/p1/01';
  const LAB_KEY = 'electronics~p1~01';
  const REWARD_ID = `lab~${LAB_KEY}~3`;

  async function seedProgress(today) {
    await seedDocs([
      ...learnerDocs(ALICE, 'Alice'),
      [`progress/${ALICE}`, {
        utcOffsetMinutes: 0,
        offsetChangedAt: serverTimestamp(),
        streak: { current: 2, longest: 5, lastDay: today - 1 },
      }],
    ]);
  }

  // ProgressWrites.countDay: today's day document and the streak moved on.
  function addCountDay(batch, alice, dayId, today) {
    batch.set(doc(alice, `progress/${ALICE}/days/${dayId}`), { createdAt: serverTimestamp() });
    batch.set(
      doc(alice, `progress/${ALICE}`),
      { streak: { current: 3, longest: 5, lastDay: today } },
      { merge: true },
    );
  }

  // CompletionSender.send for a first 3-star completion of an official lab finished today:
  // the lab's stars, the reward with the profile's XP, and the streak day.
  function completionBatch(alice, dayId, today) {
    const batch = writeBatch(alice);
    batch.set(doc(alice, `progress/${ALICE}/labs/${LAB_KEY}`), {
      labId: LAB_ID,
      version: 1,
      stars: 3,
      kind: 'official',
      firstCompletedAt: serverTimestamp(),
      lastCompletedAt: serverTimestamp(),
    });
    batch.set(doc(alice, `progress/${ALICE}/rewards/${REWARD_ID}`), {
      source: 'lab',
      entityId: LAB_KEY,
      xp: 30,
      createdAt: serverTimestamp(),
    });
    batch.set(
      doc(alice, `profiles/${ALICE}`),
      { lastRewardId: REWARD_ID, xp: increment(30) },
      { merge: true },
    );
    addCountDay(batch, alice, dayId, today);
    return batch;
  }

  it('accepts the completion commit with an int day id', async () => {
    await awayFromMidnight();
    const today = todayUtc();
    await seedProgress(today);
    const alice = db(ALICE);
    await assertSucceeds(completionBatch(alice, String(today), today).commit());
  });

  it("refuses the completion commit with a day id like '20793.0'", async () => {
    await awayFromMidnight();
    const today = todayUtc();
    await seedProgress(today);
    const alice = db(ALICE);
    await assertFails(completionBatch(alice, `${today}.0`, today).commit());
  });

  it('accepts the streak-only commit (countToday) with an int day id', async () => {
    await awayFromMidnight();
    const today = todayUtc();
    await seedProgress(today);
    const alice = db(ALICE);
    const batch = writeBatch(alice);
    addCountDay(batch, alice, String(today), today);
    await assertSucceeds(batch.commit());
  });

  it("refuses the streak-only commit with a day id like '20793.0'", async () => {
    await awayFromMidnight();
    const today = todayUtc();
    await seedProgress(today);
    const alice = db(ALICE);
    const batch = writeBatch(alice);
    addCountDay(batch, alice, `${today}.0`, today);
    await assertFails(batch.commit());
  });

  it('refuses the streak step without its day document', async () => {
    await awayFromMidnight();
    const today = todayUtc();
    await seedProgress(today);
    await assertFails(setDoc(
      doc(db(ALICE), `progress/${ALICE}`),
      { streak: { current: 3, longest: 5, lastDay: today } },
      { merge: true },
    ));
  });
});

// =============================================================================================
// 3 and 4. Joining by link, leaving, cancelling; blocks
// =============================================================================================

describe('challenge join, withdraw and cancel', () => {
  const CID = id20('chalJoin');
  const TOKEN = token22('linkToken');

  function seedLinkedChallenge(extra = []) {
    const challenge = challengeDoc();
    return seedDocs([
      ...learnerDocs(ALICE, 'Alice'),
      ...learnerDocs(BOB, 'Bob'),
      ...learnerDocs(CAROL, 'Carol'),
      [`challenges/${CID}`, challenge],
      [`challenges/${CID}/attempts/${ALICE}`, attemptDoc(ALICE)],
      [`challengeInvitations/${TOKEN}`, {
        challengeId: CID,
        inviterId: ALICE,
        state: 'active',
        maxUses: 3,
        uses: 0,
        preview: challengePreview(challenge),
        createdAt: serverTimestamp(),
      }],
      ...extra,
    ]);
  }

  // ChallengeInvitationRepositoryImpl.accept: useInvitation, join, countJoin in one commit.
  function joinByLink(uid) {
    const learner = db(uid);
    const batch = writeBatch(learner);
    batch.update(doc(learner, `challengeInvitations/${TOKEN}`), { uses: increment(1) });
    batch.set(
      doc(learner, `challenges/${CID}/attempts/${uid}`),
      attemptDoc(uid, { invitation: TOKEN }),
    );
    batch.update(doc(learner, `challenges/${CID}`), { participantCount: increment(1) });
    return batch.commit();
  }

  it('accepts joining by link invitation (uses +1, attempt, participantCount +1)', async () => {
    await seedLinkedChallenge();
    await assertSucceeds(joinByLink(BOB));
  });

  it('refuses joining without counting the participant', async () => {
    await seedLinkedChallenge();
    const bob = db(BOB);
    const batch = writeBatch(bob);
    batch.update(doc(bob, `challengeInvitations/${TOKEN}`), { uses: increment(1) });
    batch.set(doc(bob, `challenges/${CID}/attempts/${BOB}`), attemptDoc(BOB, { invitation: TOKEN }));
    await assertFails(batch.commit());
  });

  it('accepts withdrawing (attempt withdrawn, withdrawnCount +1)', async () => {
    await seedLinkedChallenge([
      [`challenges/${CID}`, challengeDoc({ participantCount: 2 })],
      [`challenges/${CID}/attempts/${BOB}`, playingAttempt(BOB, [2], { invitation: TOKEN })],
    ]);
    const bob = db(BOB);
    const batch = writeBatch(bob);
    batch.set(doc(bob, `challenges/${CID}/attempts/${BOB}`), { state: 'withdrawn' }, { merge: true });
    batch.update(doc(bob, `challenges/${CID}`), { withdrawnCount: increment(1) });
    await assertSucceeds(batch.commit());
  });

  it('accepts the creator cancelling before anyone finished', async () => {
    await seedLinkedChallenge();
    await assertSucceeds(setDoc(
      doc(db(ALICE), `challenges/${CID}`), { status: 'cancelled' }, { merge: true },
    ));
  });

  it('refuses the creator cancelling once someone finished', async () => {
    await seedLinkedChallenge([
      [`challenges/${CID}`, challengeDoc({ participantCount: 2, finishedCount: 1 })],
    ]);
    await assertFails(setDoc(
      doc(db(ALICE), `challenges/${CID}`), { status: 'cancelled' }, { merge: true },
    ));
  });

  it('refuses a participant cancelling a challenge they did not create', async () => {
    await seedLinkedChallenge();
    await assertFails(updateDoc(doc(db(BOB), `challenges/${CID}`), { status: 'cancelled' }));
  });

  describe('blocks', () => {
    const blockDoc = () => ({ createdAt: serverTimestamp() });

    it('refuses the join when the creator has blocked the joiner', async () => {
      await seedLinkedChallenge([[`users/${ALICE}/blocks/${BOB}`, blockDoc()]]);
      await assertFails(joinByLink(BOB));
    });

    it('refuses the join when the joiner has blocked the creator', async () => {
      await seedLinkedChallenge([[`users/${BOB}/blocks/${ALICE}`, blockDoc()]]);
      await assertFails(joinByLink(BOB));
    });

    it('accepts the join when neither has blocked the other', async () => {
      // A block between the creator and someone else changes nothing for the joiner.
      await seedLinkedChallenge([[`users/${ALICE}/blocks/${CAROL}`, blockDoc()]]);
      await assertSucceeds(joinByLink(BOB));
    });
  });
});

// =============================================================================================
// 5. League round results
// =============================================================================================

describe('league round results', () => {
  const LID = id20('leagueVolt');
  const RID = id20('roundOne');
  const POINTS_ID = `${RID}~${BOB}`;

  function leagueDoc(overrides = {}) {
    return {
      name: 'Volt Club',
      description: 'Weekly circuits',
      emblemId: 'league-bolt',
      ownerId: ALICE,
      createdAt: serverTimestamp(),
      memberLimit: 10,
      memberCount: 2,
      memberChangeId: BOB,
      status: 'active',
      roundCount: 1,
      activeRoundId: RID,
      ...overrides,
    };
  }

  function memberDoc(uid, role) {
    return { uid, role, joinedAt: serverTimestamp(), points: 0 };
  }

  function roundDoc(overrides = {}) {
    return {
      number: 1,
      sequence: sequence('electronics', P1_LABS),
      eligible: [ALICE, BOB],
      participantCount: 1,
      finishedCount: 0,
      openedAt: serverTimestamp(),
      ...overrides,
    };
  }

  function seedLeague(extra) {
    return seedDocs([
      ...learnerDocs(ALICE, 'Alice'),
      ...learnerDocs(BOB, 'Bob'),
      [`leagues/${LID}`, leagueDoc()],
      [`leagues/${LID}/members/${ALICE}`, memberDoc(ALICE, 'owner')],
      [`leagues/${LID}/members/${BOB}`, memberDoc(BOB, 'member')],
      [`leagues/${LID}/rounds/${RID}`, roundDoc()],
      ...extra,
    ]);
  }

  const attemptPath = `leagues/${LID}/rounds/${RID}/attempts/${BOB}`;

  it('accepts entering a round (attempt + participantCount +1)', async () => {
    await seedLeague([[`leagues/${LID}/rounds/${RID}`, roundDoc({ participantCount: 0 })]]);
    const bob = db(BOB);
    const batch = writeBatch(bob);
    batch.set(doc(bob, attemptPath), attemptDoc(BOB));
    batch.update(doc(bob, `leagues/${LID}/rounds/${RID}`), { participantCount: increment(1) });
    await assertSucceeds(batch.commit());
  });

  // A member who joined after the round opened adds themselves as they enter.
  const CAROL_ATTEMPT = `leagues/${LID}/rounds/${RID}/attempts/${CAROL}`;
  function lateEntry(uid, eligible) {
    const learner = db(uid);
    const batch = writeBatch(learner);
    batch.set(doc(learner, `leagues/${LID}/rounds/${RID}/attempts/${uid}`), attemptDoc(uid));
    batch.update(doc(learner, `leagues/${LID}/rounds/${RID}`), {
      participantCount: increment(1),
      eligible,
    });
    return batch.commit();
  }

  it('accepts a later member entering an open round', async () => {
    await seedLeague([
      ...learnerDocs(CAROL, 'Carol'),
      [`leagues/${LID}`, leagueDoc({ memberCount: 3 })],
      [`leagues/${LID}/members/${CAROL}`, memberDoc(CAROL, 'member')],
    ]);
    await assertSucceeds(lateEntry(CAROL, arrayUnion(CAROL)));
  });

  it('refuses a non-member adding themselves to a round', async () => {
    await seedLeague([...learnerDocs(CAROL, 'Carol')]);
    await assertFails(lateEntry(CAROL, arrayUnion(CAROL)));
  });

  it('refuses a later member adding someone else to a round', async () => {
    await seedLeague([
      ...learnerDocs(CAROL, 'Carol'),
      [`leagues/${LID}`, leagueDoc({ memberCount: 3 })],
      [`leagues/${LID}/members/${CAROL}`, memberDoc(CAROL, 'member')],
    ]);
    await assertFails(lateEntry(CAROL, [ALICE, BOB, CAROL, 'someoneElse0000000000']));
  });

  it('refuses a later member entering a round that has ended', async () => {
    await seedLeague([
      ...learnerDocs(CAROL, 'Carol'),
      [`leagues/${LID}`, leagueDoc({ memberCount: 3 })],
      [`leagues/${LID}/members/${CAROL}`, memberDoc(CAROL, 'member')],
      [`leagues/${LID}/rounds/${RID}`, roundDoc({ finishedCount: 2 })],
    ]);
    await assertFails(lateEntry(CAROL, arrayUnion(CAROL)));
  });

  it('accepts a member recording a round result', async () => {
    await seedLeague([[attemptPath, playingAttempt(BOB, [])]]);
    await assertSucceeds(setDoc(
      doc(db(BOB), attemptPath),
      { stars: [2], totalStars: 2, completedLabs: 1, state: 'playing' },
      { merge: true },
    ));
  });

  // LeagueRoundRepositoryImpl.resultWrites for the finishing lab: four writes.
  function finishBatch(points, { withPoints = true } = {}) {
    const bob = db(BOB);
    const batch = writeBatch(bob);
    batch.set(
      doc(bob, attemptPath),
      { stars: [3, 2, 1], totalStars: 6, completedLabs: 3, state: 'finished', finishedAt: serverTimestamp() },
      { merge: true },
    );
    batch.update(doc(bob, `leagues/${LID}/rounds/${RID}`), { finishedCount: increment(1) });
    if (withPoints) {
      batch.set(doc(bob, `leagues/${LID}/points/${POINTS_ID}`), {
        uid: BOB, roundId: RID, points, createdAt: serverTimestamp(),
      });
      batch.set(
        doc(bob, `leagues/${LID}/members/${BOB}`),
        { lastPointsId: POINTS_ID, points: increment(points) },
        { merge: true },
      );
    }
    return batch.commit();
  }

  it('accepts the finishing result with finishedCount, points record and member total', async () => {
    await seedLeague([[attemptPath, playingAttempt(BOB, [3, 2])]]);
    // leagueFinishPoints() 5 + 1 per star * 6 stars.
    await assertSucceeds(finishBatch(11));
  });

  it('refuses the finishing result without the points record', async () => {
    await seedLeague([[attemptPath, playingAttempt(BOB, [3, 2])]]);
    await assertFails(finishBatch(11, { withPoints: false }));
  });

  it('refuses points that do not match the stars', async () => {
    await seedLeague([[attemptPath, playingAttempt(BOB, [3, 2])]]);
    await assertFails(finishBatch(12));
  });
});

// =============================================================================================
// 6. Community publishing
// =============================================================================================

describe('community publishing', () => {
  const LAB = id20('communityLab');
  const SOURCE = 'srcLab01';
  const SPEC = JSON.stringify({ title: 'Blink an LED', steps: [{ id: 1 }] });
  const CHECKSUM = crypto.createHash('sha256').update(SPEC, 'utf8').digest('hex');
  const LISTING = {
    title: 'Blink an LED',
    summary: 'Make an LED blink with a resistor.',
    objectives: ['Wire the LED'],
    workshop: 'electronics',
    difficulty: 2,
    estimatedMinutes: 10,
    stepCount: 5,
    engineVersion: 1,
    artworkId: 'circuit',
    keywords: ['led'],
  };
  const STATS = { likes: 0, saves: 0, opens: 0, starts: 0, learners: 0, completers: 0 };

  const privateLab = {
    title: 'Blink an LED',
    field: 'electronics',
    activity: 'build',
    json: SPEC,
    updatedAt: 1700000000000,
  };

  function labDoc(overrides = {}) {
    return {
      authorId: ALICE,
      sourceLabId: SOURCE,
      listing: LISTING,
      version: 1,
      checksum: CHECKSUM,
      status: 'pending_moderation',
      visibility: 'unlisted',
      stats: STATS,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
      ...overrides,
    };
  }

  const versionDoc = () => ({
    listing: LISTING, spec: SPEC, checksum: CHECKSUM, solutionRuns: 1, createdAt: serverTimestamp(),
  });

  function seedPublished() {
    return seedDocs([
      ...learnerDocs(ALICE, 'Alice'),
      ...learnerDocs(BOB, 'Bob'),
      [`admins/${MOD}`, {}],
      [`users/${ALICE}/labs/${SOURCE}`, { ...privateLab, communityLabId: LAB }],
      [`communityLabs/${LAB}`, labDoc()],
      [`communityLabs/${LAB}/versions/1`, versionDoc()],
    ]);
  }

  // ModerationRepositoryImpl.approve for a first approval: the log entry, the lab, and the
  // author's contribution reward with their XP.
  function approvalBatch(uid, reward = true) {
    const store = db(uid);
    const entryId = id20('moderationEntry');
    const batch = writeBatch(store);
    batch.set(doc(store, `moderation/${entryId}`), {
      labId: LAB, version: 1, adminId: uid, outcome: 'approved', at: serverTimestamp(),
    });
    batch.set(doc(store, `communityLabs/${LAB}`), {
      listing: LISTING,
      status: 'published',
      visibility: 'public',
      approvedVersion: 1,
      moderation: { entryId, outcome: 'approved' },
      updatedAt: serverTimestamp(),
      moderatedAt: serverTimestamp(),
      publishedAt: serverTimestamp(),
    }, { merge: true });
    if (!reward) return batch.commit();
    const rewardId = `contribution~${LAB}`;
    batch.set(doc(store, `progress/${ALICE}/rewards/${rewardId}`), {
      source: 'contribution', entityId: LAB, xp: 50, createdAt: serverTimestamp(),
    });
    batch.set(doc(store, `profiles/${ALICE}`), { lastRewardId: rewardId, xp: increment(50) }, { merge: true });
    return batch.commit();
  }

  it('accepts an active learner sharing a lab (link, lab, version 1, rate count)', async () => {
    await seedDocs([
      ...learnerDocs(ALICE, 'Alice'),
      [`users/${ALICE}/labs/${SOURCE}`, privateLab],
    ]);
    const alice = db(ALICE);
    const batch = writeBatch(alice);
    batch.set(doc(alice, `users/${ALICE}/labs/${SOURCE}`), { communityLabId: LAB }, { merge: true });
    batch.set(doc(alice, `communityLabs/${LAB}`), labDoc());
    batch.set(doc(alice, `communityLabs/${LAB}/versions/1`), versionDoc());
    batch.set(doc(alice, `limits/${ALICE}/actions/labVersion`), { count: 1, start: serverTimestamp() });
    await assertSucceeds(batch.commit());
  });

  it('refuses sharing without counting the version in the rate limit', async () => {
    await seedDocs([
      ...learnerDocs(ALICE, 'Alice'),
      [`users/${ALICE}/labs/${SOURCE}`, privateLab],
    ]);
    const alice = db(ALICE);
    const batch = writeBatch(alice);
    batch.set(doc(alice, `users/${ALICE}/labs/${SOURCE}`), { communityLabId: LAB }, { merge: true });
    batch.set(doc(alice, `communityLabs/${LAB}`), labDoc());
    batch.set(doc(alice, `communityLabs/${LAB}/versions/1`), versionDoc());
    await assertFails(batch.commit());
  });

  it('refuses another learner editing the listing', async () => {
    await seedPublished();
    await assertFails(setDoc(
      doc(db(BOB), `communityLabs/${LAB}`),
      { listing: { ...LISTING, title: 'Hijacked lab' }, updatedAt: serverTimestamp() },
      { merge: true },
    ));
  });

  it('refuses another learner withdrawing the lab', async () => {
    await seedPublished();
    await assertFails(setDoc(
      doc(db(BOB), `communityLabs/${LAB}`),
      { status: 'withdrawn', visibility: 'private', updatedAt: serverTimestamp() },
      { merge: true },
    ));
  });

  it('refuses a non-moderator approving a lab', async () => {
    await seedPublished();
    await assertFails(approvalBatch(BOB));
  });

  it('refuses the author approving their own lab', async () => {
    await seedPublished();
    await assertFails(approvalBatch(ALICE));
  });

  // While autoPublish() is on (the contest), an author lists their own lab, without the reward.
  it('accepts the author approving their own lab without the reward (autoPublish)', async () => {
    await seedPublished();
    await assertSucceeds(approvalBatch(ALICE, false));
  });

  it('refuses another learner approving the lab without the reward', async () => {
    await seedPublished();
    await assertFails(approvalBatch(BOB, false));
  });

  it('accepts a moderator approving it (control)', async () => {
    await seedPublished();
    await assertSucceeds(approvalBatch(MOD));
  });
});

// =============================================================================================
// 7. Chapter 0 labs are refused in ranked challenges and league rounds
// =============================================================================================

describe('chapter 0 lab ids', () => {
  const CID = id20('chalNew');

  // ChallengeRepositoryImpl.create: the challenge, its creator's attempt, the rate count.
  function createChallenge(seq) {
    const alice = db(ALICE);
    const batch = writeBatch(alice);
    batch.set(doc(alice, `challenges/${CID}`), challengeDoc({ sequence: seq }));
    batch.set(doc(alice, `challenges/${CID}/attempts/${ALICE}`), attemptDoc(ALICE));
    batch.set(doc(alice, `limits/${ALICE}/actions/challenge`), { count: 1, start: serverTimestamp() });
    return batch.commit();
  }

  describe('ranked challenges', () => {
    beforeEach(async () => {
      await seedDocs(learnerDocs(ALICE, 'Alice'));
    });

    it('accepts a ranked challenge of p1 labs', async () => {
      await assertSucceeds(createChallenge(sequence('electronics', P1_LABS)));
    });

    it("refuses a ranked challenge including 'electronics/p0/01'", async () => {
      await assertFails(createChallenge(
        sequence('electronics', ['electronics/p0/01', 'electronics/p1/02', 'electronics/p1/03'])));
    });

    it('accepts a mixed ranked challenge of p1 labs', async () => {
      await assertSucceeds(createChallenge(
        sequence('mixed', ['electronics/p1/01', 'hardware/p1/02', 'hardware/p1/03'])));
    });

    it("refuses a mixed ranked challenge including 'hardware/p0/02'", async () => {
      await assertFails(createChallenge(
        sequence('mixed', ['electronics/p1/01', 'hardware/p0/02', 'hardware/p1/03'])));
    });
  });

  describe('league rounds', () => {
    const LID = id20('leagueRounds');
    const RID = id20('roundNew');

    beforeEach(async () => {
      await seedDocs([
        ...learnerDocs(ALICE, 'Alice'),
        ...learnerDocs(BOB, 'Bob'),
        [`leagues/${LID}`, {
          name: 'Volt Club',
          description: '',
          emblemId: 'league-bolt',
          ownerId: ALICE,
          createdAt: serverTimestamp(),
          memberLimit: 10,
          memberCount: 2,
          memberChangeId: BOB,
          status: 'active',
          roundCount: 0,
        }],
        [`leagues/${LID}/members/${ALICE}`, { uid: ALICE, role: 'owner', joinedAt: serverTimestamp(), points: 0 }],
        [`leagues/${LID}/members/${BOB}`, { uid: BOB, role: 'member', joinedAt: serverTimestamp(), points: 0 }],
      ]);
    });

    // LeagueRoundRepositoryImpl.openRound: the round and the league moved to it.
    function openRound(seq) {
      const alice = db(ALICE);
      const batch = writeBatch(alice);
      batch.set(doc(alice, `leagues/${LID}/rounds/${RID}`), {
        number: 1,
        sequence: seq,
        eligible: [ALICE, BOB],
        participantCount: 0,
        finishedCount: 0,
        openedAt: serverTimestamp(),
      });
      batch.set(
        doc(alice, `leagues/${LID}`),
        { activeRoundId: RID, roundCount: increment(1) },
        { merge: true },
      );
      return batch.commit();
    }

    it('accepts a round of p1 labs', async () => {
      await assertSucceeds(openRound(sequence('electronics', P1_LABS)));
    });

    it("refuses a round including 'electronics/p0/01'", async () => {
      await assertFails(openRound(
        sequence('electronics', ['electronics/p0/01', 'electronics/p1/02', 'electronics/p1/03'])));
    });

    it("refuses a mixed round including 'hardware/p0/02'", async () => {
      await assertFails(openRound(
        sequence('mixed', ['electronics/p1/01', 'hardware/p0/02', 'hardware/p1/03'])));
    });
  });
});
