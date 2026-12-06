// More rules tests, for the holes the first suite found and the rules changed after it: leaving a
// cancelled or expired challenge, distinct labs in a league round, blocks on every way two
// learners meet, one rematch-preference rule, league invitation previews, friendly challenges of
// official labs, and the league-ownership activity entry. Same setup as rules.test.js.

const fs = require('node:fs');
const path = require('node:path');
const {
  initializeTestEnvironment,
  assertSucceeds,
  assertFails,
} = require('@firebase/rules-unit-testing');
const {
  doc,
  setDoc,
  writeBatch,
  serverTimestamp,
  increment,
  Timestamp,
  setLogLevel,
} = require('firebase/firestore');

const PROJECT_ID = 'demo-wanadolabs';
const ALICE = 'alice';
const BOB = 'bob';
const DAY_MS = 86400000;

const id20 = (seed) => (seed + 'x'.repeat(20)).slice(0, 20);
const token22 = (seed) => (seed + 'T'.repeat(22)).slice(0, 22);

let testEnv;

function emulatorHost() {
  const value = process.env.FIRESTORE_EMULATOR_HOST || '127.0.0.1:8181';
  const colon = value.lastIndexOf(':');
  return { host: value.slice(0, colon), port: Number(value.slice(colon + 1)) };
}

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

async function seedDocs(entries) {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    for (const [docPath, data] of entries) await setDoc(doc(db, docPath), data);
  });
}

function db(uid) {
  return testEnv.authenticatedContext(uid).firestore();
}

function learnerDocs(uid, displayName) {
  return [
    [`accounts/${uid}`, { status: 'active', createdAt: serverTimestamp() }],
    [`profiles/${uid}`, {
      username: uid, displayName, avatarId: 'puff-puff', xp: 0, createdAt: serverTimestamp(),
    }],
    [`usernames/${uid}`, { uid, createdAt: serverTimestamp() }],
  ];
}

const blockDoc = () => ({ createdAt: serverTimestamp() });
const P1_LABS = ['electronics/p1/01', 'electronics/p1/02', 'electronics/p1/03'];

function sequence(scope, ids) {
  return { scope, difficulty: 2, labs: ids.map((id) => ({ id, version: 1 })), seed: 42 };
}

function challengeDoc(overrides = {}) {
  return {
    creatorId: ALICE,
    kind: 'ranked',
    sequence: sequence('electronics', P1_LABS),
    theme: 'circuit-sprint',
    maxParticipants: 4,
    participantCount: 1,
    finishedCount: 0,
    withdrawnCount: 0,
    status: 'open',
    createdAt: serverTimestamp(),
    ...overrides,
  };
}

function attemptDoc(uid, overrides = {}) {
  return {
    uid, state: 'joined', stars: [], totalStars: 0, completedLabs: 0,
    joinedAt: serverTimestamp(), ...overrides,
  };
}

function playing(uid, stars) {
  return attemptDoc(uid, {
    state: 'playing',
    startedAt: serverTimestamp(),
    stars,
    totalStars: stars.reduce((a, b) => a + b, 0),
    completedLabs: stars.length,
  });
}

function previewOf(challenge) {
  return {
    theme: challenge.theme,
    scope: challenge.sequence.scope,
    kind: challenge.kind,
    labCount: challenge.sequence.labs.length,
    difficulty: challenge.sequence.difficulty,
  };
}

// =============================================================================================
// Leaving a challenge that was cancelled or ran out of time
// =============================================================================================

describe('leaving a closed challenge', () => {
  const CID = id20('closedChal');

  function seedWith(challenge) {
    return seedDocs([
      ...learnerDocs(ALICE, 'Alice'),
      ...learnerDocs(BOB, 'Bob'),
      [`challenges/${CID}`, challenge],
      [`challenges/${CID}/attempts/${ALICE}`, attemptDoc(ALICE)],
      [`challenges/${CID}/attempts/${BOB}`, playing(BOB, [2])],
    ]);
  }

  function withdraw() {
    const bob = db(BOB);
    const batch = writeBatch(bob);
    batch.set(doc(bob, `challenges/${CID}/attempts/${BOB}`), { state: 'withdrawn' }, { merge: true });
    batch.update(doc(bob, `challenges/${CID}`), { withdrawnCount: increment(1) });
    return batch.commit();
  }

  it('accepts withdrawing after the creator cancelled', async () => {
    await seedWith(challengeDoc({ participantCount: 2, status: 'cancelled' }));
    await assertSucceeds(withdraw());
  });

  it('accepts withdrawing after the challenge expired', async () => {
    const old = Timestamp.fromMillis(Date.now() - 8 * DAY_MS);
    await seedWith(challengeDoc({ participantCount: 2, createdAt: old }));
    await assertSucceeds(withdraw());
  });

  it('still refuses a result after the challenge was cancelled', async () => {
    await seedWith(challengeDoc({ participantCount: 2, status: 'cancelled' }));
    await assertFails(setDoc(
      doc(db(BOB), `challenges/${CID}/attempts/${BOB}`),
      { stars: [2, 3], totalStars: 5, completedLabs: 2 },
      { merge: true },
    ));
  });
});

// =============================================================================================
// Leagues: shapes shared below
// =============================================================================================

const LID = id20('leagueBlocks');

function leagueDoc(overrides = {}) {
  return {
    name: 'Volt Club',
    description: 'Weekly circuits',
    emblemId: 'league-bolt',
    ownerId: ALICE,
    createdAt: serverTimestamp(),
    memberLimit: 10,
    memberCount: 1,
    memberChangeId: ALICE,
    status: 'active',
    roundCount: 0,
    ...overrides,
  };
}

const ownerMember = () => ({ uid: ALICE, role: 'owner', joinedAt: serverTimestamp(), points: 0 });

// =============================================================================================
// League rounds: distinct labs
// =============================================================================================

describe('league round labs', () => {
  const RID = id20('roundDistinct');

  beforeEach(async () => {
    await seedDocs([
      ...learnerDocs(ALICE, 'Alice'),
      ...learnerDocs(BOB, 'Bob'),
      [`leagues/${LID}`, leagueDoc({ memberCount: 2, memberChangeId: BOB })],
      [`leagues/${LID}/members/${ALICE}`, ownerMember()],
      [`leagues/${LID}/members/${BOB}`, { uid: BOB, role: 'member', joinedAt: serverTimestamp(), points: 0 }],
    ]);
  });

  function openRound(seq) {
    const alice = db(ALICE);
    const batch = writeBatch(alice);
    batch.set(doc(alice, `leagues/${LID}/rounds/${RID}`), {
      number: 1, sequence: seq, eligible: [ALICE, BOB],
      participantCount: 0, finishedCount: 0, openedAt: serverTimestamp(),
    });
    batch.set(doc(alice, `leagues/${LID}`), { activeRoundId: RID, roundCount: increment(1) }, { merge: true });
    return batch.commit();
  }

  it('accepts three different labs', async () => {
    await assertSucceeds(openRound(sequence('electronics', P1_LABS)));
  });

  it('refuses a round that repeats a lab', async () => {
    await assertFails(openRound(sequence('electronics',
      ['electronics/p1/01', 'electronics/p1/01', 'electronics/p1/03'])));
  });

  it('refuses a five-lab round that repeats a lab', async () => {
    await assertFails(openRound(sequence('electronics', [
      'electronics/p1/01', 'electronics/p1/02', 'electronics/p1/03',
      'electronics/p1/04', 'electronics/p1/02',
    ])));
  });
});

// =============================================================================================
// League joins by link: blocks either way
// =============================================================================================

describe('league link joins and blocks', () => {
  const TOKEN = token22('leagueLink');

  function seedLeague(extra = []) {
    return seedDocs([
      ...learnerDocs(ALICE, 'Alice'),
      ...learnerDocs(BOB, 'Bob'),
      [`leagues/${LID}`, leagueDoc()],
      [`leagues/${LID}/members/${ALICE}`, ownerMember()],
      [`leagueInvitations/${TOKEN}`, {
        leagueId: LID, inviterId: ALICE, state: 'active', maxUses: 3, uses: 0,
        preview: { name: 'Volt Club', emblemId: 'league-bolt' }, createdAt: serverTimestamp(),
      }],
      ...extra,
    ]);
  }

  // LeagueInvitationRepositoryImpl.join: invitation use, membership, league count.
  function join() {
    const bob = db(BOB);
    const batch = writeBatch(bob);
    batch.update(doc(bob, `leagueInvitations/${TOKEN}`), { uses: increment(1) });
    batch.set(doc(bob, `leagues/${LID}/members/${BOB}`), {
      uid: BOB, role: 'member', joinedAt: serverTimestamp(), points: 0, invitation: TOKEN,
    });
    batch.set(doc(bob, `leagues/${LID}`), { memberChangeId: BOB, memberCount: increment(1) }, { merge: true });
    return batch.commit();
  }

  it('accepts a join with no block', async () => {
    await seedLeague();
    await assertSucceeds(join());
  });

  it('refuses a join when the owner blocked the joiner', async () => {
    await seedLeague([[`users/${ALICE}/blocks/${BOB}`, blockDoc()]]);
    await assertFails(join());
  });

  it('refuses a join when the joiner blocked the owner', async () => {
    await seedLeague([[`users/${BOB}/blocks/${ALICE}`, blockDoc()]]);
    await assertFails(join());
  });
});

// =============================================================================================
// Direct invitations: blocks either way, and one rematch-preference rule
// =============================================================================================

describe('direct invitations', () => {
  const PREVIOUS = id20('prevChal');
  const CID = id20('rematchChal');

  describe('a rematch invitation', () => {
    function seedRematch(extra = []) {
      const rematch = challengeDoc({ rematchOf: PREVIOUS });
      return seedDocs([
        ...learnerDocs(ALICE, 'Alice'),
        ...learnerDocs(BOB, 'Bob'),
        [`challenges/${PREVIOUS}`, challengeDoc({ participantCount: 2 })],
        [`challenges/${PREVIOUS}/attempts/${ALICE}`, attemptDoc(ALICE)],
        [`challenges/${PREVIOUS}/attempts/${BOB}`, attemptDoc(BOB)],
        [`challenges/${CID}`, rematch],
        [`challenges/${CID}/attempts/${ALICE}`, attemptDoc(ALICE)],
        ...extra,
      ]);
    }

    function invite() {
      const challenge = challengeDoc({ rematchOf: PREVIOUS });
      return setDoc(doc(db(ALICE), `challengeInvitations/${CID}~${BOB}`), {
        challengeId: CID, inviterId: ALICE, recipientId: BOB, state: 'pending',
        maxUses: 1, uses: 0, preview: previewOf(challenge), createdAt: serverTimestamp(),
      });
    }

    it('accepts inviting a previous opponent', async () => {
      await seedRematch();
      await assertSucceeds(invite());
    });

    it('refuses it when the recipient blocked the inviter', async () => {
      await seedRematch([[`users/${BOB}/blocks/${ALICE}`, blockDoc()]]);
      await assertFails(invite());
    });

    it('refuses it when the inviter blocked the recipient', async () => {
      await seedRematch([[`users/${ALICE}/blocks/${BOB}`, blockDoc()]]);
      await assertFails(invite());
    });

    it('refuses it when the recipient turned rematch invitations off', async () => {
      await seedRematch([[`users/${BOB}/settings/preferences`, { allowRematchInvites: false }]]);
      await assertFails(invite());
    });

    it('accepts it when the recipient left rematch invitations on', async () => {
      await seedRematch([[`users/${BOB}/settings/preferences`, { allowRematchInvites: true }]]);
      await assertSucceeds(invite());
    });
  });

  describe('a league invitation via a challenge', () => {
    const VIA = id20('viaChal');

    function seedLeague(extra = []) {
      return seedDocs([
        ...learnerDocs(ALICE, 'Alice'),
        ...learnerDocs(BOB, 'Bob'),
        [`leagues/${LID}`, leagueDoc()],
        [`leagues/${LID}/members/${ALICE}`, ownerMember()],
        [`challenges/${VIA}`, challengeDoc({ participantCount: 2 })],
        [`challenges/${VIA}/attempts/${ALICE}`, attemptDoc(ALICE)],
        [`challenges/${VIA}/attempts/${BOB}`, attemptDoc(BOB)],
        ...extra,
      ]);
    }

    function invite(preview = { name: 'Volt Club', emblemId: 'league-bolt' }) {
      const alice = db(ALICE);
      const batch = writeBatch(alice);
      batch.set(doc(alice, `leagueInvitations/${LID}~${BOB}`), {
        leagueId: LID, inviterId: ALICE, recipientId: BOB, viaChallengeId: VIA,
        state: 'pending', maxUses: 1, uses: 0, preview, createdAt: serverTimestamp(),
      });
      batch.set(doc(alice, `limits/${ALICE}/actions/leagueInvite`), { count: 1, start: serverTimestamp() });
      return batch.commit();
    }

    it('accepts inviting an opponent', async () => {
      await seedLeague();
      await assertSucceeds(invite());
    });

    it('refuses it when the inviter blocked the recipient', async () => {
      await seedLeague([[`users/${ALICE}/blocks/${BOB}`, blockDoc()]]);
      await assertFails(invite());
    });

    it('refuses it when the recipient blocked the inviter', async () => {
      await seedLeague([[`users/${BOB}/blocks/${ALICE}`, blockDoc()]]);
      await assertFails(invite());
    });

    it('refuses it when the recipient turned rematch invitations off', async () => {
      await seedLeague([[`users/${BOB}/settings/preferences`, { allowRematchInvites: false }]]);
      await assertFails(invite());
    });

    it('accepts a preview with the description and member count as they are', async () => {
      await seedLeague();
      await assertSucceeds(invite({
        name: 'Volt Club', emblemId: 'league-bolt', description: 'Weekly circuits', memberCount: 1,
      }));
    });

    it('refuses a preview with a made-up member count', async () => {
      await seedLeague();
      await assertFails(invite({
        name: 'Volt Club', emblemId: 'league-bolt', description: 'Weekly circuits', memberCount: 9,
      }));
    });

    it('refuses a preview with another description', async () => {
      await seedLeague();
      await assertFails(invite({
        name: 'Volt Club', emblemId: 'league-bolt', description: 'Free prizes', memberCount: 1,
      }));
    });
  });
});

// =============================================================================================
// Friendly challenges of official labs
// =============================================================================================

describe('friendly challenges', () => {
  const CID = id20('friendlyChal');

  beforeEach(async () => {
    await seedDocs(learnerDocs(ALICE, 'Alice'));
  });

  function create(challenge) {
    const alice = db(ALICE);
    const batch = writeBatch(alice);
    batch.set(doc(alice, `challenges/${CID}`), challenge);
    batch.set(doc(alice, `challenges/${CID}/attempts/${ALICE}`), attemptDoc(ALICE));
    batch.set(doc(alice, `limits/${ALICE}/actions/challenge`), { count: 1, start: serverTimestamp() });
    return batch.commit();
  }

  it('accepts a friendly challenge drawn from official labs', async () => {
    await assertSucceeds(create(challengeDoc({ kind: 'friendly' })));
  });

  it("refuses a friendly challenge including 'electronics/p0/01'", async () => {
    await assertFails(create(challengeDoc({
      kind: 'friendly',
      sequence: sequence('electronics', ['electronics/p0/01', 'electronics/p1/02', 'electronics/p1/03']),
    })));
  });

  it('refuses a friendly challenge that repeats a lab', async () => {
    await assertFails(create(challengeDoc({
      kind: 'friendly',
      sequence: sequence('electronics', ['electronics/p1/01', 'electronics/p1/01', 'electronics/p1/03']),
    })));
  });
});

// =============================================================================================
// The league-ownership activity entry
// =============================================================================================

describe('league ownership activity', () => {
  const entryId = `league_ownership~${LID}~-~${ALICE}`;
  const entry = () => ({
    category: 'league_ownership',
    resourceKind: 'league',
    resourceId: LID,
    actorId: ALICE,
    createdAt: serverTimestamp(),
    read: false,
  });

  it('accepts the former owner telling the new owner, after leaving', async () => {
    await seedDocs([
      ...learnerDocs(ALICE, 'Alice'),
      ...learnerDocs(BOB, 'Bob'),
      [`leagues/${LID}`, leagueDoc({ ownerId: BOB, memberChangeId: ALICE })],
      [`leagues/${LID}/members/${BOB}`, { uid: BOB, role: 'owner', joinedAt: serverTimestamp(), points: 0 }],
    ]);
    await assertSucceeds(setDoc(doc(db(ALICE), `users/${BOB}/activity/${entryId}`), entry()));
  });

  it('refuses it from someone who is still a member', async () => {
    await seedDocs([
      ...learnerDocs(ALICE, 'Alice'),
      ...learnerDocs(BOB, 'Bob'),
      [`leagues/${LID}`, leagueDoc({ ownerId: BOB, memberChangeId: ALICE, memberCount: 2 })],
      [`leagues/${LID}/members/${ALICE}`, { uid: ALICE, role: 'member', joinedAt: serverTimestamp(), points: 0 }],
      [`leagues/${LID}/members/${BOB}`, { uid: BOB, role: 'owner', joinedAt: serverTimestamp(), points: 0 }],
    ]);
    await assertFails(setDoc(doc(db(ALICE), `users/${BOB}/activity/${entryId}`), entry()));
  });

  it('refuses it to someone who does not own the league', async () => {
    await seedDocs([
      ...learnerDocs(ALICE, 'Alice'),
      ...learnerDocs(BOB, 'Bob'),
      [`leagues/${LID}`, leagueDoc({ ownerId: 'carol', memberChangeId: ALICE })],
    ]);
    await assertFails(setDoc(doc(db(ALICE), `users/${BOB}/activity/${entryId}`), entry()));
  });
});

